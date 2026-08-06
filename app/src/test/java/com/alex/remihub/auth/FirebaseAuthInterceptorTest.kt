package com.alex.remihub.auth

import okhttp3.Call
import okhttp3.Connection
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

class FirebaseAuthInterceptorTest {
    @Test
    fun publicRaceGetDoesNotRequestTokenOrAttachAuthorizationHeader() {
        val tokenProvider = RecordingTokenProvider(hasUser = false)
        val chain = RecordingChain(
            request = request("GET", "/race/getPools")
        )

        val response = FirebaseAuthInterceptor(tokenProvider).intercept(chain)

        assertEquals(200, response.code)
        assertEquals(0, tokenProvider.tokenRequests.size)
        assertEquals(1, chain.proceededRequests.size)
        assertNull(chain.proceededRequests.single().header("Authorization"))
    }

    @Test
    fun protectedRacePostRequestsTokenAndAttachesAuthorizationHeader() {
        val tokenProvider = RecordingTokenProvider(
            hasUser = true,
            tokens = ArrayDeque(listOf("current-token"))
        )
        val chain = RecordingChain(
            request = request("POST", "/race/createPool")
        )

        val response = FirebaseAuthInterceptor(tokenProvider).intercept(chain)

        assertEquals(200, response.code)
        assertEquals(listOf(false), tokenProvider.tokenRequests)
        assertEquals("Bearer current-token", chain.proceededRequests.single().header("Authorization"))
    }

    @Test
    fun signedOutProtectedRequestIsNotSent() {
        val tokenProvider = RecordingTokenProvider(hasUser = false)
        val chain = RecordingChain(
            request = request("POST", "/race/createPool")
        )

        val error = assertThrows(IOException::class.java) {
            FirebaseAuthInterceptor(tokenProvider).intercept(chain)
        }

        assertEquals("RemiHub authentication is required", error.message)
        assertEquals(0, tokenProvider.tokenRequests.size)
        assertEquals(0, chain.proceededRequests.size)
    }

    @Test
    fun failedTokenProtectedRequestIsNotSent() {
        val tokenProvider = RecordingTokenProvider(
            hasUser = true,
            tokens = ArrayDeque(listOf(null))
        )
        val chain = RecordingChain(
            request = request("POST", "/race/createPool")
        )

        val error = assertThrows(IOException::class.java) {
            FirebaseAuthInterceptor(tokenProvider).intercept(chain)
        }

        assertEquals("Unable to obtain a Firebase authentication token", error.message)
        assertEquals(listOf(false), tokenProvider.tokenRequests)
        assertEquals(0, chain.proceededRequests.size)
    }

    @Test
    fun unauthorizedProtectedRequestRefreshesTokenAndRetries() {
        val tokenProvider = RecordingTokenProvider(
            hasUser = true,
            tokens = ArrayDeque(listOf("stale-token", "fresh-token"))
        )
        val chain = RecordingChain(
            request = request("POST", "/race/startRace"),
            responseCodes = ArrayDeque(listOf(401, 200))
        )

        val response = FirebaseAuthInterceptor(tokenProvider).intercept(chain)

        assertEquals(200, response.code)
        assertEquals(listOf(false, true), tokenProvider.tokenRequests)
        assertEquals(2, chain.proceededRequests.size)
        assertEquals("Bearer stale-token", chain.proceededRequests[0].header("Authorization"))
        assertEquals("Bearer fresh-token", chain.proceededRequests[1].header("Authorization"))
    }

    @Test
    fun forbiddenProtectedRequestUsesEstablishedHttpResponseHandling() {
        val tokenProvider = RecordingTokenProvider(
            hasUser = true,
            tokens = ArrayDeque(listOf("current-token"))
        )
        val chain = RecordingChain(
            request = request("POST", "/race/stopRace"),
            responseCodes = ArrayDeque(listOf(403))
        )

        val response = FirebaseAuthInterceptor(tokenProvider).intercept(chain)

        assertEquals(403, response.code)
        assertEquals(listOf(false), tokenProvider.tokenRequests)
        assertEquals(1, chain.proceededRequests.size)
        assertEquals("Bearer current-token", chain.proceededRequests.single().header("Authorization"))
    }

    private fun request(method: String, path: String): Request {
        val body = if (method == "GET") null else "".toRequestBody()
        return Request.Builder()
            .url("https://remihub.example$path")
            .method(method, body)
            .build()
    }

    private class RecordingTokenProvider(
        private val hasUser: Boolean,
        private val tokens: ArrayDeque<String?> = ArrayDeque()
    ) : AuthTokenProvider {
        val tokenRequests = mutableListOf<Boolean>()

        override fun hasSignedInUser(): Boolean = hasUser

        override fun getIdToken(forceRefresh: Boolean): String? {
            tokenRequests += forceRefresh
            return tokens.removeFirstOrNull()
        }
    }

    private class RecordingChain(
        private val request: Request,
        private val responseCodes: ArrayDeque<Int> = ArrayDeque(listOf(200))
    ) : Interceptor.Chain {
        val proceededRequests = mutableListOf<Request>()

        override fun request(): Request = request

        override fun proceed(request: Request): Response {
            proceededRequests += request
            val code = responseCodes.removeFirstOrNull() ?: 200
            return Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("HTTP $code")
                .body("".toResponseBody())
                .build()
        }

        override fun connection(): Connection? = null

        override fun call(): Call = OkHttpClient().newCall(request)

        override fun connectTimeoutMillis(): Int = 0

        override fun withConnectTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this

        override fun readTimeoutMillis(): Int = 0

        override fun withReadTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this

        override fun writeTimeoutMillis(): Int = 0

        override fun withWriteTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
    }
}
