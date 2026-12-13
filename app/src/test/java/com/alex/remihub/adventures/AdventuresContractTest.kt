package com.alex.remihub.adventures

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.Instant
import java.time.ZoneId
import java.time.Clock
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Retrofit
import retrofit2.HttpException
import retrofit2.converter.gson.GsonConverterFactory

class AdventuresContractTest {
    @Test fun mealLibraryHidesStaleRowsDuringFilterChangesAndFailedSearch() {
        val old = MealLibraryFilter("pasta", false, null)
        val oldMeal = Meal("old", "Old dish", null, false, null, emptyList(), null)
        var state = AdventuresUiState(meals = listOf(oldMeal), mealResultsFilter = old)
        assertEquals(listOf(oldMeal), state.visibleLibraryMeals(old))

        val changedFilters = listOf(
            MealLibraryFilter("soup", false, null),
            MealLibraryFilter("pasta", true, null),
            MealLibraryFilter("pasta", false, "dinner")
        )
        changedFilters.forEach { filter ->
            // The old response is still present while the next request is debounced or in flight.
            assertTrue(state.visibleLibraryMeals(filter).isEmpty())
        }

        state = state.invalidateLibraryMeals()
        assertTrue(state.visibleLibraryMeals(old).isEmpty())
        state = state.copy(mealsLoading = false, mealsError = "Search failed")
        changedFilters.forEach { filter -> assertTrue(state.visibleLibraryMeals(filter).isEmpty()) }
        assertTrue(state.visibleLibraryMeals(old).isEmpty())

        val currentMeal = Meal("new", "New dish", "dinner", true, null, emptyList(), null)
        val current = changedFilters.last()
        state = state.copy(meals = listOf(currentMeal), mealResultsFilter = current, mealsError = null)
        assertEquals(listOf(currentMeal), state.visibleLibraryMeals(current))
        assertTrue(state.visibleLibraryMeals(old).isEmpty())
    }

    @Test fun ingredientPickerIgnoresOutOfOrderSearchResponses() {
        val search = LatestPickerSearch<Ingredient>()
        val firstRequest = search.begin()
        val secondRequest = search.begin()
        var visible = emptyList<Ingredient>()
        val newer = listOf(Ingredient("flour", "Flour", "Baking"))
        val older = listOf(Ingredient("milk", "Milk", "Dairy"))
        search.deliver(secondRequest, newer) { visible = it }
        search.deliver(firstRequest, older) { visible = it }
        assertEquals(newer, visible)
        search.invalidate()
        search.deliver(secondRequest, older) { visible = it }
        assertEquals(newer, visible)
    }

    @Test fun mealPickerIgnoresInFlightResultsAfterQueryChanges() {
        val search = LatestPickerSearch<Meal>()
        val oldQuery = search.begin()
        val stale = listOf(Meal("old", "Old dish", null, false, null, emptyList(), null))
        var visible = emptyList<Meal>()
        search.invalidate() // Typing a new query immediately hides and invalidates the old result.
        search.deliver(oldQuery, stale) { visible = it }
        assertTrue(visible.isEmpty())
        val newQuery = search.begin()
        val current = listOf(Meal("new", "New dish", null, true, null, emptyList(), null))
        search.deliver(newQuery, current) { visible = it }
        search.deliver(oldQuery, stale) { visible = it }
        assertEquals(current, visible)
    }

