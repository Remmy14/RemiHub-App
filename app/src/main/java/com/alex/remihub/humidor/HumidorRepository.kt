package com.alex.remihub.humidor

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import com.alex.remihub.common.RetrofitClient
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

internal fun groupedInventory(items: List<Placement>): Map<String, List<Placement>> =
    items.groupBy { it.cigar_id }

internal fun canLoadMore(loaded: Int, total: Int) = loaded < total

internal fun acceptablePhoto(mime: String, bytes: Int, width: Int, height: Int): Boolean =
    mime in setOf("image/jpeg", "image/png", "image/webp") &&
        bytes in 1..(5 * 1024 * 1024) && width > 0 && height > 0 &&
        width.toLong() * height <= 12_000_000L

/** A stored JSON string is sent byte-for-byte on every retry. Files live outside Android backup. */
class PendingSmokeStore(private val directory: File) {
    private companion object { val lock = Any() }
    private fun fileFor(userId: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(userId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return File(directory, "humidor-smoke-$digest.json")
    }

    fun read(userId: String): String? = synchronized(lock) {
        fileFor(userId).takeIf { it.exists() }?.readText(Charsets.UTF_8)
    }

    /** Never replace an unconfirmed request, even if an in-memory guard is stale. */
    fun saveIfAbsent(userId: String, body: String): Boolean = synchronized(lock) {
        val target = fileFor(userId)
        if (target.exists()) return@synchronized false
        directory.mkdirs()
        val temporary = File(directory, "${target.name}.tmp")
        FileOutputStream(temporary).use { output ->
            output.write(body.toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        try {
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        true
    }

    fun owns(userId: String, body: String): Boolean = synchronized(lock) {
        read(userId) == body
    }

    fun clearIfMatches(userId: String, body: String): Boolean = synchronized(lock) {
        if (read(userId) != body) return@synchronized false
        val target = fileFor(userId)
        if (target.exists() && !target.delete()) throw IOException("Unable to clear pending smoke")
        true
    }

    fun abandon(userId: String) = synchronized(lock) {
        val target = fileFor(userId)
        if (target.exists() && !target.delete()) throw IOException("Unable to abandon pending smoke")
    }
}

class HumidorRepository(
    private val api: HumidorService = RetrofitClient.humidorService,
    private val gson: Gson = GsonBuilder().serializeNulls().create()
) {
    suspend fun search(q: String) = api.search(q).data
    suspend fun cigars(q: String, offset: Int = 0) = api.cigars(q, 200, offset).data
    suspend fun cigar(id: String) = api.cigar(id).data
    suspend fun saveCigar(input: CigarInput, id: String? = null): Cigar {
        val body = gson.toJson(input).toRequestBody("application/json; charset=utf-8".toMediaType())
        return if (id == null) api.createCigar(body).data else api.editCigar(id, body).data
    }
    suspend fun providerVariants(match: CatalogMatch): List<ProviderVariant> {
        val data = api.provider(match.provider, match.source_id, match.display_text).data
        val variants = if (data.isJsonObject && data.asJsonObject.has("variants"))
            data.asJsonObject.getAsJsonArray("variants").toList() else listOf(data)
        return variants.map { gson.fromJson(it, ProviderVariant::class.java) }
    }
    suspend fun locations() = api.locations().data
    suspend fun saveLocation(input: LocationInput, id: String? = null) =
        if (id == null) api.createLocation(input).data else api.editLocation(id, input).data
    suspend fun archiveLocation(id: String) = api.archiveLocation(id).data
    suspend fun inventory(filters: InventoryFilters, offset: Int = 0) = api.inventory(
        filters.cigarId, filters.locationId, filters.q, filters.wrapper, filters.strength,
        filters.minAgeDays, filters.minRestDays, 200, offset).data
    suspend fun batches(cigarId: String) = api.batches(cigarId).data
    suspend fun placements(batchId: String) = api.placements(batchId).data
    suspend fun add(input: AddInput) = api.add(input).data
    suspend fun remove(input: MovementInput) = api.remove(input).data
    suspend fun transfer(input: TransferInput) = api.transfer(input).data
    suspend fun adjust(input: AdjustInput) = api.adjust(input).data
    suspend fun history(offset: Int = 0) = api.history(200, offset).data
    suspend fun smokes(cigarId: String? = null, offset: Int = 0) = api.smokes(cigarId, 200, offset).data
    suspend fun dashboard() = api.dashboard().data
    fun smokeJson(input: SmokeInput): String = gson.toJson(input)
    fun pendingInput(json: String): SmokeInput = gson.fromJson(json, SmokeInput::class.java)
    suspend fun smoke(json: String) = api.smoke(json.toRequestBody("application/json; charset=utf-8".toMediaType())).data
    suspend fun photos(smokeId: String) = api.photos(smokeId).data
    suspend fun deletePhoto(smokeId: String, photoId: String) = api.deletePhoto(smokeId, photoId)
    suspend fun photoBytes(smokeId: String, photoId: String, original: Boolean) = withContext(Dispatchers.IO) {
        (if (original) api.original(smokeId, photoId) else api.thumbnail(smokeId, photoId))
            .use { it.bytes() }
    }
    suspend fun upload(smokeId: String, resolver: ContentResolver, uri: Uri): Photo {
        val mime = resolver.getType(uri) ?: throw IOException("Unknown photo type")
        val extension = when (mime) {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> throw IOException("Choose a JPEG, PNG, or WebP photo")
        }
        val bytes = withContext(Dispatchers.IO) {
            resolver.openInputStream(uri)?.use { stream ->
                val output = ByteArrayOutputStream()
                val chunk = ByteArray(65536)
                while (true) {
                    val count = stream.read(chunk)
                    if (count < 0) break
                    if (output.size() + count > 5 * 1024 * 1024) throw IOException("Photo exceeds 5 MiB")
                    output.write(chunk, 0, count)
                }
                output.toByteArray()
            } ?: throw IOException("Unable to read photo")
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (!acceptablePhoto(mime, bytes.size, bounds.outWidth, bounds.outHeight))
            throw IOException("Photo exceeds 12 MP or is invalid")
        val part = MultipartBody.Part.createFormData("file", "humidor.$extension",
            bytes.toRequestBody(mime.toMediaType()))
        return api.upload(smokeId, part).data
    }

    fun message(error: Throwable): String = when (error) {
        is HttpException -> when (error.code()) {
            400, 422 -> "Check the entered values and dates."
            401 -> "Sign in again to use Humidor."
            403 -> "You no longer have Humidor access."
            404 -> "Record unavailable. Refresh and try again."
            409 -> "This record conflicts with current stock or an existing variant. Refresh and try again."
            413 -> "Photo exceeds 5 MiB."
            503 -> "Catalog provider is unavailable. You can enter a cigar manually."
            else -> "Humidor request failed (${error.code()})."
        }
        is IOException -> error.message ?: "Unable to reach RemiHub. Retry when connected."
        else -> "Unable to complete Humidor request."
    }
}
