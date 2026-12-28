package com.quikoseva.quikosevapartner.data.remote

import com.quikoseva.quikosevapartner.core.common.ApiJson
import com.quikoseva.quikosevapartner.core.common.AppException
import com.quikoseva.quikosevapartner.core.network.ApiOrigin
import com.quikoseva.quikosevapartner.core.network.AuthInterceptor
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import com.quikoseva.quikosevapartner.core.network.SessionEvents
import com.quikoseva.quikosevapartner.core.network.TokenAuthenticator
import com.quikoseva.quikosevapartner.core.security.SessionTokens
import com.quikoseva.quikosevapartner.core.security.Tokens
import com.quikoseva.quikosevapartner.data.remote.dto.GoogleLoginRequest
import com.quikoseva.quikosevapartner.data.remote.dto.LogoutRequest
import com.quikoseva.quikosevapartner.data.remote.dto.RefreshRequest
import com.quikoseva.quikosevapartner.data.remote.dto.RejectRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Exercises the real Retrofit/OkHttp stack (interceptor, authenticator, error mapping) against a local server. */
class NetworkLayerTest {
    private class FakeTokens(var tokens: Tokens?) : SessionTokens {
        var cleared = false
        override suspend fun load() = tokens
        override suspend fun save(tokens: Tokens) { this.tokens = tokens }
        override suspend fun clear() { tokens = null; cleared = true }
    }

