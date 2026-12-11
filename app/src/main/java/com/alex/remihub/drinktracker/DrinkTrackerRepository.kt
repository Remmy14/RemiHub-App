package com.alex.remihub.drinktracker

import android.content.ContentResolver
import android.net.Uri
import com.alex.remihub.common.RetrofitClient
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun trackerBody(vararg fields: Pair<String, Any?>): JsonObject =
    GsonBuilder().serializeNulls().create().toJsonTree(fields.toMap()).asJsonObject

internal fun offsetTimestamp(local: String, zone: ZoneId = ZoneId.systemDefault()): String =
    LocalDateTime.parse(local).atZone(zone).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

internal fun localTimestamp(value: String, zone: ZoneId = ZoneId.systemDefault()): String =
    java.time.OffsetDateTime.parse(value).atZoneSameInstant(zone).toLocalDateTime()
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))

class DrinkTrackerRepository(private val api: DrinkTrackerService = RetrofitClient.drinkTrackerService) {
    private val timezone get() = ZoneId.systemDefault().id

    private suspend fun <T> pages(fetch: suspend (Int) -> TrackerPage<T>): List<T> {
        val result = mutableListOf<T>()
        while (true) {
            val page = fetch(result.size)
            result += page.items
            if (page.items.isEmpty() || result.size >= page.total) return result
        }
    }

    suspend fun drinks(query: String = "") = pages { api.drinks(query, offset = it).data }
    suspend fun consumptions(start: LocalDate, end: LocalDate) = pages { api.consumptions(start.toString(), end.toString(), timezone, offset = it).data }
    suspend fun reactions(start: LocalDate, end: LocalDate) = pages { api.reactions(start.toString(), end.toString(), timezone, offset = it).data }
    suspend fun consumptionsOn(date: LocalDate, offset: Int = 0) = api.consumptions(date.toString(), date.toString(), timezone, 50, offset).data
    suspend fun consumption(id: String) = api.consumption(id).data
    suspend fun symptoms() = api.symptoms().data
    suspend fun summary(start: LocalDate, end: LocalDate) = api.summary(start.toString(), end.toString(), timezone).data
    suspend fun photos(id: String) = api.photos(id).data

    suspend fun saveDrink(id: String?, body: JsonObject) = if (id == null) api.createDrink(body).data else api.updateDrink(id, body).data
    suspend fun archiveDrink(id: String) = api.archiveDrink(id)
    suspend fun saveConsumption(id: String?, body: JsonObject) = if (id == null) api.createConsumption(body).data else api.updateConsumption(id, body).data
    suspend fun deleteConsumption(id: String) = api.deleteConsumption(id)
    suspend fun assess(id: String, noReaction: Boolean) = api.assess(id, trackerBody("no_reaction" to noReaction)).data
    suspend fun saveReaction(id: String?, body: JsonObject) = if (id == null) api.createReaction(body).data else api.updateReaction(id, body).data
    suspend fun deleteReaction(id: String) = api.deleteReaction(id)
    suspend fun createSymptom(name: String) = api.createSymptom(trackerBody("name" to name.trim())).data
    suspend fun deleteSymptom(id: String) = api.deleteSymptom(id)
    suspend fun deletePhoto(reaction: String, photo: String) = api.deletePhoto(reaction, photo)

    suspend fun uploadPhoto(reaction: String, resolver: ContentResolver, uri: Uri): ReactionPhoto {
        val mime = resolver.getType(uri) ?: throw IOException("Unsupported photo format")
        val extension = when (mime) {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> throw IOException("Choose a JPEG, PNG, or WebP photo")
        }
        val bytes = withContext(Dispatchers.IO) {
            resolver.openInputStream(uri)?.use { stream ->
                val out = ByteArrayOutputStream()
                val chunk = ByteArray(65536)
                while (true) {
                    val count = stream.read(chunk)
                    if (count < 0) break
                    if (out.size() + count > 15 * 1024 * 1024) throw IOException("Photo exceeds 15 MiB")
                    out.write(chunk, 0, count)
                }
                out.toByteArray()
            }
        } ?: throw IOException("Cannot open photo")
        val part = MultipartBody.Part.createFormData("file", "reaction.$extension", bytes.toRequestBody(mime.toMediaType()))
        return api.uploadPhoto(reaction, part).data
    }

    fun message(error: Throwable): String = when (error) {
        is HttpException -> when (error.code()) {
            401 -> "Session expired. Sign in again."
            403 -> "You no longer have Drink Tracker access."
            404 -> "Record unavailable. Refresh and try again."
            409 -> "This item is in use or has changed. Unlink related records first, then retry."
            413 -> "Photo exceeds 15 MiB."
            422 -> "Check the entered values and try again."
            503 -> "Drink Tracker is temporarily unavailable."
            else -> "Drink Tracker request failed (${error.code()})."
        }
        is IOException -> error.message ?: "Unable to connect to RemiHub."
        else -> error.message ?: "Unable to complete this action."
    }
}
