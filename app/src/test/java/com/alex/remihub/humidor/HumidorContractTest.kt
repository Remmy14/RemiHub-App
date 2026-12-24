package com.alex.remihub.humidor

import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import org.junit.Assert.*
import org.junit.Test
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.HttpException
import retrofit2.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow

class HumidorContractTest {
    private val gson = GsonBuilder().serializeNulls().create()

    @Test fun sixHalfStepRatingsProduceExactContributionsAndRequireExplicitZero() {
        assertFalse(validRatings(listOf(null, 0, 0, 0, 0, 0)))
        assertTrue(validRatings(listOf(0, 0, 0, 0, 0, 0)))
        assertEquals(0, scoreCents(listOf(0, 0, 0, 0, 0, 0)))
        assertEquals(750, contributionCents(10, 15))
        assertEquals(8525, scoreCents(listOf(17, 16, 18, 15, 18, 17)))
        assertEquals("85.25", centsText(8525))
        assertEquals("0.75", centsText(contributionCents(1, 15)))
        assertFalse(validRatings(listOf(0, 0, 0, 0, 0, 21)))
        assertFalse(validRatings(listOf(0, 0, 0)))
    }

    @Test fun smokeWireUsesSixFieldsAndServerScoresAcrossMixedHistory() {
        val body = gson.toJsonTree(SmokeInput("key", "placement", "2026-12-20T19:00:00Z",
            0.0, 8.0, 9.0, 7.5, 9.0, 8.5, null, emptyList(), null)).asJsonObject
        assertEquals(0.0, body.get("appearance").asDouble, 0.0)
        assertEquals(7.5, body.get("burn").asDouble, 0.0)
        assertFalse(body.has("rating"))
        assertFalse(body.has("score"))
        assertFalse(body.has("total"))

        val type = object : TypeToken<HumidorEnvelope<HumidorPage<Smoke>>>() {}.type
        val page: HumidorEnvelope<HumidorPage<Smoke>> = gson.fromJson("""{
          "success":true,"data":{"total":2,"limit":200,"offset":0,"items":[
          {"id":"new","cigar_id":"c","batch_id":"b","placement_id":"p",
           "display_label":"Blend","smoked_at":"2026-12-20T19:00:00Z","age_days_at_smoking":10,
           "score":85.25,"appearance":8.5,"construction":8,"draw":9,"burn":7.5,
           "flavor":9,"overall_experience":8.5,"flavors":[]},
          {"id":"old","cigar_id":"c","batch_id":"b","placement_id":"p",
           "display_label":"Blend","smoked_at":"2025-12-20T19:00:00Z","age_days_at_smoking":5,
           "score":84,"appearance":null,"construction":null,"draw":null,"burn":null,
           "flavor":null,"overall_experience":null,"flavors":[]}]}}""", type)
        assertEquals("85.25", scoreText(page.data.items[0].score))
        assertTrue(hasBreakdown(page.data.items[0]))
        assertEquals("84", scoreText(page.data.items[1].score))
        assertFalse(hasBreakdown(page.data.items[1]))

        val dashboard: Dashboard = gson.fromJson("""{"total":3,"locations":[],
          "resting_180_days":0,"recent":[],"personal_rating":84.63,"smoke_count":2,
          "highest_rated":[{"id":"c","display_label":"Blend","score":85.25}]}""",
            Dashboard::class.java)
        assertEquals("84.63", scoreText(dashboard.personal_rating!!))
        assertEquals("85.25", scoreText(dashboard.highest_rated.single().score))
    }

    @Test fun adaptiveCardsUsePhoneAndTabletWidthsWithoutNewDeviceRequirements() {
        assertEquals(1, humidorCardColumns(412.dp))
        assertEquals(2, humidorCardColumns(800.dp))
        assertEquals(1, humidorCardColumns(599.dp))
        assertEquals(2, humidorCardColumns(600.dp))
    }

    @Test fun firstUseCollectionSelectsLookupOnlyAfterLoadingAndErrorsResolve() {
        val firstUse = HumidorState()
        assertEquals(HumidorEmptyPrompt("No saved blends yet.", "Find a cigar",
            HumidorEmptyAction.FindCigar), collectionEmptyPrompt(firstUse))
        assertNull(collectionEmptyPrompt(firstUse.copy(loading = true)))
        assertNull(collectionEmptyPrompt(firstUse.copy(error = "Unable to load blends")))
        val saved = Cigar("variant-a", "Brand", "Robusto", null, "Robusto", "5 in", 50,
            null, null, null, null, null, emptyList(), null, null, null, false,
            "Brand Robusto", 12)
        assertNull(collectionEmptyPrompt(firstUse.copy(catalog = listOf(saved))))
    }

