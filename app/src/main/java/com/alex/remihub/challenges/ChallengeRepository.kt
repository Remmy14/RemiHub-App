package com.alex.remihub.challenges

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

fun challengeBody(vararg fields: Pair<String, Any?>): JsonObject =
    GsonBuilder().serializeNulls().create().toJsonTree(fields.toMap()).asJsonObject

class ChallengeRepository(private val api: ChallengeService = RetrofitClient.challengeService) {
    suspend fun list() = api.list().data
    suspend fun detail(id: String) = api.detail(id).data
    suspend fun entries(id: String, offset: Int = 0) = api.entries(id, offset = offset).data
    suspend fun create(body: JsonObject) = api.create(body).data
    suspend fun update(id: String, body: JsonObject) = api.update(id, body).data
    suspend fun participants(id: String, ids: List<String>) = api.participants(id, challengeBody("participant_ids" to ids)).data
    suspend fun createEntry(id: String, body: JsonObject) = api.createEntry(id, body).data
    suspend fun updateEntry(id: String, entry: String, body: JsonObject) = api.updateEntry(id, entry, body).data
    suspend fun deleteEntry(id: String, entry: String) = api.deleteEntry(id, entry)
    suspend fun deleteEntryPhoto(id: String, entry: String, photo: String) = api.deleteEntryPhoto(id, entry, photo)
    suspend fun history(id: String) = api.weighins(id).data
    suspend fun createWeighin(id: String, body: JsonObject) = api.createWeighin(id, body).data
    suspend fun updateWeighin(id: String, weighin: String, body: JsonObject) = api.updateWeighin(id, weighin, body).data
    suspend fun deleteWeighin(id: String, weighin: String) = api.deleteWeighin(id, weighin)
    suspend fun consent(id: String, consent: WeightConsent) = api.consent(id, consent).data
    suspend fun sharePhoto(id: String, weighin: String, photo: String, share: Boolean) =
        api.shareWeighinPhoto(id, weighin, photo, challengeBody("share_photo" to share)).data
    suspend fun deleteWeighinPhoto(id: String, weighin: String, photo: String) = api.deleteWeighinPhoto(id, weighin, photo)

    suspend fun upload(id: String, owner: String, weight: Boolean, resolver: ContentResolver, uri: Uri) {
        val mime = resolver.getType(uri) ?: throw IOException("Unsupported photo format")
        val allowed = if (weight) setOf("image/jpeg", "image/png", "image/webp")
            else setOf("image/jpeg", "image/png", "image/webp", "image/heic", "image/heif")
        if (mime !in allowed) throw IOException("Unsupported photo format")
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
        val extension = when (mime) { "image/jpeg" -> "jpg"; "image/png" -> "png"; "image/webp" -> "webp"; "image/heic" -> "heic"; else -> "heif" }
        val part = MultipartBody.Part.createFormData("file", "challenge.$extension", bytes.toRequestBody(mime.toMediaType()))
        if (weight) api.uploadWeighinPhoto(id, owner, part) else api.uploadEntryPhoto(id, owner, part)
    }

    fun message(error: Throwable): String = when (error) {
        is HttpException -> when (error.code()) {
            401 -> "Session expired. Sign in again."
            403 -> "You do not have access to this challenge."
            404 -> "Challenge item is unavailable. Refresh and try again."
            409 -> "This action conflicts with the challenge state. Refresh and try again."
            413 -> "Photo is too large."
            422 -> "Check the entered values and try again."
            503 -> "Challenges is temporarily unavailable."
            else -> "Challenge request failed (${error.code()})."
        }
        is IOException -> error.message ?: "Unable to connect to RemiHub."
        else -> error.message ?: "Unable to complete this action."
    }
}
