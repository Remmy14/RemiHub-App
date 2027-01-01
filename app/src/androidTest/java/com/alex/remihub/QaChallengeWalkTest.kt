package com.alex.remihub

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onIndex
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.alex.remihub.auth.AuthenticatedUser
import com.alex.remihub.challenges.ChallengeRepository
import com.alex.remihub.challenges.ChallengeScreen
import com.alex.remihub.challenges.ChallengeViewModel
import com.alex.remihub.challenges.Weighin
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.Before
import org.junit.After

/** Walks the QA launcher and the shared challenge screen using only local synthetic responses. */
class QaChallengeWalkTest {
    @get:Rule val compose = createComposeRule()

    @Before fun freshAuthenticatedFixture() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("qa_biggest_loser_fixture", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @After fun clearAuthenticatedFixture() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("qa_biggest_loser_fixture", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun launch() {
        compose.setContent {
            MaterialTheme { QaCodexQuotaFixtureScreen(onBack = {}, onSignOut = {}) }
        }
    }

    private fun openChallenge() {
        compose.onAllNodesWithText("Fitness Challenges").onFirst().performClick()
        compose.onNodeWithText("Synthetic QA · masked member").assertIsDisplayed()
        compose.onAllNodesWithText("Biggest Loser", substring = true).onFirst().assertIsDisplayed()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Record check-in").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun toggle(index: Int) {
        compose.onAllNodes(isToggleable()).onIndex(index).performScrollTo().performClick()
    }

    private fun confirmSharing() {
        compose.onNodeWithText("Confirm sharing change").assertIsDisplayed()
        compose.onNodeWithText("Confirm").performClick()
    }

    @Test fun firstSaveBackReopenAndFixtureRestartKeepSingleEntry() {
        launch()
        openChallenge()
        compose.onNodeWithText("Biggest Loser · 1 check-in · Percentage only").assertIsDisplayed()
        compose.onNodeWithText("2026-12-30: 200.00 lb").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Start empty").performClick()
        compose.onNodeWithText("Biggest Loser · No check-ins").assertIsDisplayed()
        compose.onNodeWithText("2026-12-30: 200.00 lb").assertDoesNotExist()
        compose.onNodeWithText("Sharing: percentage on · weight off").assertIsDisplayed()
        compose.onNodeWithText("Back to launcher").performClick()
        openChallenge()
        compose.onNodeWithText("Biggest Loser · No check-ins").assertIsDisplayed()
        compose.onNodeWithText("Record check-in").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("2026-12-30: 200.00 lb").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("2026-12-30: 200.00 lb").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Masked member · 0.0%").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Another participant with a deliberately long display name · 0.0%")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Biggest Loser · 1 check-in · Percentage only").assertIsDisplayed()

        compose.onNodeWithText("Back to launcher").performClick()
        openChallenge()
        compose.onNodeWithText("2026-12-30: 200.00 lb").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Biggest Loser · 1 check-in · Percentage only").assertIsDisplayed()

        // Recreate the shared screen and service from the persisted synthetic response.
        compose.onNodeWithText("Restart screen").performClick()
        compose.onNodeWithText("2026-12-30: 200.00 lb").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Biggest Loser · 1 check-in · Percentage only").assertIsDisplayed()
    }

    @Test fun sharingConfirmationCancellationRedactionAndReopenUseLoadedState() {
        launch()
        openChallenge()
        compose.onNodeWithText("Biggest Loser · 1 check-in · Percentage only").assertIsDisplayed()
        compose.onNodeWithText("Sharing: percentage on · weight off").assertIsDisplayed()

        toggle(1)
        compose.onNodeWithText("Confirm sharing change").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Sharing: percentage on · weight off").assertIsDisplayed()
        compose.onNodeWithText("200.0 lb current weight").assertDoesNotExist()

        toggle(1)
        confirmSharing()
        compose.onNodeWithText("Sharing: percentage on · weight on").assertIsDisplayed()
        compose.onNodeWithText("Biggest Loser · 1 check-in · Weight shared").assertIsDisplayed()
        compose.onNodeWithText("200.0 lb current weight").performScrollTo().assertIsDisplayed()

        toggle(1)
        confirmSharing()
        compose.onNodeWithText("Sharing: percentage on · weight off").assertIsDisplayed()
        compose.onNodeWithText("Biggest Loser · 1 check-in · Percentage only").assertIsDisplayed()
        compose.onNodeWithText("200.0 lb current weight").assertDoesNotExist()

        toggle(0)
        confirmSharing()
        compose.onNodeWithText("Sharing: percentage off · weight off").assertIsDisplayed()
        compose.onNodeWithText("Biggest Loser · 1 check-in · Private").assertIsDisplayed()
        compose.onNodeWithText("Masked member · 0.0%").assertDoesNotExist()
        compose.onNodeWithText("2026-12-30: 200.00 lb").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Another participant with a deliberately long display name · 0.0%")
            .performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Back to launcher").performClick()
        openChallenge()
        compose.onNodeWithText("Sharing: percentage off · weight off").assertIsDisplayed()
        compose.onNodeWithText("Biggest Loser · 1 check-in · Private").assertIsDisplayed()
        compose.onNodeWithText("Restart screen").performClick()
        compose.onNodeWithText("Sharing: percentage off · weight off").assertIsDisplayed()
        compose.onNodeWithText("Biggest Loser · 1 check-in · Private").assertIsDisplayed()
        toggle(0)
        confirmSharing()
        compose.onNodeWithText("Sharing: percentage on · weight off").assertIsDisplayed()
        compose.onNodeWithText("Biggest Loser · 1 check-in · Percentage only").assertIsDisplayed()
        compose.onNodeWithText("Masked member · 0.0%").performScrollTo().assertIsDisplayed()
    }

    @Test fun localConsentFailureShowsErrorThenRetryRecovers() {
        var fail = true
        val service = QaChallengeService(Weighin("synthetic-checkin-1", "2026-12-30", 200.0),
            persistConsent = { if (fail) { fail = false; false } else true })
        val vm = ChallengeViewModel(ChallengeRepository(service))
        compose.setContent { MaterialTheme {
            ChallengeScreen(AuthenticatedUser("synthetic-qa-member", "", null, "member", emptyList()),
                vm, qaInitialWeight = "200.00")
        } }
        compose.waitUntil(5_000) {
            compose.onAllNodes(isToggleable()).fetchSemanticsNodes().size >= 3
        }
        toggle(1)
        confirmSharing()
        compose.onNodeWithText("Synthetic sharing change was not saved").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("200.0 lb current weight").assertDoesNotExist()
        toggle(1)
        confirmSharing()
        compose.onNodeWithText("200.0 lb current weight").performScrollTo().assertIsDisplayed()
    }

    @Test fun separatePhoneFixtureRestoresSyntheticSaveAndConsentFromPreferences() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "qa_biggest_loser_phone_preview_test"
        val fixture = QaChallengeFixture(context, name)
        fixture.resetToEmpty()
        try {
            val service = fixture.service()
            assertTrue(service.snapshotHistory().weighins.isEmpty())
            val id = service.snapshotDetail().id
            kotlinx.coroutines.runBlocking {
                service.createWeighin(id, com.alex.remihub.challenges.challengeBody(
                    "checkin_date" to "2026-12-30", "weight_lb" to 200.0))
                service.consent(id, com.alex.remihub.challenges.WeightConsent(
                    sharePercentage = true, shareCurrentWeight = true))
            }
            val reopened = QaChallengeFixture(context, name).service()
            assertEquals(1, reopened.snapshotHistory().weighins.size)
            assertTrue(reopened.snapshotHistory().consent.shareCurrentWeight)
            assertEquals(200.0, reopened.snapshotDetail().rankings.last().currentWeight!!, 0.0)
            val separate = QaChallengeFixture(context, "${name}_separate")
            separate.resetToEmpty()
            assertTrue(separate.service().snapshotHistory().weighins.isEmpty())
        } finally { fixture.resetToEmpty() }
    }

