package com.alex.remihub.christmas

import com.alex.remihub.settings.EnrolledUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChristmasPurchaserTest {
    private fun member(id: String, name: String?, email: String) =
        EnrolledUser(id, "firebase-$id", email, name, "member", true, listOf("christmas"), null)

    @Test fun chooserUsesNamesAndEmailsButSendsIds() {
        val members = listOf(member("me", "Alex", "alex@example.test"),
            member("other", null, "other@example.test"))
        assertEquals("Alex", purchaserLabel("me", "me", members))
        assertEquals("other@example.test", purchaserLabel("other", "me", members))
        assertEquals(listOf("", "me", "other"), purchaserChoices("me", null, members))
        assertTrue(christmasBody("purchased_by_user_id" to "other").get("purchased_by_user_id").asString == "other")
        assertTrue(christmasBody("purchased_by_user_id" to null).get("purchased_by_user_id").isJsonNull)
    }

    @Test fun limitedAccessKeepsMeClearAndExistingAssignmentWithoutExposingAnId() {
        val choices = purchaserChoices("me", "saved", emptyList())
        assertEquals(listOf("", "me", "saved"), choices)
        assertEquals("Me", purchaserLabel("me", "me", emptyList()))
        assertEquals("Unassigned", purchaserLabel("", "me", emptyList()))
        assertEquals("Saved purchaser (name unavailable)", purchaserLabel("saved", "me", emptyList()))
        assertFalse(purchaserLabel("saved", "me", emptyList()) == "saved")
    }

    @Test fun delayedAdminListCannotPopulateMemberOrLaterSession() {
        assertTrue(mayApplyPurchaserMembers("me", 1, "me", 1, true))
        assertFalse(mayApplyPurchaserMembers("me", 1, "me", 2, false))
        assertFalse(mayApplyPurchaserMembers("me", 1, "me", 3, true))
        assertFalse(mayApplyPurchaserMembers("me", 1, "other", 2, true))
    }
}
