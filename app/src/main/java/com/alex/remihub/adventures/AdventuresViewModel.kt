package com.alex.remihub.adventures

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth
import java.time.Clock
import java.time.ZoneId
import java.time.LocalDate

private val adventuresZone = ZoneId.of("America/New_York")
internal fun adventuresCurrentMonth(clock: Clock = Clock.systemUTC()): YearMonth =
    YearMonth.now(clock.withZone(adventuresZone))
internal fun adventuresCurrentYear(clock: Clock = Clock.systemUTC()): Int = adventuresCurrentMonth(clock).year
internal fun dashboardYear(selectedYear: Int?, clock: Clock = Clock.systemUTC()): Int =
    selectedYear ?: adventuresCurrentYear(clock)

data class AdventuresUiState(
    val section: Int = 0, val detailId: String? = null, val detailTab: Int = 0,
    val dashboard: Dashboard? = null, val month: YearMonth = adventuresCurrentMonth(),
    val selectedDashboardYear: Int? = null,
    val calendar: List<CalendarEntry> = emptyList(), val tripKind: String = "upcoming",
    val trips: List<Trip> = emptyList(), val tripsTotal: Int = 0,
    val campgrounds: List<Campground> = emptyList(), val campgroundsTotal: Int = 0,
    val trip: Trip? = null, val stays: List<CampgroundStay> = emptyList(), val staysLoaded: Boolean = false,
    val stayError: String? = null,
    val stayRatings: Map<String, Rating?> = emptyMap(), val stayRatingError: String? = null,
    val summaryStays: Map<String, List<CampgroundStay>> = emptyMap(),
    val stayCampgrounds: Map<String, Campground> = emptyMap(),
    val calendarStays: Map<String, List<CampgroundStay>> = emptyMap(),
    val activities: List<Activity> = emptyList(), val activitiesTotal: Int = 0,
    val checklist: Checklist? = null, val template: Template? = null,
    val photos: List<Photo> = emptyList(), val photosTotal: Int = 0,
    val journal: Journal? = null, val memories: List<Memory> = emptyList(), val memoriesTotal: Int = 0,
    val rating: Rating? = null, val campground: Campground? = null,
    val tripCampground: Campground? = null,
    val visits: CampgroundStayVisits? = null, val loading: Boolean = false,
    val loadingMore: Boolean = false, val busy: Boolean = false,
    val uploadProgress: String? = null,
    val error: String? = null, val photoError: String? = null, val notice: String? = null
)

internal fun AdventuresUiState.selectTrip(id: String?): AdventuresUiState = copy(
    detailId = id, detailTab = 0, trip = null, stays = emptyList(), staysLoaded = false, stayError = null,
    stayRatings = emptyMap(), stayRatingError = null, stayCampgrounds = emptyMap(),
    calendarStays = emptyMap(),
    activities = emptyList(), activitiesTotal = 0,
    checklist = null, photos = emptyList(), photosTotal = 0, journal = null,
    memories = emptyList(), memoriesTotal = 0, rating = null, campground = null, tripCampground = null,
    visits = null, error = null, photoError = null, notice = null,
    loading = false, loadingMore = false, uploadProgress = null
)

internal inline fun AdventuresUiState.ifTrip(id: String, change: (AdventuresUiState) -> AdventuresUiState): AdventuresUiState =
    if (detailId == id) change(this) else this

internal fun AdventuresUiState.appendTrips(kind: String, offset: Int, page: Page<Trip>): AdventuresUiState =
    if (tripKind == kind && trips.size == offset) copy(trips = trips + page.items, tripsTotal = page.total) else this

internal fun AdventuresUiState.appendVisits(id: String, previous: CampgroundStayVisits, next: CampgroundStayVisits): AdventuresUiState =
    if (campground?.id == id && visits === previous)
        copy(visits = previous.copy(visits = previous.visits.copy(
            items = previous.visits.items + next.visits.items, total = next.visits.total))) else this

