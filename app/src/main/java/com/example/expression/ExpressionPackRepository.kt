package com.example.expression

import android.content.Context
import com.example.data.CustomExpressionItemDao
import com.example.data.CustomExpressionItemEntity
import com.example.data.CustomExpressionPackDao
import com.example.data.CustomExpressionPackEntity
import com.example.data.ExpressionPackDao
import com.example.data.ExpressionPackEntity
import com.example.data.KeyScribeDatabase
import com.example.data.RecentExpressionDao
import com.example.data.RecentExpressionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Offline-first repository for the 44 downloadable expression packs
 * (13 Emoji, 18 Stickers [static & animated Nano Banana GIFs], 13 Emoticons),
 * user-created custom Sticker/Emoji packs, custom items added to any pack,
 * and the last-10 quick-reply recents memory.
 */
class ExpressionPackRepository(
    private val context: Context,
    private val packDao: ExpressionPackDao,
    private val recentDao: RecentExpressionDao,
    private val customPackDao: CustomExpressionPackDao = KeyScribeDatabase.getInstance(context).customExpressionPackDao(),
    private val customItemDao: CustomExpressionItemDao = KeyScribeDatabase.getInstance(context).customExpressionItemDao(),
) {
    private val busyPackIds = MutableStateFlow<Set<String>>(emptySet())

    val packStates: Flow<List<ExpressionPackState>> = combine(
        packDao.observeAll(),
        customPackDao.observeAll(),
        customItemDao.observeAll(),
        busyPackIds,
    ) { builtInRows, customPacks, customItems, busy ->
        val rowMap = builtInRows.associateBy { it.packId }
        val customItemsByPack = customItems.groupBy { it.packId }

        val builtInStates = ExpressionPackCatalog.ALL_PACKS.map { pack ->
            val saved = rowMap[pack.id]
            val isDownloaded = saved?.isDownloaded ?: pack.isStarter
            val isHidden = saved?.isHidden ?: false
            val extraItems = customItemsByPack[pack.id].orEmpty().map { it.toExpressionItem(pack.accentColorHex) }
            val mergedPack = if (extraItems.isNotEmpty()) {
                pack.copy(
                    items = extraItems + pack.items,
                    isAnimated = pack.isAnimated || extraItems.any { it.animated },
                )
            } else {
                pack
            }
            ExpressionPackState(
                pack = mergedPack,
                isDownloaded = isDownloaded || extraItems.isNotEmpty(),
                isHidden = isHidden,
                sizeBytes = (saved?.sizeBytes ?: 0L) + extraItems.sumOf { File(it.customFilePath).length() },
                installedVersion = saved?.version ?: if (pack.isStarter) pack.version else "0.0.0",
                isBusy = pack.id in busy,
            )
        }

        val customStates = customPacks.map { cp ->
            val category = ExpressionCategory.entries.find { it.name == cp.category }
                ?: ExpressionCategory.STICKER
            val items = customItemsByPack[cp.packId].orEmpty().map { it.toExpressionItem(cp.accentColorHex) }
            val pack = ExpressionPack(
                id = cp.packId,
                category = category,
                title = cp.title,
                subtitle = "Custom ${category.label.lowercase()} pack",
                version = "Custom",
                isAnimated = items.any { it.animated },
                isStarter = false,
                isCustom = true,
                accentColorHex = cp.accentColorHex,
                items = items,
            )
            ExpressionPackState(
                pack = pack,
                isDownloaded = true,
                isHidden = cp.isHidden,
                sizeBytes = items.sumOf { File(it.customFilePath).length() },
                installedVersion = "Custom",
                isBusy = cp.packId in busy,
            )
        }

        customStates + builtInStates
    }

    val recentAll: Flow<List<ExpressionItem>> = recentDao.observeRecentAll(10)
        .map { list -> list.map { it.toItem() } }

    fun recentFor(category: ExpressionCategory): Flow<List<ExpressionItem>> =
        recentDao.observeRecentByCategory(category.name, 10)
            .map { list -> list.map { it.toItem() } }

    suspend fun ensureStarterPacksSeeded() = withContext(Dispatchers.IO) {
        val existing = packDao.getAllSnapshot().associateBy { it.packId }
        val toInsert = mutableListOf<ExpressionPackEntity>()
        for (pack in ExpressionPackCatalog.ALL_PACKS) {
            if (pack.id !in existing) {
                var size = 0L
                val downloaded = pack.isStarter
                if (downloaded) {
                    size = writePackManifest(pack)
                }
                toInsert.add(
                    ExpressionPackEntity(
                        packId = pack.id,
                        category = pack.category.name,
                        version = if (downloaded) pack.version else "0.0.0",
                        sizeBytes = size,
                        isDownloaded = downloaded,
                        isHidden = false,
                        downloadedAt = if (downloaded) System.currentTimeMillis() else 0L,
                    )
                )
            }
        }
        if (toInsert.isNotEmpty()) {
            packDao.upsertAll(toInsert)
        }
    }

    suspend fun createCustomPack(
        title: String,
        category: ExpressionCategory,
        accentColorHex: Long = if (category == ExpressionCategory.EMOJI) 0xFFF59E0B else 0xFF38BDF8,
    ): ExpressionPack = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifBlank { "My ${category.label}" }.take(32)
        val packId = "custom_${category.name.lowercase()}_${UUID.randomUUID().toString().take(8)}"
        val entity = CustomExpressionPackEntity(
            packId = packId,
            title = cleanTitle,
            category = category.name,
            accentColorHex = accentColorHex,
        )
        customPackDao.upsert(entity)
        ExpressionPack(
            id = packId,
            category = category,
            title = cleanTitle,
            subtitle = "Custom ${category.label.lowercase()} pack",
            version = "Custom",
            isCustom = true,
            accentColorHex = accentColorHex,
            items = emptyList(),
        )
    }

    suspend fun addCustomItemToPack(
        packId: String,
        category: ExpressionCategory,
        label: String,
        fallbackEmoji: String,
        sourceFile: File,
        mimeType: String,
        isAnimated: Boolean,
    ): Result<ExpressionItem> = withContext(Dispatchers.IO) {
        try {
            if (!sourceFile.exists() || sourceFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Media file not found."))
            }
            val itemId = "custom_${UUID.randomUUID().toString().take(10)}"
            val ext = when {
                isAnimated || mimeType == "image/gif" -> "gif"
                else -> "png"
            }
            val destDir = StickerRenderer.packDir(context, packId)
            val destFile = File(destDir, "$itemId.$ext")
            sourceFile.copyTo(destFile, overwrite = true)

            val cleanLabel = label.trim().ifBlank {
                if (category == ExpressionCategory.EMOJI) ":custom:" else "Sticker"
            }.take(24)
            val cleanEmoji = fallbackEmoji.trim().ifBlank { "✨" }.take(4)

            val entity = CustomExpressionItemEntity(
                itemId = itemId,
                packId = packId,
                category = category.name,
                label = cleanLabel,
                fallbackEmoji = cleanEmoji,
                mimeType = if (ext == "gif") "image/gif" else "image/png",
                localFilePath = destFile.absolutePath,
                isAnimated = ext == "gif",
            )
            customItemDao.upsert(entity)
            Result.success(entity.toExpressionItem(0xFF38BDF8))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteCustomItem(itemId: String) = withContext(Dispatchers.IO) {
        customItemDao.deleteById(itemId)
    }

    suspend fun downloadPack(packId: String): Result<Long> = withContext(Dispatchers.IO) {
        val pack = ExpressionPackCatalog.findPack(packId)
            ?: return@withContext Result.failure(IllegalArgumentException("Unknown pack: $packId"))
        busyPackIds.value = busyPackIds.value + packId
        try {
            var totalBytes = writePackManifest(pack)
            if (pack.category == ExpressionCategory.STICKER) {
                for (item in pack.items) {
                    val file = StickerRenderer.ensureStickerFile(context, item)
                    totalBytes += file.length()
                }
            }
            val existing = packDao.getAllSnapshot().firstOrNull { it.packId == packId }
            packDao.upsert(
                ExpressionPackEntity(
                    packId = pack.id,
                    category = pack.category.name,
                    version = pack.version,
                    sizeBytes = totalBytes,
                    isDownloaded = true,
                    isHidden = existing?.isHidden ?: false,
                    downloadedAt = System.currentTimeMillis(),
                )
            )
            Result.success(totalBytes)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            busyPackIds.value = busyPackIds.value - packId
        }
    }

    suspend fun removePack(packId: String) = withContext(Dispatchers.IO) {
        if (packId.startsWith("custom_")) {
            busyPackIds.value = busyPackIds.value + packId
            try {
                StickerRenderer.packDir(context, packId).deleteRecursively()
                customItemDao.deleteByPack(packId)
                customPackDao.deleteById(packId)
            } finally {
                busyPackIds.value = busyPackIds.value - packId
            }
            return@withContext
        }
        val pack = ExpressionPackCatalog.findPack(packId) ?: return@withContext
        if (pack.isStarter) {
            packDao.setHidden(packId, true)
            return@withContext
        }
        busyPackIds.value = busyPackIds.value + packId
        try {
            val dir = StickerRenderer.packDir(context, packId)
            dir.deleteRecursively()
            packDao.markRemoved(packId)
        } finally {
            busyPackIds.value = busyPackIds.value - packId
        }
    }

    suspend fun setPackHidden(packId: String, hidden: Boolean) = withContext(Dispatchers.IO) {
        if (packId.startsWith("custom_")) {
            customPackDao.setHidden(packId, hidden)
            return@withContext
        }
        val existing = packDao.getAllSnapshot().firstOrNull { it.packId == packId }
        if (existing != null) {
            packDao.setHidden(packId, hidden)
        } else {
            val pack = ExpressionPackCatalog.findPack(packId) ?: return@withContext
            packDao.upsert(
                ExpressionPackEntity(
                    packId = packId,
                    category = pack.category.name,
                    version = if (pack.isStarter) pack.version else "0.0.0",
                    isDownloaded = pack.isStarter,
                    isHidden = hidden,
                )
            )
        }
    }

    suspend fun downloadAllInCategory(category: ExpressionCategory) {
        val existing = packDao.getAllSnapshot().associateBy { it.packId }
        for (pack in ExpressionPackCatalog.packsFor(category)) {
            if (existing[pack.id]?.isDownloaded != true) {
                downloadPack(pack.id)
            }
        }
    }

    suspend fun recordUsed(item: ExpressionItem) = withContext(Dispatchers.IO) {
        recentDao.upsert(
            RecentExpressionEntity(
                itemId = item.id,
                category = item.category.name,
                packId = item.packId,
                display = item.display,
                label = item.label,
                isAnimated = item.animated,
                motion = item.motion.name,
                bgColorHex = item.bgColorHex,
                accentColorHex = item.accentColorHex,
                stickerSymbol = item.stickerSymbol,
                customFilePath = item.customFilePath,
                fallbackEmoji = item.fallbackEmoji,
                mimeType = item.mimeType,
                usedAt = System.currentTimeMillis(),
            )
        )
        recentDao.trimCategoryToLast10(item.category.name)
    }

    suspend fun clearRecents(category: ExpressionCategory? = null) = withContext(Dispatchers.IO) {
        if (category == null) recentDao.clearAll() else recentDao.clearCategory(category.name)
    }

    suspend fun resolveStickerFile(item: ExpressionItem): File =
        StickerRenderer.ensureStickerFile(context, item)

    private fun writePackManifest(pack: ExpressionPack): Long {
        val dir = StickerRenderer.packDir(context, pack.id)
        val arr = JSONArray()
        pack.items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("display", item.display)
                    .put("label", item.label)
                    .put("animated", item.animated)
                    .put("motion", item.motion.name)
                    .put("symbol", item.stickerSymbol)
            )
        }
        val root = JSONObject()
            .put("packId", pack.id)
            .put("title", pack.title)
            .put("category", pack.category.name)
            .put("version", pack.version)
            .put("items", arr)
        val file = File(dir, "manifest.json")
        val bytes = root.toString().toByteArray(Charsets.UTF_8)
        file.writeBytes(bytes)
        return bytes.size.toLong()
    }

    private fun CustomExpressionItemEntity.toExpressionItem(accentHex: Long): ExpressionItem {
        val cat = ExpressionCategory.entries.find { it.name == category } ?: ExpressionCategory.STICKER
        return ExpressionItem(
            id = itemId,
            packId = packId,
            category = cat,
            display = if (cat == ExpressionCategory.EMOJI) fallbackEmoji.ifBlank { label } else label,
            label = label,
            keywords = label.lowercase(),
            animated = isAnimated,
            motion = StickerMotion.NONE,
            bgColorHex = 0xFF1E293B,
            accentColorHex = accentHex,
            stickerSymbol = fallbackEmoji,
            customFilePath = localFilePath,
            fallbackEmoji = fallbackEmoji,
            mimeType = mimeType,
        )
    }

    private fun RecentExpressionEntity.toItem(): ExpressionItem = ExpressionItem(
        id = itemId,
        packId = packId,
        category = ExpressionCategory.entries.find { it.name == category } ?: ExpressionCategory.EMOJI,
        display = display,
        label = label,
        animated = isAnimated,
        motion = StickerMotion.entries.find { it.name == motion } ?: StickerMotion.NONE,
        bgColorHex = bgColorHex,
        accentColorHex = accentColorHex,
        stickerSymbol = stickerSymbol,
        customFilePath = customFilePath,
        fallbackEmoji = fallbackEmoji,
        mimeType = mimeType,
    )
}
