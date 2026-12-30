package com.quikoseva.quikosevapartner.core.network

import com.quikoseva.quikosevapartner.BuildConfig
import com.quikoseva.quikosevapartner.core.appcontrol.AppControl
import com.quikoseva.quikosevapartner.core.security.SessionTokens
import com.quikoseva.quikosevapartner.core.security.Tokens
import com.quikoseva.quikosevapartner.data.remote.dto.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The QuikoSeva REST API as used by the partner app (`BuildConfig.API_BASE_URL`, e.g. `.../api/v1/`). Every call
 * except sign-in and refresh carries the partner's bearer token; the server decides what the partner may see.
 */
interface PartnerApi {
    // ---- app control (public) ----
    @GET("app-config") suspend fun appConfig(@Query("app") app: String = "partner", @Query("versionCode") versionCode: Int = BuildConfig.VERSION_CODE): AppConfigDto

    // ---- auth ----
    @POST("auth/partner/google") suspend fun googleLogin(@Body body: GoogleLoginRequest): AuthResponse
    @POST("auth/refresh") suspend fun refresh(@Body body: RefreshRequest): TokenResponse
    @POST("auth/logout") suspend fun logout(@Body body: LogoutRequest)
    @GET("me") suspend fun me(): UserDto

    // ---- bookings ----
    @GET("partner/bookings") suspend fun bookings(
        @Query("page") page: Int = 0,
        @Query("pageSize") pageSize: Int = 100,
    ): PageDto<PartnerBookingDto>
    @GET("partner/bookings/{id}") suspend fun booking(@Path("id") id: String): PartnerBookingDto
    @POST("partner/bookings/{id}/accept") suspend fun accept(@Path("id") id: String): PartnerBookingDto
    @POST("partner/bookings/{id}/reject") suspend fun reject(@Path("id") id: String, @Body body: RejectRequest): PartnerBookingDto
    @POST("partner/bookings/{id}/status") suspend fun changeStatus(@Path("id") id: String, @Body body: StatusRequest): PartnerBookingDto

    // ---- categories and services ----
    @GET("partner/categories") suspend fun categories(): List<PartnerCategoryDto>
    @POST("partner/categories") suspend fun createCategory(@Body body: CategoryRequest): PartnerCategoryDto
    @PUT("partner/categories/{id}") suspend fun updateCategory(@Path("id") id: String, @Body body: CategoryRequest): PartnerCategoryDto
    @PUT("partner/categories/{id}/active") suspend fun setCategoryActive(@Path("id") id: String, @Body body: ActiveRequest): PartnerCategoryDto
    @PUT("partner/categories/{id}/pause-services") suspend fun pauseCategoryServices(@Path("id") id: String)
    @DELETE("partner/categories/{id}") suspend fun deleteCategory(@Path("id") id: String)
    @GET("partner/services") suspend fun services(): List<PartnerServiceDto>
    @POST("partner/services") suspend fun createService(@Body body: ServiceRequest): PartnerServiceDto
    @PUT("partner/services/{id}") suspend fun updateService(@Path("id") id: String, @Body body: ServiceRequest): PartnerServiceDto
    @PUT("partner/services/{id}/active") suspend fun setServiceActive(@Path("id") id: String, @Body body: ActiveRequest): PartnerServiceDto
    @DELETE("partner/services/{id}") suspend fun deleteService(@Path("id") id: String)
    @POST("uploads/images") suspend fun uploadImage(@Body body: RequestBody): UploadResponse

    // ---- availability and settings ----
    @GET("partner/schedule") suspend fun schedule(): ScheduleDto
    @PUT("partner/schedule") suspend fun setSchedule(@Body body: ScheduleDto): ScheduleDto
    @GET("partner/unavailability") suspend fun unavailability(): List<UnavailableDto>
    @POST("partner/unavailability") suspend fun addUnavailable(@Body body: UnavailableRequest): UnavailableDto
    @DELETE("partner/unavailability/{id}") suspend fun removeUnavailable(@Path("id") id: String)
    @GET("partner/settings") suspend fun settings(): SettingsDto
    @PUT("partner/settings/service-area") suspend fun setServiceArea(@Body body: AreaRequest): SettingsDto
    @POST("partner/settings/blocked-customers") suspend fun blockCustomer(@Body body: BlockRequest): SettingsDto
    @DELETE("partner/settings/blocked-customers/{email}") suspend fun unblockCustomer(@Path("email") email: String): SettingsDto

    // ---- notifications / devices ----
    @GET("notifications") suspend fun notifications(
        @Query("page") page: Int = 0,
        @Query("pageSize") pageSize: Int = 50,
    ): NotificationPageDto
    @POST("notifications/read-all") suspend fun markAllRead()
    @POST("notifications/{id}/read") suspend fun markRead(@Path("id") id: String)
    @POST("devices/fcm-token") suspend fun registerFcmToken(@Body body: FcmTokenRequest)
    @HTTP(method = "DELETE", path = "devices/fcm-token", hasBody = true) suspend fun unregisterFcmToken(@Body body: FcmTokenRequest)
}

