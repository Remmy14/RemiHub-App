package com.alex.remihub.agent

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.http.POST

class AgentParityTest {
    private val gson = Gson()
    private val digest = "a".repeat(64)

    @Test fun reviewRequestBindsLatestRunCandidateAndSelectedFindings() {
        val evidence = JsonParser.parseString("""{"candidate_digest":"$digest","findings":[{"issue":"one"},{"issue":"two"}]}""").asJsonObject
        val run = AgentRun(id = "review-run", phase = "review", status = "succeeded", cardRevision = 2, independentReview = evidence)
        val card = AgentCardDetail(revision = 2, latestRun = AgentLatestRun(id = "review-run"), runs = listOf(run),
            allowedActions = listOf(AgentActions.CONTINUE_CORRECTIONS))
        val (id, request) = AgentReviewPolicy.request(card, AgentActions.CONTINUE_CORRECTIONS, "Skip second", listOf(0))
        assertEquals("review-run", id)
        assertEquals(digest, request.candidateDigest)
        assertEquals(listOf(0), request.findingIndexes)
        assertTrue(gson.toJson(request).contains("finding_indexes"))
        assertTrue(runCatching { AgentReviewPolicy.request(card, AgentActions.CONTINUE_CORRECTIONS, null, listOf(0)) }.isFailure)
    }

    @Test fun retryReviewUsesFrozenImplementationDigestOnExecutionFailure() {
        val metadata = JsonParser.parseString("""{"review_source":{"implementation_metadata":{"candidate_digest":"$digest"}}}""").asJsonObject
        val run = AgentRun(id = "review-run", phase = "review", status = "failed", resultMetadata = metadata)
        val card = AgentCardDetail(latestRun = AgentLatestRun(id = "review-run"), runs = listOf(run),
            allowedActions = listOf(AgentActions.RETRY_REVIEW))
        val (_, request) = AgentReviewPolicy.request(card, AgentActions.RETRY_REVIEW, null, null)
        assertEquals(digest, request.candidateDigest)
        assertNull(request.findingIndexes)
    }

    @Test fun deploymentRecoveryAndUsageContractsDeserialize() {
        val detail = gson.fromJson("""{"success":true,"data":{"id":"11111111-1111-1111-1111-111111111111",
          "title":"Deployment recovery","description":"Retry sync","status":"failed","repository_scope":"android",
          "revision":1,"base_branch":"master","created_by":"22222222-2222-2222-2222-222222222222",
          "created_at":"2026-01-01T00:00:00Z","updated_at":"2026-01-01T00:01:00Z",
          "deployment_recovery":{"github_sync_status":"failed_retryable","retryable":true,"deployment_run_id":"33333333-3333-3333-3333-333333333333","production_deployed":true},
          "allowed_actions":["retry_github_sync"]}}""", AgentCardResponse::class.java)
        assertEquals("33333333-3333-3333-3333-333333333333", detail.data.deploymentRecovery?.deploymentRunId)
        assertEquals(listOf(AgentActions.RETRY_GITHUB_SYNC), detail.data.allowedActions)
        val quota = gson.fromJson("""{"data":{"status":"stale","source":"collector","buckets":[{"windows":[{"name":"weekly","used_percent":35,"status":"available"}]}]}}""", CodexQuotaResponse::class.java)
        assertEquals(65, CodexUsageMath.remaining(quota.data.buckets.single().windows.single().usedPercent, "available"))
        assertEquals(80L, CodexUsageMath.freshInput(100L, 20L))
        assertEquals(20.0, CodexUsageMath.cachedPercent(100L, 20L)!!, 0.01)
        assertNull(CodexUsageMath.freshInput(10L, 20L))
    }

    @Test fun workflowRoutesMatchExistingBackendContracts() {
        val expected = mapOf(
            "retryReview" to "agent/cards/{card_id}/reviews/{review_run_id}/retry",
            "continueCorrections" to "agent/cards/{card_id}/reviews/{review_run_id}/continue-corrections",
            "returnToImplementation" to "agent/cards/{card_id}/return-to-implementation",
            "retryGithubSync" to "agent/cards/{card_id}/deployments/{deployment_run_id}/retry-github-sync"
        )
        expected.forEach { (name, path) ->
            val method = AgentService::class.java.methods.single { it.name == name }
            assertEquals(path, method.getAnnotation(POST::class.java).value)
        }
    }
}
