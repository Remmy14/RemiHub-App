package com.alex.remihub.autographs

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT

class AutographsV2ContractTest {
    private val gson = Gson()

    @Test fun nullableLegacyAndV2FieldsRemainReadable() {
        val missing = gson.fromJson("""{"id":31,"helmet_id":"11111111-1111-4111-8111-111111111111","driver_id":"22222222-2222-4222-8222-222222222222","driver_name":"Alex Palou","image_path":"","helmet_view":"left","x_percent":0.4,"y_percent":0.7}""", ScopedAutograph::class.java)
        assertEquals(31, missing.id)
        assertNull(photoPath(missing.image_path))
        assertNull(missing.date_signed)
        assertNull(missing.notes)
        val history = gson.fromJson("""{"id":31,"helmet_id":"11111111-1111-4111-8111-111111111111","driver_id":"22222222-2222-4222-8222-222222222222","driver_name":"Alex Palou","image_path":"","image_url":null,"helmet_view":"left","x_percent":0.4,"y_percent":0.7,"helmet_year":2026,"helmet_name":"2026 Helmet"}""", DriverHistoryItem::class.java)
        assertNull(history.image_url)
        assertEquals(2026, history.helmet_year)
    }

    @Test fun scopedRequestSelectsExactlyOneDriverAndOptionalDate() {
        val existing = ScopedAutographCreate(driver_id = "22222222-2222-4222-8222-222222222222", helmet_view = "front", x_percent = .5, y_percent = .6)
        val existingJson = gson.toJsonTree(existing).asJsonObject
        assertEquals("22222222-2222-4222-8222-222222222222", existingJson.get("driver_id").asString)
        assertFalse(existingJson.has("driver_name"))
        assertFalse(existingJson.has("date_signed"))
        val newDriver = ScopedAutographCreate(driver_name = normalizedDriverName("  ALEX   PALOU  "), helmet_view = "right", x_percent = .1, y_percent = .2, date_signed = "2026-05-24")
        val newJson = gson.toJsonTree(newDriver).asJsonObject
        assertEquals("ALEX PALOU", newJson.get("driver_name").asString)
        assertFalse(newJson.has("driver_id"))
        assertEquals("2026-05-24", newJson.get("date_signed").asString)
        assertTrue(validSigningDate(""))
        assertTrue(validSigningDate("2026-05-24"))
        assertFalse(validSigningDate("2026-02-31"))
    }

    @Test fun fittedPhotoCoordinatesRespectLetterboxing() {
        val wide = fittedImage(280f, 280f, 400f, 200f)!!
        assertEquals(0f, wide.left)
        assertEquals(70f, wide.top)
        assertNull(wide.normalized(140f, 20f))
        assertEquals(Pair(.5, .5), wide.normalized(140f, 140f))
        assertEquals(Pair(140f, 140f), wide.point(.5, .5))
        val tall = fittedImage(300f, 150f, 100f, 200f)!!
        assertEquals(112.5f, tall.left)
        assertNull(tall.normalized(20f, 75f))
        assertEquals(Pair(.5, .5), tall.normalized(150f, 75f))
    }

    @Test fun historyKeepsSeparateSignaturesAndCollectionStatistics() {
        val rows = gson.fromJson("""[
            {"id":10,"helmet_id":"helmet-a","driver_id":"driver-a","driver_name":"Alex Palou","helmet_view":"front","x_percent":0.2,"y_percent":0.3,"helmet_year":2027,"helmet_name":"2027 Helmet","date_signed":null},
            {"id":11,"helmet_id":"helmet-a","driver_id":"driver-a","driver_name":"Alex Palou","helmet_view":"right","x_percent":0.7,"y_percent":0.8,"helmet_year":2027,"helmet_name":"2027 Helmet","date_signed":"2027-05-30"}
        ]""", Array<DriverHistoryItem>::class.java)
        assertEquals(listOf(10, 11), rows.map { it.id })
        assertEquals(1, rows.map { it.helmet_id }.distinct().size)
        assertNull(rows[0].date_signed)
        assertEquals("2027-05-30", rows[1].date_signed)
        val stats = gson.fromJson("""{"total_helmets":3,"total_signatures":34,"unique_signers":30}""", CollectionStats::class.java)
        assertEquals(3, stats.total_helmets)
        assertEquals(34, stats.total_signatures)
        assertEquals(30, stats.unique_signers)
    }