    @Test fun mealAndGroceryWireModelsPreserveBackendState() {
        val gson = Gson()
        val plan = gson.fromJson("""{"days":[{"date":"2027-06-01","stays":["Lake"],"arrivals":["Lake"],"departures":[],
            "slots":[{"meal_type":"breakfast","eating_out":false,"meals":[{"id":"planned-1","meal_id":"meal-1",
            "meal_date":"2027-06-01","meal_type":"breakfast","name":"Pancakes","notes":null,"ingredients":[{"ingredient_id":"milk",
            "name":"Milk","category":"Dairy","quantity":"1.50","unit":"cup"}]}]}]},
            {"date":"2027-06-02","stays":["Lake","Pines"],"arrivals":["Pines"],"departures":["Lake"],"slots":[]}],
            "outside_dates":[]}""", MealPlan::class.java)
        assertEquals(listOf("2027-06-01", "2027-06-02"), plan.days.map { it.date })
        assertEquals(listOf("Lake"), plan.days[1].departures)
        assertEquals("1.50", plan.days[0].slots[0].meals[0].ingredients[0].quantity)
        val groceries = gson.fromJson("""{"completed_count":1,"total_count":1,"items":[{"id":"g-1",
            "ingredient_id":"milk","name":"Milk","category":"Dairy","manual":false,"quantity":null,"unit":null,
            "completed":true,"additional_needed":true,"totals":[{"quantity":"2.50","unit":"cup","unspecified_count":0}],
            "requirements":[{"quantity":"2.50","unit":"cup","planned_meal_id":"planned-1","meal_name":"Pancakes"}]}]}""",
            GroceryList::class.java)
        assertTrue(groceries.items.single().additionalNeeded)
        assertEquals("2.50", groceries.items.single().totals.single().quantity)
        assertEquals("Pancakes", groceries.items.single().requirements.single().mealName)
        assertFalse(AdventuresUiState(currentUserId = "guest", trip = Trip(ownerUserId = "owner")).canEditTrip())
    }

