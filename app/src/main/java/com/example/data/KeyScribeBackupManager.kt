package com.example.data

import com.example.BuildConfig
import com.example.text.AutoCorrectRule
import com.example.text.MacroCategories
import com.example.text.TextShortcut
import com.example.text.TextShortcutsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BackupPayload(
    val formatVersion: Int = BACKUP_FORMAT_VERSION,
    val shortcuts: List<TextShortcut> = emptyList(),
    val autoCorrectRules: List<AutoCorrectRule> = emptyList(),
    val clipboardTexts: List<Pair<String, Boolean>> = emptyList(), // text to isPinned
    val historyCount: Int = 0,
) {
    companion object {
        const val BACKUP_FORMAT_VERSION = 2
    }
}

data class BackupImportSummary(
    val shortcutsImported: Int,
    val autoCorrectImported: Int,
    val clipboardImported: Int,
    val wasEncrypted: Boolean,
)

/**
 * Pure JSON encoder/decoder & orchestrator for KeyScribe backups (`.json` and encrypted `.ksb`).
 * Covers Quick Text Snippets/Macros, Auto-Correct rules, History, and decrypted Clipboard Vault text.
 */
object KeyScribeBackupManager {

    fun encodeShortcutsBundleJson(
        shortcuts: List<TextShortcut>,
        autoCorrectRules: List<AutoCorrectRule>,
        appVersion: String = BuildConfig.VERSION_NAME,
    ): String {
        val root = JSONObject()
        root.put("app", "KeyScribe")
        root.put("backupFormatVersion", BackupPayload.BACKUP_FORMAT_VERSION)
        root.put("appVersion", appVersion)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("shortcuts", encodeShortcutsArray(shortcuts))
        root.put("autoCorrectRules", encodeAutoCorrectArray(autoCorrectRules))
        return root.toString(2)
    }

    suspend fun buildFullBackupJson(
        historyRepository: HistoryRepository,
        clipboardVault: ClipboardVaultRepository,
        shortcutsRepository: TextShortcutsRepository? = null,
        toolVersionSnapshot: List<ToolVersionEntity> = emptyList(),
        appVersion: String = BuildConfig.VERSION_NAME,
    ): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("app", "KeyScribe")
        root.put("backupFormatVersion", BackupPayload.BACKUP_FORMAT_VERSION)
        root.put("appVersion", appVersion)
        root.put("schemaVersion", KeyScribeDatabase.CURRENT_SCHEMA_VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        if (shortcutsRepository != null) {
            root.put("shortcuts", encodeShortcutsArray(shortcutsRepository.getShortcutsSnapshot()))
            root.put("autoCorrectRules", encodeAutoCorrectArray(shortcutsRepository.getAutoCorrectSnapshot()))
        }

        val historyArr = JSONArray()
        historyRepository.getAllSnapshot().forEach { h ->
            historyArr.put(
                JSONObject()
                    .put("type", h.type)
                    .put("title", h.title)
                    .put("content", h.content)
                    .put("secondaryText", h.secondaryText)
                    .put("createdAt", h.createdAt)
            )
        }
        root.put("history", historyArr)

        val clipArr = JSONArray()
        clipboardVault.getAllSnapshot().forEach { c ->
            clipArr.put(
                JSONObject()
                    .put("itemType", c.itemType)
                    .put("title", c.title)
                    .put("textContent", c.textContent)
                    .put("mimeType", c.mimeType)
                    .put("sizeBytes", c.sizeBytes)
                    .put("isPinned", c.isPinned)
                    .put("createdAt", c.createdAt)
            )
        }
        root.put("clipboard", clipArr)

        val toolArr = JSONArray()
        toolVersionSnapshot.forEach { t ->
            toolArr.put(
                JSONObject()
                    .put("toolKey", t.toolKey)
                    .put("installedVersion", t.installedVersion)
                    .put("latestVersion", t.latestVersion)
                    .put("status", t.status)
            )
        }
        root.put("toolVersions", toolArr)
        root.toString(2)
    }

