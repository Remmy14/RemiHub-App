package com.alex.remihub.agent

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.alex.remihub.common.RetrofitClient
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Query

private val Context.quotaPaceDataStore by preferencesDataStore("codex_quota_pace")

/** The old value has no owner. It is never applied or uploaded without an account-confirmed action. */
class QuotaPacePreferences(private val context: Context) {
    private val key = intPreferencesKey("on_pace_range")
    suspend fun legacyCandidate(): Int? = context.quotaPaceDataStore.data.first()[key]?.takeIf { it in 0..100 }
}

data class PacePreferenceResponse(val data: PacePreferenceData?)
data class PacePreferenceData(
    @SerializedName("pace_tolerance_points") val points: Int?,
    @SerializedName("pace_tolerance_is_set") val isSet: Boolean?
)

data class PaceWriteRequest(
    @SerializedName("pace_tolerance_points") val points: Int,
    @SerializedName("import_if_unset") val importIfUnset: Boolean? = null
)

interface PacePreferenceService {
    @GET("portal/preferences/quick-access")
    suspend fun load(@Query("include_pace") includePace: Boolean = true): PacePreferenceResponse

    @PUT("portal/preferences/quick-access")
    suspend fun save(@Body request: PaceWriteRequest): PacePreferenceResponse
}

data class PacePreferenceState(
    val points: Int = QuotaPaceMath.DEFAULT_RANGE,
    val confirmed: Boolean = false,
    val isSet: Boolean = false,
    val loading: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val legacyCandidate: Int? = null
) {
    val paceReady: Boolean get() = confirmed && error == null
}

val LocalPacePreference = staticCompositionLocalOf { PacePreferenceState() }

interface PacePreferenceSource {
    val state: StateFlow<PacePreferenceState>
    suspend fun refresh()
    /** Returns the server's winning value only when this write was confirmed. */
    suspend fun save(points: Int, importIfUnset: Boolean = false): Int?
}

class ServerPacePreferenceSource(
    private val service: PacePreferenceService,
    private val readLegacy: suspend () -> Int?,
    val userId: String
) : PacePreferenceSource {
    constructor(context: Context, userId: String) : this(RetrofitClient.pacePreferenceService,
        { QuotaPacePreferences(context.applicationContext).legacyCandidate() }, userId)
    private val mutex = Mutex()
    private val mutable = MutableStateFlow(PacePreferenceState())
    override val state: StateFlow<PacePreferenceState> = mutable

    override suspend fun refresh() = mutex.withLock {
        mutable.value = mutable.value.copy(loading = true, error = null)
        try {
            val winner = requireNotNull(service.load().data)
            val points = requireNotNull(winner.points).also { require(it in 0..100) }
            val isSet = requireNotNull(winner.isSet)
            val candidate = if (isSet) null else try { readLegacy()?.takeIf { it in 0..100 } }
                catch (error: CancellationException) { throw error }
                catch (error: Exception) { null }
            mutable.value = mutable.value.copy(points = points, confirmed = true,
                isSet = isSet, legacyCandidate = candidate, error = null)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            // Keep the last confirmed server value on a failed reread.
            mutable.value = mutable.value.copy(error = "Pace preference could not be loaded. Retry.")
        } finally {
            mutable.value = mutable.value.copy(loading = false)
        }
    }

    override suspend fun save(points: Int, importIfUnset: Boolean): Int? = mutex.withLock {
        require(points in 0..100)
        if (importIfUnset && (mutable.value.isSet || mutable.value.legacyCandidate != points)) return@withLock null
        mutable.value = mutable.value.copy(saving = true, error = null)
        try {
            val winner = requireNotNull(service.save(PaceWriteRequest(points, if (importIfUnset) true else null)).data)
            val saved = requireNotNull(winner.points).also { require(it in 0..100) }
            require(winner.isSet == true)
            mutable.value = mutable.value.copy(points = saved, confirmed = true,
                isSet = true, legacyCandidate = null, error = null)
            saved
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            mutable.value = mutable.value.copy(error = "Save could not be confirmed. Reload the saved preference before trying again.")
            null
        } finally {
            mutable.value = mutable.value.copy(saving = false)
        }
    }
}
