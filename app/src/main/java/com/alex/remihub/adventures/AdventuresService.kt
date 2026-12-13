package com.alex.remihub.adventures

import com.google.gson.JsonObject
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.*

interface AdventuresService {
    @GET("adventures/ingredients") suspend fun ingredients(@Query("q") query: String = ""): Envelope<List<Ingredient>>
    @POST("adventures/ingredients") suspend fun createIngredient(@Body body: JsonObject): Envelope<Ingredient>
    @PATCH("adventures/ingredients/{id}") suspend fun editIngredient(@Path("id") id: String, @Body body: JsonObject): Envelope<Ingredient>
    @DELETE("adventures/ingredients/{id}") suspend fun deleteIngredient(@Path("id") id: String)
    @GET("adventures/meals") suspend fun meals(@Query("q") query: String = "", @Query("favorite") favorite: Boolean = false,
        @Query("meal_type") mealType: String? = null): Envelope<List<Meal>>
    @POST("adventures/meals") suspend fun createMeal(@Body body: JsonObject): Envelope<Meal>
    @PATCH("adventures/meals/{id}") suspend fun editMeal(@Path("id") id: String, @Body body: JsonObject): Envelope<Meal>
    @DELETE("adventures/meals/{id}") suspend fun deleteMeal(@Path("id") id: String)
    @GET("adventures/trips/{trip}/meal-plan") suspend fun mealPlan(@Path("trip") trip: String): Envelope<MealPlan>
    @POST("adventures/trips/{trip}/meal-plan/copy") suspend fun copyMealPlan(@Path("trip") trip: String, @Body body: JsonObject): Envelope<MealPlan>
    @PUT("adventures/trips/{trip}/meal-plan/{date}/{type}") suspend fun setMealSlot(@Path("trip") trip: String,
        @Path("date") date: String, @Path("type") type: String, @Body body: JsonObject): Envelope<MealSlot>
    @POST("adventures/trips/{trip}/planned-meals") suspend fun addPlannedMeal(@Path("trip") trip: String, @Body body: JsonObject): Envelope<PlannedMeal>
    @PATCH("adventures/trips/{trip}/planned-meals/{id}") suspend fun editPlannedMeal(@Path("trip") trip: String,
        @Path("id") id: String, @Body body: JsonObject): Envelope<PlannedMeal>
    @DELETE("adventures/trips/{trip}/planned-meals/{id}") suspend fun deletePlannedMeal(@Path("trip") trip: String, @Path("id") id: String)
    @POST("adventures/trips/{trip}/planned-meals/{id}/copy") suspend fun copyPlannedMeal(@Path("trip") trip: String,
        @Path("id") id: String, @Body body: JsonObject): Envelope<PlannedMeal>
    @POST("adventures/trips/{trip}/planned-meals/{id}/save-to-library") suspend fun saveVariation(@Path("trip") trip: String,
        @Path("id") id: String): Envelope<Meal>
    @GET("adventures/trips/{trip}/groceries") suspend fun groceries(@Path("trip") trip: String): Envelope<GroceryList>
    @POST("adventures/trips/{trip}/groceries") suspend fun addGrocery(@Path("trip") trip: String, @Body body: JsonObject): Envelope<GroceryItem>
    @PATCH("adventures/trips/{trip}/groceries/{id}") suspend fun editGrocery(@Path("trip") trip: String,
        @Path("id") id: String, @Body body: JsonObject): Envelope<GroceryItem>
    @DELETE("adventures/trips/{trip}/groceries/{id}") suspend fun deleteGrocery(@Path("trip") trip: String, @Path("id") id: String)
    @GET("adventures/attendee-choices") suspend fun attendeeChoices(): Envelope<List<AttendeeChoice>>
    @GET("adventures/dashboard") suspend fun dashboard(@Query("year") year: Int, @Query("upcoming_limit") limit: Int = 20): Envelope<Dashboard>
    @GET("adventures/calendar") suspend fun calendar(@Query("month") month: String): Envelope<List<CalendarEntry>>
    @GET("adventures/campgrounds") suspend fun campgrounds(@Query("limit") limit: Int = 50, @Query("offset") offset: Int = 0): Envelope<Page<Campground>>
    @POST("adventures/campgrounds") suspend fun createCampground(@Body body: JsonObject): Envelope<Campground>
    @GET("adventures/campgrounds/{id}") suspend fun campground(@Path("id") id: String): Envelope<Campground>
    @PATCH("adventures/campgrounds/{id}") suspend fun editCampground(@Path("id") id: String, @Body body: JsonObject): Envelope<Campground>
    @DELETE("adventures/campgrounds/{id}") suspend fun deleteCampground(@Path("id") id: String)
    @GET("adventures/campgrounds/{id}/visits") suspend fun visits(@Path("id") id: String, @Query("limit") limit: Int = 50, @Query("offset") offset: Int = 0): Envelope<CampgroundVisits>
    @GET("adventures/campgrounds/{id}/stay-visits") suspend fun stayVisits(@Path("id") id: String, @Query("limit") limit: Int = 50, @Query("offset") offset: Int = 0): Envelope<CampgroundStayVisits>
    @GET("adventures/trips") suspend fun trips(@Query("kind") kind: String, @Query("limit") limit: Int = 50, @Query("offset") offset: Int = 0, @Query("year") year: Int? = null): Envelope<Page<Trip>>
    @POST("adventures/trips") suspend fun createTrip(@Body body: JsonObject): Envelope<Trip>
    @GET("adventures/trips/{trip}") suspend fun trip(@Path("trip") trip: String): Envelope<Trip>
    @PATCH("adventures/trips/{trip}") suspend fun editTrip(@Path("trip") trip: String, @Body body: JsonObject): Envelope<Trip>
    @DELETE("adventures/trips/{trip}") suspend fun deleteTrip(@Path("trip") trip: String)
    @GET("adventures/trips/{trip}/stays") suspend fun stays(@Path("trip") trip: String, @Query("limit") limit: Int = 100, @Query("offset") offset: Int = 0): Envelope<Page<CampgroundStay>>
    @POST("adventures/trips/{trip}/stays") suspend fun createStay(@Path("trip") trip: String, @Body body: JsonObject): Envelope<CampgroundStay>
    @PATCH("adventures/trips/{trip}/stays/{id}") suspend fun editStay(@Path("trip") trip: String, @Path("id") id: String, @Body body: JsonObject): Envelope<CampgroundStay>
    @DELETE("adventures/trips/{trip}/stays/{id}") suspend fun deleteStay(@Path("trip") trip: String, @Path("id") id: String)
    @GET("adventures/trips/{trip}/stays/{id}/rating") suspend fun stayRating(@Path("trip") trip: String, @Path("id") id: String): Envelope<Rating?>
    @PUT("adventures/trips/{trip}/stays/{id}/rating") suspend fun saveStayRating(@Path("trip") trip: String, @Path("id") id: String, @Body body: JsonObject): Envelope<Rating>
    @PATCH("adventures/trips/{trip}/notes") suspend fun notes(@Path("trip") trip: String, @Body body: JsonObject): Envelope<Trip>
    @GET("adventures/trips/{trip}/activities") suspend fun activities(@Path("trip") trip: String, @Query("limit") limit: Int = 100, @Query("offset") offset: Int = 0): Envelope<Page<Activity>>
    @POST("adventures/trips/{trip}/activities") suspend fun createActivity(@Path("trip") trip: String, @Body body: JsonObject): Envelope<Activity>
    @GET("adventures/trips/{trip}/activities/{id}") suspend fun activity(@Path("trip") trip: String, @Path("id") id: String): Envelope<Activity>
    @PATCH("adventures/trips/{trip}/activities/{id}") suspend fun editActivity(@Path("trip") trip: String, @Path("id") id: String, @Body body: JsonObject): Envelope<Activity>
    @DELETE("adventures/trips/{trip}/activities/{id}") suspend fun deleteActivity(@Path("trip") trip: String, @Path("id") id: String)
    @GET("adventures/checklist-template") suspend fun template(@Query("limit") limit: Int = 200, @Query("offset") offset: Int = 0): Envelope<Template>
    @POST("adventures/checklist-template/items") suspend fun createTemplateItem(@Body body: JsonObject): Envelope<ChecklistItem>
    @GET("adventures/checklist-template/items/{id}") suspend fun templateItem(@Path("id") id: String): Envelope<ChecklistItem>
    @PATCH("adventures/checklist-template/items/{id}") suspend fun editTemplateItem(@Path("id") id: String, @Body body: JsonObject): Envelope<ChecklistItem>
    @DELETE("adventures/checklist-template/items/{id}") suspend fun deleteTemplateItem(@Path("id") id: String)
    @GET("adventures/trips/{trip}/checklist") suspend fun checklist(@Path("trip") trip: String): Envelope<Checklist>
    @POST("adventures/trips/{trip}/checklist/instantiate") suspend fun instantiate(@Path("trip") trip: String): Envelope<Checklist>
    @POST("adventures/trips/{trip}/checklist/reset") suspend fun resetChecklist(@Path("trip") trip: String): Envelope<Checklist>
    @POST("adventures/trips/{trip}/checklist/items") suspend fun createChecklistItem(@Path("trip") trip: String, @Body body: JsonObject): Envelope<ChecklistItem>
    @GET("adventures/trips/{trip}/checklist/items/{id}") suspend fun checklistItem(@Path("trip") trip: String, @Path("id") id: String): Envelope<ChecklistItem>
    @PATCH("adventures/trips/{trip}/checklist/items/{id}") suspend fun editChecklistItem(@Path("trip") trip: String, @Path("id") id: String, @Body body: JsonObject): Envelope<ChecklistItem>
    @DELETE("adventures/trips/{trip}/checklist/items/{id}") suspend fun deleteChecklistItem(@Path("trip") trip: String, @Path("id") id: String)
    @GET("adventures/trips/{trip}/photos") suspend fun photos(@Path("trip") trip: String, @Query("limit") limit: Int = 50, @Query("offset") offset: Int = 0): Envelope<Page<Photo>>
    @Multipart @POST("adventures/trips/{trip}/photos") suspend fun upload(@Path("trip") trip: String, @Part file: MultipartBody.Part, @Part("caption") caption: RequestBody?): Envelope<Photo>
    @GET("adventures/trips/{trip}/photos/{id}") suspend fun photo(@Path("trip") trip: String, @Path("id") id: String): Envelope<Photo>
    @PATCH("adventures/trips/{trip}/photos/{id}") suspend fun editPhoto(@Path("trip") trip: String, @Path("id") id: String, @Body body: JsonObject): Envelope<Photo>
    @DELETE("adventures/trips/{trip}/photos/{id}") suspend fun deletePhoto(@Path("trip") trip: String, @Path("id") id: String)
    @GET("adventures/trips/{trip}/photos/{id}/thumbnail") @Streaming suspend fun thumbnail(@Path("trip") trip: String, @Path("id") id: String): okhttp3.ResponseBody
    @GET("adventures/trips/{trip}/photos/{id}/original") @Streaming suspend fun original(@Path("trip") trip: String, @Path("id") id: String): okhttp3.ResponseBody
    @GET("adventures/trips/{trip}/photos/{id}/download") @Streaming suspend fun download(@Path("trip") trip: String, @Path("id") id: String): okhttp3.ResponseBody
    @PUT("adventures/trips/{trip}/cover/{id}") suspend fun setCover(@Path("trip") trip: String, @Path("id") id: String): Envelope<Trip>
    @DELETE("adventures/trips/{trip}/cover") suspend fun clearCover(@Path("trip") trip: String): Envelope<Trip>
    @GET("adventures/trips/{trip}/journal") suspend fun journal(@Path("trip") trip: String): Envelope<Journal?>
    @PUT("adventures/trips/{trip}/journal") suspend fun saveJournal(@Path("trip") trip: String, @Body body: JsonObject): Envelope<Journal>
    @GET("adventures/trips/{trip}/memories") suspend fun memories(@Path("trip") trip: String, @Query("limit") limit: Int = 50, @Query("offset") offset: Int = 0): Envelope<Page<Memory>>
    @POST("adventures/trips/{trip}/memories") suspend fun createMemory(@Path("trip") trip: String, @Body body: JsonObject): Envelope<Memory>
    @GET("adventures/trips/{trip}/memories/{id}") suspend fun memory(@Path("trip") trip: String, @Path("id") id: String): Envelope<Memory>
    @PATCH("adventures/trips/{trip}/memories/{id}") suspend fun editMemory(@Path("trip") trip: String, @Path("id") id: String, @Body body: JsonObject): Envelope<Memory>
    @DELETE("adventures/trips/{trip}/memories/{id}") suspend fun deleteMemory(@Path("trip") trip: String, @Path("id") id: String)
    @GET("adventures/trips/{trip}/rating") suspend fun rating(@Path("trip") trip: String): Envelope<Rating?>
    @PUT("adventures/trips/{trip}/rating") suspend fun saveRating(@Path("trip") trip: String, @Body body: JsonObject): Envelope<Rating>
}
