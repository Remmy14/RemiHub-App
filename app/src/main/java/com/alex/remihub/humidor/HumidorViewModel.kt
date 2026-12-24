package com.alex.remihub.humidor

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.UUID
import java.util.concurrent.CopyOnWriteArraySet

data class HumidorState(
    val accountId: String? = null,
    val loading: Boolean = false, val busy: Boolean = false, val error: String? = null,
    val dashboard: Dashboard? = null, val locations: List<Location> = emptyList(),
    val catalog: List<Cigar> = emptyList(), val catalogTotal: Int = 0,
    val inventory: List<Placement> = emptyList(), val inventoryTotal: Int = 0,
    val inventoryFilters: InventoryFilters = InventoryFilters(),
    val history: List<StockEvent> = emptyList(), val historyTotal: Int = 0,
    val smokes: List<Smoke> = emptyList(), val smokesTotal: Int = 0,
    val smokeFilterCigarId: String? = null,
    val search: CatalogResult? = null, val searchQuery: String = "", val searchBusy: Boolean = false,
    val savedHits: List<Cigar> = emptyList(), val savedTotal: Int = 0,
    val providerVariants: List<ProviderVariant> = emptyList(),
    val selectedCigar: Cigar? = null, val batches: List<Batch> = emptyList(),
    val notice: String? = null,
    val batchPlacements: Map<String, List<BatchPlacement>> = emptyMap(),
    val selectedSmoke: Smoke? = null, val photos: List<Photo> = emptyList(),
    val photoBytes: Map<String, ByteArray> = emptyMap(), val photoError: String? = null,
    val failedPhotoDownloads: Map<String, FailedPhotoDownload> = emptyMap(),
    val failedPhotoUri: Uri? = null, val failedPhotoOwner: String? = null,
    val failedPhotoGeneration: Int? = null,
    val pendingJson: String? = null, val pendingRestore: Boolean = true,
    val pendingReadFailed: Boolean = false,
    val smokeBusy: Boolean = false, val confirmedSmoke: Smoke? = null,
    val accessRevoked: Boolean = false, val stockSyncing: Boolean = false,
    val stockUnavailable: Boolean = false
)

data class FailedPhotoDownload(val photoId: String, val original: Boolean,
    val owner: String, val generation: Int, val smokeId: String)

internal fun photoRequestKey(photoId: String, original: Boolean): String = "$photoId:$original"

internal fun retryPhotoBytes(failure: FailedPhotoDownload?, owner: String?, generation: Int,
    smokeId: String?, denied: Boolean, load: (String, Boolean) -> Unit): Boolean {
    if (failure == null || !photoScopeMatches(failure.owner, failure.generation,
            failure.smokeId, owner, generation, smokeId, denied)) return false
    load(failure.photoId, failure.original)
    return true
}

internal fun retryAllPhotoBytes(failures: Collection<FailedPhotoDownload>, owner: String?,
    generation: Int, smokeId: String?, denied: Boolean,
    load: (String, Boolean) -> Unit): Int = failures.count { failure ->
    retryPhotoBytes(failure, owner, generation, smokeId, denied, load)
}

internal fun authorizedRefreshClearsDenial(successes: Int): Boolean = successes > 0

internal fun acceptProviderVariants(state: HumidorState, variants: List<ProviderVariant>,
    requestVersion: Int, currentVersion: Int): HumidorState =
    if (requestVersion == currentVersion) state.copy(providerVariants = variants, searchBusy = false)
    else state

internal fun clearedLookupState(current: HumidorState, query: String): HumidorState =
    current.copy(searchQuery = query, search = null, savedHits = emptyList(),
        providerVariants = emptyList(), searchBusy = false)

internal fun providerVariantForReview(observed: List<ProviderVariant>,
    current: List<ProviderVariant>, anotherSelectionOpen: Boolean): ProviderVariant? =
    observed.singleOrNull()?.takeIf { !anotherSelectionOpen && current == observed }

internal fun detailResultIsCurrent(requestVersion: Int, currentVersion: Int): Boolean =
    requestVersion == currentVersion

internal fun postAddState(current: HumidorState, page: HumidorPage<Placement>? = null): HumidorState =
    current.copy(selectedCigar = null, batches = emptyList(), batchPlacements = emptyMap(),
        inventory = page?.items ?: emptyList(),
        inventoryTotal = page?.total ?: 0,
        notice = if (page == null) "Cigars added to inventory." else current.notice)

