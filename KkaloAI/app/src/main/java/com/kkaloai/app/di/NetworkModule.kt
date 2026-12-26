package com.kkaloai.app.di

import com.google.gson.Gson
import com.kkaloai.app.data.remote.OpenFoodFactsService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideGson(): Gson = Gson()

    @Provides
    @Singleton
    fun provideGroqApiService(billingManager: com.kkaloai.app.data.billing.BillingManager): com.kkaloai.app.data.remote.GroqApiService {
        val retrofit = Retrofit.Builder()
            .client(okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
                if (!billingManager.hasConfirmedSubscription()) throw java.io.IOException("An active subscription is required")
                val purchaseToken = billingManager.confirmedPurchaseToken()
                    ?: throw java.io.IOException("An active subscription is required")
                val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                    ?: throw java.io.IOException("Sign in is required")
                val idToken = try {
                    com.google.android.gms.tasks.Tasks.await(user.getIdToken(false), 15, java.util.concurrent.TimeUnit.SECONDS).token
                } catch (error: Exception) {
                    throw java.io.IOException("Authentication unavailable", error)
                } ?: throw java.io.IOException("Sign in is required")
                chain.proceed(chain.request().newBuilder()
                    .header("Authorization", "Bearer $idToken")
                    .header("X-Play-Purchase-Token", purchaseToken)
                    .build())
            }.connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS).readTimeout(60, java.util.concurrent.TimeUnit.SECONDS).callTimeout(75, java.util.concurrent.TimeUnit.SECONDS).build())
            .baseUrl("https://europe-west1-snapcal-9b8e5.cloudfunctions.net/aiProxy/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
        return retrofit.create(com.kkaloai.app.data.remote.GroqApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideRetrofit(): Retrofit = Retrofit.Builder()
        .baseUrl("https://world.openfoodfacts.org/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    @Provides
    @Singleton
    fun provideOpenFoodFactsService(retrofit: Retrofit): OpenFoodFactsService =
        retrofit.create(OpenFoodFactsService::class.java)
}
