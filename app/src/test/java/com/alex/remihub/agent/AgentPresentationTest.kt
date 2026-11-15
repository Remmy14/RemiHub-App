package com.alex.remihub.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentPresentationTest {
    @Test
    fun labelsMatchFrontendContractValues() {
        assertEquals("Awaiting Implementation Approval", AgentPresentation.statusLabel("awaiting_implementation_approval"))
        assertEquals("Backend + Android", AgentPresentation.scopeLabel("backend_and_android"))
        assertEquals("Approve Deployment", AgentPresentation.actionLabel(AgentActions.APPROVE_DEPLOYMENT))
        assertEquals("Codex", AgentPresentation.authorLabel("assistant"))
    }

    @Test
    fun activeAndDestructiveActionsAreExplicit() {
        assertTrue(AgentPresentation.isActivelyRunning("deploying"))
        assertFalse(AgentPresentation.isActivelyRunning("review_ready"))
        assertTrue(AgentPresentation.isDestructiveAction(AgentActions.CANCEL))
        assertFalse(AgentPresentation.isDestructiveAction(AgentActions.RETRY))
    }

    @Test
    fun staleOrRefreshingCardCannotOfferLifecycleActions() {
        assertTrue(AgentUiState().canActOnCard())
        assertFalse(AgentUiState(cardStale = true).canActOnCard())
        assertFalse(AgentUiState(isLoadingCard = true).canActOnCard())
    }
}
