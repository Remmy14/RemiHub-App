package com.alex.remihub.adventures

import android.content.ContentResolver
import android.net.Uri
import com.alex.remihub.common.RetrofitClient
import com.google.gson.Gson
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private const val DEFAULT_MAX_IMAGE_BYTES = 15 * 1024 * 1024

/** FastAPI may return a plain detail string or a list of field validation issues. */
internal fun adventuresErrorDetail(body: String?): String? {
    if (body.isNullOrBlank()) return null
    return runCatching {
        val detail = JsonParser.parseString(body).asJsonObject.get("detail") ?: return@runCatching null
        when {
            detail.isJsonPrimitive && detail.asJsonPrimitive.isString -> detail.asString
            detail.isJsonArray -> detail.asJsonArray.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                val issue = element.asJsonObject
                val message = issue.get("msg")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
                    ?.asString?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                val location = issue.get("loc")?.takeIf { it.isJsonArray }?.asJsonArray
                    ?.mapNotNull { if (it.isJsonPrimitive) it.asString else null }
                    .orEmpty().dropWhile { it == "body" || it == "query" || it == "path" }
                    .joinToString(".")
                if (location.isBlank()) message else "$location: $message"
            }.take(4).joinToString("; ")
            else -> null
        }
    }.getOrNull()?.takeIf(String::isNotBlank)?.take(600)
}

/** Add only fields actually edited. A null is an intentional clear; absence preserves server data. */
fun patch(vararg fields: Pair<String, Any?>): JsonObject = JsonObject().apply {
    fields.forEach { (name, value) ->
        when (value) {
            null -> add(name, JsonNull.INSTANCE)
            is Boolean -> addProperty(name, value)
            is Number -> addProperty(name, value)
            is String -> addProperty(name, value)
            is List<*> -> add(name, Gson().toJsonTree(value))
            else -> error("Unsupported patch field: $name")
        }
    }
}

fun validTripDates(arrival: String?, departure: String?): Boolean {
    if (arrival.isNullOrBlank() && departure.isNullOrBlank()) return true
    if (arrival.isNullOrBlank() || departure.isNullOrBlank()) return false
    return runCatching { !LocalDate.parse(departure).isBefore(LocalDate.parse(arrival)) }.getOrDefault(false)
}

fun tripDuration(arrival: String?, departure: String?): Pair<Long, Long>? {
    if (!validTripDates(arrival, departure) || arrival.isNullOrBlank() || departure.isNullOrBlank()) return null
    val nights = ChronoUnit.DAYS.between(LocalDate.parse(arrival), LocalDate.parse(departure))
    return nights to nights + 1
}

fun monthGrid(month: YearMonth): List<LocalDate?> {
    val leading = month.atDay(1).dayOfWeek.value - 1
    return List(leading) { null } + (1..month.lengthOfMonth()).map(month::atDay)
}