    fun parseBackupJson(json: String): Result<BackupPayload> = runCatching {
        val root = JSONObject(json)
        val shortcutsArr = root.optJSONArray("shortcuts")
        val shortcuts = buildList {
            if (shortcutsArr != null) {
                for (i in 0 until shortcutsArr.length()) {
                    val obj = shortcutsArr.optJSONObject(i) ?: continue
                    val trigger = TextShortcutsRepository.normalizeTrigger(
                        obj.optString("trigger").ifBlank { obj.optString("t") }
                    )
                    val expansion = obj.optString("expansion").ifBlank { obj.optString("e") }.trim()
                    if (trigger.isNotEmpty() && expansion.isNotEmpty()) {
                        add(
                            TextShortcut(
                                trigger = trigger,
                                expansion = expansion,
                                enabled = obj.optBoolean("enabled", obj.optBoolean("on", true)),
                                category = TextShortcutsRepository.normalizeCategory(
                                    obj.optString("category").ifBlank { obj.optString("cat", MacroCategories.GENERAL) }
                                ),
                                usageCount = obj.optInt("usageCount", obj.optInt("use", 0)).coerceAtLeast(0),
                                lastUsedAt = obj.optLong("lastUsedAt", obj.optLong("last", 0L)).coerceAtLeast(0L),
                                appendSpace = obj.optBoolean("appendSpace", obj.optBoolean("sp", true)),
                            )
                        )
                    }
                }
            }
        }

        val rulesArr = root.optJSONArray("autoCorrectRules")
        val rules = buildList {
            if (rulesArr != null) {
                for (i in 0 until rulesArr.length()) {
                    val obj = rulesArr.optJSONObject(i) ?: continue
                    val typo = TextShortcutsRepository.normalizeTrigger(
                        obj.optString("typo").ifBlank { obj.optString("k") }
                    )
                    val replacement = obj.optString("replacement").ifBlank { obj.optString("v") }.trim()
                    if (typo.isNotEmpty() && replacement.isNotEmpty()) {
                        add(
                            AutoCorrectRule(
                                typo = typo,
                                replacement = replacement,
                                enabled = obj.optBoolean("enabled", obj.optBoolean("on", true)),
                            )
                        )
                    }
                }
            }
        }

        val clipArr = root.optJSONArray("clipboard")
        val clipTexts = buildList {
            if (clipArr != null) {
                for (i in 0 until clipArr.length()) {
                    val obj = clipArr.optJSONObject(i) ?: continue
                    val itemType = obj.optString("itemType", ClipboardItemType.TEXT.name)
                    if (itemType == ClipboardItemType.TEXT.name) {
                        val content = obj.optString("textContent").trim()
                        if (content.isNotEmpty()) {
                            add(content to obj.optBoolean("isPinned", false))
                        }
                    }
                }
            }
        }

        val historyCount = root.optJSONArray("history")?.length() ?: 0
        BackupPayload(
            formatVersion = root.optInt("backupFormatVersion", 1),
            shortcuts = shortcuts,
            autoCorrectRules = rules,
            clipboardTexts = clipTexts,
            historyCount = historyCount,
        )
    }

    suspend fun importPayload(
        rawContent: String,
        passphrase: String?,
        shortcutsRepository: TextShortcutsRepository,
        clipboardVault: ClipboardVaultRepository? = null,
    ): Result<BackupImportSummary> = withContext(Dispatchers.IO) {
        val encrypted = VaultCrypto.isEncryptedBackup(rawContent)
        val jsonResult = if (encrypted) {
            VaultCrypto.decryptBackupWithPassphrase(rawContent, passphrase.orEmpty())
        } else {
            Result.success(rawContent)
        }
        jsonResult.mapCatching { plainJson ->
            val payload = parseBackupJson(plainJson).getOrThrow()
            val (shortcutsAdded, rulesAdded) = shortcutsRepository.importShortcutsAndRules(
                incomingShortcuts = payload.shortcuts,
                incomingRules = payload.autoCorrectRules,
            )
            var clipsAdded = 0
            if (clipboardVault != null) {
                payload.clipboardTexts.forEach { (text, pinned) ->
                    clipboardVault.saveText(text = text, pinned = pinned)
                    clipsAdded++
                }
            }
            BackupImportSummary(
                shortcutsImported = shortcutsAdded,
                autoCorrectImported = rulesAdded,
                clipboardImported = clipsAdded,
                wasEncrypted = encrypted,
            )
        }
    }

    private fun encodeShortcutsArray(shortcuts: List<TextShortcut>): JSONArray {
        val arr = JSONArray()
        shortcuts.forEach { s ->
            arr.put(
                JSONObject()
                    .put("trigger", s.trigger)
                    .put("expansion", s.expansion)
                    .put("enabled", s.enabled)
                    .put("category", s.category)
                    .put("usageCount", s.usageCount)
                    .put("lastUsedAt", s.lastUsedAt)
                    .put("appendSpace", s.appendSpace)
            )
        }
        return arr
    }

    private fun encodeAutoCorrectArray(rules: List<AutoCorrectRule>): JSONArray {
        val arr = JSONArray()
        rules.forEach { r ->
            arr.put(
                JSONObject()
                    .put("typo", r.typo)
                    .put("replacement", r.replacement)
                    .put("enabled", r.enabled)
            )
        }
        return arr
    }
}