/** Emits when the server rejected the refresh token (session revoked or expired): the partner must sign in again. */
@Singleton
class SessionEvents @Inject constructor() {
    private val _expired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val expired: SharedFlow<Unit> = _expired.asSharedFlow()
    fun notifyExpired() { _expired.tryEmit(Unit) }
}

private val PUBLIC_AUTH_PATHS = listOf("/auth/refresh", "/auth/partner/google")
private fun Request.isPublicAuthCall() = PUBLIC_AUTH_PATHS.any { url.encodedPath.endsWith(it) }

/** Adds the short-lived access token. Tokens are never logged. */
class AuthInterceptor @Inject constructor(private val tokens: SessionTokens) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        // Only the token-issuing calls go out without credentials; /auth/logout needs the bearer token.
        if (request.isPublicAuthCall()) return chain.proceed(request)
        val access = runBlocking { tokens.load()?.access }
        val builder: Request.Builder = request.newBuilder()
        if (access != null) builder.header("Authorization", "Bearer $access")
        return chain.proceed(builder.build())
    }
}

/** On 401, refresh once for all concurrent callers (synchronised), then retry. */
@Singleton
class TokenAuthenticator @Inject constructor(
    private val tokens: SessionTokens,
    private val refreshCall: dagger.Lazy<PartnerApi>,
    private val sessionEvents: SessionEvents,
) : Authenticator {
    private val lock = Mutex()
    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.priorResponse != null) return null // avoid infinite loops
        if (response.request.isPublicAuthCall()) return null // a rejected refresh / login must never trigger another refresh
        if (response.request.header("Authorization") == null) return null // unauthenticated call: nothing to refresh
        return runBlocking {
            lock.withLock {
                val current = tokens.load() ?: return@runBlocking null
                val used = response.request.header("Authorization")?.removePrefix("Bearer ")
                // Another caller already refreshed while we were waiting on the lock.
                if (used != null && used != current.access) {
                    return@runBlocking response.request.newBuilder().header("Authorization", "Bearer ${current.access}").build()
                }
                val fresh = try {
                    refreshCall.get().refresh(RefreshRequest(current.refresh))
                } catch (e: HttpException) {
                    // The server explicitly refused the refresh token: the session is over.
                    if (e.code() == 400 || e.code() == 401 || e.code() == 403) { tokens.clear(); sessionEvents.notifyExpired() }
                    return@runBlocking null
                } catch (e: Exception) {
                    return@runBlocking null // network trouble: keep the session, the caller sees the 401/IO error and may retry
                }
                tokens.save(Tokens(fresh.accessToken, fresh.refreshToken, System.currentTimeMillis() + fresh.expiresInSeconds * 1000))
                response.request.newBuilder().header("Authorization", "Bearer ${fresh.accessToken}").build()
            }
        }
    }
}

/**
 * Identifies this app and build on every request (`X-App`, `X-App-Version`) so the backend can apply the maintenance
 * and forced-update settings for the partner app only, and reports a blocking 503/426 answer to [AppControl].
 */
class AppControlInterceptor(private val appControl: AppControl, private val versionCode: Int) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request().newBuilder()
            .header("X-App", "partner").header("X-App-Version", versionCode.toString()).build()
        val response = chain.proceed(request)
        if (response.code == 503 || response.code == 426) {
            val body = runCatching { response.peekBody(64 * 1024).string() }.getOrNull()
            appControl.reportBlocked(body)
        }
        return response
    }
}

object HttpClientFactory {
    /**
     * HTTPS only in release (see network_security_config), default system trust manager and hostname verification
     * (never overridden). Certificate pinning should be added with the real backend pins via CertificatePinner.
     */
    fun create(auth: AuthInterceptor, authenticator: TokenAuthenticator, appControl: AppControl): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(40, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false) // retries are explicit and idempotent only
            .addInterceptor(AppControlInterceptor(appControl, BuildConfig.VERSION_CODE))
            .addInterceptor(auth)
            .authenticator(authenticator)
        if (BuildConfig.DEBUG) {
            builder.addInterceptor(HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC // never BODY: would leak PII / tokens
                redactHeader("Authorization")
            })
        }
        return builder.build()
    }
}

/** Resolves server-relative file URLs (`/uploads/x.jpg`) against the API's origin. */
object ApiOrigin {
    fun resolve(url: String, baseUrl: String = BuildConfig.API_BASE_URL): String {
        if (!url.startsWith("/")) return url
        val parsed = baseUrl.toHttpUrlOrNull() ?: return url
        val port = if (parsed.port != okhttp3.HttpUrl.defaultPort(parsed.scheme)) ":${parsed.port}" else ""
        return "${parsed.scheme}://${parsed.host}$port$url"
    }
}