    @Test fun firstUseInventoryAndFilteredNoMatchSelectDifferentActions() {
        val firstUse = HumidorState()
        assertEquals(HumidorEmptyPrompt("No stock yet. Find a blend to add.", "Find a cigar",
            HumidorEmptyAction.FindCigar), inventoryEmptyPrompt(firstUse))

        val noMatch = firstUse.copy(inventoryFilters = InventoryFilters(q = "No match"))
        assertEquals(HumidorEmptyPrompt("No stock matches these filters.", "Clear filters",
            HumidorEmptyAction.ClearFilters), inventoryEmptyPrompt(noMatch))
        assertNull(inventoryEmptyPrompt(noMatch.copy(loading = true)))
        assertNull(inventoryEmptyPrompt(noMatch.copy(stockSyncing = true)))
        assertNull(inventoryEmptyPrompt(noMatch.copy(error = "Unable to load stock")))

        val place = Placement("source-one", "batch-one", "variant-a", "home", "Home", 7,
            "2026-12-20", "2026-12-20T12:00:00Z", 3, 3, 12, 12,
            "Brand Robusto", null, null)
        val cleared = noMatch.copy(inventoryFilters = InventoryFilters(), loading = true)
        val restored = applyInventoryResponse(cleared,
            HumidorPage(listOf(place), 1, 200, 0), 2, 2, InventoryFilters())
        assertNull(inventoryEmptyPrompt(restored))
        assertEquals(7, restored.inventory.single().quantity)
        assertEquals("Home", restored.inventory.single().location_name)
    }

    @Test fun lookupByBlendNameKeepsBothMonteClaroSizesAndCountsVisible() {
        fun variant(id: String, vitola: String, length: String, ring: Int, total: Int) =
            Cigar(id, "Monte Claro", "Maduro", "Reserva", vitola, length, ring,
                null, null, null, null, null, emptyList(), null, null, null, false,
                "Monte Claro Reserva Maduro · $vitola · $length · $ring ring", total)
        val robusto = variant("robusto", "Robusto", "5 in", 50, 12)
        val torpedo = variant("torpedo", "Torpedo", "6 in", 52, 4)
        val searched = HumidorState(searchQuery = "Monte Claro",
            search = CatalogResult(listOf(robusto, torpedo), emptyList(), emptyList(), emptyMap()),
            savedHits = listOf(robusto, torpedo), savedTotal = 2)
        assertEquals(listOf("robusto", "torpedo"), searched.savedHits.map(Cigar::id))
        assertEquals(listOf(12, 4), searched.savedHits.map(Cigar::total))
        assertEquals("Robusto · 5 in · 50 ring", cigarShape(robusto))
        assertEquals("Torpedo · 6 in · 52 ring", cigarShape(torpedo))
        assertFalse(lookupHasNoMatches(searched))

        val noMatch = searched.copy(searchQuery = "No match", savedHits = emptyList(),
            search = CatalogResult(emptyList(), emptyList(), emptyList(), emptyMap()))
        assertTrue(lookupHasNoMatches(noMatch))
        val cleared = clearedLookupState(noMatch, "")
        assertEquals("", cleared.searchQuery)
        assertNull(cleared.search)
        assertTrue(cleared.savedHits.isEmpty())
        assertFalse(lookupHasNoMatches(cleared))
    }

