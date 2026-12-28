package com.quikoseva.quikosevapartner.data.remote

import com.quikoseva.quikosevapartner.core.common.ApiJson
import com.quikoseva.quikosevapartner.core.common.AppException
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import com.quikoseva.quikosevapartner.domain.BookingStatus
import com.quikoseva.quikosevapartner.domain.PartnerPrincipal
import com.quikoseva.quikosevapartner.domain.PartnerRole
import com.quikoseva.quikosevapartner.domain.StatusUpdateResult
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** The repository against a fake server: the server's answer is the only thing that changes local state. */
class RemotePartnerBookingRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: RemotePartnerBookingRepository
    private val partner = PartnerPrincipal("p1", PartnerRole.PARTNER)

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val api = Retrofit.Builder().baseUrl(server.url("/api/v1/")).client(OkHttpClient())
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType())).build().create(PartnerApi::class.java)
        repo = RemotePartnerBookingRepository(api)
    }

    @After fun tearDown() { server.shutdown() }

    private fun json(code: Int, body: String) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    private fun booking(status: String, phone: String = "") =
        """{"id":"b1","reference":"QS-1","kind":"FREE_VISIT","assignedPartnerId":"","customerName":"Asha","serviceName":"Fan repair","status":"$status","visitDate":"2030-01-01","timeWindow":"09:00 AM - 10:00 AM","address":"Sector 5","customerPhone":"$phone","history":[{"status":"$status","at":"2030-01-01T04:00:00.000Z","note":""}],"createdAt":"2029-12-30T10:00:00.000Z"}"""

    private fun page(vararg items: String) = """{"items":[${items.joinToString(",")}],"page":0,"pageSize":100,"total":${items.size},"hasMore":false}"""

    @Test fun `refresh stores the bookings the server returned for this partner`() = runBlocking<Unit> {
        server.enqueue(json(200, page(booking("AWAITING_CONFIRMATION"))))
        repo.refresh(partner)
        val stored = repo.assignedBookings(partner).single()
        assertEquals("b1", stored.id)
        assertEquals("p1", stored.assignedPartnerId) // mapped to the signed-in partner
        assertEquals(BookingStatus.AWAITING_CONFIRMATION, stored.status)
        assertNull(stored.startOtp)
    }

    @Test fun `another principal sees nothing`() = runBlocking<Unit> {
        server.enqueue(json(200, page(booking("AWAITING_CONFIRMATION"))))
        repo.refresh(partner)
        assertTrue(repo.assignedBookings(PartnerPrincipal("p2", PartnerRole.PARTNER)).isEmpty())
        assertTrue(repo.assignedBookings(PartnerPrincipal("p1", PartnerRole.CUSTOMER)).isEmpty())
        assertTrue(repo.assignedBookings(null).isEmpty())
    }

    @Test fun `accept replaces local state with the server's booking`() = runBlocking<Unit> {
        server.enqueue(json(200, page(booking("AWAITING_CONFIRMATION"))))
        repo.refresh(partner)
        server.enqueue(json(200, booking("CONFIRMED", phone = "9876543210")))
        assertEquals(StatusUpdateResult.UPDATED, repo.changeStatus(partner, "b1", BookingStatus.CONFIRMED))
        assertTrue(server.takeRequest().path!!.contains("/partner/bookings?")) // the refresh
        val accept = server.takeRequest()
        assertTrue(accept.path!!.endsWith("/partner/bookings/b1/accept"))
        val stored = repo.assignedBooking(partner, "b1")!!
        assertEquals(BookingStatus.CONFIRMED, stored.status)
        assertEquals("9876543210", stored.customerPhone)
    }

    @Test fun `losing a contested request reports NOT_AVAILABLE and reloads`() = runBlocking<Unit> {
        server.enqueue(json(200, page(booking("AWAITING_CONFIRMATION"))))
        repo.refresh(partner)
        server.enqueue(json(409, """{"error":{"code":"BOOKING_ALREADY_TAKEN","message":"taken"}}"""))
        server.enqueue(json(200, page())) // the reload: the request is no longer offered
        assertEquals(StatusUpdateResult.NOT_AVAILABLE, repo.changeStatus(partner, "b1", BookingStatus.CONFIRMED))
        assertTrue(repo.assignedBookings(partner).isEmpty())
    }

    @Test fun `reject sends the reason and later statuses use the status endpoint`() = runBlocking<Unit> {
        server.enqueue(json(200, page(booking("AWAITING_CONFIRMATION"), booking("CONFIRMED").replace("\"b1\"", "\"b2\""))))
        repo.refresh(partner); server.takeRequest()
        server.enqueue(json(200, booking("REJECTED")))
        assertEquals(StatusUpdateResult.UPDATED, repo.changeStatus(partner, "b1", BookingStatus.REJECTED, "Outside my service area"))
        val reject = server.takeRequest()
        assertTrue(reject.path!!.endsWith("/partner/bookings/b1/reject"))
        assertTrue(reject.body.readUtf8().contains("Outside my service area"))

        server.enqueue(json(200, booking("ON_THE_WAY").replace("\"b1\"", "\"b2\"")))
        assertEquals(StatusUpdateResult.UPDATED, repo.changeStatus(partner, "b2", BookingStatus.ON_THE_WAY))
        val status = server.takeRequest()
        assertTrue(status.path!!.endsWith("/partner/bookings/b2/status"))
        assertTrue(status.body.readUtf8().contains("ON_THE_WAY"))
    }

    @Test fun `server side invalid transition maps to INVALID_TRANSITION`() = runBlocking<Unit> {
        server.enqueue(json(200, page(booking("CONFIRMED"))))
        repo.refresh(partner)
        server.enqueue(json(409, """{"error":{"code":"INVALID_TRANSITION","message":"no"}}"""))
        server.enqueue(json(200, page(booking("CONFIRMED"))))
        assertEquals(StatusUpdateResult.INVALID_TRANSITION, repo.changeStatus(partner, "b1", BookingStatus.ARRIVED))
    }

    @Test fun `network failure leaves the booking unchanged and is reported`() = runBlocking<Unit> {
        server.enqueue(json(200, page(booking("AWAITING_CONFIRMATION"))))
        repo.refresh(partner)
        server.shutdown()
        try {
            repo.changeStatus(partner, "b1", BookingStatus.CONFIRMED)
            fail("expected NoInternet")
        } catch (e: AppException.NoInternet) {
            // expected
        }
        assertEquals(BookingStatus.AWAITING_CONFIRMATION, repo.assignedBooking(partner, "b1")!!.status)
    }

    @Test fun `unknown bookings and non-partner principals never reach the server`() = runBlocking<Unit> {
        assertEquals(StatusUpdateResult.NOT_AVAILABLE, repo.changeStatus(partner, "missing", BookingStatus.CONFIRMED))
        assertEquals(StatusUpdateResult.NOT_AVAILABLE, repo.changeStatus(null, "b1", BookingStatus.CONFIRMED))
        assertEquals(0, server.requestCount)
    }

    @Test fun `clear forgets everything`() = runBlocking<Unit> {
        server.enqueue(json(200, page(booking("AWAITING_CONFIRMATION"))))
        repo.refresh(partner)
        repo.clear()
        assertTrue(repo.allBookings.value.isEmpty())
    }
}
