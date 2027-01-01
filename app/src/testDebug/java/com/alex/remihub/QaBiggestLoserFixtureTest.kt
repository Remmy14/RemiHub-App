package com.alex.remihub

import com.alex.remihub.challenges.Weighin
import com.alex.remihub.challenges.WeightConsent
import com.alex.remihub.challenges.ChallengeUiState
import com.alex.remihub.challenges.challengeBody
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QaBiggestLoserFixtureTest {
    @Test fun firstSaveReloadAndFreshServiceUseOnlySyntheticResponses() = runBlocking {
        var persisted: Weighin? = null
        val service = QaChallengeService(persist = { persisted = it })
        val id = service.list().data.single().id
        assertTrue(service.weighins(id).data.weighins.isEmpty())
        assertEquals(1, service.detail(id).data.rankings.size)
        assertNull(service.detail(id).data.rankings.single().photos)

        val saved = service.createWeighin(id, challengeBody(
            "checkin_date" to "2026-12-30", "weight_lb" to 200.00
        )).data
        assertEquals(saved, persisted)
        assertEquals("2026-12-30", service.weighins(id).data.weighins.single().date)
        assertEquals(0.0, service.detail(id).data.rankings.last().percentageLost, 0.0)
        assertTrue(service.detail(id).data.rankings.all { it.photos.orEmpty().isEmpty() })

        val reopened = QaChallengeService(persisted)
        assertEquals(saved, reopened.weighins(id).data.weighins.single().copy(photos = emptyList()))
        assertEquals(2, reopened.detail(id).data.rankings.size)
    }

    @Test fun consentUpdatesRedactOnlySharedFieldsAndSurviveFreshService() = runBlocking {
        val saved = Weighin("synthetic-checkin-1", "2026-12-30", 200.0)
        var persisted = WeightConsent(sharePercentage = true)
        val service = QaChallengeService(saved, initialConsent = persisted,
            persistConsent = { persisted = it; true })
        fun labels() = qaChallengeStateLabels(ChallengeUiState(
            detail = service.snapshotDetail(), history = service.snapshotHistory()))
        val id = service.list().data.single().id
        val other = service.detail(id).data.rankings.first()
        assertNull(other.currentWeight)

        service.consent(id, WeightConsent(sharePercentage = true, shareCurrentWeight = true))
        assertTrue(service.weighins(id).data.consent.shareCurrentWeight)
        assertEquals(200.0, service.detail(id).data.rankings.last().currentWeight!!, 0.0)
        assertEquals("Biggest Loser · 1 check-in · Weight shared" to "Sharing: percentage on · weight on", labels())
        assertNull(service.detail(id).data.rankings.first().currentWeight)
        assertEquals(200.0, QaChallengeService(saved, initialConsent = persisted)
            .detail(id).data.rankings.last().currentWeight!!, 0.0)

        service.consent(id, WeightConsent(sharePercentage = true))
        assertNull(service.detail(id).data.rankings.last().currentWeight)
        assertEquals("Biggest Loser · 1 check-in · Percentage only" to "Sharing: percentage on · weight off", labels())
        service.consent(id, WeightConsent(sharePercentage = false, shareCurrentWeight = true,
            shareAbsoluteChange = true))
        assertEquals(WeightConsent(), persisted)
        assertEquals("Biggest Loser · 1 check-in · Private" to "Sharing: percentage off · weight off", labels())
        assertEquals(1, service.detail(id).data.rankings.size)
        assertEquals(saved.weight, service.weighins(id).data.weighins.single().weight, 0.0)
        service.consent(id, WeightConsent(sharePercentage = true))
        assertEquals(2, service.detail(id).data.rankings.size)
        assertNull(service.detail(id).data.rankings.last().currentWeight)
    }

    @Test fun failedConsentPersistenceKeepsLoadedStateUntilRetry() = runBlocking {
        val saved = Weighin("synthetic-checkin-1", "2026-12-30", 200.0)
        var fail = true
        val service = QaChallengeService(saved, persistConsent = {
            if (fail) { fail = false; false } else true
        })
        val id = service.list().data.single().id
        try {
            service.consent(id, WeightConsent(sharePercentage = true, shareCurrentWeight = true))
            throw AssertionError("Expected local persistence failure")
        } catch (expected: IllegalStateException) {
            assertEquals("Synthetic sharing change was not saved", expected.message)
        }
        assertEquals(WeightConsent(sharePercentage = true), service.weighins(id).data.consent)
        assertNull(service.detail(id).data.rankings.last().currentWeight)
        service.consent(id, WeightConsent(sharePercentage = true, shareCurrentWeight = true))
        assertEquals(200.0, service.detail(id).data.rankings.last().currentWeight!!, 0.0)
    }

    @Test fun persistentLabelsDescribeLoadedDataAndNeverCallEmptyWhileLoading() {
        val service = QaChallengeService()
        val detail = service.snapshotDetail()
        val empty = ChallengeUiState(detail = detail, history = service.snapshotHistory())
        assertEquals("Biggest Loser · Loading check-ins" to "Sharing: unavailable",
            qaChallengeStateLabels(empty.copy(loading = true)))
        assertEquals("Biggest Loser · No check-ins" to "Sharing: percentage on · weight off",
            qaChallengeStateLabels(empty))
        assertEquals("Biggest Loser · No check-ins · Private" to "Sharing: percentage off · weight off",
            qaChallengeStateLabels(empty.copy(history = empty.history!!.copy(consent = WeightConsent()))))
        val stored = QaChallengeService(Weighin("synthetic-checkin-1", "2026-12-30", 200.0))
        assertEquals("Biggest Loser · 1 check-in · Percentage only" to "Sharing: percentage on · weight off",
            qaChallengeStateLabels(ChallengeUiState(detail = stored.snapshotDetail(), history = stored.snapshotHistory())))
        val multiple = stored.snapshotHistory().copy(weighins = listOf(
            Weighin("synthetic-checkin-1", "2026-12-30", 200.0),
            Weighin("synthetic-checkin-2", "2027-01-06", 199.0)))
        assertEquals("Biggest Loser · 2 check-ins · Percentage only" to
            "Sharing: percentage on · weight off",
            qaChallengeStateLabels(ChallengeUiState(detail = stored.snapshotDetail(), history = multiple)))
        val withChange = stored.snapshotHistory().copy(consent = WeightConsent(
            sharePercentage = true, shareAbsoluteChange = true))
        assertEquals("Biggest Loser · 1 check-in · Change shared" to
            "Sharing: percentage on · weight off · change on",
            qaChallengeStateLabels(ChallengeUiState(detail = stored.snapshotDetail(), history = withChange)))
        val withBoth = withChange.copy(consent = withChange.consent.copy(shareCurrentWeight = true))
        assertEquals("Biggest Loser · 1 check-in · Weight + change shared" to
            "Sharing: percentage on · weight on · change on",
            qaChallengeStateLabels(ChallengeUiState(detail = stored.snapshotDetail(), history = withBoth)))
    }
}