    @Test fun inventoryFallbackShowsFullSimilarLabelsUntilCatalogVariantArrives() {
        fun cigar(id: String, vitola: String, length: String, ring: Int) = Cigar(id,
            "Monte Claro", "Maduro", "Reserva de la Casa Edición Especial", vitola,
            length, ring, null, null, null, null, null, emptyList(), null, null,
            null, false, "Monte Claro Reserva de la Casa Edición Especial Maduro · $vitola · $length · $ring ring", 12)
        fun place(id: String, cigar: Cigar, location: String) = Placement(id, "batch-$id",
            cigar.id, location, location, 6, "2026-09-14", "2026-09-14T12:00:00Z",
            100, 100, 6, 12, cigar.display_label, null, null)
        val robusto = cigar("robusto", "Robusto", "5 in", 50)
        val torpedo = cigar("torpedo", "Torpedo", "6 in", 52)
        val split = listOf(place("one", robusto, "Main humidor"),
            place("two", robusto, "Travel case"))
        val fallbackRobusto = inventoryIdentity(split, null)
        val fallbackTorpedo = inventoryIdentity(listOf(place("three", torpedo, "Main humidor")), null)
        assertEquals(robusto.display_label, fallbackRobusto.title)
        assertEquals(torpedo.display_label, fallbackTorpedo.title)
        assertNotEquals(fallbackRobusto.title, fallbackTorpedo.title)
        assertEquals(Int.MAX_VALUE, fallbackRobusto.titleMaxLines)
        assertEquals("Main humidor · Travel case", fallbackRobusto.secondary)
        val loaded = inventoryIdentity(split, robusto)
        assertEquals(2, loaded.titleMaxLines)
        assertEquals("Robusto · 5 in · 50 ring · Main humidor · Travel case", loaded.secondary)
    }

    @Test fun inventoryPreviewsHaveReadySplitStockAndMatchingLocations() {
        val ready = previewInventory()
        assertFalse(ready.pendingRestore)
        assertEquals(2, ready.catalog.size)
        assertEquals(3, ready.inventory.size)
        assertEquals(12, groupedInventory(ready.inventory)["variant-a"]?.sumOf(Placement::quantity))
        assertEquals(4, groupedInventory(ready.inventory)["variant-b"]?.sumOf(Placement::quantity))
        assertEquals(setOf("home", "travel"), ready.inventory.map(Placement::location_id).toSet())
        assertEquals(ready.locations.map(Location::id).toSet(),
            ready.inventory.map(Placement::location_id).toSet())
        val fallback = previewFallbackInventory()
        assertFalse(fallback.pendingRestore)
        assertTrue(fallback.catalog.isEmpty())
        assertEquals(ready.inventory, fallback.inventory)
    }

    @Test fun correctingSavedDetailsNeverPromptsStockCreation() {
        assertTrue(shouldPromptStockAfterSave(null))
        assertFalse(shouldPromptStockAfterSave("saved-variant-id"))
    }

    @Test fun liveEliteMatchesRemainHiddenWhileQaSimulationIsAvailable() {
        val matches = listOf(
            CatalogMatch("cigar_shelf", "shelf", "Shelf blend", null),
            CatalogMatch("elite", "live", "Live Elite", null, simulated = false),
            CatalogMatch("elite", "qa", "QA Elite", null, simulated = true))
        val result = CatalogResult(emptyList(), matches, emptyList(), emptyMap())
        assertEquals(listOf("shelf", "qa"), visibleCatalogMatches(result).map { it.source_id })
    }

    @Test fun stockSnapshotUpdatesLookupCollectionInventoryAndDashboardById() {
        fun cigar(id: String, total: Int) = Cigar(id, "Same Brand", "Robusto", null,
            "Robusto", "5 in", 50, null, null, null, null, null, emptyList(),
            null, null, null, false, "Same Brand Robusto 5 × 50", total)
        fun placement(id: String, cigarId: String, quantity: Int, total: Int) = Placement(
            id, "batch-$id", cigarId, "home", "Home", quantity, "2026-12-20",
            "2026-12-20T12:00:00Z", 3, 3, quantity, total,
            "Same Brand Robusto 5 × 50", null, null)
        val old = cigar("variant-a", 0)
        val other = cigar("variant-b", 4)
        val updated = cigar("variant-a", 12)
        val initial = HumidorState(searchQuery = "Robusto", savedHits = listOf(old, other),
            catalog = listOf(old, other), selectedCigar = old, stockSyncing = true)
        val newInventory = HumidorPage(listOf(placement("one", "variant-a", 7, 12),
            placement("two", "variant-a", 5, 12), placement("three", "variant-b", 4, 4)), 3, 200, 0)
        val newCatalog = HumidorPage(listOf(updated, other), 2, 200, 0)
        val dashboard = Dashboard(16, listOf(Location("home", "Home", false, null, 16)),
            0, emptyList(), null, 0, emptyList())
        val result = applyStockSnapshot(initial, newInventory, newCatalog, dashboard,
            dashboard.locations, newCatalog, "Robusto", true, old.id, updated)
        assertEquals(12, result.savedHits.first { it.id == old.id }.total)
        assertEquals(4, result.savedHits.first { it.id == other.id }.total)
        assertEquals(12, result.catalog.first { it.id == old.id }.total)
        assertEquals(12, result.selectedCigar?.total)
        assertEquals(12, groupedInventory(result.inventory)[old.id]?.sumOf { it.quantity })
        assertEquals(16, result.dashboard?.total)
        assertFalse(result.stockSyncing)
    }

