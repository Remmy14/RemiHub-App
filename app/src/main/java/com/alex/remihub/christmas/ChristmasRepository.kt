package com.alex.remihub.christmas

import com.alex.remihub.common.RetrofitClient
import com.alex.remihub.settings.UserManagementService
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.IOException

fun christmasBody(vararg fields: Pair<String, Any?>): JsonObject = JsonObject().apply {
    fields.forEach { (key, value) -> when (value) {
        null -> add(key, JsonNull.INSTANCE)
        is Boolean -> addProperty(key, value)
        is Number -> addProperty(key, value)
        else -> addProperty(key, value.toString())
    } }
}

// Gson's default converter omits JsonNull members; PATCH must transmit explicit clears.
internal fun JsonObject.toChristmasRequestBody(): RequestBody =
    toString().toRequestBody("application/json; charset=utf-8".toMediaType())

class ChristmasRepository(
    private val api: ChristmasService = RetrofitClient.christmasService,
    private val usersApi: UserManagementService = RetrofitClient.userManagementService
) {
    suspend fun purchaserMembers() = usersApi.list().data
    suspend fun years() = api.years().data
    suspend fun createYear(year: Int, source: Int?) = api.createYear(christmasBody("year" to year, "copy_from_year" to source).toChristmasRequestBody()).data
    suspend fun dashboard(year: Int) = api.dashboard(year).data
    suspend fun comparison(year: Int) = api.comparison(year).data
    suspend fun gifts(year: Int) = api.gifts(year).data
    suspend fun shopping(year: Int) = api.shopping(year).data
    suspend fun createRecipient(year: Int, body: JsonObject) { api.createRecipient(year, body.toChristmasRequestBody()) }
    suspend fun updateRecipient(year: Int, id: String, body: JsonObject) { api.updateRecipient(year, id, body.toChristmasRequestBody()) }
    suspend fun deleteRecipient(year: Int, id: String) { api.deleteRecipient(year, id) }
    suspend fun createSection(year: Int, recipient: String, body: JsonObject) { api.createSection(year, recipient, body.toChristmasRequestBody()) }
    suspend fun updateSection(year: Int, recipient: String, section: String, body: JsonObject) { api.updateSection(year, recipient, section, body.toChristmasRequestBody()) }
    suspend fun deleteSection(year: Int, recipient: String, section: String) { api.deleteSection(year, recipient, section) }
    suspend fun createGift(year: Int, recipient: String, body: JsonObject) { api.createGift(year, recipient, body.toChristmasRequestBody()) }
    suspend fun updateGift(year: Int, id: String, body: JsonObject) { api.updateGift(year, id, body.toChristmasRequestBody()) }
    suspend fun deleteGift(year: Int, id: String) { api.deleteGift(year, id) }
    fun message(error: Throwable): String = when (error) {
        is HttpException -> when (error.code()) {
            401 -> "Sign in again to access Christmas Planner."
            403 -> "Your account does not have Christmas Planner access."
            404 -> "This item is no longer available. Refresh and try again."
            409 -> "This change conflicts with existing gifts or a year. Refresh and try again."
            422 -> "Check the entered values and try again."
            else -> "Christmas request failed (${error.code()})."
        }
        is IOException -> "Unable to reach RemiHub. Check your connection and retry."
        else -> "Christmas request failed. Try again."
    }
}
