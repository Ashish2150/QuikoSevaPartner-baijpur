package com.quikoseva.quikosevapartner.di

import com.quikoseva.quikosevapartner.BuildConfig
import com.quikoseva.quikosevapartner.core.common.ApiJson
import com.quikoseva.quikosevapartner.core.common.ApplicationScope
import com.quikoseva.quikosevapartner.core.network.AuthInterceptor
import com.quikoseva.quikosevapartner.core.network.HttpClientFactory
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import com.quikoseva.quikosevapartner.core.network.TokenAuthenticator
import com.quikoseva.quikosevapartner.core.security.Crypto
import com.quikoseva.quikosevapartner.core.security.KeystoreCrypto
import com.quikoseva.quikosevapartner.core.security.SecureTokenStore
import com.quikoseva.quikosevapartner.core.security.SessionTokens
import com.quikoseva.quikosevapartner.data.GoogleSignInService
import com.quikoseva.quikosevapartner.data.PartnerBookingRepository
import com.quikoseva.quikosevapartner.data.PartnerCatalogRepository
import com.quikoseva.quikosevapartner.data.PartnerEnquiryRepository
import com.quikoseva.quikosevapartner.data.PartnerSettingsRepository
import com.quikoseva.quikosevapartner.data.InMemoryPartnerEnquiryRepository
import com.quikoseva.quikosevapartner.data.remote.ApiImageUploader
import com.quikoseva.quikosevapartner.data.remote.ImageUploader
import com.quikoseva.quikosevapartner.data.remote.RemoteGoogleSignInService
import com.quikoseva.quikosevapartner.data.remote.RemotePartnerBookingRepository
import com.quikoseva.quikosevapartner.data.remote.RemotePartnerCatalogRepository
import com.quikoseva.quikosevapartner.data.remote.RemotePartnerSettingsRepository
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides @Singleton
    fun okHttp(auth: AuthInterceptor, authenticator: TokenAuthenticator): OkHttpClient = HttpClientFactory.create(auth, authenticator)

    @Provides @Singleton
    fun retrofit(client: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(client)
        .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides @Singleton
    fun api(retrofit: Retrofit): PartnerApi = retrofit.create(PartnerApi::class.java)

    @Provides @Singleton @ApplicationScope
    fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Quotation enquiries have no backend counterpart yet (the customer app's quotations are local), so none are shown. */
    @Provides @Singleton
    fun enquiries(): PartnerEnquiryRepository = InMemoryPartnerEnquiryRepository()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds abstract fun crypto(impl: KeystoreCrypto): Crypto
    @Binds abstract fun sessionTokens(impl: SecureTokenStore): SessionTokens
    @Binds abstract fun signIn(impl: RemoteGoogleSignInService): GoogleSignInService
    @Binds abstract fun bookings(impl: RemotePartnerBookingRepository): PartnerBookingRepository
    @Binds abstract fun catalog(impl: RemotePartnerCatalogRepository): PartnerCatalogRepository
    @Binds abstract fun settings(impl: RemotePartnerSettingsRepository): PartnerSettingsRepository
    @Binds abstract fun images(impl: ApiImageUploader): ImageUploader
}
