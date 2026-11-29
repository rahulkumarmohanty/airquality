package com.aeronest.app.di

import android.content.Context
import androidx.room.Room
import com.aeronest.app.BuildConfig
import com.aeronest.app.data.local.AppDatabase
import com.aeronest.app.data.local.MIGRATION_1_2
import com.aeronest.app.data.remote.OpenMeteoApi
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun okHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    @Provides @Singleton
    fun openMeteo(client: OkHttpClient): OpenMeteoApi {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        return Retrofit.Builder()
            .baseUrl(OpenMeteoApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(OpenMeteoApi::class.java)
    }

    @Provides @Singleton
    fun database(@ApplicationContext ctx: Context): AppDatabase =
        Room.databaseBuilder(ctx, AppDatabase::class.java, "aeronest.db")
            .addMigrations(MIGRATION_1_2)
            .apply { if (BuildConfig.DEBUG) fallbackToDestructiveMigration() }
            .build()

    @Provides fun personaDao(db: AppDatabase) = db.personaDao()
    @Provides fun roomAuditDao(db: AppDatabase) = db.roomAuditDao()
    @Provides fun forecastCacheDao(db: AppDatabase) = db.forecastCacheDao()
    @Provides fun swapLogDao(db: AppDatabase) = db.swapLogDao()
    @Provides fun exposureLogDao(db: AppDatabase) = db.exposureLogDao()
    @Provides fun microPlumeDao(db: AppDatabase) = db.microPlumeDao()
}
