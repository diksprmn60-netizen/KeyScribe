package com.example.scanner

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persists user-drawn reusable signature stamps locally in private app storage.
 * Never uploaded or included in external backups.
 */
object SignatureStore {
    private const val FILE_NAME = "saved_signatures.json"

    private fun storeFile(context: Context): File = File(context.filesDir, FILE_NAME)

    suspend fun loadAll(context: Context): List<SavedSignature> = withContext(Dispatchers.IO) {
        runCatching {
            val file = storeFile(context)
            if (!file.exists()) return@withContext emptyList()
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val strokesJson = obj.getJSONArray("strokes")
                    val strokes = buildList {
                        for (s in 0 until strokesJson.length()) {
                            val ptsJson = strokesJson.getJSONArray(s)
                            val pts = buildList {
                                for (p in 0 until ptsJson.length()) {
                                    val pair = ptsJson.getJSONArray(p)
                                    add(NormPoint(pair.getDouble(0).toFloat(), pair.getDouble(1).toFloat()))
                                }
                            }
                            if (pts.isNotEmpty()) add(pts)
                        }
                    }
                    if (strokes.isNotEmpty()) {
                        add(
                            SavedSignature(
                                id = obj.getString("id"),
                                label = obj.optString("label", "Signature"),
                                strokes = strokes,
                                colorArgb = obj.optLong("colorArgb", 0xFF0F172A),
                                createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun save(context: Context, signature: SavedSignature): List<SavedSignature> =
        withContext(Dispatchers.IO) {
            val current = loadAll(context).filterNot { it.id == signature.id }.toMutableList()
            current.add(0, signature)
            val trimmed = current.take(8)
            persist(context, trimmed)
            trimmed
        }

    suspend fun delete(context: Context, signatureId: String): List<SavedSignature> =
        withContext(Dispatchers.IO) {
            val updated = loadAll(context).filterNot { it.id == signatureId }
            persist(context, updated)
            updated
        }

    private fun persist(context: Context, items: List<SavedSignature>) {
        runCatching {
            val arr = JSONArray()
            items.forEach { sig ->
                val strokesArr = JSONArray()
                sig.strokes.forEach { stroke ->
                    val ptsArr = JSONArray()
                    stroke.forEach { pt ->
                        ptsArr.put(JSONArray().put(pt.x.toDouble()).put(pt.y.toDouble()))
                    }
                    strokesArr.put(ptsArr)
                }
                arr.put(
                    JSONObject()
                        .put("id", sig.id)
                        .put("label", sig.label)
                        .put("colorArgb", sig.colorArgb)
                        .put("createdAt", sig.createdAt)
                        .put("strokes", strokesArr)
                )
            }
            storeFile(context).writeText(arr.toString(), Charsets.UTF_8)
        }
    }
}
