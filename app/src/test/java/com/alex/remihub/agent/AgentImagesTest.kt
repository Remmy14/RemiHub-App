package com.alex.remihub.agent

import com.alex.remihub.auth.AuthRequestPolicy
import com.google.gson.Gson
import okhttp3.MultipartBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.http.Multipart
import retrofit2.http.Part

class AgentImagesTest {
    private val gson = Gson()

    private fun png(width: Int = 1, height: Int = 1, animated: Boolean = false): ByteArray {
        val bytes = ByteArray(if (animated) 45 else 33)
        byteArrayOf(137.toByte(), 80, 78, 71, 13, 10, 26, 10).copyInto(bytes)
        bytes[11] = 13
        "IHDR".toByteArray().copyInto(bytes, 12)
        bytes[16] = (width ushr 24).toByte(); bytes[17] = (width ushr 16).toByte()
        bytes[18] = (width ushr 8).toByte(); bytes[19] = width.toByte()
        bytes[20] = (height ushr 24).toByte(); bytes[21] = (height ushr 16).toByte()
        bytes[22] = (height ushr 8).toByte(); bytes[23] = height.toByte()
        bytes[24] = 8
        if (animated) "acTL".toByteArray().copyInto(bytes, 37)
        return bytes
    }

    @Test fun validatesTypeAnimationAndLimits() {
        assertEquals("image/png", validateAgentImage(png(), "image/png"))
        assertThrows(IllegalArgumentException::class.java) {
            validateAgentImage(png().also { it[24] = 16 }, "image/png")
        }
        assertThrows(IllegalArgumentException::class.java) { validateAgentImage(png(), "image/jpeg") }
        assertThrows(IllegalArgumentException::class.java) { validateAgentImage(png(animated = true), "image/png") }
        assertThrows(IllegalArgumentException::class.java) { validateAgentImage(png(width = 4097), "image/png") }
        assertThrows(IllegalArgumentException::class.java) { validateAgentImage(png(4000, 4001), "image/png") }
        assertThrows(IllegalArgumentException::class.java) { validateAgentImage(ByteArray(8) { 71 }, "image/gif") }
        assertThrows(IllegalArgumentException::class.java) { validateAgentImage(ByteArray(AGENT_MAX_IMAGE_BYTES + 1), "image/png") }
        val one = AgentSelectedImage(png(), "image/png", "one")
        assertThrows(IllegalArgumentException::class.java) { validateAgentSelection(List(6) { one }) }
        val large = AgentSelectedImage(ByteArray(AGENT_MAX_IMAGE_BYTES).also { png().copyInto(it) }, "image/png", "large")
        assertThrows(IllegalArgumentException::class.java) { validateAgentSelection(List(4) { large }) }
        val animatedWebp = ByteArray(30)
        "RIFF".toByteArray().copyInto(animatedWebp)
        "WEBP".toByteArray().copyInto(animatedWebp, 8)
        "VP8X".toByteArray().copyInto(animatedWebp, 12)
        animatedWebp[16] = 10
        animatedWebp[20] = 2
        assertThrows(IllegalArgumentException::class.java) { validateAgentImage(animatedWebp, "image/webp") }
    }

    @Test fun multipartNamesAndJsonStayAlignedWithTextOnly() {
        val write = AgentBacklogWrite("Title", "  Instruction\n", BacklogPriority.LOW)
        val textJson = gson.toJson(write)
        assertFalse(textJson.contains("replace_images"))
        val request = agentRequestPart(gson, write)
        val buffer = Buffer()
        request.writeTo(buffer)
        assertEquals(textJson, buffer.readUtf8())
        val parts = agentImageParts(listOf(AgentSelectedImage(png(), "image/png", "one")))
        assertEquals(1, parts.size)
        assertTrue(parts[0].headers.toString().contains("name=\"images\""))
        val method = AgentService::class.java.methods.single { it.name == "createBacklogItemWithImages" }
        assertTrue(method.isAnnotationPresent(Multipart::class.java))
        assertEquals("request", method.parameterAnnotations[0].filterIsInstance<Part>().single().value)
        val replacement = gson.toJson(write.copy(replaceImages = true))
        assertTrue(replacement.contains("\"replace_images\":true"))
        assertFalse(backlogUsesMultipart("draft", emptyList(), false))
        assertTrue(backlogUsesMultipart("draft", emptyList(), true))
        assertTrue(backlogUsesMultipart(null, listOf(AgentSelectedImage(png(), "image/png", "one")), false))
        assertThrows(IllegalArgumentException::class.java) {
            backlogUsesMultipart("draft", listOf(AgentSelectedImage(png(), "image/png", "one")), false)
        }
        assertEquals(0, agentImageParts(emptyList()).size)
    }

    @Test fun draftImageChangesAreExplicitAndMetadataIsReadOnly() {
        val attachment = AgentAttachment("image-1", "image/png", 1, 1, 33, "digest")
        val saved = BacklogEditor(id = "draft", title = "Title", prompt = "Instruction",
            attachments = listOf(attachment))
        assertFalse(AgentBacklogUiState(editor = saved, savedEditor = saved).dirty)
        val replacement = saved.copy(imageMode = "replace", images = listOf(AgentSelectedImage(png(), "image/png", "one")))
        assertTrue(AgentBacklogUiState(editor = replacement, savedEditor = saved).dirty)
        val removal = saved.copy(imageMode = "remove")
        assertTrue(AgentBacklogUiState(editor = removal, savedEditor = saved).dirty)
        assertEquals(emptyList<AgentSelectedImage>(), BacklogEditor().images)
        assertEquals("preserve", BacklogEditor().imageMode)
        val message = gson.fromJson("""{"id":"message","content":"Instruction","attachments":[{"id":"image-1","content_type":"image/png","width":1,"height":1,"byte_size":33,"sha256":"digest"}]}""",
            AgentMessage::class.java)
        assertEquals("image-1", message.attachments.orEmpty().single().id)
    }

    @Test fun privateAttachmentPathRequiresAuthentication() {
        val path = agentAttachmentPath("id/one")
        assertEquals("/agent/attachments/id%2Fone", path)
        assertFalse(AuthRequestPolicy.isPublicRequest("GET", path))
    }
}