class AdventuresRepository(private val api: AdventuresService = RetrofitClient.adventuresService) {
    suspend fun ingredients(query: String = "") = api.ingredients(query).data
    suspend fun createIngredient(body: JsonObject) = api.createIngredient(body).data
    suspend fun editIngredient(id: String, body: JsonObject) = api.editIngredient(id, body).data
    suspend fun deleteIngredient(id: String) = api.deleteIngredient(id)
    suspend fun meals(query: String = "", favorite: Boolean = false, type: String? = null) = api.meals(query, favorite, type).data
    suspend fun createMeal(body: JsonObject) = api.createMeal(body).data
    suspend fun editMeal(id: String, body: JsonObject) = api.editMeal(id, body).data
    suspend fun deleteMeal(id: String) = api.deleteMeal(id)
    suspend fun mealPlan(trip: String) = api.mealPlan(trip).data
    suspend fun copyMealPlan(trip: String, source: String) = api.copyMealPlan(trip, patch("source_trip_id" to source)).data
    suspend fun setMealSlot(trip: String, date: String, type: String, eatingOut: Boolean) =
        api.setMealSlot(trip, date, type, patch("eating_out" to eatingOut)).data
    suspend fun addPlannedMeal(trip: String, meal: String, date: String, type: String) =
        api.addPlannedMeal(trip, patch("meal_id" to meal, "meal_date" to date, "meal_type" to type)).data
    suspend fun editPlannedMeal(trip: String, id: String, body: JsonObject) = api.editPlannedMeal(trip, id, body).data
    suspend fun deletePlannedMeal(trip: String, id: String) = api.deletePlannedMeal(trip, id)
    suspend fun copyPlannedMeal(trip: String, id: String, date: String, type: String) =
        api.copyPlannedMeal(trip, id, patch("meal_date" to date, "meal_type" to type)).data
    suspend fun saveVariation(trip: String, id: String) = api.saveVariation(trip, id).data
    suspend fun groceries(trip: String) = api.groceries(trip).data
    suspend fun addGrocery(trip: String, body: JsonObject) = api.addGrocery(trip, body).data
    suspend fun editGrocery(trip: String, id: String, body: JsonObject) = api.editGrocery(trip, id, body).data
    suspend fun deleteGrocery(trip: String, id: String) = api.deleteGrocery(trip, id)
    suspend fun allTrips(): List<Trip> {
        val result = mutableListOf<Trip>()
        do {
            val page = trips("all", result.size)
            result.addAll(page.items)
        } while (page.items.isNotEmpty() && result.size < page.total)
        return result
    }
    suspend fun mealPlanSources(targetTripId: String): List<MealPlanSource> = allTrips()
        .filter { it.id != targetTripId }
        .mapNotNull { trip ->
            val tripStart = trip.arrivalDate?.takeIf { trip.departureDate != null }
            val start = tripStart ?: allStays(trip.id).mapNotNull { stay ->
                stay.arrivalDate?.takeIf { stay.departureDate != null }
            }.minOrNull()
            start?.let { MealPlanSource(trip, it) }
        }
    suspend fun attendeeChoices() = api.attendeeChoices().data
    suspend fun dashboard(year: Int) = api.dashboard(year).data
    suspend fun calendar(month: YearMonth) = api.calendar(month.toString()).data
    suspend fun trips(kind: String, offset: Int = 0) = api.trips(kind, offset = offset).data
    suspend fun trip(id: String) = api.trip(id).data
    suspend fun campgrounds(offset: Int = 0) = api.campgrounds(offset = offset).data
    suspend fun campground(id: String) = api.campground(id).data
    suspend fun visits(id: String, offset: Int = 0) = api.visits(id, offset = offset).data
    suspend fun stayVisits(id: String, offset: Int = 0) = api.stayVisits(id, offset = offset).data
    suspend fun stays(id: String, offset: Int = 0) = api.stays(id, offset = offset).data
    suspend fun allStays(id: String): List<CampgroundStay> {
        val result = mutableListOf<CampgroundStay>()
        do {
            val page = stays(id, result.size)
            result.addAll(page.items)
        } while (page.items.isNotEmpty() && result.size < page.total)
        return result
    }
    suspend fun stayRating(trip: String, stay: String) = api.stayRating(trip, stay).data
    suspend fun activities(id: String, offset: Int = 0) = api.activities(id, offset = offset).data
    suspend fun template(offset: Int = 0) = api.template(offset = offset).data
    suspend fun checklist(id: String) = api.checklist(id).data
    suspend fun photos(id: String, offset: Int = 0) = api.photos(id, offset = offset).data
    suspend fun journal(id: String) = api.journal(id).data
    suspend fun memories(id: String, offset: Int = 0) = api.memories(id, offset = offset).data
    suspend fun rating(id: String) = api.rating(id).data
    suspend fun createTrip(body: JsonObject) = api.createTrip(body).data
    suspend fun editTrip(id: String, body: JsonObject) = api.editTrip(id, body).data
    suspend fun deleteTrip(id: String) = api.deleteTrip(id)
    suspend fun createStay(trip: String, body: JsonObject) = api.createStay(trip, body).data
    suspend fun editStay(trip: String, stay: String, body: JsonObject) = api.editStay(trip, stay, body).data
    suspend fun deleteStay(trip: String, stay: String) = api.deleteStay(trip, stay)
    suspend fun saveStayRating(trip: String, stay: String, body: JsonObject) = api.saveStayRating(trip, stay, body).data
    suspend fun createCampground(body: JsonObject) = api.createCampground(body).data
    suspend fun editCampground(id: String, body: JsonObject) = api.editCampground(id, body).data
    suspend fun deleteCampground(id: String) = api.deleteCampground(id)
    suspend fun createActivity(trip: String, body: JsonObject) = api.createActivity(trip, body).data
    suspend fun editActivity(trip: String, id: String, body: JsonObject) = api.editActivity(trip, id, body).data
    suspend fun deleteActivity(trip: String, id: String) = api.deleteActivity(trip, id)
    suspend fun createTemplateItem(body: JsonObject) = api.createTemplateItem(body).data
    suspend fun editTemplateItem(id: String, body: JsonObject) = api.editTemplateItem(id, body).data
    suspend fun deleteTemplateItem(id: String) = api.deleteTemplateItem(id)
    suspend fun instantiate(trip: String) = api.instantiate(trip).data
    suspend fun resetChecklist(trip: String) = api.resetChecklist(trip).data
    suspend fun createChecklistItem(trip: String, body: JsonObject) = api.createChecklistItem(trip, body).data
    suspend fun editChecklistItem(trip: String, id: String, body: JsonObject) = api.editChecklistItem(trip, id, body).data
    suspend fun deleteChecklistItem(trip: String, id: String) = api.deleteChecklistItem(trip, id)
    suspend fun editPhoto(trip: String, id: String, body: JsonObject) = api.editPhoto(trip, id, body).data
    suspend fun deletePhoto(trip: String, id: String) = api.deletePhoto(trip, id)
    suspend fun setCover(trip: String, id: String) = api.setCover(trip, id).data
    suspend fun clearCover(trip: String) = api.clearCover(trip).data
    suspend fun saveJournal(trip: String, body: JsonObject) = api.saveJournal(trip, body).data
    suspend fun createMemory(trip: String, body: JsonObject) = api.createMemory(trip, body).data
    suspend fun editMemory(trip: String, id: String, body: JsonObject) = api.editMemory(trip, id, body).data
    suspend fun deleteMemory(trip: String, id: String) = api.deleteMemory(trip, id)
    suspend fun saveRating(trip: String, body: JsonObject) = api.saveRating(trip, body).data
    suspend fun download(trip: String, photo: String) = api.download(trip, photo)

