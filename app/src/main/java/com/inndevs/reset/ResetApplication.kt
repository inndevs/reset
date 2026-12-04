package com.inndevs.reset

import android.app.Application
import android.content.Context
import com.inndevs.reset.data.ResetDatabase
import com.inndevs.reset.data.RoomResetRepository
import com.inndevs.reset.domain.ResetRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@HiltAndroidApp
class ResetApplication : Application()

@Module
@InstallIn(SingletonComponent::class)
object PersistenceModule {
    @Provides
    @Singleton
    fun repository(@ApplicationContext context: Context): ResetRepository =
        RoomResetRepository(ResetDatabase.get(context))
}
