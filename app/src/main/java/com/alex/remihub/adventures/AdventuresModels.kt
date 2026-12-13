package com.alex.remihub.adventures

import com.google.gson.annotations.SerializedName

/** Dates are ISO calendar dates, never instants. Keep wire values as strings. */
data class Envelope<T>(val success: Boolean, val data: T)
data class Page<T>(val items: List<T>, val total: Int, val limit: Int, val offset: Int)

data class Campground(
    val id: String = "", val name: String = "", val address: String? = null,
    val city: String? = null, @SerializedName("state_province") val stateProvince: String? = null,
    @SerializedName("postal_code") val postalCode: String? = null, val country: String? = null,
    val website: String? = null, val latitude: Double? = null, val longitude: Double? = null,
    val notes: String? = null
)
data class Trip(
    val id: String = "", val title: String = "", val description: String? = null,
    @SerializedName("owner_user_id") val ownerUserId: String = "",
    @SerializedName("attendee_user_ids") val attendeeUserIds: List<String> = emptyList(),
    val destination: String? = null, @SerializedName("campground_id") val campgroundId: String? = null,
    @SerializedName("campground_name") val campgroundName: String? = null,
    @SerializedName("arrival_date") val arrivalDate: String? = null,
    @SerializedName("departure_date") val departureDate: String? = null,
    val intent: String = "Considering", val state: String = "Considering",
    val classification: String = "undated", val notes: String? = null,
    @SerializedName("campsite_number") val campsiteNumber: String? = null,
    @SerializedName("confirmation_number") val confirmationNumber: String? = null,
    @SerializedName("reservation_status") val reservationStatus: String? = null,
    @SerializedName("check_in_time") val checkInTime: String? = null,
    @SerializedName("check_out_time") val checkOutTime: String? = null,
    val electricity: String = "unknown", @SerializedName("water_hookup") val waterHookup: Boolean? = null,
    @SerializedName("sewer_hookup") val sewerHookup: Boolean? = null,
    @SerializedName("site_length_feet") val siteLengthFeet: Double? = null,
    @SerializedName("access_notes") val accessNotes: String? = null,
    @SerializedName("booking_website") val bookingWebsite: String? = null,
    @SerializedName("reservation_notes") val reservationNotes: String? = null,
    @SerializedName("cover_photo_id") val coverPhotoId: String? = null,
    @SerializedName("days_until_arrival") val daysUntilArrival: Int? = null,
    val nights: Int? = null, @SerializedName("calendar_days") val calendarDays: Int? = null,
    @SerializedName("trip_day") val tripDay: Int? = null,
    @SerializedName("updated_at") val updatedAt: String? = null
)
data class AttendeeChoice(val id: String, @SerializedName("display_name") val displayName: String?, val email: String)

internal fun Trip.isOwnedBy(userId: String): Boolean = ownerUserId.isNotBlank() && ownerUserId == userId
internal fun attendeeLabel(id: String, choices: List<AttendeeChoice>): String =
    choices.firstOrNull { it.id == id }?.let { it.displayName?.takeIf(String::isNotBlank) ?: it.email }
        ?: "Member ${id.take(8)}"
