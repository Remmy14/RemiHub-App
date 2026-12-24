package com.alex.remihub.humidor

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.*

data class HumidorEnvelope<T>(val success: Boolean, val data: T)
data class HumidorPage<T>(val items: List<T>, val total: Int, val limit: Int, val offset: Int)
data class CigarInput(
    val brand: String, val name: String, val line: String? = null, val vitola: String? = null,
    val length: String? = null, val ring: Int? = null, val wrapper: String? = null,
    val binder: String? = null, val filler: String? = null, val origin: String? = null,
    val strength: String? = null, val flavors: List<String> = emptyList(),
    val provider: String? = null, val source_id: String? = null, val source_url: String? = null,
    val source_edited: Boolean = false
)
data class Cigar(
    val id: String, val brand: String, val name: String, val line: String?, val vitola: String?,
    val length: String?, val ring: Int?, val wrapper: String?, val binder: String?,
    val filler: String?, val origin: String?, val strength: String?, val flavors: List<String>,
    val provider: String?, val source_id: String?, val source_url: String?,
    val source_edited: Boolean, val display_label: String, val total: Int
) {
    fun input() = CigarInput(brand, name, line, vitola, length, ring, wrapper, binder, filler,
        origin, strength, flavors, provider, source_id, source_url, source_edited)
}
data class CatalogMatch(val provider: String, val source_id: String, val label: String,
    val source_url: String?, val display_text: String? = null, val simulated: Boolean = false)
data class CatalogMore(val more: Boolean, val total: Int?, val returned: Int)
data class CatalogResult(val local: List<Cigar>, val matches: List<CatalogMatch>,
    val errors: List<String>, val more: Map<String, CatalogMore>)
data class ProviderVariant(
    val brand: String, val name: String, val line: String?, val vitola: String?,
    val length: String?, val ring: Int?, val wrapper: String?, val binder: String?,
    val filler: String?, val origin: String?, val strength: String?, val flavors: List<String>?,
    val provider: String?, val source_id: String?, val source_url: String?,
    val display_label: String? = null
) {
    fun input() = CigarInput(brand, name, line, vitola, length, ring, wrapper, binder, filler,
        origin, strength, flavors.orEmpty(), provider, source_id, source_url)
}
data class Location(val id: String, val name: String, val travel: Boolean,
    val notes: String?, val total: Int)
data class LocationInput(val name: String, val travel: Boolean, val notes: String?)
data class Placement(val id: String, val batch_id: String, val cigar_id: String,
    val location_id: String, val location_name: String, val quantity: Int,
    val acquired_on: String, val placed_at: String, val age_days: Int, val rest_days: Int,
    val original_count: Int, val variant_total: Int, val display_label: String,
    val wrapper: String?, val strength: String?)
data class Batch(val id: String, val cigar_id: String, val original_count: Int,
    val remaining_count: Int, val acquired_on: String, val notes: String?)
data class BatchPlacement(val id: String, val location_name: String, val quantity: Int,
    val placed_at: String, val closed_at: String?)
data class StockEvent(val id: String, val kind: String, val quantity: Int,
    val occurred_at: String, val display_label: String, val from_location: String?,
    val to_location: String?, val notes: String?)
data class Smoke(val id: String, val cigar_id: String, val batch_id: String,
    val placement_id: String, val display_label: String, val smoked_at: String,
    val age_days_at_smoking: Int, val score: Double,
    val appearance: Double?, val construction: Double?, val draw: Double?,
    val burn: Double?, val flavor: Double?, val overall_experience: Double?,
    val tasting_notes: String?,
    val flavors: List<String>, val other_notes: String?, val remaining_in_placement: Int?)
data class Photo(val id: String, val smoke_id: String, val byte_size: Int,
    val content_type: String?, val created_at: String?)
data class RatedCigar(val id: String, val display_label: String, val score: Double)
data class RecentActivity(val kind: String, val occurred_at: String, val display_label: String)
data class Dashboard(val total: Int, val locations: List<Location>, val resting_180_days: Int,
    val recent: List<RecentActivity>, val personal_rating: Double?, val smoke_count: Int,
    val highest_rated: List<RatedCigar>)
data class AddInput(val cigar_id: String, val location_id: String, val quantity: Int,
    val acquired_on: String, val placed_at: String, val notes: String?)
data class MovementInput(val placement_id: String, val quantity: Int,
    val occurred_at: String, val notes: String?)
data class TransferInput(val placement_id: String, val quantity: Int,
    val occurred_at: String, val notes: String?, val destination_id: String)
data class AdjustInput(val placement_id: String, val delta: Int,
    val occurred_at: String, val notes: String)
data class SmokeInput(val idempotency_key: String, val placement_id: String,
    val smoked_at: String, val appearance: Double, val construction: Double,
    val draw: Double, val burn: Double, val flavor: Double, val overall_experience: Double,
    val tasting_notes: String?,
    val flavors: List<String>, val other_notes: String?)
