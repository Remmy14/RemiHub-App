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
import kotlinx.coroutines.flow.MutableStateFlow

class HumidorContractTest {
    private val gson = GsonBuilder().serializeNulls().create()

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
                "2026-12-20T19:00:00Z", 8.5, "Cocoa", listOf("cedar"), null))
            assertTrue(store.saveIfAbsent("account-a", json))
            assertEquals(json, PendingSmokeStore(directory).read("account-a"))
            assertNull(store.read("account-b"))
            assertTrue(json.contains("\"idempotency_key\""))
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
                "2026-12-20T19:00:00Z", 8.5, null, emptyList(), null))
            val second = gson.toJson(SmokeInput("22222222-2222-4222-8222-222222222222", "placement",
                "2026-12-20T19:00:01Z", 8.5, null, emptyList(), null))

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