    @Test fun staleLookupQueryCannotBeReplacedByStockReconciliation() {
        val preserved = HumidorState(searchQuery = "Torpedo", savedTotal = 1, stockSyncing = true)
        val emptyPlacements = HumidorPage<Placement>(emptyList(), 0, 200, 0)
        val emptyCatalog = HumidorPage<Cigar>(emptyList(), 0, 200, 0)
        val dashboard = Dashboard(0, emptyList(), 0, emptyList(), null, 0, emptyList())
        val result = applyStockSnapshot(preserved, emptyPlacements, emptyCatalog, dashboard,
            emptyList(), emptyCatalog, "Robusto", false, null, null)
        assertEquals("Torpedo", result.searchQuery)
        assertEquals(1, result.savedTotal)
    }

    @Test fun manualEntryWithNoSearchQueryCannotKeepZeroLookupCount() {
        val old = Cigar("robusto", "Brand", "Robusto", null, "Robusto", "5 in", 50,
            null, null, null, null, null, emptyList(), null, null, null, false,
            "Brand Robusto", 0)
        val updated = old.copy(total = 12)
        val dashboard = Dashboard(12, emptyList(), 0, emptyList(), null, 0, emptyList())
        val result = applyStockSnapshot(HumidorState(savedHits = listOf(old)),
            HumidorPage(emptyList(), 0, 200, 0), HumidorPage(listOf(updated), 1, 200, 0),
            dashboard, emptyList(), null, "", true, null, null)
        assertEquals(12, result.savedHits.single().total)
    }

    @Test fun fullCigarWriteOmitsResponseFieldsAndKeepsNulls() {
        val input = CigarInput("Padrón", "Torpedo", length = "6 in", ring = 52,
            flavors = listOf("cocoa"), provider = "cigar_shelf", source_id = "padron-1964",
            source_url = "https://www.thecigarshelf.com/api/v1/cigars/padron-1964")
        val json = gson.toJsonTree(input).asJsonObject
        assertEquals("6 in", json.get("length").asString)
        assertEquals(52, json.get("ring").asInt)
        assertTrue(json.has("line"))
        assertTrue(json.has("source_edited"))
        assertFalse(json.has("display_label"))
        assertFalse(json.has("total"))
        assertFalse(json.has("id"))
    }

    @Test fun pagedAndArrayWireShapesRemainDistinct() {
        val type = object : TypeToken<HumidorEnvelope<HumidorPage<Smoke>>>() {}.type
        val page: HumidorEnvelope<HumidorPage<Smoke>> = gson.fromJson(
            """{"success":true,"data":{"items":[],"total":201,"limit":200,"offset":0}}""", type)
        assertTrue(page.success)
        assertEquals(201, page.data.total)
        assertTrue(canLoadMore(page.data.items.size, page.data.total))
        val locationsType = object : TypeToken<HumidorEnvelope<List<Location>>>() {}.type
        val locations: HumidorEnvelope<List<Location>> = gson.fromJson(
            """{"success":true,"data":[{"id":"a","name":"Travel","travel":true,"notes":null,"total":0}]}""",
            locationsType)
        assertTrue(locations.data.single().travel)
    }

    @Test fun inventoryGroupsPlacementsByVariantWithServerTotal() {
        fun placement(id: String, cigar: String, total: Int) = Placement(id, "batch", cigar, "loc",
            "Home", 1, "2025-10-01", "2025-10-01T12:00:00Z", 100, 100, 5, total,
            "$cigar Torpedo 6 × 52", "Maduro", "Full")
        val grouped = groupedInventory(listOf(placement("one", "c1", 3),
            placement("two", "c2", 1), placement("three", "c1", 3)))
        assertEquals(2, grouped.size)
        assertEquals(2, grouped["c1"]?.size)
        assertEquals(3, grouped["c1"]?.first()?.variant_total)
    }

