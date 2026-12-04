package com.alex.remihub.agent

import android.graphics.Bitmap
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import coil.ImageLoader
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class AgentSavedImagesTest {
    @get:Rule val compose = createComposeRule()

    @Test fun rendersPrivateAttachmentThroughAuthenticatedLoader() {
        val output = ByteArrayOutputStream()
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, output)
        val calls = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("Authorization", "Bearer test-admin-token").build())
        }).addInterceptor(Interceptor { chain ->
            val request = chain.request()
            assertEquals("/agent/attachments/image-1", request.url.encodedPath)
            assertEquals("Bearer test-admin-token", request.header("Authorization"))
            calls.incrementAndGet()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body(output.toByteArray().toResponseBody("image/png".toMediaType())).build()
        }).build()
        val loader = ImageLoader.Builder(InstrumentationRegistry.getInstrumentation().targetContext)
            .okHttpClient(client).build()
        compose.setContent {
            AgentSavedImages(listOf(AgentAttachment("image-1", "image/png", 1, 1, output.size().toLong(), "digest")), loader)
        }
        compose.waitUntil(5_000) { calls.get() > 0 }
        compose.onNodeWithContentDescription("Attached image, 1 by 1 pixels").assertExists()
    }
}