internal fun applyStockSnapshot(current: HumidorState, inventory: HumidorPage<Placement>,
    catalog: HumidorPage<Cigar>, dashboard: Dashboard, locations: List<Location>,
    saved: HumidorPage<Cigar>?, requestedQuery: String, searchStillCurrent: Boolean,
    selectedId: String?, detail: Cigar?): HumidorState {
    val visibleSaved = if (saved != null && searchStillCurrent && current.searchQuery == requestedQuery)
        saved.items else if (current.searchQuery.isBlank()) {
        val byId = catalog.items.associateBy(Cigar::id)
        val quantityById = inventory.items.associate { it.cigar_id to it.variant_total }
        current.savedHits.mapNotNull { hit -> byId[hit.id] ?: quantityById[hit.id]?.let { hit.copy(total = it) } }
    } else current.savedHits
    return current.copy(
    inventory = inventory.items, inventoryTotal = inventory.total,
    catalog = catalog.items, catalogTotal = catalog.total,
    dashboard = dashboard, locations = locations,
    savedHits = visibleSaved,
    savedTotal = if (saved != null && searchStillCurrent && current.searchQuery == requestedQuery)
        saved.total else if (current.searchQuery.isBlank()) visibleSaved.size else current.savedTotal,
    selectedCigar = if (selectedId != null && current.selectedCigar?.id == selectedId)
        detail else current.selectedCigar,
    stockSyncing = false, stockUnavailable = false, loading = false, error = null)
}

internal fun applyInventoryResponse(current: HumidorState, page: HumidorPage<Placement>,
    requestVersion: Int, latestVersion: Int, requestFilters: InventoryFilters,
    offset: Int = 0): HumidorState {
    if (requestVersion != latestVersion || current.inventoryFilters != requestFilters ||
        (offset > 0 && current.inventory.size != offset)) return current
    return current.copy(inventory = if (offset > 0) current.inventory + page.items else page.items,
        inventoryTotal = page.total, loading = false)
}

internal fun canStartSmoke(state: HumidorState): Boolean =
    !state.accessRevoked && !state.pendingRestore && !state.pendingReadFailed &&
        state.pendingJson == null && !state.smokeBusy

internal fun reserveNewSmoke(state: MutableStateFlow<HumidorState>): Boolean {
    while (true) {
        val current = state.value
        if (!canStartSmoke(current)) return false
        if (state.compareAndSet(current, current.copy(smokeBusy = true, error = null))) return true
    }
}

internal fun reservePendingSmoke(state: MutableStateFlow<HumidorState>): String? {
    while (true) {
        val current = state.value
        val body = current.pendingJson ?: return null
        if (current.accessRevoked || current.pendingRestore || current.pendingReadFailed || current.smokeBusy) return null
        if (state.compareAndSet(current, current.copy(smokeBusy = true, error = null))) return body
    }
}

private class PendingSmokeOwnershipException(message: String) : java.io.IOException(message)

internal fun isHumidorAuthDenial(error: Throwable): Boolean {
    val code = (error as? retrofit2.HttpException)?.code()
    return code == 401 || code == 403
}

internal fun redactedHumidorState(message: String, accountId: String? = null): HumidorState =
    HumidorState(accountId = accountId, error = message, accessRevoked = true)

internal fun canRetryPhoto(state: HumidorState, owner: String?, generation: Int): Boolean =
    !state.accessRevoked && state.selectedSmoke != null && state.failedPhotoUri != null &&
        state.failedPhotoOwner == owner && state.failedPhotoGeneration == generation

internal fun photoScopeMatches(scopeOwner: String, scopeGeneration: Int, scopeSmoke: String,
    currentOwner: String?, currentGeneration: Int, currentSmoke: String?, denied: Boolean): Boolean =
    !denied && scopeOwner == currentOwner && scopeGeneration == currentGeneration &&
        scopeSmoke == currentSmoke

