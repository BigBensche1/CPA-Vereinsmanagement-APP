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

    private fun baseClient() =
        OkHttpClient
            .Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)

    private fun retrofit(client: OkHttpClient) =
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
    fun plainClient(): OkHttpClient = baseClient().build()

    @Provides
    @Singleton
    fun refreshApi(
        @Named("plain") client: OkHttpClient,
    ): RefreshApi = retrofit(client).create(RefreshApi::class.java)

    @Provides
    @Singleton
    fun tokenRefresher(
        tokenStore: TokenStore,
        refreshApi: RefreshApi,
        session: SessionManager,
    ) = TokenRefresher(tokenStore, refreshApi, session)

    @Provides
    @Singleton
    fun authenticatedClient(
        tokenStore: TokenStore,
        refresher: TokenRefresher,
    ): OkHttpClient =
        baseClient()
            .addInterceptor(AuthInterceptor(tokenStore))
            .authenticator(TokenAuthenticator(refresher))
            .build()

    @Provides
    @Singleton
    fun authApi(client: OkHttpClient): AuthApi = retrofit(client).create(AuthApi::class.java)

    @Provides
    @Singleton
    fun membersApi(client: OkHttpClient): MembersApi = retrofit(client).create(MembersApi::class.java)

    @Provides
    @Singleton
    fun timeApi(client: OkHttpClient): TimeApi = retrofit(client).create(TimeApi::class.java)

    @Provides
    @Singleton
    fun tokensApi(client: OkHttpClient): TokensApi = retrofit(client).create(TokensApi::class.java)

    @Provides
    @Singleton
    fun calendarApi(client: OkHttpClient): CalendarApi = retrofit(client).create(CalendarApi::class.java)

    @Provides
    @Singleton
    fun inventoryApi(client: OkHttpClient): InventoryApi = retrofit(client).create(InventoryApi::class.java)

    @Provides
    @Singleton
    fun authGateway(
        api: AuthApi,
        tokenStore: TokenStore,
        session: SessionManager,
    ): AuthGateway = AuthRepository(api, tokenStore, session)
}
