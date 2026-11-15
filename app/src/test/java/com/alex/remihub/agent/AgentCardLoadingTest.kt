package com.alex.remihub.agent

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentCardLoadingTest {
    private val gson = Gson()
    private val repository = AgentRepository(
        java.lang.reflect.Proxy.newProxyInstance(AgentService::class.java.classLoader,
            arrayOf(AgentService::class.java)) { _, _, _ -> error("No network calls in fixture tests") } as AgentService
    )
    private val review = """{"decision":"approve","summary":"Checks passed"}"""

    private fun card(status: String, reviewField: String = "", runPhase: String = "planning") = """
        {
          "id":"11111111-1111-1111-1111-111111111111", "title":"Example card",
          "description":"Test description", "status":"$status", "repository_scope":"android",
          "revision":1, "base_branch":"master", "created_by":"22222222-2222-2222-2222-222222222222",
          "created_at":"2026-01-01T00:00:00Z", "updated_at":"2026-01-01T00:01:00Z",
          "allowed_actions":["cancel"], "deployment_recovery":null,
          "latest_run":{"id":"33333333-3333-3333-3333-333333333333", "phase":"$runPhase",
            "status":"succeeded", "card_revision":1, "attempt_count":1,
            "created_at":"2026-01-01T00:00:00Z", "updated_at":"2026-01-01T00:01:00Z"$reviewField}
        }
    """.trimIndent()

    @Test fun mixedLifecycleListAcceptsObjectNullAndOmittedReview() {
        val states = listOf("planning", "implementing", "reviewing", "deploying", "completed", "failed", "cancelled")
        val cards = states.mapIndexed { index, state ->
            val reviewField = when (index) { 0 -> ",\"independent_review\":null"; 2 -> ",\"independent_review\":$review"; else -> "" }
            card(state, reviewField, if (index == 2) "review" else "planning")
                .replace("11111111-1111-1111-1111-111111111111", "11111111-1111-1111-1111-${(index + 1).toString().padStart(12, '0')}")
        }
        val response = gson.fromJson("""{"success":true,"data":[${cards.joinToString(",")}]}""", AgentCardListResponse::class.java)
        val parsed = repository.validatedList(response)
        assertEquals(states, parsed.map { it.status })
        assertNull(parsed[0].latestRun?.independentReview)
        assertEquals("approve", parsed[2].latestRun?.independentReview?.get("decision")?.asString)
        assertNull(parsed[3].latestRun?.independentReview)
        assertEquals(listOf("cancel"), parsed[2].allowedActions)
    }

    @Test fun detailRetainsReviewAndHistoryWithNullableMetadata() {
        val summary = card("review_ready", ",\"independent_review\":$review", "review")
        val run = """{"id":"33333333-3333-3333-3333-333333333333","card_id":"11111111-1111-1111-1111-111111111111",
          "phase":"review","status":"succeeded","card_revision":1,"requested_by":"22222222-2222-2222-2222-222222222222",
          "attempt_count":1,"available_at":"2026-01-01T00:00:00Z","result_metadata":{},"independent_review":null,
          "created_at":"2026-01-01T00:00:00Z","updated_at":"2026-01-01T00:01:00Z"}"""
        val detail = gson.fromJson("""{"success":true,"data":${summary.dropLast(1)},"runs":[$run],"messages":[],"approvals":[],"events":[]}}""", AgentCardResponse::class.java)
        assertEquals("approve", detail.data.latestRun?.independentReview?.get("decision")?.asString)
        assertNull(detail.data.runs.single().independentReview)
        assertEquals("review", detail.data.runs.single().phase)
        assertEquals(listOf("cancel"), detail.data.allowedActions)
    }

    @Test fun malformedRequiredFieldsAndWrongReviewTypesFail() {
        val missingId = card("planning").replace(Regex("\"id\":\"[^\"]+\", ?"), "")
        assertTrue(runCatching { gson.fromJson("""{"success":true,"data":[$missingId]}""", AgentCardListResponse::class.java) }.isFailure)
        assertTrue(runCatching { gson.fromJson("""{"success":true,"data":[${card("planning", ",\"independent_review\":[]")}] }""", AgentCardListResponse::class.java) }.isFailure)
        assertTrue(runCatching { gson.fromJson("""{"success":true}""", AgentCardListResponse::class.java) }.isFailure)
        assertTrue(runCatching { gson.fromJson("""{"success":false,"data":[]}""", AgentCardListResponse::class.java) }.isFailure)
    }

    @Test fun omittedRequiredFieldsFailInListAndDetailButOptionalFieldsMayBeAbsent() {
        val valid = JsonParser.parseString(card("planning")).asJsonObject
        listOf("revision", "repository_scope", "description", "base_branch").forEach { field ->
            val missing = valid.deepCopy().apply { remove(field) }
            assertTrue("list accepted missing $field", runCatching {
                gson.fromJson("""{"success":true,"data":[$missing]}""", AgentCardListResponse::class.java)
            }.isFailure)
            assertTrue("detail accepted missing $field", runCatching {
                gson.fromJson("""{"success":true,"data":$missing}""", AgentCardResponse::class.java)
            }.isFailure)
        }
        val wrongRevision = valid.deepCopy().apply { addProperty("revision", "one") }
        assertTrue(runCatching {
            gson.fromJson("""{"success":true,"data":[$wrongRevision]}""", AgentCardListResponse::class.java)
        }.isFailure)
        val optional = valid.deepCopy().apply {
            remove("allowed_actions")
            remove("deployment_recovery")
            remove("latest_run")
        }
        val parsed = gson.fromJson("""{"success":true,"data":[$optional]}""", AgentCardListResponse::class.java)
        assertEquals(emptyList<String>(), repository.validatedList(parsed).single().allowedActions)
        val optionalDetail = gson.fromJson("""{"success":true,"data":$optional}""", AgentCardResponse::class.java)
        assertNull(optionalDetail.data.latestRun)
        assertEquals(emptyList<AgentRun>(), optionalDetail.data.runs)
    }
}
