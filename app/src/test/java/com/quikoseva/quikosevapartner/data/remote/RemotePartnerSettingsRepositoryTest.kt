package com.quikoseva.quikosevapartner.data.remote

import com.quikoseva.quikosevapartner.core.common.ApiJson
import com.quikoseva.quikosevapartner.core.common.AppException
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import com.quikoseva.quikosevapartner.data.remote.dto.AreaRequest
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** The repository against a fake server: the server's answer is the only thing that changes local state. */
class RemotePartnerSettingsRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: RemotePartnerSettingsRepository

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val api = Retrofit.Builder().baseUrl(server.url("/api/v1/")).client(OkHttpClient())
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType())).build().create(PartnerApi::class.java)
        repo = RemotePartnerSettingsRepository(api)
    }

    @After fun tearDown() { server.shutdown() }

    private fun json(code: Int, body: String) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    @Test fun loginUsesServerRadiusEvenBeforeFirstRefresh() = runBlocking {
        server.enqueue(json(200, """{"serviceRadiusKm":37}"""))
        server.enqueue(json(200, """{"serviceAreaLabel":"25.338,82.156","serviceRadiusKm":37}"""))
        repo.updateLoginLocation(25.338, 82.156)
        assertEquals("GET", server.takeRequest().method)
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        assertEquals("/api/v1/partner/settings/service-area", put.path)
        val area = ApiJson.decodeFromString(AreaRequest.serializer(), put.body.readUtf8())
        assertEquals(AreaRequest("25.338,82.156", 37, 25.338, 82.156), area)
        assertEquals(37, repo.settings.value.serviceRadiusKm)
        assertEquals("25.338,82.156", repo.settings.value.serviceAreaLabel)
    }

    @Test fun failedReadDoesNotOverwriteBaseWithDefaultRadius() = runBlocking {
        server.enqueue(json(403, """{"message":"Access denied"}"""))
        server.enqueue(json(403, """{"message":"Access denied"}"""))
        try {
            repo.updateLoginLocation(25.338, 82.156)
            fail("Expected a server error")
        } catch (_: AppException) {
            assertTrue(repo.settings.value.serviceAreaLabel.isBlank())
            repeat(server.requestCount) { assertEquals("GET", server.takeRequest().method) }
        }
    }
}
