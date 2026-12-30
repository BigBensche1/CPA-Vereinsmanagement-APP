package de.cpa.verein.core.network

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.cpa.verein.BuildConfig
import de.cpa.verein.core.auth.AuthGateway
import de.cpa.verein.core.auth.AuthInterceptor
import de.cpa.verein.core.auth.AuthRepository
import de.cpa.verein.core.auth.KeystoreTokenCipher
import de.cpa.verein.core.auth.SessionManager
import de.cpa.verein.core.auth.TokenAuthenticator
import de.cpa.verein.core.auth.TokenRefresher
import de.cpa.verein.core.auth.TokenStore
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

private val Context.authDataStore: DataStore<Preferences> by preferencesDataStore(name = "auth")

@Module
@InstallIn(SingletonComponent::class)
object ApiModule {
    internal val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false // the API treats a missing field and null differently
        }

    private fun buildRetrofit(client: OkHttpClient) =
        Retrofit
            .Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

    @Provides
    @Singleton
    fun tokenStore(
        @ApplicationContext context: Context,
    ) = TokenStore(context.authDataStore, KeystoreTokenCipher())

    @Provides
    @Singleton
    fun sessionManager() = SessionManager()

    /** Without auth handling: used only to refresh tokens, so a refresh can't trigger itself. */
    @Provides
    @Singleton
    @Named("plain")
    fun plainClient(): OkHttpClient =
        OkHttpClient
            .Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

    @Provides
    @Singleton
    fun refreshApi(
        @Named("plain") client: OkHttpClient,
    ): RefreshApi = buildRetrofit(client).create(RefreshApi::class.java)

    @Provides
    @Singleton
    fun tokenRefresher(
        tokenStore: TokenStore,
        refreshApi: RefreshApi,
        session: SessionManager,
    ) = TokenRefresher(tokenStore, refreshApi, session)

    /**
     * Built from the plain client with [OkHttpClient.newBuilder], so both share one connection pool
     * and dispatcher (threads) and only differ in the auth interceptor and authenticator.
     */
    @Provides
    @Singleton
    fun authenticatedClient(
        @Named("plain") plain: OkHttpClient,
        tokenStore: TokenStore,
        refresher: TokenRefresher,
    ): OkHttpClient =
        plain
            .newBuilder()
            .addInterceptor(AuthInterceptor(tokenStore))
            .authenticator(TokenAuthenticator(refresher))
            .build()

    /** One Retrofit for all logged-in APIs; [Retrofit.create] is cheap and meant to be reused. */
    @Provides
    @Singleton
    fun retrofit(client: OkHttpClient): Retrofit = buildRetrofit(client)

    @Provides
    @Singleton
    fun authApi(retrofit: Retrofit): AuthApi = retrofit.create(AuthApi::class.java)

    @Provides
    @Singleton
    fun membersApi(retrofit: Retrofit): MembersApi = retrofit.create(MembersApi::class.java)

    @Provides
    @Singleton
    fun guestCodesApi(retrofit: Retrofit): GuestCodesApi = retrofit.create(GuestCodesApi::class.java)

    @Provides
    @Singleton
    fun timeApi(retrofit: Retrofit): TimeApi = retrofit.create(TimeApi::class.java)

    @Provides
    @Singleton
    fun tokensApi(retrofit: Retrofit): TokensApi = retrofit.create(TokensApi::class.java)

    @Provides
    @Singleton
    fun dashboardApi(retrofit: Retrofit): DashboardApi = retrofit.create(DashboardApi::class.java)

    @Provides
    @Singleton
    fun calendarApi(retrofit: Retrofit): CalendarApi = retrofit.create(CalendarApi::class.java)

    @Provides
    @Singleton
    fun inventoryApi(retrofit: Retrofit): InventoryApi = retrofit.create(InventoryApi::class.java)

    @Provides
    @Singleton
    fun gameDayApi(retrofit: Retrofit): GameDayApi = retrofit.create(GameDayApi::class.java)

    @Provides
    @Singleton
    fun financesApi(retrofit: Retrofit): FinancesApi = retrofit.create(FinancesApi::class.java)

    @Provides
    @Singleton
    fun legalApi(retrofit: Retrofit): LegalApi = retrofit.create(LegalApi::class.java)

    @Provides
    @Singleton
    fun clubCalendarApi(retrofit: Retrofit): ClubCalendarApi = retrofit.create(ClubCalendarApi::class.java)

    @Provides
    @Singleton
    fun announcementsApi(retrofit: Retrofit): AnnouncementsApi = retrofit.create(AnnouncementsApi::class.java)

    @Provides
    @Singleton
    fun authGateway(
        api: AuthApi,
        tokenStore: TokenStore,
        session: SessionManager,
    ): AuthGateway = AuthRepository(api, tokenStore, session)
}
