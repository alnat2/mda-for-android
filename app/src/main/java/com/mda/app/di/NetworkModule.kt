package com.mda.app.di

import android.content.Context
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.mda.app.BuildConfig
import com.mda.app.data.network.MdaApiClient
import com.mda.app.data.network.PersistentCookieJar
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideGson(): Gson = GsonBuilder().create()

    @Provides
    @Singleton
    fun provideCookieJar(@ApplicationContext context: Context): PersistentCookieJar {
        val prefs = context.getSharedPreferences("mda_cookies", Context.MODE_PRIVATE)
        return PersistentCookieJar(prefs)
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(cookieJar: PersistentCookieJar): OkHttpClient {
        return OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideMdaApiClient(
        okHttpClient: OkHttpClient,
        gson: Gson,
    ): MdaApiClient {
        return MdaApiClient(
            baseUrl = BuildConfig.MDA_BASE_URL,
            okHttpClient = okHttpClient,
            gson = gson,
        )
    }
}
