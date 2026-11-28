package com.ivor.openstream.data.repository

import com.ivor.openstream.data.remote.model.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class SeasonEpisodeFallbackTest {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private fun title(last: AiringEpisodeDto? = null, next: AiringEpisodeDto? = null) =
        AnimeDetailsDto(
            id = 42, tvName = "Example", overview = "", posterPath = null,
            backdropPath = null, voteAverage = 0.0,
            seasons = listOf(SeasonDto(10, "Season 1", "", null, 1, 12, null)),
            lastEpisodeToAir = last, nextEpisodeToAir = next
        )

    @Test fun sparseSeasonResponseDoesNotDiscardAllEpisodes() {
        val result = json.decodeFromString(SeasonDetailsDto.serializer(), """
            {"id":10,"season_number":1,"episodes":[
              {"id":123,"season_number":1,"episode_number":1,"name":"Pilot","production_code":null},
              {"id":124,"season_number":1,"episode_number":2,"name":null}
            ]}
        """.trimIndent())
        assertEquals(listOf(1, 2), result.episodes.map { it.episodeNumber })
        assertEquals(0, result.episodes[0].showId)
    }

    @Test fun reportedAiredEpisodesAndDatedNextEpisodeAreRecovered() {
        val result = SeasonEpisodeFallback.fromSummary(title(
            last = AiringEpisodeDto("2026-11-01", 8, 1, "Eight"),
            next = AiringEpisodeDto("2026-12-01", 9, 1, "Nine")
        ), 1)!!
        assertEquals((1..9).toList(), result.episodes.map { it.episodeNumber })
        assertEquals("Eight", result.episodes[7].name)
        assertEquals("2026-12-01", result.episodes[8].airDate)
        assertNull(result.episodes[0].airDate)
        assertEquals(42, result.episodes[0].showId)
    }

    @Test fun unknownAiringDoesNotInventEpisodes() {
        assertNull(SeasonEpisodeFallback.fromSummary(title(), 1))
    }

    @Test fun completeReportedSeasonRestoresTwelveEpisodes() {
        val result = SeasonEpisodeFallback.fromSummary(title(
            last = AiringEpisodeDto("2026-11-01", 12, 1)
        ), 1)!!
        assertEquals((1..12).toList(), result.episodes.map { it.episodeNumber })
        assertEquals(12, result.episodes.map { it.id }.distinct().size)
    }
}