    @Test fun pickerKeepsLaunchDestinationAfterHelmetSwitchAndBlocksConcurrentTransfers() {
        val original = HelmetPhotoTarget("helmet-2027", "right", "/autographs/image/old.jpg")
        val other = HelmetPhotoTarget("helmet-2028", "front", null)
        val awaitingPicker = HelmetPhotoTransfer().start(original)!!
        // The visible selection changes while Android's gallery/camera activity is open.
        val nowSelectedHelmetId = other.helmetId
        assertNull(awaitingPicker.start(other))
        val (uploading, captured) = awaitingPicker.acceptPickerResult()!!
        assertEquals(original.helmetId, captured.helmetId)
        assertEquals("right", captured.view)
        assertNotEquals(nowSelectedHelmetId, captured.helmetId)
        assertNull(uploading.start(other))
        assertFalse(uploading.finish(captured).busy)
        assertFalse(awaitingPicker.cancelPicker().busy)
    }

    @Test fun autographPhotoPickerRejectsResultsAfterHelmetViewOrDraftChanges() {
        val target = AutographPhotoTarget("helmet-2027", "right", 4L)
        val waiting = AutographPhotoTransfer().start(target)!!
        assertNull(waiting.start(AutographPhotoTarget("helmet-2028", "front", 5L)))

        // Both gallery and camera results use the same captured target when returned.
        val (afterHelmetSwitch, acceptsOtherHelmet) = waiting.consume("helmet-2028", "right", 5L)
        assertFalse(acceptsOtherHelmet)
        assertFalse(afterHelmetSwitch.busy)
        assertFalse(waiting.consume("helmet-2027", "front", 5L).second)
        assertFalse(waiting.consume("helmet-2027", "right", 5L).second)
        assertTrue(waiting.consume("helmet-2027", "right", 4L).second)
        assertFalse(afterHelmetSwitch.consume("helmet-2027", "right", 4L).second)
    }

    @Test fun replacingPhotoInvalidatesPendingPlacementAndOldImageCannotBeSaved() {
        val oldImage = "/autographs/image/old.jpg"
        val newImage = "/autographs/image/new.jpg"
        val placement = PlacementImage("helmet-2027", "front", oldImage)
        val replacement = HelmetPhotoTarget("helmet-2027", "front", oldImage)
        assertTrue(placement.matches("helmet-2027", "front", oldImage))
        assertTrue(placement.invalidatedBy(replacement))
        assertFalse(placement.matches("helmet-2027", "front", newImage))
        assertFalse(placement.invalidatedBy(HelmetPhotoTarget("helmet-2028", "front", oldImage)))
        assertFalse(placement.invalidatedBy(HelmetPhotoTarget("helmet-2027", "left", oldImage)))
    }

    @Test fun retrofitRoutesMatchV2Contract() {
        val methods = AutographService::class.java.methods.associateBy { it.name }
        assertEquals("autographs/helmets", methods.getValue("helmets").getAnnotation(GET::class.java).value)
        assertEquals("autographs/helmets/{id}/autographs", methods.getValue("createAutograph").getAnnotation(POST::class.java).value)
        assertEquals("autographs/helmets/{id}/images/{view}", methods.getValue("uploadHelmetImage").getAnnotation(PUT::class.java).value)
        assertEquals("autographs/drivers/{id}/history", methods.getValue("history").getAnnotation(GET::class.java).value)
    }
}