    @Test fun authenticatedFixtureSeedsOnlyOnceAndEmptySurvivesReopen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "qa_biggest_loser_seed_test"
        context.getSharedPreferences(name, android.content.Context.MODE_PRIVATE).edit().clear().commit()
        try {
            val first = QaChallengeFixture(context, name, startStoredWhenFresh = true)
            assertEquals(1, first.service().snapshotHistory().weighins.size)
            first.resetToEmpty()
            assertTrue(QaChallengeFixture(context, name, startStoredWhenFresh = true)
                .service().snapshotHistory().weighins.isEmpty())
            val phone = QaChallengeFixture(context, "${name}_phone")
            assertTrue(phone.service().snapshotHistory().weighins.isEmpty())
            first.resetToStored()
            assertEquals(1, QaChallengeFixture(context, name, startStoredWhenFresh = true)
                .service().snapshotHistory().weighins.size)
            kotlinx.coroutines.runBlocking {
                first.service().consent("synthetic-biggest-loser",
                    com.alex.remihub.challenges.WeightConsent(sharePercentage = false))
            }
            val privateReopen = QaChallengeFixture(context, name, startStoredWhenFresh = true).service()
            assertEquals(1, privateReopen.snapshotHistory().weighins.size)
            assertTrue(!privateReopen.snapshotHistory().consent.sharePercentage)
            assertEquals(1, privateReopen.snapshotDetail().rankings.size)
            // Existing R2 preferences have no initialized marker; do not overwrite their consent.
            context.getSharedPreferences(name, android.content.Context.MODE_PRIVATE).edit().clear()
                .putBoolean("share_percentage", false).commit()
            val existingEmpty = QaChallengeFixture(context, name, startStoredWhenFresh = true).service()
            assertTrue(existingEmpty.snapshotHistory().weighins.isEmpty())
            assertTrue(!existingEmpty.snapshotHistory().consent.sharePercentage)
        } finally {
            context.getSharedPreferences(name, android.content.Context.MODE_PRIVATE).edit().clear().commit()
            context.getSharedPreferences("${name}_phone", android.content.Context.MODE_PRIVATE)
                .edit().clear().commit()
        }
    }

    @Test fun disconnectedPhonePreviewRecordActionPersistsToItsOwnFixture() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = QaChallengeFixture(context, QA_PHONE_PREFERENCES)
        fixture.resetToEmpty()
        try {
            compose.setContent { QaBiggestLoserPhonePreview() }
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("Record check-in").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Record check-in").performScrollTo().performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("2026-12-30: 200.00 lb").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(1, QaChallengeFixture(context, QA_PHONE_PREFERENCES)
                .service().snapshotHistory().weighins.size)
            compose.onNodeWithText("Masked member · 0.0%").performScrollTo().assertIsDisplayed()
        } finally { fixture.resetToEmpty() }
    }

    @Test fun existingSingleEntryOpensWithoutCrash() {
        launch()
        openChallenge()
        compose.onNodeWithText("Start empty").performClick()
        compose.onNodeWithText("Biggest Loser · No check-ins").assertIsDisplayed()
        compose.onNodeWithText("Existing check-in").performClick()
        compose.onNodeWithText("Biggest Loser · 1 check-in · Percentage only").assertIsDisplayed()
        compose.onNodeWithText("2026-12-30: 200.00 lb").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Another participant with a deliberately long display name · 0.0%")
            .performScrollTo().assertIsDisplayed()
    }
}
