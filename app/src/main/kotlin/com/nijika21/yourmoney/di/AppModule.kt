package com.nijika21.yourmoney.di

import com.nijika21.yourmoney.domain.parser.ParserRegistry
import com.nijika21.yourmoney.domain.time.SystemTimeProvider
import com.nijika21.yourmoney.domain.time.TimeProvider
import com.nijika21.yourmoney.platform.widget.GlanceWidgetRefresher
import com.nijika21.yourmoney.platform.widget.WidgetRefreshTrigger
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideTimeProvider(): TimeProvider = SystemTimeProvider()

    /**
     * The default parser set (§3.4). Provided rather than `@Inject`-constructed
     * so the list stays a constructor parameter, which is what lets a test run
     * one parser in isolation without the others' patterns interfering.
     */
    @Provides
    @Singleton
    fun provideParserRegistry(): ParserRegistry = ParserRegistry()

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    /**
     * Outlives any one screen or service binding. The notification listener
     * needs this: its callback must return in under a millisecond (§3.3), so
     * the insert is handed to a scope that is not tied to the callback.
     */
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(
        @IoDispatcher dispatcher: CoroutineDispatcher,
    ): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)

    @Provides
    @Singleton
    fun provideWidgetRefreshTrigger(impl: GlanceWidgetRefresher): WidgetRefreshTrigger = impl
}
