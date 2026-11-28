package com.ivor.openstream.data.recognition

import android.content.Context
import com.ivor.openstream.data.auth.VistaCloudAuth
import com.ivor.openstream.domain.model.SkipSegment
import com.ivor.openstream.domain.model.SkipType
import com.ivor.openstream.domain.model.forDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class MarkerKey(val title: String, val season: Int, val episode: Int, val cut: String, val duration: Long) {
    val episodeKey get() = "$title:$season:$episode"
    val storageKey get() = "$episodeKey:$cut:$duration"
    val seriesKey get() = "$title:$season"
    companion object {
        fun create(mediaType: String, tmdbId: Int, season: Int, episode: Int, source: String, duration: Long): MarkerKey? {
            if (tmdbId <= 0 || duration <= 0 || source.isBlank() || mediaType !in setOf("tv","movie")) return null
            // No video URL, header or token is stored/shared. Full source identifier avoids joining different cuts.
            val digest = MessageDigest.getInstance("SHA-256").digest(source.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 255) }
            return MarkerKey("$mediaType:$tmdbId", season, episode, digest, duration)
        }
    }
}

data class SavedMarker(val type: SkipType, val mode: String, val startMs: Long, val endMs: Long, val updatedAt: Long) {
    fun segment(duration: Long): SkipSegment? =
        if (mode == "manual" || mode == "learned") SkipSegment(type, startMs, endMs, duration, false)
            .let { listOf(it).forDuration(duration).firstOrNull() } else null
}

fun applyMarkers(base: List<SkipSegment>, markers: List<SavedMarker>, duration: Long): List<SkipSegment> {
    val byType = markers.associateBy { it.type }
    return (base.filter { segment ->
        val marker = byType[segment.type]
        marker == null || marker.mode == "auto" || marker.mode == "learned"
    } + markers.filter { it.mode != "learned" || base.none { b -> b.type == it.type } }
        .mapNotNull { it.segment(duration) }).forDuration(duration)
}

/** Private on-device template store; cloud only receives small per-cut timestamps. */
class RecognitionStore(context: Context) {
    private val app = context.applicationContext
    private val cloud = VistaCloudAuth(app)
    private val prefs = app.getSharedPreferences("vista_recognition_v1", Context.MODE_PRIVATE)
    private val account = cloud.localUserId().orEmpty()
    var enabled: Boolean
        get() = prefs.getBoolean("enabled_opt_in_v2", false)
        set(value) { prefs.edit().putBoolean("enabled_opt_in_v2", value).apply() }
    private fun prefix(key: MarkerKey) = "marker:$account:${key.storageKey}:"
    private fun templateKey(key: MarkerKey, kind: String) = "template:$account:${key.seriesKey}:$kind"

    private fun local(key: MarkerKey): List<SavedMarker> = SkipType.entries.mapNotNull { type ->
        prefs.getString(prefix(key) + type.name, null)?.let { raw ->
            runCatching { decode(JSONObject(raw)) }.getOrNull()
        }
    }

    private fun decode(row: JSONObject) = SavedMarker(SkipType.valueOf(row.getString("segment_type")),
        row.getString("mode"), row.optLong("start_ms"), row.optLong("end_ms"), row.optLong("client_updated_at"))

    private fun encode(marker: SavedMarker) = JSONObject().put("segment_type", marker.type.name)
        .put("mode", marker.mode).put("start_ms", marker.startMs).put("end_ms", marker.endMs)
        .put("client_updated_at", marker.updatedAt)

    private fun write(key: MarkerKey, marker: SavedMarker) {
        prefs.edit().putString(prefix(key) + marker.type.name, encode(marker).toString()).apply()
        // Keep the persistent cache bounded (at most 400 marker rows per installation).
        val entries = prefs.all.filterKeys { it.startsWith("marker:") }
        if (entries.size > 400) {
            val edit = prefs.edit()
            entries.entries.sortedBy {
                runCatching { JSONObject(it.value as String).optLong("client_updated_at") }.getOrDefault(0)
            }.take(entries.size - 400).forEach { edit.remove(it.key) }
            edit.apply()
        }
    }

    suspend fun load(key: MarkerKey, sync: Boolean = true): List<SavedMarker> = withContext(Dispatchers.IO) {
        if (account.isBlank() || cloud.localUserId() != account) return@withContext emptyList()
        val local = local(key).associateBy { it.type }.toMutableMap()
        if (sync) try {
            val remote = cloud.skipMarkers(key.episodeKey, key.cut, key.duration)
            val known = mutableMapOf<SkipType, SavedMarker>()
            for (i in 0 until remote.length()) runCatching { decode(remote.getJSONObject(i)) }.getOrNull()?.let { known[it.type] = it }
            for ((type, marker) in known) {
                if ((local[type]?.updatedAt ?: 0) <= marker.updatedAt) { local[type] = marker; write(key, marker) }
            }
            // Retry local edits not yet synced; no media files or fingerprints go to the server.
            for ((type, marker) in local) if ((known[type]?.updatedAt ?: 0) < marker.updatedAt)
                cloud.saveSkipMarker(key.episodeKey, key.cut, key.duration, encode(marker))
        } catch (e: CancellationException) { throw e }
          catch (_: Exception) { /* Local markers remain available offline. */ }
        local.values.toList()
    }

    suspend fun save(key: MarkerKey, type: SkipType, mode: String, start: Long = 0, end: Long = 0): List<SavedMarker> =
        withContext(Dispatchers.IO) {
            require(mode in setOf("manual", "learned", "auto", "hide"))
            if (mode == "manual" || mode == "learned") require(start >= 0 && end > start && end <= key.duration)
            if (account.isBlank() || cloud.localUserId() != account) return@withContext emptyList()
            val existing = local(key).firstOrNull { it.type == type }
            if (mode == "learned" && existing != null && existing.mode != "learned" && existing.mode != "auto")
                return@withContext local(key)
            val marker = SavedMarker(type, mode, start, end, maxOf(System.currentTimeMillis(), (existing?.updatedAt ?: 0) + 1))
            write(key, marker)
            local(key)
        }

    suspend fun templates(key: MarkerKey, kind: String): List<IntroTemplate> = withContext(Dispatchers.IO) {
        if (account.isBlank() || cloud.localUserId() != account) return@withContext emptyList()
        runCatching {
            val array = JSONArray(prefs.getString(templateKey(key, kind), "[]"))
            (0 until array.length()).mapNotNull { i ->
                val row = array.getJSONObject(i)
                val hashes = row.getJSONArray("hashes")
                IntroTemplate(row.getInt("episode"), row.getLong("length"),
                    (0 until hashes.length()).map { hashes.getString(it).toLong() }).takeIf { it.valid() }
            }.take(6)
        }.getOrDefault(emptyList())
    }

    suspend fun learn(key: MarkerKey, kind: String, template: IntroTemplate) = withContext(Dispatchers.IO) {
        if (account.isBlank() || cloud.localUserId() != account || !template.valid()) return@withContext
        val storage = templateKey(key, kind)
        val previous = templates(key, kind).filter { it.episode != template.episode }
        val array = JSONArray()
        (listOf(template) + previous).take(6).forEach { item ->
            array.put(JSONObject().put("episode", item.episode).put("length", item.lengthMs)
                .put("hashes", JSONArray(item.hashes.map { it.toString() })))
        }
        prefs.edit().putString(storage, array.toString()).apply()
        val keys = prefs.all.keys.filter { it.startsWith("template:") }
        if (keys.size > 64) prefs.edit().also { editor -> keys.filter { it != storage }.take(keys.size - 64).forEach { editor.remove(it) } }.apply()
    }
}
