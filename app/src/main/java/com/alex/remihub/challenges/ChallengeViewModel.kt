package com.alex.remihub.challenges

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alex.remihub.common.RetrofitClient
import com.alex.remihub.settings.EnrolledUser
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class ChallengeUiState(
    val list: List<Challenge> = emptyList(), val selectedId: String? = null,
    val detail: Challenge? = null, val entries: List<ChallengeEntry> = emptyList(),
    val history: WeightHistory? = null, val users: List<EnrolledUser> = emptyList(),
    val loading: Boolean = false, val busy: Boolean = false,
    val error: String? = null, val notice: String? = null,
    val pendingPhotos: PendingChallengePhotos? = null,
    val savedRecordRevision: Long = 0, val adminResetRevision: Long = 0
)

data class PendingChallengePhotos(
    val challengeId: String, val recordId: String, val weight: Boolean,
    val failed: List<IndexedValue<Uri>>, val total: Int
) {
    val failedPositions: String get() = failed.joinToString(", ") { (it.index + 1).toString() }
}

internal suspend fun <T> failedUploads(
    items: List<IndexedValue<T>>, upload: suspend (T) -> Unit
): List<IndexedValue<T>> = items.filter { item ->
    try { upload(item.value); false }
    catch (cancel: CancellationException) { throw cancel }
    catch (_: Exception) { true }
}

