package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "command_history")
data class CommandHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userCommand: String,
    val actionType: String,
    val actionTitle: String,
    val resultSummary: String,
    val status: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_shortcuts")
data class CustomShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val commandPrompt: String,
    val iconKey: String = "bolt",
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface AssistantDao {
    @Query("SELECT * FROM command_history ORDER BY timestamp DESC LIMIT 200")
    fun observeHistory(): Flow<List<CommandHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: CommandHistoryEntity)

    @Query("DELETE FROM command_history WHERE id = :id")
    suspend fun deleteHistoryById(id: Long)

    @Query("DELETE FROM command_history")
    suspend fun clearAllHistory()

    @Query("SELECT * FROM custom_shortcuts ORDER BY createdAt DESC")
    fun observeShortcuts(): Flow<List<CustomShortcutEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShortcut(shortcut: CustomShortcutEntity)

    @Query("DELETE FROM custom_shortcuts WHERE id = :id")
    suspend fun deleteShortcutById(id: Long)
}

@Database(
    entities = [CommandHistoryEntity::class, CustomShortcutEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SaathiDatabase : RoomDatabase() {
    abstract fun assistantDao(): AssistantDao

    companion object {
        @Volatile
        private var INSTANCE: SaathiDatabase? = null

        fun getInstance(context: Context): SaathiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SaathiDatabase::class.java,
                    "saathi_assistant_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class AssistantRepository(private val dao: AssistantDao) {
    val history: Flow<List<CommandHistoryEntity>> = dao.observeHistory()
    val shortcuts: Flow<List<CustomShortcutEntity>> = dao.observeShortcuts()

    suspend fun logCommand(
        userCommand: String,
        actionType: String,
        actionTitle: String,
        resultSummary: String,
        status: ActionStatus
    ) {
        dao.insertHistory(
            CommandHistoryEntity(
                userCommand = userCommand.take(240),
                actionType = actionType,
                actionTitle = actionTitle.take(80),
                resultSummary = resultSummary.take(240),
                status = status.name
            )
        )
    }

    suspend fun deleteHistory(id: Long) = dao.deleteHistoryById(id)

    suspend fun clearHistory() = dao.clearAllHistory()

    suspend fun addShortcut(title: String, commandPrompt: String, iconKey: String = "bolt") {
        dao.insertShortcut(
            CustomShortcutEntity(
                title = title.trim().take(32),
                commandPrompt = commandPrompt.trim().take(240),
                iconKey = iconKey
            )
        )
    }

    suspend fun deleteShortcut(id: Long) = dao.deleteShortcutById(id)
}