    private lateinit var server: MockWebServer
    private lateinit var tokens: FakeTokens
    private lateinit var events: SessionEvents
    private lateinit var api: PartnerApi

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        tokens = FakeTokens(Tokens("access-1", "refresh-1", System.currentTimeMillis() + 60_000))
        events = SessionEvents()
        lateinit var holder: PartnerApi
        val authenticator = TokenAuthenticator(tokens, dagger.Lazy { holder }, events)
        val client = OkHttpClient.Builder()
            .callTimeout(5, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false) // same as production
            .addInterceptor(AuthInterceptor(tokens))
            .authenticator(authenticator)
            .build()
        holder = Retrofit.Builder().baseUrl(server.url("/api/v1/")).client(client)
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType())).build().create(PartnerApi::class.java)
        api = holder
    }

    @After fun tearDown() { server.shutdown() }

    private fun json(code: Int, body: String) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    private val tokenJson = """{"accessToken":"access-2","refreshToken":"refresh-2","expiresInSeconds":900}"""
    private val emptyPage = """{"items":[],"page":0,"pageSize":100,"total":0,"hasMore":false}"""

    @Test fun `partner Google login sends Firebase token without a stale bearer`() = runBlocking<Unit> {
        server.enqueue(json(200, """{"accessToken":"new","refreshToken":"next","expiresInSeconds":900,"user":{"id":"p1","role":"partner"}}"""))
        val auth = api.googleLogin(GoogleLoginRequest("firebase-test-token", "Test phone", "android"))
        val request = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("POST", request.method)
        assertEquals("/api/v1/auth/partner/google", request.path)
        assertNull(request.getHeader("Authorization"))
        assertEquals(
            ApiJson.parseToJsonElement("""{"idToken":"firebase-test-token","deviceName":"Test phone","platform":"android"}"""),
            ApiJson.parseToJsonElement(request.body.readUtf8())
        )
        assertEquals("partner", auth.user.role)
        assertEquals("new", auth.accessToken)
    }

    @Test fun `bearer token is added to normal calls`() = runBlocking<Unit> {
        server.enqueue(json(200, emptyPage))
        api.bookings()
        assertEquals("Bearer access-1", server.takeRequest().getHeader("Authorization"))
    }

    @Test fun `logout carries the token but refresh and login do not`() = runBlocking<Unit> {
        server.enqueue(json(204, "")); server.enqueue(json(200, tokenJson))
        api.logout(LogoutRequest())
        api.refresh(RefreshRequest("refresh-1"))
        assertEquals("Bearer access-1", server.takeRequest().getHeader("Authorization"))
        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test fun `expired access token is refreshed once and the call retried with the new token`() = runBlocking<Unit> {
        server.enqueue(json(401, """{"error":{"code":"UNAUTHORIZED","message":"expired"}}"""))
        server.enqueue(json(200, tokenJson))
        server.enqueue(json(200, emptyPage))
        api.bookings()
        assertEquals("Bearer access-1", server.takeRequest().getHeader("Authorization"))
        val refresh = server.takeRequest()
        assertTrue(refresh.path!!.endsWith("/auth/refresh")); assertNull(refresh.getHeader("Authorization"))
        assertTrue(refresh.body.readUtf8().contains("refresh-1"))
        assertEquals("Bearer access-2", server.takeRequest().getHeader("Authorization"))
        assertEquals("refresh-2", tokens.tokens!!.refresh) // rotated refresh token is stored
    }

    @Test fun `rejected refresh token ends the session and notifies the app`() = runBlocking<Unit> {
        val seen = AtomicInteger()
        val job = launch(Dispatchers.Unconfined) { events.expired.collect { seen.incrementAndGet() } }
        server.enqueue(json(401, """{"error":{"code":"UNAUTHORIZED","message":"expired"}}"""))
        server.enqueue(json(401, """{"error":{"code":"REFRESH_REUSED","message":"revoked"}}"""))
        val r = apiCall { api.bookings() }
        assertTrue(r.exceptionOrNull() is AppException.SessionExpired)
        assertTrue(tokens.cleared)
        assertEquals(1, seen.get())
        assertEquals(2, server.requestCount) // no refresh loop
        job.cancel()
    }

    @Test fun `network failure during refresh keeps the session`() = runBlocking<Unit> {
        server.enqueue(json(401, "{}"))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        apiCall { api.bookings() }
        assertFalse(tokens.cleared)
        assertNotNull(tokens.tokens)
    }

    @Test fun `calls without a token are never refreshed`() = runBlocking<Unit> {
        tokens.tokens = null
        server.enqueue(json(401, "{}"))
        val r = apiCall { api.bookings() }
        assertTrue(r.exceptionOrNull() is AppException.SessionExpired)
        assertEquals(1, server.requestCount)
    }

    @Test fun `error responses map to typed exceptions with server messages`() = runBlocking<Unit> {
        server.enqueue(json(403, """{"error":{"code":"PARTNER_NOT_ALLOWED","message":"This account is not allowed."}}"""))
        val forbidden = apiCall { api.profileLikeCall() }.exceptionOrNull()
        assertTrue(forbidden is AppException.Forbidden)

        server.enqueue(json(409, """{"error":{"code":"BOOKING_ALREADY_TAKEN","message":"Another partner took it."}}"""))
        val conflict = apiCall { api.accept("b1") }.exceptionOrNull()
        assertTrue(conflict is AppException.Conflict)
        assertEquals("Another partner took it.", conflict!!.message)

        server.enqueue(json(422, """{"error":{"code":"VALIDATION_ERROR","message":"Validation failed","details":[{"field":"reason","message":"reason is required"}]}}"""))
        val validation = apiCall { api.reject("b1", RejectRequest("")) }.exceptionOrNull()
        assertTrue(validation is AppException.Validation)
        assertEquals("Reason is required", validation!!.message)

        server.enqueue(json(404, """{"error":{"code":"NOT_FOUND","message":"Booking not found"}}"""))
        assertTrue(apiCall { api.booking("x") }.exceptionOrNull() is AppException.NotFound)
        server.enqueue(json(429, """{"error":{"code":"RATE_LIMITED","message":"Too many requests"}}"""))
        assertTrue(apiCall { api.booking("x") }.exceptionOrNull() is AppException.Server)
        server.enqueue(json(500, "<html>boom</html>"))
        assertTrue(apiCall { api.booking("x") }.exceptionOrNull() is AppException.Server)
    }

    @Test fun `reads are retried on server errors but writes are not`() = runBlocking<Unit> {
        server.enqueue(json(503, "{}")); server.enqueue(json(200, emptyPage))
        assertTrue(apiCall(retries = 1) { api.bookings() }.isSuccess)
        assertEquals(2, server.requestCount)
        server.enqueue(json(503, "{}")); server.enqueue(json(200, "{}"))
        assertTrue(apiCall { api.accept("b1") }.exceptionOrNull() is AppException.Server)
        assertEquals(3, server.requestCount)
    }

    @Test fun `an unreachable server maps to NoInternet`() = runBlocking<Unit> {
        server.shutdown()
        assertTrue(apiCall { api.bookings() }.exceptionOrNull() is AppException.NoInternet)
    }

    @Test fun `unknown response fields do not break parsing`() = runBlocking<Unit> {
        server.enqueue(json(200, """{"items":[{"id":"b1","brandNewField":42,"customerName":"Asha","status":"AWAITING_CONFIRMATION"}],"hasMore":false}"""))
        assertEquals("Asha", api.bookings().items.single().customerName)
    }

    @Test fun `relative upload urls resolve against the api origin`() {
        assertEquals("http://10.0.2.2:4000/uploads/a.jpg", ApiOrigin.resolve("/uploads/a.jpg", "http://10.0.2.2:4000/api/v1/"))
        assertEquals("https://api.example.com/uploads/a.jpg", ApiOrigin.resolve("/uploads/a.jpg", "https://api.example.com/api/v1/"))
        assertEquals("https://cdn.example.com/a.jpg", ApiOrigin.resolve("https://cdn.example.com/a.jpg", "https://api.example.com/api/v1/"))
    }

    private suspend fun PartnerApi.profileLikeCall() = settings()
}