    @Test fun smokeBodyAndAccountScopedPersistenceSurviveRestartAndRetry() {
        val directory = Files.createTempDirectory("humidor-smoke-test").toFile()
        try {
            val store = PendingSmokeStore(directory)
            val json = gson.toJson(SmokeInput("55555555-5555-4555-8555-555555555555", "placement",
                "2026-12-20T19:00:00Z", 8.5, 8.0, 9.0, 7.5, 9.0, 8.5,
                "Cocoa", listOf("cedar"), null))
            assertTrue(store.saveIfAbsent("account-a", json))
            assertEquals(json, PendingSmokeStore(directory).read("account-a"))
            assertNull(store.read("account-b"))
            assertTrue(json.contains("\"idempotency_key\""))
            assertTrue(json.contains("\"overall_experience\":8.5"))
            assertFalse(json.contains("\"rating\""))
            assertTrue(json.contains("\"other_notes\":null"))
            assertTrue(store.clearIfMatches("account-a", json))
            assertNull(store.read("account-a"))
        } finally { directory.deleteRecursively() }
    }

    @Test fun doubleSubmitCannotReplaceOrClearTheFirstPendingRequest() {
        val directory = Files.createTempDirectory("humidor-double-smoke-test").toFile()
        try {
            val state = MutableStateFlow(HumidorState(pendingRestore = false))
            val store = PendingSmokeStore(directory)
            val first = gson.toJson(SmokeInput("11111111-1111-4111-8111-111111111111", "placement",
                "2026-12-20T19:00:00Z", 8.5, 8.0, 9.0, 7.5, 9.0, 8.5,
                null, emptyList(), null))
            val second = gson.toJson(SmokeInput("22222222-2222-4222-8222-222222222222", "placement",
                "2026-12-20T19:00:01Z", 8.5, 8.0, 9.0, 7.5, 9.0, 8.5,
                null, emptyList(), null))

            assertTrue(reserveNewSmoke(state))
            assertFalse(reserveNewSmoke(state)) // Before the first coroutine has saved anything.
            assertTrue(store.saveIfAbsent("account-a", first))
            assertFalse(store.saveIfAbsent("account-a", second))
            assertTrue(store.owns("account-a", first))
            assertFalse(store.owns("account-a", second))
            assertFalse(store.clearIfMatches("account-a", second))
            assertEquals(first, PendingSmokeStore(directory).read("account-a"))

            state.value = state.value.copy(smokeBusy = false, pendingJson = first)
            assertEquals(first, reservePendingSmoke(state))
            assertNull(reservePendingSmoke(state))
            assertTrue(store.clearIfMatches("account-a", first))
            assertNull(store.read("account-a"))
        } finally { directory.deleteRecursively() }
    }

    @Test fun uncertainSixFieldSaveRetriesTheSameRequestAndKeyOnce() {
        val directory = Files.createTempDirectory("humidor-uncertain-smoke-test").toFile()
        try {
            val state = MutableStateFlow(HumidorState(pendingRestore = false))
            val store = PendingSmokeStore(directory)
            val body = gson.toJson(SmokeInput("33333333-3333-4333-8333-333333333333", "placement",
                "2026-12-20T19:00:00Z", 0.0, 8.0, 9.0, 7.5, 9.0, 8.5,
                "Cocoa", listOf("cedar"), null))
            val request = gson.fromJson(body, SmokeInput::class.java)
            val serialized = gson.toJsonTree(request).asJsonObject
            for (category in ratingCategories) assertTrue(serialized.has(category.key))
            assertFalse(serialized.has("rating"))
            assertFalse(serialized.has("score"))

            var stock = 2
            var attempts = 0
            val committed = mutableMapOf<String, String>()
            fun send(json: String): String {
                attempts++
                val key = gson.fromJson(json, SmokeInput::class.java).idempotency_key
                val prior = committed[key]
                if (prior == null) { committed[key] = json; stock-- }
                else assertEquals(prior, json)
                if (attempts == 1) throw java.io.IOException("response lost after commit")
                return "smoke-one"
            }

            assertTrue(reserveNewSmoke(state))
            assertTrue(store.saveIfAbsent("account-a", body))
            try {
                send(body)
                fail("The first response should be lost")
            } catch (_: java.io.IOException) { }
            state.value = state.value.copy(smokeBusy = false, pendingJson = body)
            assertEquals(1, stock)
            assertFalse(canStartSmoke(state.value))
            assertNull(PendingSmokeStore(directory).read("account-b"))
            val retry = reservePendingSmoke(state)
            assertEquals(body, retry)
            assertNull(reservePendingSmoke(state))
            assertEquals("smoke-one", send(retry!!))
            assertTrue(store.clearIfMatches("account-a", retry!!))
            assertNull(store.read("account-a"))
            assertEquals(2, attempts)
            assertEquals(1, stock)
        } finally { directory.deleteRecursively() }
    }