class ChallengeViewModel(
    private val repo: ChallengeRepository = ChallengeRepository(),
    initialState: ChallengeUiState = ChallengeUiState()
) : ViewModel() {
    private val state = MutableStateFlow(initialState)
    val ui = state.asStateFlow()

    fun refreshList(admin: Boolean = false) = viewModelScope.launch {
        state.update { it.copy(loading = true, error = null) }
        try {
            val rows = repo.list()
            state.update { it.copy(list = rows, loading = false) }
            if (admin) loadUsers()
            val id = state.value.selectedId?.takeIf { selected -> rows.any { it.id == selected } }
                ?: rows.firstOrNull { it.status == "active" }?.id
                ?: rows.firstOrNull { it.status == "upcoming" }?.id
                ?: rows.firstOrNull()?.id
            if (id != null && rows.any { it.id == id }) select(id)
            else if (state.value.selectedId != null) state.update { it.copy(selectedId = null, detail = null, entries = emptyList(), history = null) }
        } catch (cancel: CancellationException) { throw cancel }
        catch (error: Throwable) { state.update { it.copy(loading = false, error = repo.message(error)) } }
    }

    fun loadUsers() = viewModelScope.launch {
        try {
            val users = RetrofitClient.userManagementService.list().data
            state.update { it.copy(users = users) }
        }
        catch (cancel: CancellationException) { throw cancel }
        catch (error: Throwable) { state.update { it.copy(error = repo.message(error)) } }
    }

    fun select(id: String) = viewModelScope.launch {
        state.update {
            if (it.selectedId == id) it.copy(loading = true, error = null)
            else it.copy(selectedId = id, detail = null, entries = emptyList(), history = null, loading = true, error = null)
        }
        reload(id)
    }

    private suspend fun reload(id: String): Boolean {
        var detailLoaded = false
        try {
            val detail = repo.detail(id)
            if (state.value.selectedId == id) state.update { it.copy(detail = detail) }
            detailLoaded = true
            val entries = if (detail.type in setOf("cumulative_distance", "weekly_workouts", "cumulative_steps")) repo.entries(id) else emptyList()
            val member = detail.participants.any { it.userId == currentUserId }
            val history = if (detail.type == "percentage_weight_loss" && member) repo.history(id) else null
            if (state.value.selectedId == id) state.update { it.copy(detail = detail, entries = entries, history = history, loading = false) }
            try {
                val rows = repo.list()
                state.update { it.copy(list = rows) }
            }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Throwable) { /* Detail was refreshed; keep it available if list refresh fails. */ }
            return true
        } catch (cancel: CancellationException) { throw cancel }
        catch (error: Throwable) { if (state.value.selectedId == id) state.update { it.copy(loading = false, error = repo.message(error)) }; return detailLoaded }
    }

    private var currentUserId: String = ""
    fun setUser(id: String) {
        if (currentUserId.isNotEmpty() && currentUserId != id) state.value = ChallengeUiState()
        currentUserId = id
    }

    fun more() = viewModelScope.launch {
        val id = state.value.selectedId ?: return@launch
        val offset = state.value.entries.size
        if (state.value.busy) return@launch
        state.update { it.copy(busy = true) }
        try {
            val next = repo.entries(id, offset)
            if (state.value.selectedId == id && state.value.entries.size == offset)
                state.update { it.copy(entries = it.entries + next) }
        } catch (error: Throwable) { state.update { it.copy(error = repo.message(error)) } }
        finally { state.update { it.copy(busy = false) } }
    }

    fun mutate(action: suspend (ChallengeRepository, String) -> Unit) = viewModelScope.launch {
        val id = state.value.selectedId ?: return@launch
        if (state.value.busy) return@launch
        state.update { it.copy(busy = true, error = null, notice = null) }
        try { action(repo, id); reload(id) }
        catch (cancel: CancellationException) { throw cancel }
        catch (error: Throwable) {
            state.update { it.copy(error = repo.message(error)) }
            reload(id)
        } finally { state.update { it.copy(busy = false) } }
    }

    fun saveChallenge(body: JsonObject, participantIds: List<String>, creating: Boolean) = viewModelScope.launch {
        if (state.value.busy) return@launch
        state.update { it.copy(busy = true, error = null, notice = null) }
        try {
            var participantsFailed = false
            val id = if (creating) repo.create(body).id else {
                val selected = state.value.selectedId ?: return@launch
                repo.update(selected, body)
                val before = state.value.detail?.participants?.map { it.userId }?.toSet().orEmpty()
                if (before != participantIds.toSet()) {
                    try { repo.participants(selected, participantIds) }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (error: Throwable) {
                        participantsFailed = true
                        state.update { it.copy(notice = "Challenge details saved, but participants were not updated: ${repo.message(error)}") }
                    }
                }
                selected
            }
            state.update { it.copy(selectedId = id) }
            val refreshed = reload(id)
            if (participantsFailed && refreshed) state.update { it.copy(adminResetRevision = it.adminResetRevision + 1) }
        } catch (cancel: CancellationException) { throw cancel }
        catch (error: Throwable) { state.update { it.copy(error = repo.message(error)) } }
        finally { state.update { it.copy(busy = false) } }
    }

    fun saveEntry(body: JsonObject, editing: String?, photos: List<Uri>, resolver: ContentResolver) =
        saveRecord(body, editing, photos, resolver, weight = false)

    fun saveWeighin(body: JsonObject, editing: String?, photos: List<Uri>, resolver: ContentResolver) =
        saveRecord(body, editing, photos, resolver, weight = true)

    private fun saveRecord(body: JsonObject, editing: String?, photos: List<Uri>, resolver: ContentResolver, weight: Boolean) = viewModelScope.launch {
        val id = state.value.selectedId ?: return@launch
        if (state.value.busy || state.value.pendingPhotos != null) return@launch
        state.update { it.copy(busy = true, error = null, notice = null) }
        try {
            val recordId = if (weight) {
                if (editing == null) repo.createWeighin(id, body).id else repo.updateWeighin(id, editing, body).id
            } else {
                if (editing == null) repo.createEntry(id, body).id else repo.updateEntry(id, editing, body).id
            }
            state.update { it.copy(savedRecordRevision = it.savedRecordRevision + 1) }
            val failed = failedUploads(photos.withIndex().toList()) { photo -> repo.upload(id, recordId, weight, resolver, photo) }
            if (failed.isNotEmpty()) {
                val pending = PendingChallengePhotos(id, recordId, weight, failed, photos.size)
                state.update { it.copy(pendingPhotos = pending, notice = "Record saved. Photos ${pending.failedPositions} of ${pending.total} failed to upload. Retry photos on the saved record.") }
            } else state.update { it.copy(notice = "Record saved${if (photos.isNotEmpty()) " with photos" else ""}.") }
            reload(id)
        } catch (cancel: CancellationException) { throw cancel }
        catch (error: Throwable) {
            val duplicateHint = !weight && state.value.detail?.type == "cumulative_steps" && error is HttpException && error.code() == 409
            state.update { it.copy(error = if (duplicateHint) "Unable to save daily steps. A total may already exist for this date; check history and edit that entry. ${repo.message(error)}" else repo.message(error)) }
        }
        finally { state.update { it.copy(busy = false) } }
    }

    fun retryPhotos(resolver: ContentResolver) = viewModelScope.launch {
        val pending = state.value.pendingPhotos ?: return@launch
        if (state.value.busy) return@launch
        state.update { it.copy(busy = true, error = null) }
        try {
            val failed = failedUploads(pending.failed) { photo ->
                repo.upload(pending.challengeId, pending.recordId, pending.weight, resolver, photo)
            }
            val next = pending.copy(failed = failed)
            state.update { it.copy(pendingPhotos = next.takeIf { failed.isNotEmpty() },
                notice = if (failed.isEmpty()) "All photos uploaded to the saved record." else "Photos ${next.failedPositions} of ${next.total} still failed. Retry photos on the saved record.") }
            reload(pending.challengeId)
        } catch (cancel: CancellationException) { throw cancel }
        finally { state.update { it.copy(busy = false) } }
    }

    fun dismissPendingPhotos() {
        state.update { it.copy(pendingPhotos = null, notice = "Saved record kept without the remaining photos.") }
    }
}
