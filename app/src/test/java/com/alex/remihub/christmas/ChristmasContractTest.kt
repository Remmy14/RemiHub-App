package com.alex.remihub.christmas

import com.alex.remihub.auth.AuthenticatedUser
import com.alex.remihub.canUseChristmas
import com.google.gson.Gson
import com.google.gson.JsonParser
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChristmasContractTest {
    @Test fun grantsRequireTheChristmasModule() {
        fun user(role: String, modules: List<String>?) = AuthenticatedUser("id", "a@example.invalid", null, role, modules)
        assertFalse(canUseChristmas(user("member", null)))
        assertFalse(canUseChristmas(user("member", listOf("finance"))))
        assertTrue(canUseChristmas(user("member", listOf("christmas"))))
        assertTrue(canUseChristmas(user("admin", emptyList())))
    }

    @Test fun nullsSurviveGiftPatchSerialization() {
        val body = christmasBody("status" to "Purchased", "actual_cost" to null,
            "product_link" to null, "recipient_id" to "recipient", "section_id" to "section")
        val bytes = Buffer()
        body.toChristmasRequestBody().writeTo(bytes)
        val payload = JsonParser.parseString(bytes.readUtf8()).asJsonObject
        assertTrue(payload.has("actual_cost"))
        assertTrue(payload.get("actual_cost").isJsonNull)
        assertTrue(payload.has("product_link"))
        assertTrue(payload.get("product_link").isJsonNull)
        assertEquals("recipient", body.get("recipient_id").asString)
    }

    @Test fun summariesUseServerValuesAndKeepUnknownDistinctFromFree() {
        val summary = Gson().fromJson("""{
            "budget":"35.00","actual_spending":"12.00","projected_spending":"15.00",
            "remaining_projected":"20.00","status_counts":{"Idea":1,"Purchased":1}
        }""", ChristmasSummary::class.java)
        assertEquals("\$15.00", money(summary.projectedSpending))
        assertEquals("\$0.00", money("0.00"))
        assertEquals("Price missing", money(null))
        assertEquals(1, summary.statusCounts["Purchased"])
        assertNull(safeProductUrl("javascript:alert(1)"))
    }

    @Test fun sharedTextAndShoppingFiltersWorkAcrossRecipients() {
        assertEquals("https://shop.example/item", sharedProductUrl("Look at https://shop.example/item!"))
        assertNull(sharedProductUrl("No product URL"))
        val a = gift("a", "Book", "r1", "Mom", "Purchased")
        val b = gift("b", "Game", "r2", "Dad", "Idea")
        assertEquals(listOf(a), filterShopping(listOf(a, b), "book", "", "", ""))
        assertEquals(listOf(b), filterShopping(listOf(a, b), "", "r2", "Dad", "Idea"))
        assertTrue(filterShopping(listOf(a, b), "", "r1", "Dad", "").isEmpty())
    }

    private fun gift(id: String, name: String, recipient: String, giver: String, status: String) =
        ChristmasGift(id, name, status, recipient, "section", null, null, null, null,
            null, null, null, "Recipient", giver)
}
