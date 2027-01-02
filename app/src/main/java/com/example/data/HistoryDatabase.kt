package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class HistoryType(val label: String) {
    MATH_SOLVE("Math"),
    SCAN_OCR("Scan"),
    HANDWRITING("Ink"),
    VOICE_TRANSCRIPT("Voice"),
    CLIPBOARD_PIN("Pinned"),
}

enum class ClipboardItemType(val label: String) {
    TEXT("Text"),
    IMAGE("Image"),
    VIDEO("Video"),
    FILE("File"),
}

object ClipboardSaveState {
    const val STAGED = "STAGED"
    const val SAVED = "SAVED"
}

@Entity(tableName = "history_entries")
data class HistoryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val title: String,
    val content: String,
    val secondaryText: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "clipboard_items")
data class ClipboardItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemType: String,
    val title: String,
    val textContent: String = "",
    val localPath: String = "",
    val mimeType: String = "text/plain",
    val sizeBytes: Long = 0L,
    val isPinned: Boolean = false,
    val schemaVersion: Int = 4,
    val createdAt: Long = System.currentTimeMillis(),
    val sourceUrl: String = "",
    val savedFolderPath: String = "",
    val savedUri: String = "",
    val monthBucket: String = "",
    val dateBucket: String = "",
    val saveState: String = ClipboardSaveState.STAGED,
    val durationMs: Long = 0L,
)

@Entity(tableName = "tool_versions")
data class ToolVersionEntity(
    @PrimaryKey val toolKey: String,
    val displayName: String,
    val category: String,
    val installedVersion: String,
    val latestVersion: String,
    val status: String, // INSTALLED, UPDATE_AVAILABLE, NOT_INSTALLED, OPTIONAL_ONLINE, REFERENCE
    val sizeLabel: String,
    val notes: String,
    val lastCheckedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "expression_packs")
data class ExpressionPackEntity(
    @PrimaryKey val packId: String,
    val category: String,
    val version: String,
    val sizeBytes: Long = 0L,
    val isDownloaded: Boolean = false,
    val isHidden: Boolean = false,
    val downloadedAt: Long = 0L,
)

@Entity(tableName = "custom_expression_packs")
data class CustomExpressionPackEntity(
    @PrimaryKey val packId: String,
    val title: String,
    val category: String, // STICKER or EMOJI
    val accentColorHex: Long = 0xFF38BDF8,
    val isHidden: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "custom_expression_items")
data class CustomExpressionItemEntity(
    @PrimaryKey val itemId: String,
    val packId: String,
    val category: String, // STICKER or EMOJI
    val label: String,
    val fallbackEmoji: String = "✨",
    val mimeType: String = "image/png",
    val localFilePath: String,
    val isAnimated: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recent_expressions")
data class RecentExpressionEntity(
    @PrimaryKey val itemId: String,
    val category: String,
    val packId: String,
    val display: String,
    val label: String,
    val isAnimated: Boolean = false,
    val motion: String = "NONE",
    val bgColorHex: Long = 0xFF1E293B,
    val accentColorHex: Long = 0xFF38BDF8,
    val stickerSymbol: String = "",
    val customFilePath: String = "",
    val fallbackEmoji: String = "",
    val mimeType: String = "",
    val usedAt: Long = System.currentTimeMillis(),
)

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history_entries ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<HistoryEntryEntity>>

    @Query("SELECT * FROM history_entries ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<HistoryEntryEntity>>

    @Query("SELECT * FROM history_entries ORDER BY createdAt DESC")
    suspend fun getAllSnapshot(): List<HistoryEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntryEntity): Long

    @Delete
    suspend fun delete(entry: HistoryEntryEntity)

    @Query("DELETE FROM history_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history_entries")
    suspend fun clearAll()
}

@Dao
interface ClipboardDao {
    @Query("SELECT * FROM clipboard_items ORDER BY isPinned DESC, createdAt DESC")
    fun observeAll(): Flow<List<ClipboardItemEntity>>

    @Query("SELECT * FROM clipboard_items WHERE itemType = :type ORDER BY isPinned DESC, createdAt DESC")
    fun observeByType(type: String): Flow<List<ClipboardItemEntity>>