    suspend fun upload(trip: String, resolver: ContentResolver, uri: Uri): Photo {
        val mime = resolver.getType(uri) ?: throw IOException("This image type is unavailable")
        if (mime !in setOf("image/jpeg", "image/png", "image/webp")) {
            throw IOException("Choose a JPEG, PNG, or WebP photograph")
        }
        val bytes = withContext(Dispatchers.IO) { resolver.openInputStream(uri)?.use { stream ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                if (output.size() + count > DEFAULT_MAX_IMAGE_BYTES) {
                    throw IOException("Photo exceeds the 15 MiB default upload limit")
                }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } } ?: throw IOException("Cannot open selected photograph")
        val extension = when (mime) { "image/jpeg" -> "jpg"; "image/png" -> "png"; else -> "webp" }
        val part = MultipartBody.Part.createFormData("file", "adventure.$extension", bytes.toRequestBody(mime.toMediaType()))
        return api.upload(trip, part, null).data
    }

    fun message(error: Throwable): String = when (error) {
        is HttpException -> {
            val detail = runCatching { adventuresErrorDetail(error.response()?.errorBody()?.string()) }.getOrNull()
            when (error.code()) {
                401 -> "Your session expired. Sign in again."
                403 -> "Your account cannot access Adventures."
                409 -> detail?.takeIf(String::isNotBlank) ?: "This item changed or is still in use. Refresh and try again."
                413 -> "That photograph is too large."
                422 -> detail?.takeIf(String::isNotBlank) ?: "Check the entered values and try again."
                503 -> "Adventures is temporarily unavailable. Try again later."
                else -> detail?.takeIf(String::isNotBlank) ?: "Adventures request failed (${error.code()})."
            }
        }
        is IOException -> error.message ?: "Unable to connect to RemiHub."
        else -> "Unable to complete this action."
    }
}