    @Test fun pendingSmokeBlocksAnotherSubmissionUntilResolved() {
        assertFalse(canStartSmoke(HumidorState()))
        assertTrue(canStartSmoke(HumidorState(pendingRestore = false)))
        assertFalse(canStartSmoke(HumidorState(pendingRestore = false, accessRevoked = true)))
        assertFalse(canStartSmoke(HumidorState(pendingRestore = false, pendingJson = "{saved}")))
        assertFalse(canStartSmoke(HumidorState(pendingRestore = false, pendingReadFailed = true)))
        assertFalse(canStartSmoke(HumidorState(pendingRestore = false, smokeBusy = true)))
    }

    @Test fun photoLimitsRejectUnsupportedOversizedAndTooManyPixels() {
        assertTrue(acceptablePhoto("image/jpeg", 1000, 3000, 4000))
        assertFalse(acceptablePhoto("image/gif", 1000, 100, 100))
        assertFalse(acceptablePhoto("image/png", 5 * 1024 * 1024 + 1, 100, 100))
        assertFalse(acceptablePhoto("image/webp", 1000, 4000, 4000))
    }

    @Test fun stalePhotoCallbacksCannotCrossAccountsGenerationsOrExperiences() {
        assertTrue(photoScopeMatches("account-a", 4, "smoke-a", "account-a", 4, "smoke-a", false))
        assertFalse(photoScopeMatches("account-a", 4, "smoke-a", "account-b", 5, "smoke-b", false))
        assertFalse(photoScopeMatches("account-a", 4, "smoke-a", "account-a", 5, "smoke-a", false))
        assertFalse(photoScopeMatches("account-a", 4, "smoke-a", "account-a", 4, "smoke-b", false))
        assertFalse(photoScopeMatches("account-a", 4, "smoke-a", "account-a", 4, "smoke-a", true))
    }

    @Test fun authenticationDenialsRedactLoadedHumidorData() {
        fun http(code: Int) = HttpException(Response.error<Any>(code, "{}".toResponseBody()))
        assertTrue(isHumidorAuthDenial(http(401)))
        assertTrue(isHumidorAuthDenial(http(403)))
        assertFalse(isHumidorAuthDenial(http(503)))

        val before = HumidorState(searchQuery = "private cigar", inventoryTotal = 5,
            smokesTotal = 2, pendingJson = "{private}", failedPhotoOwner = "account-a",
            photoBytes = mapOf("private-photo" to byteArrayOf(1, 2)))
        val after = redactedHumidorState("Access denied", "account-a")
        assertTrue(after.accessRevoked)
        assertEquals("account-a", after.accountId)
        assertTrue(after.pendingRestore)
        assertEquals("Access denied", after.error)
        assertTrue(after.searchQuery.isEmpty())
        assertEquals(0, after.inventoryTotal)
        assertEquals(0, after.smokesTotal)
        assertNull(after.pendingJson)
        assertNull(after.failedPhotoUri)
        assertNull(after.failedPhotoOwner)
        assertTrue(after.photoBytes.isEmpty())
        assertFalse(before.photoBytes.isEmpty())
    }

    @Test fun restoredAuthorizationOpensAfterOneSuccessEvenWithUnrelated503() {
        val denied = redactedHumidorState("Access denied", "account-a")
        assertFalse(authorizedRefreshClearsDenial(0))
        assertTrue(authorizedRefreshClearsDenial(1)) // Dashboard succeeds; history returns 503.
        val recovered = denied.copy(accessRevoked = !authorizedRefreshClearsDenial(1),
            error = "History is temporarily unavailable")
        assertFalse(recovered.accessRevoked)
        assertTrue(recovered.pendingRestore) // Saved request must be read before another smoke.
        assertFalse(canStartSmoke(recovered))
        assertTrue(isHumidorAuthDenial(HttpException(Response.error<Any>(403, "{}".toResponseBody()))))
        assertTrue(redactedHumidorState("Access denied", "account-a").accessRevoked)
    }