internal fun AdventuresUiState.applyCalendar(
    requestedMonth: YearMonth, requestedGeneration: Long, currentGeneration: Long,
    entries: List<CalendarEntry>
): AdventuresUiState = if (section == 1 && month == requestedMonth && requestedGeneration == currentGeneration)
    copy(calendar = entries) else this

internal enum class TripRead { DETAILS, STAYS, STAY_RATINGS, ACTIVITIES, CHECKLIST, PHOTOS, MEMORIES }

internal data class TripReadToken(
    val tripId: String, val contextGeneration: Long, val resource: TripRead, val resourceGeneration: Long
)

internal inline fun AdventuresUiState.ifCurrentTripRead(
    token: TripReadToken, currentContextGeneration: Long, currentResourceGeneration: Long,
    change: (AdventuresUiState) -> AdventuresUiState
): AdventuresUiState = if (detailId == token.tripId && token.contextGeneration == currentContextGeneration &&
    token.resourceGeneration == currentResourceGeneration) change(this) else this

class AdventuresViewModel(private val repo: AdventuresRepository = AdventuresRepository()) : ViewModel() {
    private val state = MutableStateFlow(AdventuresUiState())
    val ui = state.asStateFlow()
    private var tripsGeneration = 0L
    private var dashboardGeneration = 0L
    private var calendarGeneration = 0L
    private var calendarStaysGeneration = 0L
    private var campgroundsGeneration = 0L
    private var templateGeneration = 0L
    private var campgroundGeneration = 0L
    private var contextGeneration = 0L
    private val tripReadGenerations = mutableMapOf<TripRead, Long>()
    private var foregroundTripLoad: TripReadToken? = null
    private var summaryGeneration = 0L
    private val summaryLoading = mutableMapOf<String, Long>()
    private val deferredOutcomes = mutableMapOf<String, Pair<String, Boolean>>()

    private fun nextTripRead(resource: TripRead): Long = (tripReadGenerations[resource] ?: 0L).plus(1).also {
        tripReadGenerations[resource] = it
    }
    private fun currentTripRead(token: TripReadToken): Boolean =
        state.value.detailId == token.tripId && contextGeneration == token.contextGeneration &&
            tripReadGenerations[token.resource] == token.resourceGeneration
    private fun tripPageToken(id: String, resource: TripRead) =
        TripReadToken(id, contextGeneration, resource, tripReadGenerations[resource] ?: 0L)
    private fun updateTripRead(token: TripReadToken, change: (AdventuresUiState) -> AdventuresUiState) {
        state.update { it.ifCurrentTripRead(token, contextGeneration, tripReadGenerations[token.resource] ?: 0L, change) }
    }
    private fun invalidateTripTabs() {
        listOf(TripRead.STAYS, TripRead.STAY_RATINGS, TripRead.ACTIVITIES, TripRead.CHECKLIST, TripRead.PHOTOS, TripRead.MEMORIES).forEach {
            nextTripRead(it)
        }
    }

    private fun contextKey(value: AdventuresUiState = state.value): String = when {
        value.detailId != null -> "trip:${value.detailId}"
        value.campground != null -> "campground:${value.campground.id}"
        else -> "section:${value.section}"
    }
    private fun showDeferredOutcome() {
        val outcome = deferredOutcomes.remove(contextKey()) ?: return
        state.update { if (outcome.second) it.copy(error = outcome.first) else it.copy(notice = outcome.first) }
    }

    init { refresh() }

