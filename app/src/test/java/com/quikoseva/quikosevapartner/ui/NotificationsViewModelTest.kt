package com.quikoseva.quikosevapartner.ui

import com.quikoseva.quikosevapartner.core.common.ApiJson
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import com.quikoseva.quikosevapartner.ui.screens.NotificationsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModelTest {
    private lateinit var server: MockWebServer
    private lateinit var vm: NotificationsViewModel

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = MockWebServer().also { it.start() }
        val api = Retrofit.Builder().baseUrl(server.url("/api/v1/")).client(OkHttpClient())
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType())).build().create(PartnerApi::class.java)
        vm = NotificationsViewModel(api)
    }

    @After fun tearDown() { server.shutdown(); Dispatchers.resetMain() }

    private fun json(code: Int, body: String) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    /** Retrofit completes on OkHttp's threads, so wait for the state to settle. */
    private fun await(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!condition() && System.currentTimeMillis() < end) Thread.sleep(10)
        assertTrue("timed out", condition())
    }

    private val list = """{"items":[{"id":"n1","title":"New request","body":"b","time":"2030-01-01T04:00:00.000Z","read":false,"target":"booking:b1"},{"id":"n2","title":"Old","body":"b","read":true}],"unread":1}"""

    @Test fun `load shows the server history and unread count`() {
        server.enqueue(json(200, list))
        vm.load()
        await { !vm.state.value.loading }
        val s = vm.state.value
        assertEquals(2, s.items.size); assertEquals(1, s.unread); assertFalse(s.loading)
    }

    @Test fun `a notification is only marked read after the server confirms`() {
        server.enqueue(json(200, list)); vm.load(); await { !vm.state.value.loading }
        server.enqueue(json(500, "{}"))
        vm.markRead("n1")
        await { vm.state.value.error != null }
        assertFalse(vm.state.value.items.first { it.id == "n1" }.read)
        assertNotNull(vm.state.value.error)
        server.enqueue(json(204, ""))
        vm.markRead("n1")
        await { vm.state.value.items.first { it.id == "n1" }.read }
        assertTrue(vm.state.value.items.first { it.id == "n1" }.read)
        assertEquals(0, vm.state.value.unread)
    }

    @Test fun `mark all read updates every item`() {
        server.enqueue(json(200, list)); vm.load(); await { !vm.state.value.loading }
        server.enqueue(json(204, ""))
        vm.markAllRead()
        await { vm.state.value.unread == 0 }
        assertTrue(vm.state.value.items.all { it.read }); assertEquals(0, vm.state.value.unread)
    }

    @Test fun `load failure keeps an error and no items`() {
        server.enqueue(json(401, "{}"))
        vm.load()
        await { !vm.state.value.loading }
        assertTrue(vm.state.value.items.isEmpty()); assertNotNull(vm.state.value.error); assertFalse(vm.state.value.loading)
    }
}