    @Test fun mealAndGroceryCallsUseSharedAdventuresRoutes() = runBlocking {
        val paths = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            paths += "${request.method} ${request.url.encodedPath}"
            val body = when {
                request.url.encodedPath.endsWith("/meal-plan") -> """{"success":true,"data":{"days":[],"outside_dates":[]}}"""
                request.url.encodedPath.endsWith("/groceries") -> """{"success":true,"data":{"items":[],"completed_count":0,"total_count":0}}"""
                else -> """{"success":true,"data":[]}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body(body.toResponseBody()).build()
        }.build()
        val service = Retrofit.Builder().baseUrl("https://example.invalid/").client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(AdventuresService::class.java)
        val repo = AdventuresRepository(service)
        assertTrue(repo.mealPlan("trip-1").days.isEmpty())
        assertTrue(repo.groceries("trip-1").items.isEmpty())
        assertTrue(repo.meals("pancakes", true, "breakfast").isEmpty())
        assertEquals(listOf("GET /adventures/trips/trip-1/meal-plan", "GET /adventures/trips/trip-1/groceries",
            "GET /adventures/meals"), paths)
    }

    @Test fun copyPlanSourcesIncludeAdventuresDatedOnlyByStays() = runBlocking {
        val paths = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val path = chain.request().url.encodedPath
            paths += path
            val body = when (path) {
                "/adventures/trips" -> """{"success":true,"data":{"items":[
                    {"id":"target","arrival_date":"2027-07-01","departure_date":"2027-07-05"},
                    {"id":"dated","title":"Dated","arrival_date":"2027-06-01","departure_date":"2027-06-03"},
                    {"id":"stays-only","title":"Campground loop","arrival_date":null,"departure_date":null},
                    {"id":"undated","title":"No dates","arrival_date":null,"departure_date":null}],
                    "total":4,"limit":50,"offset":0}}"""
                "/adventures/trips/stays-only/stays" -> """{"success":true,"data":{"items":[
                    {"id":"stay-1","arrival_date":"2027-05-02","departure_date":"2027-05-04"},
                    {"id":"stay-2","arrival_date":"2027-05-04","departure_date":"2027-05-07"}],
                    "total":2,"limit":100,"offset":0}}"""
                else -> """{"success":true,"data":{"items":[],"total":0,"limit":100,"offset":0}}"""
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body(body.toResponseBody()).build()
        }.build()
        val service = Retrofit.Builder().baseUrl("https://example.invalid/").client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(AdventuresService::class.java)
        val sources = AdventuresRepository(service).mealPlanSources("target")
        assertEquals(listOf("dated", "stays-only"), sources.map { it.trip.id })
        assertEquals(listOf("2027-06-01", "2027-05-02"), sources.map { it.startDate })
        assertFalse(paths.contains("/adventures/trips/dated/stays"))
    }
    @Test fun child404OnlyRevokesWhenTripReadAlsoFails() = runBlocking {
        fun http(code: Int) = HttpException(retrofit2.Response.error<Any>(code, "missing".toResponseBody()))
        var checks = 0
        val deletedPhoto = http(404)
        assertNull(confirmedAccessFailure(deletedPhoto, "trip-1", false) { checks++; Unit })
        assertEquals(1, checks)
        assertEquals(404, confirmedAccessFailure(deletedPhoto, "trip-1", true) { checks++; Unit })
        assertEquals(1, checks)
        assertEquals(404, confirmedAccessFailure(deletedPhoto, "trip-1", false) { throw http(404) })
        assertEquals(403, confirmedAccessFailure(deletedPhoto, "trip-1", false) { throw http(403) })
        assertNull(confirmedAccessFailure(deletedPhoto, "trip-1", false) { throw java.io.IOException("offline") })
        assertEquals(403, confirmedAccessFailure(http(403), "trip-1", false) { checks++; Unit })
        assertEquals(1, checks)
    }

    @Test fun attendeeChoicesUseTheDeployedAdventuresRoute() = runBlocking {
        val paths = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            paths += chain.request().url.encodedPath
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body("""{"success":true,"data":[{"id":"guest-1",
                    "display_name":"Guest","email":"guest@example.invalid"}]}""".toResponseBody()).build()
        }.build()
        val service = Retrofit.Builder().baseUrl("https://example.invalid/").client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(AdventuresService::class.java)
        assertEquals("Guest", AdventuresRepository(service).attendeeChoices().single().displayName)
        assertEquals(listOf("/adventures/attendee-choices"), paths)
    }

    @Test fun attendeeContractPreservesOwnerAndReplacementSet() {
        val trip = Gson().fromJson("""{"id":"trip-1","owner_user_id":"owner-1",
            "attendee_user_ids":["owner-1","guest-1"]}""", Trip::class.java)
        assertTrue(trip.isOwnedBy("owner-1"))
        assertFalse(trip.isOwnedBy("guest-1"))
        assertEquals(listOf("owner-1", "guest-1"), trip.attendeeUserIds)
        val body = withAttendees(tripEditBody("Weekend", "", "", "", "", "Planned", ""),
            listOf("guest-1", "guest-1", "guest-2"))
        assertEquals(listOf("guest-1", "guest-2"), body.getAsJsonArray("attendee_user_ids").map { it.asString })
        assertEquals(0, withAttendees(body, emptyList()).getAsJsonArray("attendee_user_ids").size())
        assertEquals("Member former-1", attendeeLabel("former-1234", emptyList()))
    }

    @Test fun revokedTripClearsAllProtectedState() {
        val previous = AdventuresUiState(currentUserId = "guest-1", detailId = "trip-1",
            trip = Trip(id = "trip-1", ownerUserId = "owner-1"),
            trips = listOf(Trip(id = "trip-1")),
            photos = listOf(Photo("photo-1", "trip-1", "a.jpg", "image/jpeg", 2,
                null, false, 0, "now", "now", false, "/thumb", "/original")),
            summaryStays = mapOf("trip-1" to emptyList()),
            calendarTrips = mapOf("trip-1" to Trip(id = "trip-1")))
        assertFalse(previous.canEditTrip())
        val cleared = previous.clearProtected("Access removed")
        assertEquals("guest-1", cleared.currentUserId)
        assertTrue(cleared.accessRevoked)
        assertNull(cleared.trip)
        assertNull(cleared.detailId)
        assertTrue(cleared.trips.isEmpty())
        assertTrue(cleared.photos.isEmpty())
        assertTrue(cleared.summaryStays.isEmpty())
        assertTrue(cleared.calendarTrips.isEmpty())
    }

    @Test fun campgroundAddressRequiresStreetAndIncludesSavedLocation() {
        assertNull(campgroundAddress(null))
        assertNull(campgroundAddress(Campground(address = "  ", city = "Denver")))
        assertEquals("123 Pine Rd, Denver, CO, 80202, US", campgroundAddress(Campground(
            address = " 123 Pine Rd ", city = " Denver ", stateProvince = "CO",
            postalCode = "80202", country = "US")))
    }

    @Test fun mapsLinksEncodeTheSameAddressForPreviewAndDriving() {
        val address = "123 Pine Rd, Denver, CO"
        assertEquals("geo:0,0?q=123+Pine+Rd%2C+Denver%2C+CO", mapsUri(address, false, false))
        assertEquals("google.navigation:q=123+Pine+Rd%2C+Denver%2C+CO&mode=d", mapsUri(address, true, false))
        assertEquals("https://www.google.com/maps/search/?api=1&query=123+Pine+Rd%2C+Denver%2C+CO",
            mapsUri(address, false, true))
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=123+Pine+Rd%2C+Denver%2C+CO&travelmode=driving",
            mapsUri(address, true, true))
    }

    @Test fun dateOnlyDurationsAllowSameDayAndRejectPartialOrReversedDates() {
        assertEquals(3L to 4L, tripDuration("2026-11-20", "2026-11-23"))
        assertEquals(0L to 1L, tripDuration("2026-11-20", "2026-11-20"))
        assertNull(tripDuration("2026-11-23", "2026-11-20"))
        assertFalse(validTripDates("2026-11-20", null))
        assertFalse(validTripDates("2026-11-20T00:00:00Z", "2026-11-21"))
        assertTrue(validTripDates(null, null))
    }

    @Test fun monthGridStartsOnMondayAndHandlesLeapYears() {
        val grid = monthGrid(YearMonth.of(2028, 2))
        assertEquals(LocalDate.of(2028, 2, 1), grid[1])
        assertEquals(LocalDate.of(2028, 2, 29), grid.last())
    }

    @Test fun patchDistinguishesOmittedFromExplicitNullAndPreservesWireNames() {
        val body = patch("arrival_date" to null, "intent" to "Booked", "water_hookup" to false)
        assertTrue(body.get("arrival_date").isJsonNull)
        assertFalse(body.has("departure_date"))
        assertEquals("Booked", body.get("intent").asString)
        assertFalse(body.get("water_hookup").asBoolean)
    }

    @Test fun nullableRatingRemainsAbsentRatherThanZero() {
        val rating = Gson().fromJson("{\"overall\":null,\"facilities\":5,\"would_return\":\"undecided\"}", Rating::class.java)
        assertNull(rating.overall)
        assertEquals(5, rating.facilities)
        assertEquals("undecided", rating.wouldReturn)
    }

    @Test fun stayContractKeepsIndependentDatesReservationAndHookups() {
        val stay = Gson().fromJson("""{"id":"stay-2","trip_id":"trip-1","campground_id":"camp-2",
            "campground_name":"Pine Ridge","arrival_date":"2027-06-02","departure_date":"2027-06-05",
            "confirmation_number":"R-22","campsite_number":"B7","electricity":"30A",
            "water_hookup":false,"sewer_hookup":null}""", CampgroundStay::class.java)
        assertEquals("2027-06-02", stay.arrivalDate)
        assertEquals("R-22", stay.confirmationNumber)
        assertEquals("B7", stay.campsiteNumber)
        assertEquals("30A", stay.electricity)
        assertEquals(false, stay.waterHookup)
        assertNull(stay.sewerHookup)
    }

    @Test fun moveDayAndTripPatchKeepStayDetailsIndependent() {
        val first = CampgroundStay(campgroundId = "a", campgroundName = "Lake", arrivalDate = "2027-06-01", departureDate = "2027-06-02")
        val second = CampgroundStay(campgroundId = "b", campgroundName = "Pines", arrivalDate = "2027-06-02", departureDate = "2027-06-05")
        assertEquals("Move day 2027-06-02: check out of Lake and check in at Pines", stayMoveLabel(first, second))
        assertTrue(stayMoveLabel(first, second.copy(arrivalDate = "2027-06-04"))!!.contains("check out 2027-06-02; check in 2027-06-04"))
        assertNull(stayMoveLabel(first, second.copy(campgroundId = "a")))
        val trip = tripEditBody(" Summer ", "", "", "2027-06-01", "2027-06-05", "Booked", "")
        assertEquals("Summer", trip.get("title").asString)
        for (field in listOf("campground_id", "campsite_number", "confirmation_number", "electricity", "water_hookup"))
            assertFalse("Trip PATCH must not edit $field", trip.has(field))
    }

    @Test fun summariesNameEveryStayWithoutChangingTripDates() {
        val trip = Trip(id = "trip-1", destination = "Mountain loop", campgroundName = "Lake",
            arrivalDate = "2027-06-01", departureDate = "2027-06-05", nights = 4)
        val stays = listOf(CampgroundStay(id = "one", campgroundName = "Lake"),
            CampgroundStay(id = "two", campgroundName = "Pines"))
        assertEquals("First campground: Lake", campgroundSummary(trip, null))
        assertEquals("Lake", campgroundSummary(trip, stays.take(1)))
        assertEquals("2 stays: Lake → Pines", campgroundSummary(trip, stays))
        assertEquals("2027-06-01 – 2027-06-05", tripDateLabel(trip.arrivalDate, trip.departureDate))
        assertEquals(4, trip.nights)
    }

    @Test fun onlyReservationOnlyHistoricalTripsUseLegacyReservationEditor() {
        val historical = Trip(id = "old-trip", confirmationNumber = "R-42", campsiteNumber = "B7")
        assertTrue(canEditLegacyReservation(historical, staysLoaded = true, stays = emptyList()))
        assertTrue(canEditLegacyReservation(Trip(id = "old-trip", checkInTime = "14:00"),
            staysLoaded = true, stays = emptyList()))
        assertTrue(canEditLegacyReservation(Trip(id = "old-trip", waterHookup = false),
            staysLoaded = true, stays = emptyList()))
        assertTrue(canEditLegacyReservation(Trip(id = "old-trip", siteLengthFeet = 35.0),
            staysLoaded = true, stays = emptyList()))
        assertTrue(canEditLegacyReservation(Trip(id = "old-trip", accessNotes = "Gate code"),
            staysLoaded = true, stays = emptyList()))
        assertFalse(canEditLegacyReservation(historical, staysLoaded = false, stays = emptyList()))
        assertFalse(canEditLegacyReservation(historical, staysLoaded = true,
            stays = listOf(CampgroundStay(id = "stay-1"))))
        assertFalse(canEditLegacyReservation(historical.copy(campgroundId = "camp-1"),
            staysLoaded = true, stays = emptyList()))
        assertFalse(canEditLegacyReservation(Trip(id = "no-reservation"),
            staysLoaded = true, stays = emptyList()))
    }

    @Test fun retainedHistoricalReservationDetailsRemainVisibleAfterAddingStay() {
        val historical = Trip(id = "old-trip", checkInTime = "14:00", waterHookup = false)
        val stays = listOf(CampgroundStay(id = "stay-1", tripId = historical.id))
        assertTrue(hasLegacyReservationDetails(historical))
        assertFalse(canEditLegacyReservation(historical, staysLoaded = true, stays = stays))
        assertFalse(hasLegacyReservationDetails(historical.copy(campgroundId = "camp-1")))
        assertFalse(hasLegacyReservationDetails(Trip(id = "no-reservation")))
    }

    @Test fun stayRoutesPageByOffsetAndAllowRepeatedTripVisits() = runBlocking {
        val paths = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            paths += request.method + " " + request.url.encodedPath + "?" + request.url.encodedQuery
            val body = when {
                request.url.encodedPath.endsWith("/stays") -> {
                    val offset = request.url.queryParameter("offset")?.toIntOrNull() ?: 0
                    """{"success":true,"data":{"items":[{"id":"stay-${offset + 1}","trip_id":"trip-1",
                        "campground_id":"camp-${offset + 1}","campground_name":"Camp ${offset + 1}"}],
                        "total":2,"limit":1,"offset":$offset}}"""
                }
                request.url.encodedPath.endsWith("/stay-visits") ->
                    """{"success":true,"data":{"visits":{"items":[
                        {"trip":{"id":"trip-1"},"stay":{"id":"stay-1"},"rating":null},
                        {"trip":{"id":"trip-1"},"stay":{"id":"stay-2"},"rating":{"overall":5}}],
                        "total":2,"limit":50,"offset":0},"overall_average":5,"overall_recorded_count":1}}"""
                else -> """{"success":true,"data":{"overall":4}}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body(body.toResponseBody()).build()
        }.build()
        val service = Retrofit.Builder().baseUrl("https://example.invalid/").client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(AdventuresService::class.java)
        val repository = AdventuresRepository(service)
        assertEquals(listOf("stay-1", "stay-2"), repository.allStays("trip-1").map { it.id })
        assertTrue(paths[0].contains("/trips/trip-1/stays?"))
        assertTrue(paths[1].contains("offset=1"))
        val visits = repository.stayVisits("camp-1")
        assertEquals(listOf("stay-1", "stay-2"), visits.visits.items.map { it.stay.id })
        assertEquals(listOf("trip-1", "trip-1"), visits.visits.items.map { it.trip.id })
        assertEquals(5, visits.visits.items[1].rating?.overall)
        assertEquals(4, repository.stayRating("trip-1", "stay-2")?.overall)
        assertTrue(paths.last().contains("/trips/trip-1/stays/stay-2/rating"))
    }

