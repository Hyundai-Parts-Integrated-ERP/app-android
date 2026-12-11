package com.allright.app.core.network

import com.allright.app.BuildConfig
import com.allright.app.core.network.auth.AuthInterceptor
import com.allright.app.core.network.auth.TokenAuthenticator
import com.allright.app.core.network.auth.TokenRefreshApi
import com.allright.app.core.network.auth.TokenStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/** 서버 호출 공통 설정. 앱 전체가 OkHttpClient와 Retrofit을 하나씩 나눠 쓴다. */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    /** 서버가 필드를 더해도 앱이 깨지지 않게 모르는 키는 넘긴다. */
    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(tokenStore: TokenStore, json: Json): OkHttpClient =
        createAuthenticatedClient(BuildConfig.BASE_URL, tokenStore, json)

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit =
        createRetrofit(BuildConfig.BASE_URL, client, json)

    /**
     * 토큰을 붙이고 401이면 재발급하는 클라이언트. 재발급 요청은 토큰을 붙이지 않는 [base]로 보내야
     * 재발급 요청이 다시 재발급을 부르는 일이 없다. 둘은 연결 풀을 나눠 쓴다.
     */
    internal fun createAuthenticatedClient(baseUrl: String, tokenStore: TokenStore, json: Json): OkHttpClient {
        val base = OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .apply {
                // 주소와 상태 코드만 남긴다. 본문·헤더를 남기면 비밀번호와 토큰이 로그에 찍힌다.
                if (BuildConfig.DEBUG) {
                    addInterceptor(HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BASIC))
                }
            }
            .build()
        val refreshApi = createRetrofit(baseUrl, base, json).create(TokenRefreshApi::class.java)
        return base.newBuilder()
            .addInterceptor(AuthInterceptor(tokenStore))
            .authenticator(TokenAuthenticator(tokenStore, refreshApi))
            .build()
    }

    internal fun createRetrofit(baseUrl: String, client: OkHttpClient, json: Json): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

    private const val TIMEOUT_SECONDS = 15L
}
