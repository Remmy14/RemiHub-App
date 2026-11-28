package com.alex.remihub.agent

import com.google.gson.Gson
import com.google.gson.JsonParseException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentBacklogContractTest {
    private val gson = Gson()
    private val item = """
        {
          "id": "item-1", "title": "Plan an Android feature",
          "prompt": "First line.\n\n  Keep indentation.  ",
          "priority": "High", "created_by": "admin-1",
          "created_at": "2026-11-28T10:00:00Z", "updated_at": "2026-11-28T10:01:00Z",
          "sort_order": 4, "promoted_card_id": null, "promoted_at": null
        }
    """.trimIndent()

    @Test
    fun listKeepsFullPromptAndRevisionForReorder() {
        val response = gson.fromJson(
            """{"success":true,"revision":7,"data":[$item]}""",
            AgentBacklogListResponse::class.java
        )

        assertEquals(7, response.revision)
        assertEquals("First line.\n\n  Keep indentation.  ", response.data.single().prompt)
        assertEquals("High", response.data.single().priority)
        assertEquals(4L, response.data.single().sortOrder)
    }

    @Test
    fun requestPreservesPromptWhitespaceAndUsesBackendOrderFields() {
        val write = AgentBacklogWrite("Title", "  Full prompt\n", BacklogPriority.LOW)
        assertNull(backlogWriteError(write.title, write.prompt))
        assertEquals("  Full prompt\n", gson.fromJson(gson.toJson(write), AgentBacklogWrite::class.java).prompt)

        val reorder = gson.toJsonTree(AgentBacklogReorder(7, listOf("item-2", "item-1"))).asJsonObject
        assertEquals(7, reorder.get("revision").asInt)
        assertEquals(listOf("item-2", "item-1"), reorder.getAsJsonArray("item_ids").map { it.asString })
        assertFalse(reorder.has("itemIds"))
    }

    @Test
    fun rejectsMissingRevisionOrIncompleteItem() {
        assertThrows(JsonParseException::class.java) {
            gson.fromJson("""{"success":true,"data":[$item]}""", AgentBacklogListResponse::class.java)
        }
        assertThrows(JsonParseException::class.java) {
            gson.fromJson("""{"success":true,"revision":1,"data":[{"id":"item-1"}]}""", AgentBacklogListResponse::class.java)
        }
    }

    @Test
    fun promotionRequiresCardIdAndEditorTracksUnsavedChanges() {
        val promotion = gson.fromJson(
            """{"success":true,"data":{"backlog_item_id":"item-1","card_id":"card-1"}}""",
            AgentBacklogPromotionResponse::class.java
        )
        assertEquals("card-1", promotion.data.cardId)
        assertThrows(JsonParseException::class.java) {
            gson.fromJson(
                """{"success":true,"data":{"backlog_item_id":"item-1"}}""",
                AgentBacklogPromotionResponse::class.java
            )
        }

        val editor = BacklogEditor("item-1", "Title", "Prompt", BacklogPriority.MEDIUM)
        assertFalse(AgentBacklogUiState(editor = editor, savedEditor = editor).dirty)
        assertTrue(AgentBacklogUiState(editor = editor.copy(prompt = "Prompt changed"), savedEditor = editor).dirty)
    }
}