    @Query("SELECT * FROM clipboard_items ORDER BY isPinned DESC, createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ClipboardItemEntity>>

    @Query("SELECT * FROM clipboard_items ORDER BY isPinned DESC, createdAt DESC")
    suspend fun getAllSnapshot(): List<ClipboardItemEntity>

    @Query("SELECT * FROM clipboard_items WHERE itemType = 'TEXT' AND textContent = :text ORDER BY createdAt DESC LIMIT 1")
    suspend fun findLatestByText(text: String): ClipboardItemEntity?

    @Query("UPDATE clipboard_items SET createdAt = :timestampMs WHERE id = :id")
    suspend fun touchTimestamp(id: Long, timestampMs: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ClipboardItemEntity): Long

    @Query("UPDATE clipboard_items SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query(
        """
        UPDATE clipboard_items
        SET savedFolderPath = :folderPath,
            savedUri = :savedUri,
            monthBucket = :monthBucket,
            dateBucket = :dateBucket,
            saveState = :saveState
        WHERE id = :id
        """
    )
    suspend fun updateSavedInfo(
        id: Long,
        folderPath: String,
        savedUri: String,
        monthBucket: String,
        dateBucket: String,
        saveState: String,
    )

    @Delete
    suspend fun delete(item: ClipboardItemEntity)

    @Query("DELETE FROM clipboard_items WHERE isPinned = 0")
    suspend fun clearUnpinned()
}

@Dao
interface ToolVersionDao {
    @Query("SELECT * FROM tool_versions ORDER BY category ASC, displayName ASC")
    fun observeAll(): Flow<List<ToolVersionEntity>>

    @Query("SELECT * FROM tool_versions")
    suspend fun getAllSnapshot(): List<ToolVersionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ToolVersionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ToolVersionEntity)
}

@Dao
interface ExpressionPackDao {
    @Query("SELECT * FROM expression_packs ORDER BY category ASC, packId ASC")
    fun observeAll(): Flow<List<ExpressionPackEntity>>

    @Query("SELECT * FROM expression_packs")
    suspend fun getAllSnapshot(): List<ExpressionPackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ExpressionPackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ExpressionPackEntity>)

    @Query("UPDATE expression_packs SET isHidden = :hidden WHERE packId = :packId")
    suspend fun setHidden(packId: String, hidden: Boolean)

    @Query("UPDATE expression_packs SET isDownloaded = 0, sizeBytes = 0, downloadedAt = 0 WHERE packId = :packId")
    suspend fun markRemoved(packId: String)
}

@Dao
interface CustomExpressionPackDao {
    @Query("SELECT * FROM custom_expression_packs ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomExpressionPackEntity>>

    @Query("SELECT * FROM custom_expression_packs")
    suspend fun getAllSnapshot(): List<CustomExpressionPackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomExpressionPackEntity)

    @Query("UPDATE custom_expression_packs SET isHidden = :hidden WHERE packId = :packId")
    suspend fun setHidden(packId: String, hidden: Boolean)

    @Query("DELETE FROM custom_expression_packs WHERE packId = :packId")
    suspend fun deleteById(packId: String)
}

@Dao
interface CustomExpressionItemDao {
    @Query("SELECT * FROM custom_expression_items ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomExpressionItemEntity>>

    @Query("SELECT * FROM custom_expression_items WHERE packId = :packId ORDER BY createdAt DESC")
    suspend fun getForPack(packId: String): List<CustomExpressionItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomExpressionItemEntity)

    @Query("DELETE FROM custom_expression_items WHERE itemId = :itemId")
    suspend fun deleteById(itemId: String)

    @Query("DELETE FROM custom_expression_items WHERE packId = :packId")
    suspend fun deleteByPack(packId: String)
}

@Dao
interface RecentExpressionDao {
    @Query("SELECT * FROM recent_expressions ORDER BY usedAt DESC LIMIT :limit")
    fun observeRecentAll(limit: Int = 10): Flow<List<RecentExpressionEntity>>

    @Query("SELECT * FROM recent_expressions WHERE category = :category ORDER BY usedAt DESC LIMIT :limit")
    fun observeRecentByCategory(category: String, limit: Int = 10): Flow<List<RecentExpressionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecentExpressionEntity)

    @Query(
        """
        DELETE FROM recent_expressions
        WHERE category = :category AND itemId NOT IN (
            SELECT itemId FROM recent_expressions
            WHERE category = :category
            ORDER BY usedAt DESC
            LIMIT 10
        )
        """
    )
    suspend fun trimCategoryToLast10(category: String)

    @Query("DELETE FROM recent_expressions WHERE category = :category")
    suspend fun clearCategory(category: String)

    @Query("DELETE FROM recent_expressions")
    suspend fun clearAll()
}

