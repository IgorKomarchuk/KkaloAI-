package com.kkaloai.app.di

import android.content.Context
import com.kkaloai.app.data.billing.BillingManager
import com.kkaloai.app.util.AnalyticsManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object BillingModule {

    @Provides
    @Singleton
    fun provideBillingManager(
        @ApplicationContext context: Context,
        analyticsManager: AnalyticsManager
    ): BillingManager {
        return BillingManager(context, analyticsManager)
    }
}