data class InventoryFilters(val q: String = "", val locationId: String? = null,
    val wrapper: String = "", val strength: String = "", val minAgeDays: Int = 0,
    val minRestDays: Int = 0, val cigarId: String? = null)

interface HumidorService {
    @GET("humidor/catalog/search") suspend fun search(@Query("q") q: String): HumidorEnvelope<CatalogResult>
    @GET("humidor/catalog/provider/{provider}/{source_id}")
    suspend fun provider(@Path("provider") provider: String, @Path("source_id") sourceId: String,
        @Query("display_text") displayText: String?): HumidorEnvelope<com.google.gson.JsonElement>
    @GET("humidor/cigars") suspend fun cigars(@Query("q") q: String,
        @Query("limit") limit: Int = 200, @Query("offset") offset: Int = 0): HumidorEnvelope<HumidorPage<Cigar>>
    @GET("humidor/cigars/{id}") suspend fun cigar(@Path("id") id: String): HumidorEnvelope<Cigar>
    @POST("humidor/cigars") suspend fun createCigar(@Body input: RequestBody): HumidorEnvelope<Cigar>
    @PATCH("humidor/cigars/{id}") suspend fun editCigar(@Path("id") id: String,
        @Body input: RequestBody): HumidorEnvelope<Cigar>
    @GET("humidor/locations") suspend fun locations(): HumidorEnvelope<List<Location>>
    @POST("humidor/locations") suspend fun createLocation(@Body input: LocationInput): HumidorEnvelope<Location>
    @PATCH("humidor/locations/{id}") suspend fun editLocation(@Path("id") id: String,
        @Body input: LocationInput): HumidorEnvelope<Location>
    @DELETE("humidor/locations/{id}") suspend fun archiveLocation(@Path("id") id: String): HumidorEnvelope<com.google.gson.JsonObject>
    @GET("humidor/inventory") suspend fun inventory(@Query("cigar_id") cigarId: String?,
        @Query("location_id") locationId: String?, @Query("q") q: String,
        @Query("wrapper") wrapper: String, @Query("strength") strength: String,
        @Query("min_age_days") minAgeDays: Int, @Query("min_rest_days") minRestDays: Int,
        @Query("limit") limit: Int = 200, @Query("offset") offset: Int = 0): HumidorEnvelope<HumidorPage<Placement>>
    @GET("humidor/cigars/{id}/batches") suspend fun batches(@Path("id") cigarId: String): HumidorEnvelope<List<Batch>>
    @GET("humidor/batches/{id}/placements") suspend fun placements(@Path("id") batchId: String): HumidorEnvelope<List<BatchPlacement>>
    @POST("humidor/inventory/add") suspend fun add(@Body input: AddInput): HumidorEnvelope<com.google.gson.JsonObject>
    @POST("humidor/inventory/remove") suspend fun remove(@Body input: MovementInput): HumidorEnvelope<com.google.gson.JsonObject>
    @POST("humidor/inventory/transfer") suspend fun transfer(@Body input: TransferInput): HumidorEnvelope<com.google.gson.JsonObject>
    @POST("humidor/inventory/adjust") suspend fun adjust(@Body input: AdjustInput): HumidorEnvelope<com.google.gson.JsonObject>
    @GET("humidor/history") suspend fun history(@Query("limit") limit: Int = 200,
        @Query("offset") offset: Int = 0): HumidorEnvelope<HumidorPage<StockEvent>>
    @GET("humidor/smokes") suspend fun smokes(@Query("cigar_id") cigarId: String?,
        @Query("limit") limit: Int = 200, @Query("offset") offset: Int = 0): HumidorEnvelope<HumidorPage<Smoke>>
    @POST("humidor/smokes") suspend fun smoke(@Body body: RequestBody): HumidorEnvelope<Smoke>
    @GET("humidor/dashboard") suspend fun dashboard(): HumidorEnvelope<Dashboard>
    @GET("humidor/smokes/{smoke}/photos") suspend fun photos(@Path("smoke") smoke: String): HumidorEnvelope<List<Photo>>
    @Multipart @POST("humidor/smokes/{smoke}/photos") suspend fun upload(@Path("smoke") smoke: String,
        @Part file: MultipartBody.Part): HumidorEnvelope<Photo>
    @Streaming @GET("humidor/smokes/{smoke}/photos/{photo}/thumbnail")
    suspend fun thumbnail(@Path("smoke") smoke: String, @Path("photo") photo: String): ResponseBody
    @Streaming @GET("humidor/smokes/{smoke}/photos/{photo}/original")
    suspend fun original(@Path("smoke") smoke: String, @Path("photo") photo: String): ResponseBody
    @DELETE("humidor/smokes/{smoke}/photos/{photo}") suspend fun deletePhoto(@Path("smoke") smoke: String,
        @Path("photo") photo: String)
}