    @Test fun switchingTripsClearsPrivateDataAndRejectsLatePhotoResults() {
        val photo = Photo("photo-a", "trip-a", "camp.jpg", "image/jpeg", 100, null,
            false, 0, "", "", false, "/thumb", "/original")
        val first = AdventuresUiState(detailId = "trip-a", trip = Trip(id = "trip-a"),
            stays = listOf(CampgroundStay(id = "stay-a", tripId = "trip-a")), staysLoaded = true,
            stayError = "Cannot load stays",
            stayRatings = mapOf("stay-a" to Rating(overall = 5)),
            stayRatingError = "Cannot load rating",
            tripCampground = Campground(id = "camp-a", address = "123 Pine Rd"),
            photos = listOf(photo), photosTotal = 1, activities = listOf(Activity(id = "activity-a")),
            checklist = Checklist(true, emptyList(), 0, 0, 0),
            memories = listOf(Memory(id = "memory-a")), journal = Journal(notes = "Private journal"))

        val second = first.selectTrip("trip-b")
        assertNull(second.trip)
        assertTrue(second.stays.isEmpty())
        assertFalse(second.staysLoaded)
        assertNull(second.stayError)
        assertTrue(second.stayRatings.isEmpty())
        assertNull(second.stayRatingError)
        assertNull(second.tripCampground)
        assertTrue(second.photos.isEmpty())
        assertEquals(0, second.photosTotal)
        assertTrue(second.activities.isEmpty())
        assertNull(second.checklist)
        assertTrue(second.memories.isEmpty())
        assertNull(second.journal)

        val afterLateResult = second.ifTrip("trip-a") { it.copy(photos = listOf(photo)) }
        assertEquals(second, afterLateResult)
        val afterPhotoFailure = afterLateResult.ifTrip("trip-b") {
            it.copy(photoError = "Photo service unavailable")
        }
        assertTrue(afterPhotoFailure.photos.isEmpty())
        assertEquals("Photo service unavailable", afterPhotoFailure.photoError)
    }

