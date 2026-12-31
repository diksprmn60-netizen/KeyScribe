package com.example.media

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

data class NoteAppTarget(
    val packageName: String,
    val displayName: String,
    val shortLabel: String,
)

/**
 * Discovers installed note-taking apps (Google Keep, Samsung Notes, Notion, OneNote, etc.)
 * via explicit manifest <queries> entries and hands off clipboard text safely with
 * an always-available Android Share sheet fallback.
 */
object NoteAppExporter {

    private val KNOWN_NOTE_APPS = listOf(
        NoteAppTarget("com.google.android.keep", "Google Keep", "Keep"),
        NoteAppTarget("com.samsung.android.app.notes", "Samsung Notes", "Samsung"),
        NoteAppTarget("notion.id", "Notion", "Notion"),
        NoteAppTarget("com.microsoft.office.onenote", "OneNote", "OneNote"),
        NoteAppTarget("md.obsidian", "Obsidian", "Obsidian"),
        NoteAppTarget("com.automattic.simplenote", "Simplenote", "Simplenote"),
        NoteAppTarget("com.evernote", "Evernote", "Evernote"),
        NoteAppTarget("com.socialnmobile.dictapps.notepad.color.note", "ColorNote", "ColorNote"),
    )

    fun getInstalledNoteApps(context: Context): List<NoteAppTarget> {
        val pm = context.packageManager
        return KNOWN_NOTE_APPS.filter { target ->
            val probe = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage(target.packageName)
            }
            val matches = pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
            matches.isNotEmpty()
        }
    }

    fun sendToNoteApp(
        context: Context,
        target: NoteAppTarget,
        title: String,
        body: String,
    ): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(target.packageName)
            putExtra(Intent.EXTRA_SUBJECT, title.trim())
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun openShareSheet(
        context: Context,
        title: String,
        body: String,
    ): Boolean = runCatching {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title.trim())
            putExtra(Intent.EXTRA_TEXT, body)
        }
        val chooser = Intent.createChooser(send, "Save note to app").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    }.getOrDefault(false)
}
