package com.quikoseva.quikosevapartner.core.appcontrol

import com.quikoseva.quikosevapartner.core.common.ApiJson
import com.quikoseva.quikosevapartner.core.network.AppControlInterceptor
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import com.quikoseva.quikosevapartner.data.remote.dto.AppConfigDto
import com.quikoseva.quikosevapartner.data.remote.dto.MaintenanceDto
import com.quikoseva.quikosevapartner.data.remote.dto.UpdateDto
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class AppControlTest {
    private lateinit var server: MockWebServer
    private lateinit var control: AppControl
    private lateinit var api: PartnerApi

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        control = AppControl()
        val client = OkHttpClient.Builder().addInterceptor(AppControlInterceptor(control, 7)).build()
        api = Retrofit.Builder().baseUrl(server.url("/api/v1/")).client(client)
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType())).build().create(PartnerApi::class.java)
    }

    @After fun tearDown() { server.shutdown() }

    private fun json(code: Int, body: String) = MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    @Test fun `every request identifies the partner app and build`() = runBlocking {
        server.enqueue(json(200, """{"maintenance":{"active":false,"message":"m"},"update":{"required":false,"message":"u","storeUrl":""}}"""))
        api.appConfig(versionCode = 7)
        val request = server.takeRequest()
        assertEquals("partner", request.getHeader("X-App"))
        assertEquals("7", request.getHeader("X-App-Version"))
        assertEquals("/api/v1/app-config?app=partner&versionCode=7", request.path)
    }

    @Test fun `a maintenance answer from any call blocks the app with the admin message`() = runBlocking {
        server.enqueue(json(503, """{"error":{"code":"MAINTENANCE_MODE","message":"Back at 6 PM"}}"""))
        try { api.me(); error("expected failure") } catch (e: HttpException) { assertEquals(503, e.code()) }
        assertEquals(AppGate.Maintenance("Back at 6 PM"), control.gate.value)
    }

    @Test fun `an update required answer carries the store link`() = runBlocking {
        server.enqueue(json(426, """{"error":{"code":"UPDATE_REQUIRED","message":"Please update","details":{"storeUrl":"https://play.google.com/x","minVersionCode":9}}}"""))
        try { api.me(); error("expected failure") } catch (e: HttpException) { assertEquals(426, e.code()) }
        assertEquals(AppGate.UpdateRequired("Please update", "https://play.google.com/x"), control.gate.value)
    }

    @Test fun `an unrelated 503 does not lock the app`() = runBlocking {
        server.enqueue(json(503, """{"error":{"code":"UPSTREAM","message":"down"}}"""))
        try { api.me() } catch (_: HttpException) {}
        assertTrue(control.gate.value is AppGate.Open)
    }

    @Test fun `app config toggles the gate and maintenance wins over update`() {
        control.apply(AppConfigDto(update = UpdateDto(required = true, message = "u", storeUrl = "s")))
        assertEquals(AppGate.UpdateRequired("u", "s"), control.gate.value)
        control.apply(AppConfigDto(MaintenanceDto(true, "m"), UpdateDto(required = true, message = "u", storeUrl = "s")))
        assertEquals(AppGate.Maintenance("m"), control.gate.value)
        control.apply(AppConfigDto())
        assertTrue(control.gate.value is AppGate.Open)
    }
}
