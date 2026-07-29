package com.alex.remihub.agent

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentModelsTest {
    private val gson = Gson()

    @Test
    fun typedCardDetailPreservesActionsMessagesAndRunMetadata() {
        val json = """
            {
              "success": true,
              "data": {
                "id": "1d2a12b4-7329-4b53-9d69-01a7477ae701",
                "title": "Build Agent module",
                "description": "Create the Android operator console",
                "status": "review_ready",
                "repository_scope": "android",
                "revision": 2,
                "base_branch": "master",
                "created_by": "11111111-1111-1111-1111-111111111111",
                "created_at": "2026-07-29T12:00:00Z",
                "updated_at": "2026-07-29T12:10:00Z",
                "allowed_actions": ["approve_deployment", "cancel"],
                "latest_run": {
                  "id": "22222222-2222-2222-2222-222222222222",
                  "phase": "implementation",
                  "status": "succeeded",
                  "card_revision": 2,
                  "attempt_count": 1,
                  "created_at": "2026-07-29T12:01:00Z",
                  "updated_at": "2026-07-29T12:09:00Z"
                },
                "messages": [
                  {
                    "id": "33333333-3333-3333-3333-333333333333",
                    "card_id": "1d2a12b4-7329-4b53-9d69-01a7477ae701",
                    "author_type": "assistant",
                    "content": "Implementation is ready.",
                    "created_at": "2026-07-29T12:09:00Z"
                  }
                ],
                "runs": [
                  {
                    "id": "22222222-2222-2222-2222-222222222222",
                    "card_id": "1d2a12b4-7329-4b53-9d69-01a7477ae701",
                    "phase": "implementation",
                    "status": "succeeded",
                    "card_revision": 2,
                    "requested_by": "11111111-1111-1111-1111-111111111111",
                    "attempt_count": 1,
                    "available_at": "2026-07-29T12:01:00Z",
                    "result_metadata": {
                      "candidate_commit": "4b0148c226b517b0376c89af33a0ded7a162c5c9"
                    },
                    "created_at": "2026-07-29T12:01:00Z",
                    "updated_at": "2026-07-29T12:09:00Z"
                  }
                ],
                "approvals": [],
                "events": []
              }
            }
        """.trimIndent()

        val response = gson.fromJson(json, AgentCardResponse::class.java)

        assertTrue(response.success)
        assertEquals("android", response.data.repositoryScope)
        assertEquals(listOf("approve_deployment", "cancel"), response.data.allowedActions)
        assertEquals("Implementation is ready.", response.data.messages.single().content)
        assertEquals(
            "4b0148c226b517b0376c89af33a0ded7a162c5c9",
            response.data.runs.single().resultMetadata.get("candidate_commit").asString
        )
    }
}