    fun showSection(section: Int) {
        contextGeneration++
        calendarStaysGeneration++
        tripsGeneration++
        campgroundsGeneration++
        campgroundGeneration++
        state.update { it.selectTrip(null).copy(section = section, campground = null, visits = null, loadingMore = false) }
        refresh()
        showDeferredOutcome()
    }
    fun showTrip(id: String) {
        contextGeneration++
        calendarStaysGeneration++
        tripsGeneration++
        campgroundsGeneration++
        campgroundGeneration++
        state.update { it.selectTrip(id).copy(loadingMore = false) }
        refreshTrip()
        showDeferredOutcome()
    }
    fun closeTrip() { contextGeneration++; state.update { it.selectTrip(null).copy(loadingMore = false) }; refresh(); showDeferredOutcome() }
    fun setTripTab(tab: Int) { state.update { it.copy(detailTab = tab) }; refreshTripTab() }
    fun showCampground(id: String) {
        contextGeneration++
        campgroundsGeneration++
        val generation = ++campgroundGeneration
        state.update { it.copy(campground = null, visits = null, error = null, loadingMore = false) }
        load({ campgroundGeneration == generation }) {
            val campground = repo.campground(id)
            state.update { if (campgroundGeneration == generation) it.copy(campground = campground, visits = null) else it }
            if (campgroundGeneration != generation) return@load
            showDeferredOutcome()
            try {
                val visits = repo.stayVisits(id)
                state.update { if (campgroundGeneration == generation && it.campground?.id == id) it.copy(visits = visits) else it }
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                state.update { if (campgroundGeneration == generation) it.copy(error = repo.message(error)) else it }
            }
        }
    }
    fun closeCampground() { contextGeneration++; campgroundGeneration++; state.update { it.copy(campground = null, visits = null, loadingMore = false) }; refresh(); showDeferredOutcome() }
    fun changeMonth(delta: Long) {
        calendarStaysGeneration++
        state.update { it.copy(month = it.month.plusMonths(delta), calendarStays = emptyMap()) }
        refresh()
    }
    fun today() { calendarStaysGeneration++; state.update { it.copy(month = adventuresCurrentMonth(), calendarStays = emptyMap()) }; refresh() }
    fun loadCalendarStays(date: LocalDate) {
        val month = state.value.month
        val ids = state.value.calendar.filter { entry ->
            !date.isBefore(LocalDate.parse(entry.arrivalDate)) && !date.isAfter(LocalDate.parse(entry.departureDate))
        }.map { it.id }
        val generation = ++calendarStaysGeneration
        state.update { it.copy(calendarStays = emptyMap()) }
        viewModelScope.launch {
            ids.forEach { id ->
                if (calendarStaysGeneration != generation || state.value.section != 1 || state.value.month != month) return@launch
                try {
                    val stays = repo.allStays(id)
                    state.update { if (calendarStaysGeneration == generation && it.section == 1 && it.month == month)
                        it.copy(calendarStays = it.calendarStays + (id to stays)) else it }
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { /* Trip calendar remains available if stay details fail. */ }
            }
        }
    }
    fun setDashboardYear(year: Int?) {
        if (year != null && year !in 1..9998) return
        state.update { it.copy(selectedDashboardYear = year, dashboard = null) }
        refresh()
    }
    fun setTripKind(kind: String) { tripsGeneration++; state.update { it.copy(tripKind = kind, trips = emptyList(), tripsTotal = 0, loadingMore = false) }; refresh() }
    fun clearMessage() { state.update { it.copy(notice = null, error = null, photoError = null) } }

    /** Load only cards that Compose has placed on screen; keep a bounded summary cache. */
    fun loadSummaryStays(tripId: String) {
        if (state.value.summaryStays.containsKey(tripId) || summaryLoading[tripId] == summaryGeneration) return
        val generation = summaryGeneration
        summaryLoading[tripId] = generation
        viewModelScope.launch {
            try {
                val stays = repo.allStays(tripId)
                if (summaryGeneration == generation) state.update { current ->
                    current.copy(summaryStays = (current.summaryStays + (tripId to stays)).toList()
                        .takeLast(100).toMap())
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { /* A summary failure must not hide a trip. */ }
            finally { if (summaryLoading[tripId] == generation) summaryLoading.remove(tripId) }
        }
    }

    fun refresh() {
        when (state.value.section) {
            0 -> { val generation = ++dashboardGeneration; val year = dashboardYear(state.value.selectedDashboardYear)
                state.update { if (it.dashboard?.summary?.year != year) it.copy(dashboard = null) else it }
                load({ dashboardGeneration == generation && state.value.section == 0 }) {
                val dashboard = repo.dashboard(year)
                state.update { if (dashboardGeneration == generation && it.section == 0) it.copy(dashboard = dashboard) else it }
            } }
            1 -> { val month = state.value.month; val generation = ++calendarGeneration
                load({ calendarGeneration == generation && state.value.section == 1 && state.value.month == month }) {
                    val calendar = repo.calendar(month)
                    state.update { it.applyCalendar(month, generation, calendarGeneration, calendar) }
                }
            }
            2 -> { val kind = state.value.tripKind; val generation = ++tripsGeneration; state.update { it.copy(loadingMore = false) }; load({ tripsGeneration == generation && state.value.section == 2 }) { val page = repo.trips(kind); state.update { if (tripsGeneration == generation && it.tripKind == kind && it.section == 2) it.copy(trips = page.items, tripsTotal = page.total) else it } } }
            3 -> { val generation = ++campgroundsGeneration; state.update { it.copy(loadingMore = false) }; load({ campgroundsGeneration == generation && state.value.section == 3 }) { val page = repo.campgrounds(); state.update { if (campgroundsGeneration == generation && it.section == 3) it.copy(campgrounds = page.items, campgroundsTotal = page.total) else it } } }
        }
    }
    fun moreTrips() {
        val snapshot = state.value
        if (snapshot.loadingMore || snapshot.trips.size >= snapshot.tripsTotal) return
        val generation = tripsGeneration
        moreWhen({ tripsGeneration == generation && state.value.tripKind == snapshot.tripKind }) {
            val page = repo.trips(snapshot.tripKind, snapshot.trips.size)
            state.update { if (tripsGeneration == generation) it.appendTrips(snapshot.tripKind, snapshot.trips.size, page) else it }
        }
    }
    fun moreCampgrounds() {
        val snapshot = state.value
        if (snapshot.loadingMore || snapshot.campgrounds.size >= snapshot.campgroundsTotal) return
        val generation = campgroundsGeneration
        moreWhen({ campgroundsGeneration == generation }) {
            val page = repo.campgrounds(snapshot.campgrounds.size)
            state.update { if (campgroundsGeneration == generation && it.campgrounds.size == snapshot.campgrounds.size)
                it.copy(campgrounds = it.campgrounds + page.items, campgroundsTotal = page.total) else it }
        }
    }
    fun refreshTrip() {
        val id = state.value.detailId ?: return
        invalidateTripTabs()
        state.update { it.ifTrip(id) { current -> current.copy(loadingMore = false, tripCampground = null,
            stays = emptyList(), staysLoaded = false, stayError = null,
            stayRatings = emptyMap(), stayRatingError = null, stayCampgrounds = emptyMap()) } }
        loadTrip(id, TripRead.DETAILS) { token ->
            val trip = repo.trip(id)
            updateTripRead(token) { it.copy(trip = trip) }
            if (currentTripRead(token)) refreshTripTab()
        }
        loadTrip(id, TripRead.STAYS) { token ->
            val stays = repo.allStays(id)
            updateTripRead(token) { it.copy(stays = stays, staysLoaded = true, stayError = null,
                summaryStays = (it.summaryStays + (id to stays)).toList().takeLast(100).toMap()) }
            stays.map { it.campgroundId }.distinct().forEach { campgroundId ->
                try {
                    val campground = repo.campground(campgroundId)
                    updateTripRead(token) { it.copy(stayCampgrounds = it.stayCampgrounds + (campgroundId to campground)) }
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { /* A missing address must not hide the stay. */ }
            }
            if (currentTripRead(token) && state.value.detailTab == 4) refreshStayRatings()
        }
    }
    fun refreshStayRatings() {
        val id = state.value.detailId ?: return
        val stays = state.value.stays
        loadTrip(id, TripRead.STAY_RATINGS) { token ->
            stays.forEach { stay ->
                if (!currentTripRead(token)) return@loadTrip
                try {
                    val rating = repo.stayRating(id, stay.id)
                    updateTripRead(token) { it.copy(stayRatings = it.stayRatings + (stay.id to rating)) }
                } catch (cancel: CancellationException) { throw cancel }
                catch (error: Exception) {
                    updateTripRead(token) { it.copy(stayRatingError = it.stayRatingError ?: repo.message(error)) }
                }
            }
        }
    }
    fun refreshTripTab() {
        val id = state.value.detailId ?: return
        when (state.value.detailTab) {
            1 -> loadTrip(id, TripRead.ACTIVITIES) { token ->
                val page = repo.activities(id)
                updateTripRead(token) { it.copy(activities = page.items, activitiesTotal = page.total) }
            }
            2 -> loadTrip(id, TripRead.CHECKLIST) { token ->
                val checklist = repo.checklist(id)
                updateTripRead(token) { it.copy(checklist = checklist) }
            }
            3 -> loadTrip(id, TripRead.PHOTOS, photo = true) { token ->
                val page = repo.photos(id)
                updateTripRead(token) { it.copy(photos = page.items, photosTotal = page.total) }
            }
            4 -> {
                if (state.value.stays.isNotEmpty()) refreshStayRatings()
                loadTrip(id, TripRead.MEMORIES) { token ->
                    val page = repo.memories(id)
                    if (!currentTripRead(token)) return@loadTrip
                    val journal = repo.journal(id)
                    if (!currentTripRead(token)) return@loadTrip
                    val rating = repo.rating(id)
                    updateTripRead(token) { it.copy(memories = page.items, memoriesTotal = page.total, journal = journal, rating = rating) }
                }
                loadTrip(id, TripRead.PHOTOS, photo = true) { token ->
                    val photos = repo.photos(id)
                    updateTripRead(token) { it.copy(photos = photos.items, photosTotal = photos.total) }
                }
            }
        }
    }
    fun moreActivities() {
        val s = state.value; val id = s.detailId ?: return
        if (s.loadingMore || s.activities.size >= s.activitiesTotal) return
        val token = tripPageToken(id, TripRead.ACTIVITIES)
        moreTrip(token) { val p = repo.activities(id, s.activities.size); updateTripRead(token) { current ->
            if (current.activities.size == s.activities.size)
                current.copy(activities = current.activities + p.items, activitiesTotal = p.total) else current
        } }
    }
    fun morePhotos() {
        val s = state.value; val id = s.detailId ?: return
        if (s.loadingMore || s.photos.size >= s.photosTotal) return
        val token = tripPageToken(id, TripRead.PHOTOS)
        moreTrip(token, photo = true) { val p = repo.photos(id, s.photos.size); updateTripRead(token) { current ->
            if (current.photos.size == s.photos.size)
                current.copy(photos = current.photos + p.items, photosTotal = p.total) else current
        } }
    }
    fun moreMemories() {
        val s = state.value; val id = s.detailId ?: return
        if (s.loadingMore || s.memories.size >= s.memoriesTotal) return
        val token = tripPageToken(id, TripRead.MEMORIES)
        moreTrip(token) { val p = repo.memories(id, s.memories.size); updateTripRead(token) { current ->
            if (current.memories.size == s.memories.size)
                current.copy(memories = current.memories + p.items, memoriesTotal = p.total) else current
        } }
    }
    fun loadTemplate() {
        val generation = ++templateGeneration
        state.update { it.copy(loadingMore = false) }
        load({ templateGeneration == generation }) { val template = repo.template(); state.update { if (templateGeneration == generation) it.copy(template = template) else it } }
    }
    fun moreTemplateItems() {
        val old = state.value.template ?: return
        if (state.value.loadingMore || old.items.items.size >= old.items.total) return
        val generation = templateGeneration
        moreWhen({ templateGeneration == generation }) {
            val next = repo.template(old.items.items.size)
            state.update { if (templateGeneration == generation && it.template === old)
                it.copy(template = old.copy(items = old.items.copy(items = old.items.items + next.items.items, total = next.items.total))) else it }
        }
    }
    fun moreVisits() {
        val old = state.value.visits ?: return
        val id = state.value.campground?.id ?: return
        if (state.value.loadingMore || old.visits.items.size >= old.visits.total) return
        val generation = campgroundGeneration
        moreWhen({ campgroundGeneration == generation && state.value.campground?.id == id }) {
            val next = repo.stayVisits(id, old.visits.items.size)
            state.update { if (campgroundGeneration == generation) it.appendVisits(id, old, next) else it }
        }
    }
    fun loadCampgroundsForEditor() {
        val generation = ++campgroundsGeneration
        state.update { it.copy(loadingMore = false) }
        load({ campgroundsGeneration == generation }) { val page = repo.campgrounds(); state.update { if (campgroundsGeneration == generation) it.copy(campgrounds = page.items, campgroundsTotal = page.total) else it } }
    }
    fun uploadPhotos(resolver: ContentResolver, uris: List<Uri>, setAsCover: Boolean = false) {
        val id = state.value.detailId ?: return
        if (state.value.busy || uris.isEmpty()) return
        val originGeneration = contextGeneration
        viewModelScope.launch {
            state.update { it.ifTrip(id) { current -> current.copy(busy = true, photoError = null) } }
            try {
                uris.forEachIndexed { index, uri ->
                    state.update { it.ifTrip(id) { current -> current.copy(uploadProgress = "Uploading ${index + 1} of ${uris.size}…") } }
                    val photo = repo.upload(id, resolver, uri)
                    if (setAsCover && index == 0) repo.setCover(id, photo.id)
                }
                state.update { it.ifTrip(id) { current -> current.copy(notice = if (setAsCover) "Cover photo added" else "Photos uploaded") } }
                if (state.value.detailId == id) refreshTrip()
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                if (contextGeneration == originGeneration && state.value.detailId == id) {
                    val token = TripReadToken(id, originGeneration, TripRead.PHOTOS, nextTripRead(TripRead.PHOTOS))
                    try {
                        val page = repo.photos(id)
                        updateTripRead(token) { it.copy(photos = page.items, photosTotal = page.total) }
                    } catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { /* Preserve the upload failure below. */ }
                    updateTripRead(token) { it.copy(photoError = repo.message(error)) }
                }
            }
            finally { state.update { it.copy(busy = false, uploadProgress = null) } }
        }
    }
    fun downloadPhoto(photo: Photo, resolver: ContentResolver, destination: Uri) {
        if (state.value.busy || state.value.detailId != photo.tripId) return
        viewModelScope.launch {
            state.update { it.copy(busy = true, photoError = null) }
            try {
                val bytes = repo.download(photo.tripId, photo.id)
                withContext(Dispatchers.IO) {
                    resolver.openOutputStream(destination)?.use { output -> bytes.use { it.byteStream().copyTo(output) } }
                        ?: throw java.io.IOException("Cannot save the selected photograph")
                }
                state.update { it.ifTrip(photo.tripId) { current -> current.copy(notice = "Photograph saved") } }
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) { state.update { it.ifTrip(photo.tripId) { current -> current.copy(photoError = repo.message(error)) } } }
            finally { state.update { it.copy(busy = false) } }
        }
    }
    fun mutate(message: String = "Saved", photo: Boolean = false, deferToSection: Boolean = false,
        onSuccess: () -> Unit = {}, action: suspend AdventuresRepository.() -> Unit) {
        if (state.value.busy) return
        val origin = contextKey()
        val outcomeKey = if (deferToSection) "section:${state.value.section}" else origin
        val generation = contextGeneration
        viewModelScope.launch {
            state.update { it.copy(busy = true, error = null, photoError = null, notice = null) }
            try {
                repo.action()
                summaryGeneration++
                summaryLoading.clear()
                state.update { it.copy(summaryStays = emptyMap()) }
                if (contextGeneration == generation && contextKey() == origin) {
                    state.update { it.copy(notice = message) }
                    onSuccess()
                    if (contextGeneration == generation) {
                        if (state.value.detailId != null) refreshTrip() else refresh()
                        if (state.value.template != null) loadTemplate()
                    }
                } else deferredOutcomes[outcomeKey] = message to false
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                val problem = repo.message(error)
                if (contextGeneration == generation && contextKey() == origin) {
                    state.update { if (photo) it.copy(photoError = problem) else it.copy(error = problem) }
                } else deferredOutcomes[outcomeKey] = problem to true
            } finally { state.update { it.copy(busy = false) } }
        }
    }
    private fun load(isCurrent: () -> Boolean = { true }, action: suspend () -> Unit) {
        viewModelScope.launch {
            if (!isCurrent()) return@launch
            state.update { it.copy(loading = true, error = null) }
            try { action() }
            catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) { if (isCurrent()) state.update { it.copy(error = repo.message(error)) } }
            finally { if (isCurrent()) state.update { it.copy(loading = false) } }
        }
    }
    private fun loadTrip(id: String, resource: TripRead, photo: Boolean = false,
        action: suspend (TripReadToken) -> Unit) {
        val token = TripReadToken(id, contextGeneration, resource, nextTripRead(resource))
        if (!photo) foregroundTripLoad = token
        viewModelScope.launch {
            if (!currentTripRead(token)) return@launch
            updateTripRead(token) { if (photo) it.copy(photoError = null, loadingMore = false)
                else if (resource == TripRead.STAYS) it.copy(loading = true, loadingMore = false, stayError = null)
                else if (resource == TripRead.STAY_RATINGS) it.copy(loading = true, loadingMore = false, stayRatingError = null)
                else it.copy(loading = true, loadingMore = false, error = null) }
            try { action(token) }
            catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                if (photo || resource == TripRead.STAYS || resource == TripRead.STAY_RATINGS || foregroundTripLoad == token) updateTripRead(token) {
                    when {
                        photo -> it.copy(photoError = repo.message(error))
                        resource == TripRead.STAYS -> it.copy(stayError = repo.message(error))
                        resource == TripRead.STAY_RATINGS -> it.copy(stayRatingError = repo.message(error))
                        else -> it.copy(error = repo.message(error))
                    }
                }
            }
            finally {
                if (!photo && foregroundTripLoad == token) {
                    updateTripRead(token) { it.copy(loading = false) }
                    foregroundTripLoad = null
                }
            }
        }
    }
    private fun moreTrip(token: TripReadToken, photo: Boolean = false, action: suspend () -> Unit) {
        viewModelScope.launch {
            if (!currentTripRead(token)) return@launch
            updateTripRead(token) { it.copy(loadingMore = true) }
            try { action() }
            catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) { updateTripRead(token) { if (photo) it.copy(photoError = repo.message(error)) else it.copy(error = repo.message(error)) } }
            finally { updateTripRead(token) { it.copy(loadingMore = false) } }
        }
    }
    private fun moreWhen(isCurrent: () -> Boolean, action: suspend () -> Unit) {
        viewModelScope.launch {
            if (!isCurrent()) return@launch
            state.update { it.copy(loadingMore = true) }
            try { action() }
            catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) { if (isCurrent()) state.update { it.copy(error = repo.message(error)) } }
            finally { if (isCurrent()) state.update { it.copy(loadingMore = false) } }
        }
    }
}