    @Test fun imageByteRetryKeepsExactSizeAndAccountScope() {
        for (original in listOf(false, true)) {
            val failed = FailedPhotoDownload("photo-a", original, "account-a", 8, "smoke-a")
            var requested: Pair<String, Boolean>? = null
            val downloaded = mutableMapOf<String, ByteArray>()
            assertTrue(retryPhotoBytes(failed, "account-a", 8, "smoke-a", false) { id, size ->
                requested = id to size
                downloaded["$id:$size"] = if (size) byteArrayOf(1, 2, 3) else byteArrayOf(4, 5)
            })
            assertEquals("photo-a" to original, requested)
            assertArrayEquals(if (original) byteArrayOf(1, 2, 3) else byteArrayOf(4, 5),
                downloaded["photo-a:$original"])
            requested = null
            assertFalse(retryPhotoBytes(failed, "account-b", 9, "smoke-a", false) { id, size -> requested = id to size })
            assertFalse(retryPhotoBytes(failed, "account-a", 9, "smoke-a", false) { id, size -> requested = id to size })
            assertFalse(retryPhotoBytes(failed, "account-a", 8, "smoke-b", false) { id, size -> requested = id to size })
            assertFalse(retryPhotoBytes(failed, "account-a", 8, "smoke-a", true) { id, size -> requested = id to size })
            assertNull(requested)
        }
    }

    @Test fun retryAllFailedImagesIncludesTwoThumbnailsAndAnOriginal() {
        val failures = listOf(
            FailedPhotoDownload("photo-a", false, "account-a", 8, "smoke-a"),
            FailedPhotoDownload("photo-b", false, "account-a", 8, "smoke-a"),
            FailedPhotoDownload("photo-b", true, "account-a", 8, "smoke-a"))
        val byKey = failures.associateBy { photoRequestKey(it.photoId, it.original) }
        assertEquals(3, byKey.size)
        val retried = mutableListOf<Pair<String, Boolean>>()
        assertEquals(3, retryAllPhotoBytes(byKey.values, "account-a", 8, "smoke-a", false) { id, original ->
            retried += id to original
        })
        assertEquals(listOf("photo-a" to false, "photo-b" to false, "photo-b" to true), retried)
        assertEquals(0, retryAllPhotoBytes(byKey.values, "account-b", 9, "smoke-a", false) { id, original ->
            retried += id to original
        })
        assertEquals(3, retried.size)
    }

    @Test fun providerSelectionWithManyHitsRejectsOlderResultAndDistinguishesVariants() {
        val hits = (1..200).map { CatalogMatch("cigar_shelf", "id-$it", "Match $it", null) }
        assertEquals(200, hits.size)
        fun variant(vitola: String, ring: Int) = ProviderVariant("Brand", "Name", null,
            vitola, "6 in", ring, "Maduro", null, null, null, null, emptyList(),
            "cigar_shelf", "source", null)
        val choices = listOf(variant("Torpedo", 52), variant("Robusto", 50))
        val current = HumidorState(providerVariants = choices)
        assertEquals(current, acceptProviderVariants(current, listOf(variant("Old", 40)), 1, 2))
        assertEquals(choices, acceptProviderVariants(current.copy(providerVariants = emptyList()), choices, 2, 2).providerVariants)
        assertNotEquals(variantDescription(choices[0]), variantDescription(choices[1]))
        assertTrue(variantDescription(choices[0]).contains("52 ring"))
    }

    @Test fun lateProviderResultCannotReplaceManualOrSavedSelection() {
        val variant = ProviderVariant("Brand", "Name", null, "Robusto", "5 in", 50,
            "Maduro", null, null, null, null, emptyList(), "cigar_shelf", "source", null)
        val pending = HumidorState(searchBusy = true)
        for (newerChoice in listOf("manual", "saved")) {
            val afterChoice = pending.copy(providerVariants = emptyList(), searchBusy = false)
            val late = acceptProviderVariants(afterChoice, listOf(variant), 4, 5)
            assertTrue("$newerChoice should invalidate the pending request", late.providerVariants.isEmpty())
            assertNull(providerVariantForReview(listOf(variant), late.providerVariants, newerChoice == "manual"))
            assertNull(providerVariantForReview(listOf(variant), listOf(variant), true))
        }
        assertEquals(variant, providerVariantForReview(listOf(variant), listOf(variant), false))
    }

