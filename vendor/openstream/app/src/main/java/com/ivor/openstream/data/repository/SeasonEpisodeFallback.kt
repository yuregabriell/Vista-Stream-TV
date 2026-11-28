package com.ivor.openstream.data.repository

import com.ivor.openstream.data.remote.model.AnimeDetailsDto
import com.ivor.openstream.data.remote.model.EpisodeDto
import com.ivor.openstream.data.remote.model.SeasonDetailsDto

/**
 * The title summary may still be available when the individual season endpoint fails.
 * Only use episode numbers supported by the catalog's last/next aired markers.
 * Do not invent episode dates, artwork, ratings or real TMDB episode IDs.
 */
internal object SeasonEpisodeFallback {
    fun fromSummary(details: AnimeDetailsDto, seasonNumber: Int): SeasonDetailsDto? {
        if (seasonNumber <= 0) return null
        val season = details.seasons.orEmpty().firstOrNull { it.seasonNumber == seasonNumber }
            ?: return null
        val count = season.episodeCount.coerceIn(0, 5_000)
        val last = details.lastEpisodeToAir
        val next = details.nextEpisodeToAir
        val aired = when {
            last != null && last.seasonNumber > seasonNumber -> count
            last != null && last.seasonNumber == seasonNumber -> last.episodeNumber
            next != null && next.seasonNumber == seasonNumber -> next.episodeNumber - 1
            else -> 0
        }.coerceIn(0, count)
        val numbers = (1..aired).toMutableList()
        if (next != null && next.seasonNumber == seasonNumber &&
            next.episodeNumber in 1..count && !next.airDate.isNullOrBlank() &&
            next.episodeNumber !in numbers) {
            numbers.add(next.episodeNumber)
        }
        if (numbers.isEmpty()) return null
        val episodes = numbers.sorted().map { number ->
            val marker = listOfNotNull(last, next).firstOrNull {
                it.seasonNumber == seasonNumber && it.episodeNumber == number
            }
            EpisodeDto(
                airDate = marker?.airDate,
                episodeNumber = number,
                id = -number,
                name = marker?.name?.takeIf { it.isNotBlank() } ?: "Episódio $number",
                seasonNumber = seasonNumber,
                showId = details.id
            )
        }
        return SeasonDetailsDto(
            airDate = season.airDate, episodes = episodes, name = season.name,
            overview = season.overview, id = season.id, posterPath = season.posterPath,
            seasonNumber = seasonNumber
        )
    }
}
