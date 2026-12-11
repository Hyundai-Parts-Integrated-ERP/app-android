package com.allright.app.core.network.auth

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton

/** 토큰을 저장하는 DataStore. 다른 설정을 DataStore에 둘 때 섞이지 않게 따로 이름을 붙인다. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AuthDataStore

@Module
@InstallIn(SingletonComponent::class)
abstract class TokenStoreModule {

    @Binds
    abstract fun bindTokenStore(store: DataStoreTokenStore): TokenStore

    companion object {
        /** 파일 하나에 DataStore는 하나만 있어야 하므로 앱 전체에서 한 번만 만든다. */
        @Provides
        @Singleton
        @AuthDataStore
        fun provideAuthDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("auth") }
    }
}
