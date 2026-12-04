package com.alex.remihub.agent

import com.google.gson.JsonObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentActionContextTest {
    @Test fun retryDraftSurvivesRefreshOfSameCardAndRunButNotContextChanges() {
        val card = AgentCardDetail(id = "card-a", revision = 2,
            latestRun = AgentLatestRun(id = "run-a"))
        val draft = AgentActionContext.from(card, AgentActions.RETRY)
        assertTrue(draft.matches(card.copy(status = "failed")))
        assertFalse(draft.matches(card.copy(id = "card-b")))
        assertFalse(draft.matches(card.copy(revision = 3)))
        assertFalse(draft.matches(card.copy(latestRun = AgentLatestRun(id = "run-b"))))
    }

    @Test fun correctionDraftCannotMoveToDifferentReviewCandidate() {
        val first = JsonObject().apply { addProperty("candidate_digest", "a".repeat(64)) }
        val second = JsonObject().apply { addProperty("candidate_digest", "b".repeat(64)) }
        val card = AgentCardDetail(id = "card-a", revision = 2,
            latestRun = AgentLatestRun(id = "review-a"),
            runs = listOf(AgentRun(id = "review-a", independentReview = first)))
        val draft = AgentActionContext.from(card, AgentActions.CONTINUE_CORRECTIONS)
        assertTrue(draft.matches(card.copy(status = "review_ready")))
        assertFalse(draft.matches(card.copy(runs = listOf(AgentRun(id = "review-a", independentReview = second)))))
    }
}
