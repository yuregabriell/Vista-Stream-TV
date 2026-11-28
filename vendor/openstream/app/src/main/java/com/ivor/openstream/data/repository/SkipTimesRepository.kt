package com.ivor.openstream.data.repository

import android.util.Log
import com.ivor.openstream.data.remote.TmdbApi
import com.ivor.openstream.data.streaming.BROWSER_USER_AGENT
import com.ivor.openstream.data.streaming.anime.AnimeEpisodeMapper
import com.ivor.openstream.domain.model.MediaIdentity
import com.ivor.openstream.domain.model.SkipSegment
import com.ivor.openstream.domain.model.SkipType
import com.ivor.openstream.domain.model.forDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/** Public, read-only metadata; only media IDs and duration are sent, never source URLs. */
@Singleton
class SkipTimesRepository @Inject constructor(
    @Named("StreamingClient") private val client: OkHttpClient,
    private val json: Json,
    private val episodeMapper: AnimeEpisodeMapper,
    private val tmdbApi: TmdbApi
) {
    private data class Cached(val time: Long, val segments: List<SkipSegment>)
    private val cache = object : LinkedHashMap<String, Cached>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Cached>?): Boolean = size > 128
    }

    suspend fun segmentsFor(identity: MediaIdentity, durationMs: Long, anime: Boolean): List<SkipSegment> =
        withContext(Dispatchers.IO) {
            if (durationMs <= 0 || identity.tmdbId <= 0) return@withContext emptyList()
            val key = identity.cacheKey + ":" + durationMs / 1_000
            synchronized(cache) { cache[key] }?.takeIf {
                System.currentTimeMillis() - it.time < if (it.segments.isEmpty()) 300_000L else 86_400_000L
            }?.let { return@withContext it.segments.forDuration(durationMs) }

            // Anime numbering is resolved by canonical mapping; never guess a different season by title.
            val animeTimes = if (anime) safe("AniSkip") {
                val mapped = episodeMapper.map(identity)
                val malId = mapped?.malId ?: return@safe emptyList()
                aniSkip(malId, if (identity.tmdbType == "movie") 1 else mapped.episode, durationMs)
            } else emptyList()
            val otherTimes = safe("SkipDB") {
                val imdb = identity.imdbId ?: tmdbApi.getExternalIds(identity.tmdbType, identity.tmdbId).imdbId
                if (imdb == null || !imdb.matches(Regex("tt[0-9]+"))) return@safe emptyList()
                skipDb(imdb, identity, durationMs)
            }
            val result = (animeTimes + otherTimes.filter { item -> animeTimes.none { it.type == item.type } })
                .forDuration(durationMs)
            synchronized(cache) { cache[key] = Cached(System.currentTimeMillis(), result) }
            result
        }

    private suspend fun safe(provider: String, block: suspend () -> List<SkipSegment>): List<SkipSegment> =
        try { block() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (e: Exception) {
            Log.w("SkipTimes", "$provider unavailable: ${e.javaClass.simpleName}")
            emptyList()
        }

    private fun fetch(url: okhttp3.HttpUrl): String? {
        val request = Request.Builder().url(url).header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json").build()
        // No segment service should hold up playback or spend the TV decoder's memory budget.
        return client.newBuilder().callTimeout(6, java.util.concurrent.TimeUnit.SECONDS).build()
            .newCall(request).execute().use { if (it.isSuccessful) it.body?.string()?.take(128_000) else null }
    }

    private fun aniSkip(malId: Int, episode: Int, durationMs: Long): List<SkipSegment> {
        val url = "https://api.aniskip.com/v2/skip-times/$malId/$episode".toHttpUrl().newBuilder()
            .addQueryParameter("types[]", "op")
            .addQueryParameter("types[]", "ed")
            .addQueryParameter("types[]", "recap")
            .addQueryParameter("episodeLength", (durationMs / 1000.0).toString()).build()
        val body = fetch(url) ?: return emptyList()
        val response = json.decodeFromString(AniSkipResponse.serializer(), body)
        if (!response.found) return emptyList()
        return response.results.mapNotNull { result ->
            val type = when (result.skipType) {
                "op" -> SkipType.INTRO
                "recap" -> SkipType.RECAP
                "ed" -> SkipType.CREDITS
                // Mixed OP/ED may contain actual story.
                else -> return@mapNotNull null
            }
            val interval = result.interval ?: return@mapNotNull null
            if (!interval.startTime.isFinite() || !interval.endTime.isFinite() || !result.episodeLength.isFinite()) return@mapNotNull null
            val length = (result.episodeLength * 1000).toLong()
            if (length <= 0 || kotlin.math.abs(length - durationMs) > 2_000) return@mapNotNull null
            SkipSegment(type, (interval.startTime * 1000).toLong(), (interval.endTime * 1000).toLong(),
                length, autoNextSafe = type == SkipType.CREDITS)
        }.forDuration(durationMs)
    }

    private fun skipDb(imdb: String, identity: MediaIdentity, durationMs: Long): List<SkipSegment> {
        val builder = "https://api.skipdb.tv/api/segments".toHttpUrl().newBuilder()
            .addQueryParameter("imdb_id", imdb)
            .addQueryParameter("duration", (durationMs / 1000.0).toString())
            .addQueryParameter("adjust", "conservative")
        if (identity.tmdbType != "movie") {
            builder.addQueryParameter("season", identity.season.toString())
            builder.addQueryParameter("episode", identity.episode.toString())
        }
        val body = fetch(builder.build()) ?: return emptyList()
        val response = json.decodeFromString(SkipDbResponse.serializer(), body)
        return parseSkipDbSegments(response, durationMs)
    }
}

@Serializable
internal data class SkipDbResponse(val segments: Map<String, SkipDbWindow?> = emptyMap())
@Serializable
internal data class SkipDbWindow(
    val start_ms: Long = 0, val end_ms: Long? = null,
    val match: String = "", val confidence: Double = 0.0
)

internal fun parseSkipDbSegments(response: SkipDbResponse, durationMs: Long): List<SkipSegment> =
    response.segments.mapNotNull { (name, window) ->
        val value = window ?: return@mapNotNull null
        val type = when (name) {
            "intro" -> SkipType.INTRO
            "recap" -> SkipType.RECAP
            "outro" -> SkipType.CREDITS
            "preview" -> SkipType.PREVIEW
            else -> return@mapNotNull null
        }
        // The server estimates shifted timestamps. Do not offer uncertain cuts as exact.
        if (value.match != "exact" || value.confidence < 0.65) return@mapNotNull null
        val end = value.end_ms ?: return@mapNotNull null
        SkipSegment(type, value.start_ms, end, durationMs, autoNextSafe = type == SkipType.CREDITS)
    }.forDuration(durationMs)

@Serializable
private data class AniSkipResponse(val found: Boolean = false, val results: List<AniSkipResult> = emptyList())
@Serializable
private data class AniSkipResult(
    val skipType: String? = null, val interval: AniSkipInterval? = null, val episodeLength: Double = 0.0
)
@Serializable
private data class AniSkipInterval(val startTime: Double = 0.0, val endTime: Double = 0.0)