    @Test fun postAddClosesStaleDetailsAndUsesFreshInventoryPage() {
        val cigar = Cigar("cigar", "Brand", "Name", null, null, null, null, null,
            null, null, null, null, emptyList(), null, null, null, false, "Brand Name", 0)
        val placement = Placement("placement", "batch", cigar.id, "location", "Home", 2,
            "2026-12-20", "2026-12-20T12:00:00Z", 2, 2, 2, 2, cigar.display_label, null, null)
        val prior = HumidorState(selectedCigar = cigar,
            batches = listOf(Batch("old", cigar.id, 1, 0, "2025-01-01", null)))
        val afterPost = postAddState(prior)
        assertNull(afterPost.selectedCigar)
        assertTrue(afterPost.batches.isEmpty())
        assertFalse(detailResultIsCurrent(3, 4)) // Add invalidates an in-flight detail fetch.
        assertEquals("Cigars added to inventory.", afterPost.notice)
        val fresh = postAddState(afterPost, HumidorPage(listOf(placement), 1, 200, 0))
        assertEquals(placement, fresh.inventory.single())
        assertEquals(1, fresh.inventoryTotal)
    }

    @Test fun addInvalidatesOlderRefreshFilterAndPaginationResponsesInReverseOrder() {
        fun placement(id: String) = Placement(id, "batch", "cigar", "location", "Home", 1,
            "2026-12-20", "2026-12-20T12:00:00Z", 2, 2, 1, 1, id, null, null)
        fun page(id: String, total: Int = 1) = HumidorPage(listOf(placement(id)), total, 200, 0)
        val oldFilter = InventoryFilters(q = "old")
        val defaultFilter = InventoryFilters()
        // A refresh, filter and next-page request were all issued before the add.
        var state = HumidorState(inventory = listOf(placement("before")), inventoryTotal = 2,
            inventoryFilters = oldFilter)
        val addVersion = 4
        state = postAddState(state).copy(inventoryFilters = defaultFilter)
        assertEquals("Cigars added to inventory.", state.notice)
        state = applyInventoryResponse(state, page("early stale"), 2, addVersion, oldFilter)
        assertTrue(state.inventory.isEmpty())
        state = applyInventoryResponse(state, page("added"), addVersion, addVersion, defaultFilter)
        for (oldVersion in listOf(3, 2, 1)) {
            state = applyInventoryResponse(state, page("stale"), oldVersion, addVersion,
                oldFilter, if (oldVersion == 3) 1 else 0)
        }
        assertEquals(listOf("added"), state.inventory.map(Placement::id))
        assertEquals(defaultFilter, state.inventoryFilters)
        assertEquals("Cigars added to inventory.", state.notice)

        // A new user filter wins even if the post-add load finishes last.
        val newerFilter = InventoryFilters(q = "added")
        state = state.copy(inventoryFilters = newerFilter)
        state = applyInventoryResponse(state, page("new choice"), 5, 5, newerFilter)
        state = applyInventoryResponse(state, page("late post-add"), addVersion, 5, defaultFilter)
        assertEquals(listOf("new choice"), state.inventory.map(Placement::id))
        assertEquals(newerFilter, state.inventoryFilters)
    }

    @Test fun providerCorrectionsMarkSourceEditedAutomatically() {
        val source = CigarInput("Brand", "Name", vitola = "Torpedo", provider = "cigar_shelf", source_id = "one")
        assertFalse(correctedSourceInput(source, source).source_edited)
        assertTrue(correctedSourceInput(source, source.copy(vitola = "Robusto")).source_edited)
        assertFalse(correctedSourceInput(CigarInput("Brand", "Name"), CigarInput("Brand", "New")).source_edited)
    }

    @Test fun localPickersSerializeOffsetInstantsAndShowLocalTimes() {
        val zone = ZoneId.of("America/New_York")
        val day = LocalDate.of(2026, 12, 20)
        val wire = localOffsetTimestamp(day, LocalTime.of(19, 30), zone)
        assertEquals(day, OffsetDateTime.parse(wire).toLocalDate())
        assertEquals("-05:00", OffsetDateTime.parse(wire).offset.toString())
        assertTrue(friendlyTimestamp("2026-12-21T00:30:00Z", zone).contains("7:30 PM"))
        assertEquals("Dec 20, 2026", friendlyDate(day.toString()))
    }

    @Test fun retrofitContractKeepsPrivateHumidorPaths() {
        val methods = HumidorService::class.java.methods
        assertEquals("humidor/catalog/search", methods.first { it.name == "search" }.getAnnotation(GET::class.java).value)
        assertEquals("humidor/catalog/provider/{provider}/{source_id}", methods.first { it.name == "provider" }.getAnnotation(GET::class.java).value)
        assertEquals("humidor/smokes", methods.first { it.name == "smoke" }.getAnnotation(POST::class.java).value)
        assertEquals("humidor/dashboard", methods.first { it.name == "dashboard" }.getAnnotation(GET::class.java).value)
    }
}