class HumidorViewModel internal constructor(
    application: Application, private val repository: HumidorRepository,
    private val pending: PendingSmokeStore
) : AndroidViewModel(application) {
    constructor(application: Application) : this(application, HumidorRepository(),
        PendingSmokeStore(application.noBackupFilesDir))

    val state = MutableStateFlow(HumidorState())
    private var userId: String? = null
    private val work = CopyOnWriteArraySet<Job>()
    private var generation = 0
    private var queryVersion = 0
    private var searchVersion = 0
    private var providerVersion = 0
    private var detailVersion = 0
    private var stockVersion = 0
    private var smokeQueryVersion = 0
    private var filters = InventoryFilters()
    private var smokeCigarId: String? = null

    private fun isCurrent(owner: String, ticket: Int): Boolean =
        userId == owner && generation == ticket && !state.value.accessRevoked

    private data class PhotoScope(val owner: String, val ticket: Int, val smokeId: String)
    private fun photoScope(): PhotoScope? {
        val owner = userId ?: return null
        val smoke = state.value.selectedSmoke ?: return null
        if (state.value.accessRevoked) return null
        return PhotoScope(owner, generation, smoke.id)
    }
    private fun isCurrent(scope: PhotoScope): Boolean =
        photoScopeMatches(scope.owner, scope.ticket, scope.smokeId, userId, generation,
            state.value.selectedSmoke?.id, state.value.accessRevoked)

    private fun handleFailure(owner: String, ticket: Int, error: Throwable) {
        if (owner != userId || ticket != generation) return
        if (isHumidorAuthDenial(error)) {
            generation++
            queryVersion++
            filters = InventoryFilters()
            searchVersion++
            providerVersion++
            detailVersion++
            state.value = redactedHumidorState(repository.message(error), owner)
            work.forEach { it.cancel() }
            work.clear()
        } else state.update { it.copy(error = repository.message(error), loading = false, busy = false) }
    }

    fun bind(user: String) {
        if (userId == user) return
        work.forEach { it.cancel() }
        work.clear()
        generation++
        queryVersion++
        searchVersion++
        providerVersion++
        detailVersion++
        stockVersion++
        smokeQueryVersion++
        filters = InventoryFilters()
        smokeCigarId = null
        userId = user.takeIf { it.isNotBlank() }
        state.value = HumidorState(accountId = userId)
        if (userId == null) return
        restorePending()
        refresh()
    }

    fun restorePending() {
        val owner = userId ?: return
        if (state.value.smokeBusy) return
        val ticket = generation
        state.update { it.copy(pendingRestore = true, pendingReadFailed = false) }
        track(viewModelScope.launch {
            try {
                val body = withContext(Dispatchers.IO) { pending.read(owner) }
                if (ticket == generation) state.update { it.copy(pendingJson = body, pendingRestore = false) }
            } catch (error: Exception) {
                if (ticket == generation) state.update { it.copy(pendingRestore = false,
                    pendingReadFailed = true, error = "Pending smoke could not be restored: ${repository.message(error)}") }
            }
        })
    }

    fun unbind(user: String) { if (userId == user) bind("") }

    private fun track(job: Job) {
        work += job
        job.invokeOnCompletion { work.remove(job) }
    }

    fun clearError() { state.update { it.copy(error = null, photoError = null) } }
    fun clearNotice() { state.update { it.copy(notice = null) } }

    private fun runLoad(allowDenied: Boolean = false, action: suspend () -> Unit) {
        val owner = userId ?: return
        if (state.value.accessRevoked && !allowDenied) return
        val ticket = generation
        track(viewModelScope.launch {
            if (owner != userId || ticket != generation ||
                (state.value.accessRevoked && !allowDenied)) return@launch
            try {
                action()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                handleFailure(owner, ticket, error)
            }
        })
    }

    fun refresh() {
        val inventoryRequest = ++queryVersion
        val stockTicket = stockVersion
        val inventoryFilter = filters
        val savedQuery = state.value.searchQuery
        val savedTicket = searchVersion
        val smokeFilter = smokeCigarId
        val smokeTicket = smokeQueryVersion
        runLoad(allowDenied = true) {
        val owner = userId ?: return@runLoad
        val ticket = generation
        val recoverPending = state.value.accessRevoked
        state.update { it.copy(loading = true, error = null) }
        // Independent sections keep their prior results if one endpoint fails.
        val loads = listOf<suspend () -> Unit>(
            { val value = repository.dashboard(); if (ticket == generation && owner == userId && stockTicket == stockVersion) state.update { it.copy(dashboard = value) } },
            { val value = repository.locations(); if (ticket == generation && owner == userId && stockTicket == stockVersion) state.update { it.copy(locations = value) } },
            { val value = repository.inventory(inventoryFilter); if (ticket == generation && owner == userId)
                state.update { applyInventoryResponse(it, value, inventoryRequest, queryVersion, inventoryFilter) } },
            { val value = repository.cigars(""); if (ticket == generation && owner == userId && stockTicket == stockVersion) state.update { it.copy(catalog = value.items, catalogTotal = value.total) } },
            { val value = repository.history(); if (ticket == generation && owner == userId &&
                stockTicket == stockVersion) state.update { it.copy(history = value.items,
                    historyTotal = value.total) } },
            { val value = repository.smokes(smokeFilter); if (ticket == generation && owner == userId &&
                smokeTicket == smokeQueryVersion) state.update { it.copy(smokes = value.items,
                    smokesTotal = value.total) } }
        )
        val stockLoads = 4
        val errors = mutableListOf<String>()
        var successes = 0
        var stockSuccesses = 0
        var savedSuccess = savedQuery.length < 2
        for ((index, load) in loads.withIndex()) try {
            load(); successes++; if (index < stockLoads) stockSuccesses++
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            if (isHumidorAuthDenial(error)) throw error
            errors += repository.message(error)
        }
        if (savedQuery.length >= 2) try {
            val saved = repository.cigars(savedQuery)
            savedSuccess = true
            if (ticket == generation && owner == userId && stockTicket == stockVersion &&
                savedTicket == searchVersion &&
                state.value.searchQuery == savedQuery) state.update {
                it.copy(savedHits = saved.items, savedTotal = saved.total)
            }
        } catch (error: Exception) {
            if (error is CancellationException || isHumidorAuthDenial(error)) throw error
            errors += repository.message(error)
        }
        if (ticket == generation && owner == userId && stockTicket == stockVersion) {
            state.update {
                it.copy(loading = false, error = errors.distinct().joinToString(" ").ifBlank { null },
                    stockUnavailable = it.stockUnavailable &&
                        (stockSuccesses < stockLoads || !savedSuccess),
                    accessRevoked = if (authorizedRefreshClearsDenial(successes)) false else it.accessRevoked)
            }
            if (recoverPending && authorizedRefreshClearsDenial(successes)) restorePending()
        }
    }
    }

    fun filterInventory(value: InventoryFilters) {
        val owner = userId ?: return
        if (state.value.accessRevoked) return
        val generationTicket = generation
        filters = value
        val ticket = ++queryVersion
        state.update { it.copy(inventoryFilters = value, inventory = emptyList(),
            inventoryTotal = 0, loading = true) }
        runLoad {
            val page = repository.inventory(value)
            if (isCurrent(owner, generationTicket)) state.update {
                applyInventoryResponse(it, page, ticket, queryVersion, value)
            }
        }
    }

    fun moreInventory() {
        val owner = userId ?: return
        if (state.value.accessRevoked) return
        val generationTicket = generation
        val current = state.value
        if (current.loading || !canLoadMore(current.inventory.size, current.inventoryTotal)) return
        val filter = filters
        val offset = current.inventory.size
        val ticket = ++queryVersion
        runLoad {
            val page = repository.inventory(filter, offset)
            if (isCurrent(owner, generationTicket)) state.update {
                applyInventoryResponse(it, page, ticket, queryVersion, filter, offset)
            }
        }
    }
    fun moreCatalog() = runLoad {
        val current = state.value
        if (canLoadMore(current.catalog.size, current.catalogTotal)) {
            val stockTicket = stockVersion
            val page = repository.cigars("", current.catalog.size)
            if (stockTicket == stockVersion && state.value.catalog.size == current.catalog.size)
                state.update { it.copy(catalog = it.catalog + page.items, catalogTotal = page.total) }
        }
    }
    fun moreHistory() = runLoad {
        val current = state.value
        if (canLoadMore(current.history.size, current.historyTotal)) {
            val stockTicket = stockVersion
            val page = repository.history(current.history.size)
            if (stockTicket == stockVersion && state.value.history.size == current.history.size)
                state.update { it.copy(history = it.history + page.items, historyTotal = page.total) }
        }
    }
    fun moreSmokes() = runLoad {
        val current = state.value
        if (canLoadMore(current.smokes.size, current.smokesTotal)) {
            val filter = smokeCigarId
            val request = smokeQueryVersion
            val page = repository.smokes(filter, current.smokes.size)
            if (request == smokeQueryVersion && state.value.smokeFilterCigarId == filter)
                state.update { it.copy(smokes = it.smokes + page.items, smokesTotal = page.total) }
        }
    }
    fun filterSmokes(cigarId: String?) { smokeCigarId = cigarId
        val request = ++smokeQueryVersion
        state.update { it.copy(smokeFilterCigarId = cigarId, smokes = emptyList(), smokesTotal = 0) }
        runLoad {
        val page = repository.smokes(cigarId)
        if (request == smokeQueryVersion) state.update { it.copy(smokes = page.items, smokesTotal = page.total) }
    } }

    fun search(q: String) {
        if (state.value.accessRevoked) return
        providerVersion++
        val value = q.trim()
        if (value.length !in 2..100) {
            searchVersion++
            state.update { clearedLookupState(it, value) }
            return
        }
        val ticket = ++searchVersion
        state.update { it.copy(searchQuery = value, searchBusy = true, search = null,
            savedHits = emptyList(), providerVariants = emptyList()) }
        runLoad {
            try {
                val result = repository.search(value)
                if (ticket == searchVersion) state.update { it.copy(search = result,
                    savedHits = result.local, savedTotal = if (result.local.size == 20) Int.MAX_VALUE else result.local.size,
                    searchBusy = false) }
            } catch (error: Exception) {
                if (error is CancellationException || isHumidorAuthDenial(error)) throw error
                // Saved variants remain useful when provider search is unavailable.
                val page = try { repository.cigars(value) } catch (fallback: Exception) {
                    if (fallback is CancellationException || isHumidorAuthDenial(fallback)) throw fallback
                    null
                }
                if (ticket == searchVersion) state.update { it.copy(search = CatalogResult(
                    emptyList(), emptyList(), listOf(repository.message(error)), emptyMap()),
                    savedHits = page?.items.orEmpty(), savedTotal = page?.total ?: 0, searchBusy = false) }
            }
        }
    }
    fun moreSavedHits() = runLoad {
        val current = state.value
        val offset = current.savedHits.size
        if (offset >= current.savedTotal) return@runLoad
        val ticket = searchVersion
        val stockTicket = stockVersion
        val page = repository.cigars(current.searchQuery, offset)
        if (ticket == searchVersion && stockTicket == stockVersion &&
            state.value.savedHits.size == offset) state.update {
            it.copy(savedHits = (it.savedHits + page.items).distinctBy(Cigar::id), savedTotal = page.total)
        }
    }
    fun provider(match: CatalogMatch) {
        if (match.provider == "elite" && !match.simulated) return
        val ticket = ++providerVersion
        state.update { it.copy(searchBusy = true, providerVariants = emptyList()) }
        runLoad {
            if (ticket != providerVersion) return@runLoad
            try {
                val variants = repository.providerVariants(match)
                state.update { acceptProviderVariants(it, variants, ticket, providerVersion) }
            } catch (error: Exception) {
                if (error is CancellationException || isHumidorAuthDenial(error)) throw error
                if (ticket == providerVersion) state.update { it.copy(error =
                    "This catalog source could not load details. Try another match or enter the cigar manually.") }
            } finally { if (ticket == providerVersion) state.update { it.copy(searchBusy = false) } }
        }
    }
    fun clearProvider() { providerVersion++; state.update { it.copy(providerVariants = emptyList(), searchBusy = false) } }

    private fun invalidateLookupRequests() {
        searchVersion++
        providerVersion++
        state.update { it.copy(searchBusy = false, providerVariants = emptyList()) }
    }

    /** Publish related stock views together, so returning to Lookup cannot show an old count. */
    private suspend fun reconcileStock(owner: String, ticket: Int, resetFilters: Boolean = false): Boolean {
        if (!isCurrent(owner, ticket)) return false
        val stockTicket = stockVersion
        val requestedFilter = if (resetFilters) InventoryFilters() else filters
        val requestedQuery = state.value.searchQuery
        val requestedSearchVersion = searchVersion
        val inventoryTicket = ++queryVersion
        if (resetFilters) filters = requestedFilter
        state.update { it.copy(stockSyncing = true, stockUnavailable = false,
            inventoryFilters = requestedFilter) }
        return try {
            val inventory = repository.inventory(requestedFilter)
            val catalog = repository.cigars("")
            val dashboard = repository.dashboard()
            val locations = repository.locations()
            val saved = if (requestedQuery.length >= 2) repository.cigars(requestedQuery) else null
            val selectedId = state.value.selectedCigar?.id
            val detail = selectedId?.let { repository.cigar(it) }
            if (!isCurrent(owner, ticket) || stockTicket != stockVersion) return false
            state.update { current ->
                if (inventoryTicket != queryVersion) current.copy(stockSyncing = false, loading = false)
                else applyStockSnapshot(current, inventory, catalog, dashboard, locations, saved,
                    requestedQuery, requestedSearchVersion == searchVersion, selectedId, detail)
            }
            true
        } catch (error: Exception) {
            if (error is CancellationException || isHumidorAuthDenial(error)) throw error
            if (isCurrent(owner, ticket) && stockTicket == stockVersion) state.update { it.copy(stockSyncing = false,
                stockUnavailable = true, loading = false,
                error = "Stock changed, but current totals could not be loaded. Refresh to see them.") }
            false
        }
    }

    fun saveCigar(input: CigarInput, id: String? = null, onSaved: (Cigar) -> Unit) = mutate {
        val owner = userId ?: return@mutate
        val ticket = generation
        try {
            val saved = repository.saveCigar(input, id)
            if (!isCurrent(owner, ticket)) return@mutate
            stockVersion++
            invalidateLookupRequests()
            state.update { it.copy(savedHits = (listOf(saved) + it.savedHits).distinctBy(Cigar::id),
                catalog = (listOf(saved) + it.catalog).distinctBy(Cigar::id),
                selectedCigar = saved, loading = false) }
            onSaved(saved)
            refresh()
        } catch (error: retrofit2.HttpException) {
            if (error.code() != 409 || id != null) throw error
            var offset = 0
            var existing: Cigar? = null
            var total: Int
            var count: Int
            do {
                val page = repository.cigars(input.brand, offset)
                existing = page.items.firstOrNull { sameVariant(it.input(), input) }
                offset += page.items.size
                total = page.total
                count = page.items.size
            } while (existing == null && offset < total && count > 0)
            if (existing == null) throw error
            if (!isCurrent(owner, ticket)) return@mutate
            state.update { it.copy(savedHits = (listOf(existing) + it.savedHits).distinctBy(Cigar::id), selectedCigar = existing) }
            onSaved(existing)
        }
    }

    private fun sameVariant(a: CigarInput, b: CigarInput): Boolean {
        fun fold(value: Any?) = Normalizer.normalize(value?.toString().orEmpty(), Normalizer.Form.NFKD)
            .replace(Regex("\\p{M}+"), "").trim().lowercase()
        return listOf(a.brand, a.line, a.name, a.vitola, a.length, a.ring, a.wrapper,
            a.binder, a.filler, a.origin, a.strength).map(::fold) ==
            listOf(b.brand, b.line, b.name, b.vitola, b.length, b.ring, b.wrapper,
                b.binder, b.filler, b.origin, b.strength).map(::fold)
    }
    fun saveLocation(input: LocationInput, id: String? = null, onSaved: (Location) -> Unit = {}) = mutate {
        val saved = repository.saveLocation(input, id)
        state.update { it.copy(locations = (it.locations.filterNot { place -> place.id == saved.id } + saved).sortedBy(Location::name)) }
        onSaved(saved)
        refresh()
    }
    fun archiveLocation(id: String) = mutate { repository.archiveLocation(id); refresh() }
    fun add(input: AddInput, onSaved: () -> Unit = {}) = mutate {
        val owner = userId ?: return@mutate
        val generationTicket = generation
        repository.add(input)
        if (!isCurrent(owner, generationTicket)) return@mutate
        stockVersion++
        invalidateLookupRequests()
        detailVersion++
        state.update { postAddState(it) }
        reconcileStock(owner, generationTicket, resetFilters = true)
        refreshActivity()
        onSaved()
    }
    fun remove(input: MovementInput, onSaved: () -> Unit = {}) = mutate {
        val owner = userId ?: return@mutate; val ticket = generation
        repository.remove(input); if (!isCurrent(owner, ticket)) return@mutate
        stockVersion++; invalidateLookupRequests()
        reconcileStock(owner, ticket); refreshActivity(); onSaved()
    }
    fun transfer(input: TransferInput, onSaved: () -> Unit = {}) = mutate {
        val owner = userId ?: return@mutate; val ticket = generation
        repository.transfer(input); if (!isCurrent(owner, ticket)) return@mutate
        stockVersion++; invalidateLookupRequests()
        reconcileStock(owner, ticket); refreshActivity(); onSaved()
    }
    fun adjust(input: AdjustInput, onSaved: () -> Unit = {}) = mutate {
        val owner = userId ?: return@mutate; val ticket = generation
        repository.adjust(input); if (!isCurrent(owner, ticket)) return@mutate
        stockVersion++; invalidateLookupRequests()
        reconcileStock(owner, ticket); refreshActivity(); onSaved()
    }

    private suspend fun refreshActivity() {
        val owner = userId ?: return
        val ticket = generation
        val stockTicket = stockVersion
        try {
            val history = repository.history()
            if (isCurrent(owner, ticket) && stockTicket == stockVersion) state.update {
                it.copy(history = history.items, historyTotal = history.total)
            }
        } catch (error: Exception) {
            if (error is CancellationException || isHumidorAuthDenial(error)) throw error
            if (isCurrent(owner, ticket) && stockTicket == stockVersion) state.update { it.copy(
                error = "Stock was updated, but history could not be refreshed. Retry to see the latest event.") }
        }
    }
    fun inspectCigar(id: String) {
        val detailTicket = ++detailVersion
        state.update { it.copy(selectedCigar = null, batches = emptyList(), batchPlacements = emptyMap()) }
        runLoad {
        val cigar = repository.cigar(id)
        val batches = repository.batches(id)
        if (detailResultIsCurrent(detailTicket, detailVersion)) state.update { it.copy(selectedCigar = cigar,
            batches = batches, batchPlacements = emptyMap()) }
        }
    }
    fun inspectBatch(id: String) {
        val detailTicket = detailVersion
        runLoad {
            val placements = repository.placements(id)
            if (detailResultIsCurrent(detailTicket, detailVersion) && state.value.selectedCigar != null)
                state.update { it.copy(batchPlacements = it.batchPlacements + (id to placements)) }
        }
    }
    fun closeCigar() { detailVersion++; state.update { it.copy(selectedCigar = null, batches = emptyList(), batchPlacements = emptyMap()) } }

    private fun mutate(action: suspend () -> Unit) = runLoad {
        if (state.value.busy) return@runLoad
        state.update { it.copy(busy = true, error = null) }
        try { action() } finally { state.update { it.copy(busy = false) } }
    }

    fun submitSmoke(placementId: String, smokedAt: String, ratings: List<Int>, tasting: String?,
        flavors: List<String>, other: String?) {
        val owner = userId ?: return
        val ticket = generation
        if (!validRatings(ratings)) {
            state.update { it.copy(error = "Rate all six categories from 0 to 10 in half steps.") }; return
        }
        val json = repository.smokeJson(SmokeInput(UUID.randomUUID().toString(), placementId,
            smokedAt, ratings[0] / 2.0, ratings[1] / 2.0, ratings[2] / 2.0,
            ratings[3] / 2.0, ratings[4] / 2.0, ratings[5] / 2.0,
            tasting, flavors, other))
        if (!reserveNewSmoke(state)) return
        track(viewModelScope.launch {
            if (owner != userId || ticket != generation) return@launch
            try {
                val saved = withContext(Dispatchers.IO) { pending.saveIfAbsent(owner, json) }
                if (!saved) {
                    if (owner == userId && ticket == generation) state.update { it.copy(smokeBusy = false,
                        pendingReadFailed = true, error = "Another smoke is already pending. Restore it before submitting another.") }
                    return@launch
                }
                if (owner != userId || ticket != generation) return@launch
                state.update { it.copy(pendingJson = json) }
                sendPending(owner, json)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (isHumidorAuthDenial(error)) { handleFailure(owner, ticket, error); return@launch }
                if (owner == userId && ticket == generation) state.update { it.copy(error = repository.message(error),
                    pendingReadFailed = it.pendingReadFailed || error is PendingSmokeOwnershipException,
                    smokeBusy = false) }
            }
        })
    }
    fun retrySmoke() {
        val owner = userId ?: return
        val ticket = generation
        val json = reservePendingSmoke(state) ?: return
        track(viewModelScope.launch {
            if (owner != userId || ticket != generation) return@launch
            try { sendPending(owner, json) } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (isHumidorAuthDenial(error)) { handleFailure(owner, ticket, error); return@launch }
                if (owner == userId && ticket == generation) state.update { it.copy(error = repository.message(error),
                    pendingReadFailed = it.pendingReadFailed || error is PendingSmokeOwnershipException,
                    smokeBusy = false) }
            }
        })
    }
    private suspend fun sendPending(owner: String, json: String) {
        val owns = withContext(Dispatchers.IO) { pending.owns(owner, json) }
        if (!owns) throw PendingSmokeOwnershipException("Pending smoke changed. Restore it before retrying.")
        val smoke = repository.smoke(json)
        val cleared = withContext(Dispatchers.IO) { pending.clearIfMatches(owner, json) }
        if (!cleared) throw PendingSmokeOwnershipException("Pending smoke changed after submission. Restore it before retrying.")
        if (owner == userId && !state.value.accessRevoked) {
            stockVersion++
            invalidateLookupRequests()
            state.update { it.copy(pendingJson = null, smokeBusy = false, confirmedSmoke = smoke) }
            reconcileStock(owner, generation)
            refreshActivity()
            val smokeFilter = smokeCigarId
            val smokeRequest = smokeQueryVersion
            val smokes = repository.smokes(smokeFilter)
            if (owner == userId && !state.value.accessRevoked && smokeRequest == smokeQueryVersion) state.update {
                it.copy(smokes = smokes.items, smokesTotal = smokes.total)
            }
        }
    }
    fun abandonSmoke() {
        val owner = userId ?: return
        val ticket = generation
        val current = state.value
        if (current.accessRevoked || current.smokeBusy || current.pendingRestore ||
            (current.pendingJson == null && !current.pendingReadFailed)) return
        if (!state.compareAndSet(current, current.copy(smokeBusy = true, error = null))) return
        val body = current.pendingJson
        track(viewModelScope.launch {
            if (owner != userId || ticket != generation) return@launch
            try {
                val cleared = withContext(Dispatchers.IO) {
                    if (body == null || current.pendingReadFailed) { pending.abandon(owner); true }
                    else pending.clearIfMatches(owner, body)
                }
                if (owner == userId && ticket == generation) state.update { it.copy(pendingJson = if (cleared) null else it.pendingJson,
                    pendingReadFailed = !cleared, smokeBusy = false,
                    error = if (cleared) null else "Pending smoke changed. Restore it before abandoning.") }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (owner == userId && ticket == generation) state.update { it.copy(error = repository.message(error), smokeBusy = false) }
            }
        })
    }
    fun clearConfirmedSmoke() { state.update { it.copy(confirmedSmoke = null) } }

    fun inspectSmoke(smoke: Smoke) {
        val owner = userId ?: return
        val ticket = generation
        runLoad {
        if (!isCurrent(owner, ticket)) return@runLoad
        state.update { it.copy(selectedSmoke = smoke, photos = emptyList(), photoBytes = emptyMap(),
            photoError = null, failedPhotoUri = null, failedPhotoOwner = null,
            failedPhotoGeneration = null, failedPhotoDownloads = emptyMap()) }
        val photos = repository.photos(smoke.id)
        if (isCurrent(owner, ticket) && state.value.selectedSmoke?.id == smoke.id)
            state.update { it.copy(photos = photos) }
        }
    }
    fun closeSmoke() { state.update { it.copy(selectedSmoke = null, photos = emptyList(), photoBytes = emptyMap(),
        failedPhotoUri = null, failedPhotoOwner = null, failedPhotoGeneration = null,
        failedPhotoDownloads = emptyMap()) } }
    fun refreshPhotos() {
        val scope = photoScope() ?: return
        runLoad {
        if (!isCurrent(scope)) return@runLoad
        val photos = repository.photos(scope.smokeId)
        if (isCurrent(scope)) state.update { it.copy(photos = photos,
            photoError = if (it.failedPhotoDownloads.isEmpty()) null else it.photoError) }
        }
    }
    fun loadPhoto(photoId: String, original: Boolean = false) {
        val scope = photoScope() ?: return
        runLoad {
        if (!isCurrent(scope)) return@runLoad
        val key = photoRequestKey(photoId, original)
        try {
            val bytes = repository.photoBytes(scope.smokeId, photoId, original)
            if (isCurrent(scope)) state.update {
                val remaining = it.failedPhotoDownloads - key
                it.copy(photoBytes = it.photoBytes + (key to bytes),
                    photoError = if (remaining.isEmpty()) null else it.photoError,
                    failedPhotoDownloads = remaining)
            }
        } catch (error: Exception) {
            if (error is CancellationException || isHumidorAuthDenial(error)) throw error
            if (isCurrent(scope)) state.update { it.copy(photoError = repository.message(error),
                failedPhotoDownloads = it.failedPhotoDownloads + (key to FailedPhotoDownload(
                    photoId, original, scope.owner, scope.ticket, scope.smokeId))) }
        }
        }
    }
    fun uploadPhoto(resolver: ContentResolver, uri: Uri) {
        val scope = photoScope() ?: return
        runLoad {
        if (!isCurrent(scope)) return@runLoad
        if (state.value.photos.size >= 5) { state.update { it.copy(photoError = "Five photos maximum.") }; return@runLoad }
        try {
            repository.upload(scope.smokeId, resolver, uri)
            if (isCurrent(scope)) {
                state.update { it.copy(failedPhotoUri = null, failedPhotoOwner = null,
                    failedPhotoGeneration = null,
                    photoError = if (it.failedPhotoDownloads.isEmpty()) null else it.photoError) }
                refreshPhotos()
            }
        } catch (error: Exception) {
            if (error is CancellationException || isHumidorAuthDenial(error)) throw error
            if (isCurrent(scope)) state.update { it.copy(photoError = repository.message(error),
                failedPhotoUri = uri, failedPhotoOwner = scope.owner,
                failedPhotoGeneration = scope.ticket) }
        }
        }
    }
    fun retryUploadPhoto() {
        val current = state.value
        if (!canRetryPhoto(current, userId, generation)) return
        val uri = current.failedPhotoUri ?: return
        uploadPhoto(getApplication<Application>().contentResolver, uri)
    }
    fun retryPhotoDownload() {
        val current = state.value
        retryAllPhotoBytes(current.failedPhotoDownloads.values, userId, generation,
            current.selectedSmoke?.id, current.accessRevoked, ::loadPhoto)
    }
    fun deletePhoto(id: String) {
        val scope = photoScope() ?: return
        runLoad {
        if (!isCurrent(scope)) return@runLoad
        repository.deletePhoto(scope.smokeId, id)
        if (isCurrent(scope)) state.update { it.copy(photos = it.photos.filterNot { photo -> photo.id == id },
            photoBytes = it.photoBytes.filterKeys { key -> !key.startsWith("$id:") },
            failedPhotoDownloads = it.failedPhotoDownloads.filterKeys { key -> !key.startsWith("$id:") }) }
        }
    }
}
