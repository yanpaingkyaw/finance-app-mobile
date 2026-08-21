package com.ypk.financetracker.di

/**
 * Application-scoped utilities ([com.ypk.financetracker.data.prefs.SettingsDataStore],
 * [com.ypk.financetracker.data.security.PinStore], backup helpers) are constructed via
 * `@Inject @Singleton` constructors and discovered by Hilt automatically.
 *
 * Context comes from Hilt's `@ApplicationContext`. No manual `@Provides` are required here.
 */
@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
object AppModule