data class CampgroundStay(
    val id: String = "", @SerializedName("trip_id") val tripId: String = "",
    @SerializedName("campground_id") val campgroundId: String = "",
    @SerializedName("campground_name") val campgroundName: String = "",
    @SerializedName("arrival_date") val arrivalDate: String? = null,
    @SerializedName("departure_date") val departureDate: String? = null,
    @SerializedName("campsite_number") val campsiteNumber: String? = null,
    @SerializedName("confirmation_number") val confirmationNumber: String? = null,
    @SerializedName("reservation_status") val reservationStatus: String? = null,
    @SerializedName("check_in_time") val checkInTime: String? = null,
    @SerializedName("check_out_time") val checkOutTime: String? = null,
    val electricity: String = "unknown", @SerializedName("water_hookup") val waterHookup: Boolean? = null,
    @SerializedName("sewer_hookup") val sewerHookup: Boolean? = null,
    @SerializedName("site_length_feet") val siteLengthFeet: Double? = null,
    @SerializedName("access_notes") val accessNotes: String? = null,
    @SerializedName("booking_website") val bookingWebsite: String? = null,
    @SerializedName("reservation_notes") val reservationNotes: String? = null
)
data class CalendarEntry(
    val id: String, val title: String, @SerializedName("arrival_date") val arrivalDate: String,
    @SerializedName("departure_date") val departureDate: String, val intent: String, val state: String,
    val destination: String?, @SerializedName("campground_name") val campgroundName: String?,
    @SerializedName("cover_photo_id") val coverPhotoId: String?
)
data class YearSummary(
    val year: Int, @SerializedName("total_planned") val totalPlanned: Int,
    val upcoming: Int, val active: Int, val completed: Int,
    @SerializedName("planned_nights") val plannedNights: Int,
    @SerializedName("completed_nights") val completedNights: Int,
    @SerializedName("distinct_visited_campgrounds") val distinctVisitedCampgrounds: Int
)
data class Dashboard(@SerializedName("next_trip") val nextTrip: Trip?, val active: List<Trip>, val upcoming: List<Trip>, val summary: YearSummary)
data class Activity(
    val id: String = "", val title: String = "", val description: String? = null,
    @SerializedName("activity_date") val activityDate: String? = null,
    @SerializedName("activity_time") val activityTime: String? = null,
    val location: String? = null, val notes: String? = null,
    @SerializedName("display_order") val displayOrder: Int = 0, val completed: Boolean = false
)
data class ChecklistItem(
    val id: String = "", val text: String = "", val category: String = "Before Departure",
    @SerializedName("display_order") val displayOrder: Int = 0,
    val notes: String? = null, val completed: Boolean = false
)
data class Template(val categories: List<String>, val items: Page<ChecklistItem>)
data class Checklist(
    val instantiated: Boolean, val items: List<ChecklistItem>,
    @SerializedName("completed_count") val completedCount: Int,
    @SerializedName("total_count") val totalCount: Int, val percent: Int
)
data class Photo(
    val id: String, @SerializedName("trip_id") val tripId: String,
    @SerializedName("original_filename") val originalFilename: String,
    @SerializedName("content_type") val contentType: String,
    @SerializedName("byte_size") val byteSize: Int,
    val caption: String?, val favorite: Boolean, @SerializedName("display_order") val displayOrder: Int,
    @SerializedName("uploaded_at") val uploadedAt: String,
    @SerializedName("updated_at") val updatedAt: String,
    @SerializedName("is_cover") val isCover: Boolean,
    @SerializedName("thumbnail_url") val thumbnailUrl: String,
    @SerializedName("original_url") val originalUrl: String
)
data class Journal(
    @SerializedName("overall_summary") val overallSummary: String? = null,
    @SerializedName("favorite_part") val favoritePart: String? = null,
    @SerializedName("family_enjoyed") val familyEnjoyed: String? = null,
    @SerializedName("went_well") val wentWell: String? = null,
    @SerializedName("could_improve") val couldImprove: String? = null,
    @SerializedName("do_differently") val doDifferently: String? = null,
    val problems: String? = null, val notes: String? = null,
    @SerializedName("would_visit_again") val wouldVisitAgain: Boolean? = null
)
data class Memory(
    val id: String = "", val title: String = "", val description: String? = null,
    @SerializedName("long_text") val longText: String? = null,
    @SerializedName("memory_date") val memoryDate: String? = null,
    @SerializedName("photo_ids") val photoIds: List<String> = emptyList()
)
data class Rating(
    val overall: Int? = null, @SerializedName("campsite_quality") val campsiteQuality: Int? = null,
    val facilities: Int? = null, val activities: Int? = null,
    @SerializedName("family_friendliness") val familyFriendliness: Int? = null,
    @SerializedName("would_return") val wouldReturn: String? = null, val review: String? = null
)
data class Visit(val trip: Trip, val rating: Rating?)
data class CampgroundVisits(
    val visits: Page<Visit>, @SerializedName("overall_average") val overallAverage: Double?,
    @SerializedName("overall_recorded_count") val overallRecordedCount: Int
)
data class StayVisit(val trip: Trip, val stay: CampgroundStay, val rating: Rating?)
data class CampgroundStayVisits(
    val visits: Page<StayVisit>, @SerializedName("overall_average") val overallAverage: Double?,
    @SerializedName("overall_recorded_count") val overallRecordedCount: Int
)

data class Ingredient(val id: String, val name: String, val category: String?)
data class MealIngredient(
    @SerializedName("ingredient_id") val ingredientId: String, val name: String? = null,
    val category: String? = null, val quantity: String? = null, val unit: String? = null
)
data class Meal(
    val id: String, val name: String, @SerializedName("suggested_type") val suggestedType: String?,
    val favorite: Boolean, val notes: String?, val ingredients: List<MealIngredient>,
    @SerializedName("recently_used_at") val recentlyUsedAt: String?
)
data class PlannedMeal(
    val id: String, @SerializedName("meal_id") val mealId: String?,
    @SerializedName("meal_date") val mealDate: String, @SerializedName("meal_type") val mealType: String,
    val name: String, val notes: String?, val ingredients: List<MealIngredient>,
    @SerializedName("outside_dates") val outsideDates: Boolean = false
)
data class MealSlot(@SerializedName("meal_type") val mealType: String, @SerializedName("eating_out") val eatingOut: Boolean,
                    val meals: List<PlannedMeal>)
data class MealDay(val date: String, val stays: List<String>, val arrivals: List<String>,
                   val departures: List<String>, val slots: List<MealSlot>)
data class MealPlan(val days: List<MealDay>, @SerializedName("outside_dates") val outsideDates: List<PlannedMeal>)
data class MealPlanSource(val trip: Trip, val startDate: String)
data class GroceryRequirement(
    val quantity: String?, val unit: String?, @SerializedName("planned_meal_id") val plannedMealId: String,
    @SerializedName("meal_name") val mealName: String
)
data class GroceryTotal(val quantity: String?, val unit: String?,
                        @SerializedName("unspecified_count") val unspecifiedCount: Int)
data class GroceryItem(
    val id: String, @SerializedName("ingredient_id") val ingredientId: String?, val name: String,
    val category: String?, val manual: Boolean, val quantity: String?, val unit: String?,
    val completed: Boolean, @SerializedName("additional_needed") val additionalNeeded: Boolean,
    val totals: List<GroceryTotal>, val requirements: List<GroceryRequirement>
)
data class GroceryList(val items: List<GroceryItem>, @SerializedName("completed_count") val completedCount: Int,
                       @SerializedName("total_count") val totalCount: Int)
