package com.alex.remihub.settings

import com.alex.remihub.common.RetrofitClient
import com.google.gson.Gson
import retrofit2.HttpException
import java.io.IOException
import java.util.Locale

interface RemoteSettingsDataSource {
    suspend fun loadPortal(): LandingPageSettings
    suspend fun savePortal(settings: LandingPageSettings): LandingPageSettings
    suspend fun listUsers(): List<EnrolledUser>
    suspend fun enroll(firebaseUid: String, email: String): EnrolledUser
    suspend fun updateUser(userId: String, isActive: Boolean, modules: List<String>): EnrolledUser
    fun userMessage(error: Throwable): String
}

class RemoteSettingsRepository(
    private val portal: PortalSettingsService = RetrofitClient.portalSettingsService,
    private val users: UserManagementService = RetrofitClient.userManagementService,
    private val gson: Gson = Gson()
) : RemoteSettingsDataSource {
    override suspend fun loadPortal() = portal.load().data
    override suspend fun savePortal(settings: LandingPageSettings) = portal.save(settings).data
    override suspend fun listUsers() = users.list().data
    override suspend fun enroll(firebaseUid: String, email: String) =
        users.enroll(EnrollMemberRequest(firebaseUid.trim(), email.trim().lowercase(Locale.ROOT))).data

    override suspend fun updateUser(userId: String, isActive: Boolean, modules: List<String>) =
        users.update(userId, UpdateMemberAccessRequest(isActive, replacementGrants(modules))).data

    override fun userMessage(error: Throwable): String = when (error) {
        is HttpException -> {
            val detail = runCatching {
                error.response()?.errorBody()?.string()
                    ?.let { gson.fromJson(it, SettingsError::class.java).detail }
            }.getOrNull()
            detail?.takeIf { it.isNotBlank() } ?: when (error.code()) {
                401 -> "Sign in again to use Settings."
                403 -> "Administrator access is required."
                else -> "Settings request failed (${error.code()})."
            }
        }
        is IOException -> "Unable to reach RemiHub."
        else -> "Unable to complete the request."
    }
}

private data class SettingsError(val detail: String?)

// The API replaces a member's complete grant set, including any keys the client does not know.
fun replacementGrants(modules: Iterable<String>): List<String> = modules.distinct().sorted()

fun canEditAccess(user: EnrolledUser): Boolean = user.role == "member"

data class ModuleGrant(val key: String, val label: String)

val privateModuleGrants = listOf(
    ModuleGrant("pool", "Pool"), ModuleGrant("plex", "Plex"),
    ModuleGrant("fieldwatch", "Fieldwatch"), ModuleGrant("auto_logins", "Auto Logins"),
    ModuleGrant("speedtest", "Speedtest"), ModuleGrant("autographs", "Autographs"),
    ModuleGrant("weather", "Weather"), ModuleGrant("rh_storage", "RH-Storage"),
    ModuleGrant("fitness", "Fitness"), ModuleGrant("fitness_challenges", "Fitness Challenges"),
    ModuleGrant("finance", "Finance"), ModuleGrant("kids_investing", "Kids Investing"),
    ModuleGrant("mead", "Mead"), ModuleGrant("weightlifting", "Weightlifting"),
    ModuleGrant("spotify", "Spotify"), ModuleGrant("vehicles", "Vehicles"),
    ModuleGrant("blue_jackets", "Blue Jackets"), ModuleGrant("adventures", "Adventures"),
    ModuleGrant("drink_tracker", "Drink Tracker"), ModuleGrant("christmas", "Christmas Planner"),
    ModuleGrant("humidor", "Humidor")
)

fun grantOptions(current: List<String>): List<ModuleGrant> {
    val known = privateModuleGrants.map { it.key }.toSet()
    return (privateModuleGrants + current.filterNot { it in known }.map { ModuleGrant(it, it) })
        .sortedWith(compareBy<ModuleGrant> { it.label.lowercase(Locale.ROOT) }.thenBy { it.key })
}