    @Test fun dashboardSendsRequiredYearAndParsesNullableFields() = runBlocking {
        val requestedYears = mutableListOf<String?>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            requestedYears += chain.request().url.queryParameter("year")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body(("""{"success":true,"data":{"next_trip":null,"active":[],"upcoming":[{
                    "id":"trip-1","title":"Winter trip","arrival_date":null,"departure_date":null,
                    "days_until_arrival":null,"trip_day":null,"cover_photo_id":null}],"summary":{
                    "year":2026,"total_planned":0,"upcoming":0,"active":0,"completed":0,"planned_nights":0,
                    "completed_nights":0,"distinct_visited_campgrounds":0}}}""").toResponseBody()).build()
        }.build()
        val service = Retrofit.Builder().baseUrl("https://example.invalid/").client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(AdventuresService::class.java)
        val repository = AdventuresRepository(service)
        val beforeNewYear = Clock.fixed(Instant.parse("2027-01-01T04:59:59Z"), ZoneId.of("UTC"))
        val dashboard = repository.dashboard(dashboardYear(null, beforeNewYear))
        assertEquals(2026, dashboard.summary.year)
        assertNull(dashboard.nextTrip)
        assertNull(dashboard.upcoming.single().arrivalDate)
        assertNull(dashboard.upcoming.single().daysUntilArrival)
        assertNull(dashboard.upcoming.single().coverPhotoId)
        repository.dashboard(dashboardYear(2031, beforeNewYear))
        assertEquals(listOf("2026", "2031"), requestedYears)
    }

    @Test fun defaultYearUsesNewYorkDateAcrossNewYear() {
        val before = Clock.fixed(Instant.parse("2027-01-01T04:59:59Z"), ZoneId.of("UTC"))
        val after = Clock.fixed(Instant.parse("2027-01-01T05:00:00Z"), ZoneId.of("UTC"))
        assertEquals(2026, adventuresCurrentYear(before))
        assertEquals(YearMonth.of(2026, 12), adventuresCurrentMonth(before))
        assertEquals(2027, adventuresCurrentYear(after))
        assertEquals(YearMonth.of(2027, 1), adventuresCurrentMonth(after))
        assertEquals(2028, adventuresCurrentYear(Clock.fixed(Instant.parse("2028-06-01T12:00:00Z"), ZoneId.of("UTC"))))
        assertEquals(2031, dashboardYear(2031, before))
        assertEquals(2027, dashboardYear(null, after))
    }

    @Test fun calendarAndTripQueriesKeepTheirExistingParameters() = runBlocking {
        val requests = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            requests += chain.request().url.toString()
            val body = if (chain.request().url.encodedPath.endsWith("/calendar"))
                """{"success":true,"data":[]}"""
            else """{"success":true,"data":{"items":[],"total":0,"limit":50,"offset":0}}"""
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body(body.toResponseBody()).build()
        }.build()
        val service = Retrofit.Builder().baseUrl("https://example.invalid/").client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(AdventuresService::class.java)
        val repository = AdventuresRepository(service)
        assertTrue(repository.calendar(YearMonth.of(2027, 1)).isEmpty())
        assertTrue(repository.trips("historical", offset = 50).items.isEmpty())
        assertTrue(requests[0].contains("month=2027-01"))
        assertTrue(requests[1].contains("kind=historical"))
        assertTrue(requests[1].contains("offset=50"))
    }

    @Test fun oldTripPageCannotAppendToNewFilterOrChangedOffset() {
        val page = Page(listOf(Trip(id = "old-trip")), 2, 50, 1)
        val current = AdventuresUiState(tripKind = "historical", trips = listOf(Trip(id = "new-trip")))
        assertEquals(current, current.appendTrips("upcoming", 1, page))
        assertEquals(current, current.appendTrips("historical", 0, page))
        assertEquals(2, current.appendTrips("historical", 1, page).trips.size)
    }

    @Test fun oldVisitPageCannotReplaceAnotherCampgroundsVisits() {
        val old = CampgroundStayVisits(Page(listOf(StayVisit(Trip(id = "old"), CampgroundStay(id = "stay-1"), null)), 2, 50, 0), null, 0)
        val next = CampgroundStayVisits(Page(listOf(StayVisit(Trip(id = "later"), CampgroundStay(id = "stay-2"), null)), 2, 50, 1), null, 0)
        val current = AdventuresUiState(campground = Campground(id = "new"), visits = old)
        assertEquals(current, current.appendVisits("old", old, next))
        assertEquals(2, current.appendVisits("new", old, next).visits?.visits?.items?.size)
    }

    @Test fun offPageCampgroundStaysSelectedUntilExplicitlyCleared() {
        val trip = Trip(id = "trip", campgroundId = "camp-75", campgroundName = "Faraway Pines")
        val choices = campgroundChoices(listOf(Campground(id = "camp-1", name = "Nearby")), trip)
        assertEquals("Faraway Pines · camp-75", choices[requireNotNull(trip.campgroundId)])
        assertTrue(choices.containsKey("camp-75"))
    }

    @Test fun calendarDatePrefillsValidEditableTripDates() {
        val date = LocalDate.of(2027, 5, 14)
        val dates = initialTripDates(null, date)
        assertEquals("2027-05-14" to "2027-05-14", dates)
        assertTrue(validTripDates(dates.first, dates.second))
        assertEquals("2027-06-01" to "2027-06-03",
            initialTripDates(Trip(arrivalDate = "2027-06-01", departureDate = "2027-06-03"), date))
    }

    @Test fun returningToSameMonthRejectsSupersededCalendarResponse() {
        val month = YearMonth.of(2027, 5)
        val current = AdventuresUiState(section = 1, month = month)
        val old = listOf(CalendarEntry("old", "Old trip", "2027-05-01", "2027-05-02",
            "Planned", "Planned", null, null, null))
        val fresh = listOf(CalendarEntry("new", "New trip", "2027-05-14", "2027-05-15",
            "Planned", "Planned", null, null, null))
        assertEquals(current, current.applyCalendar(month, requestedGeneration = 1, currentGeneration = 3, entries = old))
        assertEquals(fresh, current.applyCalendar(month, requestedGeneration = 3, currentGeneration = 3, entries = fresh).calendar)
    }

    @Test fun fastApiValidationArrayShowsFieldsWithoutEchoingInput() {
        val body = """{"detail":[{"loc":["body","title"],"msg":"String should have at most 200 characters","input":"private trip name"},
            {"loc":["body","arrival_date"],"msg":"Invalid date","input":"secret"}]}"""
        val message = adventuresErrorDetail(body)
        assertEquals("title: String should have at most 200 characters; arrival_date: Invalid date", message)
        assertFalse(requireNotNull(message).contains("private trip name"))
        val service = Retrofit.Builder().baseUrl("https://example.invalid/").build()
            .create(AdventuresService::class.java)
        val error = HttpException(retrofit2.Response.error<Any>(422, body.toResponseBody()))
        assertEquals(message, AdventuresRepository(service).message(error))
        assertEquals("Campground is in use", adventuresErrorDetail("{\"detail\":\"Campground is in use\"}"))
        val missingYear = """{"detail":[{"loc":["query","year"],"msg":"Field required"}]}"""
        val yearError = HttpException(retrofit2.Response.error<Any>(422, missingYear.toResponseBody()))
        assertEquals("year: Field required", AdventuresRepository(service).message(yearError))
        val invalidYear = """{"detail":[{"loc":["query","year"],"msg":"Input should be less than or equal to 9998"}]}"""
        val invalidError = HttpException(retrofit2.Response.error<Any>(422, invalidYear.toResponseBody()))
        assertEquals("year: Input should be less than or equal to 9998", AdventuresRepository(service).message(invalidError))
    }

    @Test fun olderMemoryReadCannotRestoreRatingAfterMutationRefresh() {
        val pendingRead = TripReadToken("trip-a", contextGeneration = 1,
            resource = TripRead.MEMORIES, resourceGeneration = 4)
        val refreshedRead = TripReadToken("trip-a", contextGeneration = 1,
            resource = TripRead.MEMORIES, resourceGeneration = 6)
        val beforeRefresh = AdventuresUiState(detailId = "trip-a", rating = Rating(overall = 2))
        val afterFreshResponse = beforeRefresh.ifCurrentTripRead(refreshedRead, currentContextGeneration = 1,
            currentResourceGeneration = 6) { it.copy(rating = Rating(overall = 5)) }
        assertEquals(5, afterFreshResponse.rating?.overall)
        val afterLateResponse = afterFreshResponse.ifCurrentTripRead(pendingRead, currentContextGeneration = 1,
            currentResourceGeneration = 6) { it.copy(rating = Rating(overall = 2)) }
        assertEquals(afterFreshResponse, afterLateResponse)
        val afterLateFailure = afterLateResponse.ifCurrentTripRead(pendingRead, currentContextGeneration = 1,
            currentResourceGeneration = 6) { it.copy(error = "Old request failed", loading = false) }
        assertEquals(afterFreshResponse, afterLateFailure)
    }

    @Test fun overlappingTripResourcesAreGuardedIndependently() {
        val oldPhotoRead = TripReadToken("trip-a", 2, TripRead.PHOTOS, 3)
        val currentChecklistRead = TripReadToken("trip-a", 2, TripRead.CHECKLIST, 5)
        val state = AdventuresUiState(detailId = "trip-a", loading = true)
        val withChecklist = state.ifCurrentTripRead(currentChecklistRead, 2, 5) { it.copy(loading = false) }
        assertFalse(withChecklist.loading)
        val afterOldPhotoFailure = withChecklist.ifCurrentTripRead(oldPhotoRead, 2, 4) {
            it.copy(photoError = "Old photo request failed")
        }
        assertEquals(withChecklist, afterOldPhotoFailure)
    }
}
