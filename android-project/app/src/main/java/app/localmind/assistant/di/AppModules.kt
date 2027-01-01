package app.localmind.assistant.di

import android.content.Context
import androidx.room.Room
import app.localmind.assistant.data.inference.RoutingInferenceEngine
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.local.LocalMindDatabase
import app.localmind.assistant.data.repository.ChatRepositoryImpl
import app.localmind.assistant.domain.inference.LocalInferenceEngine
import app.localmind.assistant.domain.repository.ChatRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideLocalMindDatabase(
        @ApplicationContext context: Context
    ): LocalMindDatabase = Room.databaseBuilder(
        context,
        LocalMindDatabase::class.java,
        app.localmind.assistant.data.files.SealedDb.CHATS
    )
        // (2.98) Plain or sealed, whichever it is; sealing happens as it's opened.
        .openHelperFactory(app.localmind.assistant.data.files.SealedDb.Factory())
        // (2.96) No fallback: with one, a version shipped without its migration would have emptied the
        // database without a word. Now it stops with an error, and the chats are still there.
        .addMigrations(*LocalMindDatabase.MIGRATIONS)
        .build()

    @Provides
    @Singleton
    fun provideLocalMindDao(database: LocalMindDatabase): LocalMindDao = database.dao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingModule {

    @Binds
    @Singleton
    abstract fun bindInferenceEngine(
        impl: RoutingInferenceEngine
    ): LocalInferenceEngine

    @Binds
    @Singleton
    abstract fun bindChatRepository(
        impl: ChatRepositoryImpl
    ): ChatRepository
}
