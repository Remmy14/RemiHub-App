package com.alex.remihub.common

import com.alex.remihub.BuildConfig
import com.alex.remihub.agent.AgentService
import com.alex.remihub.agent.agentAttachmentPath
import com.alex.remihub.appupdate.AppUpdateService
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class ProductionApiOriginTest {
    @Test
    fun retrofitEndpointsAndDownloadUrlUseGradleProvidedOrigin() = runBlocking {
        assertEquals("https://hub.remillard.xyz/", BuildConfig.BASE_URL)

        val requestedUrls = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requestedUrls += request.url.toString()
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"success":true,"data":{"download_url":"/app-update/download/42"}}""".toResponseBody())
                .build()
        }.build()
        val retrofit = Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        val release = retrofit.create(AppUpdateService::class.java).getLatestRelease("android").data
        retrofit.create(AgentService::class.java).attachment("image one")

        assertEquals(
            listOf(
                "https://hub.remillard.xyz/app-update/latest?platform=android",
                "https://hub.remillard.xyz/agent/attachments/image%20one"
            ),
            requestedUrls
        )

        val downloadRequest = Request.Builder()
            .url(BuildConfig.BASE_URL.trimEnd('/') + "/" + release.download_url.trimStart('/'))
            .build()
        assertEquals("https://hub.remillard.xyz/app-update/download/42", downloadRequest.url.toString())
        assertEquals(
            "https://hub.remillard.xyz/agent/attachments/image%20one",
            BuildConfig.BASE_URL.trimEnd('/') + agentAttachmentPath("image one")
        )
    }
}