@Database(
    entities = [
        HistoryEntryEntity::class,
        ClipboardItemEntity::class,
        ToolVersionEntity::class,
        ExpressionPackEntity::class,
        CustomExpressionPackEntity::class,
        CustomExpressionItemEntity::class,
        RecentExpressionEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class KeyScribeDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun clipboardDao(): ClipboardDao
    abstract fun toolVersionDao(): ToolVersionDao
    abstract fun expressionPackDao(): ExpressionPackDao
    abstract fun customExpressionPackDao(): CustomExpressionPackDao
    abstract fun customExpressionItemDao(): CustomExpressionItemDao
    abstract fun recentExpressionDao(): RecentExpressionDao

    companion object {
        const val CURRENT_SCHEMA_VERSION = 4

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `clipboard_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `itemType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `textContent` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `schemaVersion` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tool_versions` (
                        `toolKey` TEXT NOT NULL PRIMARY KEY,
                        `displayName` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `installedVersion` TEXT NOT NULL,
                        `latestVersion` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `sizeLabel` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `lastCheckedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `expression_packs` (
                        `packId` TEXT NOT NULL PRIMARY KEY,
                        `category` TEXT NOT NULL,
                        `version` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `isDownloaded` INTEGER NOT NULL,
                        `isHidden` INTEGER NOT NULL,
                        `downloadedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recent_expressions` (
                        `itemId` TEXT NOT NULL PRIMARY KEY,
                        `category` TEXT NOT NULL,
                        `packId` TEXT NOT NULL,
                        `display` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `isAnimated` INTEGER NOT NULL,
                        `motion` TEXT NOT NULL,
                        `bgColorHex` INTEGER NOT NULL,
                        `accentColorHex` INTEGER NOT NULL,
                        `stickerSymbol` TEXT NOT NULL,
                        `usedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `clipboard_items` ADD COLUMN `sourceUrl` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `clipboard_items` ADD COLUMN `savedFolderPath` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `clipboard_items` ADD COLUMN `savedUri` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `clipboard_items` ADD COLUMN `monthBucket` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `clipboard_items` ADD COLUMN `dateBucket` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `clipboard_items` ADD COLUMN `saveState` TEXT NOT NULL DEFAULT 'STAGED'")
                db.execSQL("ALTER TABLE `clipboard_items` ADD COLUMN `durationMs` INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE `recent_expressions` ADD COLUMN `customFilePath` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `recent_expressions` ADD COLUMN `fallbackEmoji` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `recent_expressions` ADD COLUMN `mimeType` TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_expression_packs` (
                        `packId` TEXT NOT NULL PRIMARY KEY,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `accentColorHex` INTEGER NOT NULL,
                        `isHidden` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_expression_items` (
                        `itemId` TEXT NOT NULL PRIMARY KEY,
                        `packId` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `fallbackEmoji` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `localFilePath` TEXT NOT NULL,
                        `isAnimated` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: KeyScribeDatabase? = null

        fun getInstance(context: Context): KeyScribeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KeyScribeDatabase::class.java,
                    "keyscribe_history.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                    .also { instance = it }
            }
        }
    }
}

class HistoryRepository(private val dao: HistoryDao) {
    val allEntries: Flow<List<HistoryEntryEntity>> = dao.observeAll().map { list ->
        list.map(::decryptEntry)
    }
    val recentEntries: Flow<List<HistoryEntryEntity>> = dao.observeRecent(16).map { list ->
        list.map(::decryptEntry)
    }

    private fun decryptEntry(entry: HistoryEntryEntity): HistoryEntryEntity {
        val contentDec = VaultCrypto.decryptIfEncrypted(entry.content)
        val secondaryDec = VaultCrypto.decryptIfEncrypted(entry.secondaryText)
        return if (contentDec === entry.content && secondaryDec === entry.secondaryText) {
            entry
        } else {
            entry.copy(content = contentDec, secondaryText = secondaryDec)
        }
    }

    suspend fun save(
        type: HistoryType,
        title: String,
        content: String,
        secondaryText: String = "",
    ) {
        if (content.isBlank()) return
        dao.insert(
            HistoryEntryEntity(
                type = type.name,
                title = title.ifBlank { type.label },
                content = VaultCrypto.encryptForStorage(content.trim()),
                secondaryText = VaultCrypto.encryptForStorage(secondaryText.trim()),
            )
        )
    }

    suspend fun getAllSnapshot(): List<HistoryEntryEntity> = dao.getAllSnapshot().map(::decryptEntry)
    suspend fun delete(entry: HistoryEntryEntity) = dao.delete(entry)
    suspend fun clearAll() = dao.clearAll()
}
