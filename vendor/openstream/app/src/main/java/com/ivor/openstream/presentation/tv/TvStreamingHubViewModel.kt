package com.ivor.openstream.presentation.tv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ivor.openstream.data.remote.TmdbApi
import com.ivor.openstream.data.remote.TvStreamingProvidersAddon
import com.ivor.openstream.data.remote.model.WatchProviderDto
import com.ivor.openstream.data.remote.model.AnimeDto
import com.ivor.openstream.presentation.home.HomeRail
import com.ivor.openstream.presentation.home.HomeUiState
import com.ivor.openstream.presentation.home.RailStyle
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class TvStreamingHubViewModel @Inject constructor(private val api: TmdbApi, private val addon: TvStreamingProvidersAddon): ViewModel() {
    private val _providers = MutableStateFlow<List<WatchProviderDto>>(emptyList())
    val providers: StateFlow<List<WatchProviderDto>> = _providers
    private val _selected = MutableStateFlow<WatchProviderDto?>(null)
    val selected: StateFlow<WatchProviderDto?> = _selected
    private val _feed = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val feed: StateFlow<HomeUiState> = _feed
    private val _loadingDirectory = MutableStateFlow(false)
    val loadingDirectory: StateFlow<Boolean> = _loadingDirectory
    private var directoryJob: Job? = null
    private var feedJob: Job? = null
    private val cache = LinkedHashMap<Int, Pair<Long,HomeUiState.Success>>(8,0.75f,true)
    val enabled = addon.enabled

    fun loadDirectory() {
        if (directoryJob?.isActive == true || _providers.value.isNotEmpty() || !addon.enabled.value) return
        directoryJob = viewModelScope.launch {
            _loadingDirectory.value = true
            try { _providers.value = addon.directory() }
            finally { _loadingDirectory.value = false }
        }
    }
    fun choose(provider: WatchProviderDto?) {
        feedJob?.cancel()
        _selected.value = provider
        if (provider == null) return
        val hit = cache[provider.providerId]
        if (hit != null && System.currentTimeMillis() - hit.first < 30*60_000L) {
            _feed.value = hit.second
            return
        }
        _feed.value = HomeUiState.Loading
        feedJob = viewModelScope.launch {
            val rails = mutableListOf<HomeRail>()
            val name = provider.providerName
            try {
                suspend fun titles(type: String, genre: Int? = null, recent: Boolean = false): List<AnimeDto> {
                    val filters = mutableMapOf("page" to "1", "watch_region" to "PT",
                        "with_watch_providers" to provider.providerId.toString(),
                        "with_watch_monetization_types" to "flatrate|free|ads", "include_adult" to "false",
                        "language" to "pt-PT", "sort_by" to "popularity.desc")
                    if (genre != null) filters["with_genres"] = genre.toString()
                    if (recent) filters[if(type=="movie") "primary_release_date.gte" else "first_air_date.gte"] =
                        java.time.LocalDate.now().minusMonths(6).toString()
                    val response = if(type=="movie") api.discoverMovieWith(filters) else api.discoverTvWith(filters)
                    return response.results.filter { it.posterPath != null }.map { it.copy(mediaType=type) }.take(18)
                }
                suspend fun rail(key: String, label: String, type: String, genre: Int? = null, recent: Boolean = false) {
                    val list = try { titles(type,genre,recent) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { emptyList() }
                    if (list.isNotEmpty()) {
                        rails.add(HomeRail(key,label,RailStyle.POSTER,list))
                        val hero = rails.flatMap { it.items }.distinctBy { it.mediaType to it.id }.take(12)
                        _feed.value = HomeUiState.Success(hero,rails.toList())
                    }
                }
                // Sequential, incremental loading limits the number of simultaneous requests on TV.
                rail("series","Séries populares · $name","tv")
                rail("movies","Filmes populares · $name","movie")
                rail("new-series","Séries recentes","tv",recent=true)
                rail("new-movies","Filmes recentes","movie",recent=true)
                rail("animation","Animação","tv",16)
                rail("action","Ação e aventura","movie",28)
                rail("drama","Drama","tv",18)
                rail("doc","Documentários","tv",99)
                if (rails.isEmpty()) _feed.value = HomeUiState.Error("Não foi possível encontrar conteúdo incluído nesta plataforma.")
                else (_feed.value as? HomeUiState.Success)?.let {
                    cache[provider.providerId] = System.currentTimeMillis() to it
                    while(cache.size>4) cache.remove(cache.keys.first())
                }
            } catch (e: CancellationException) { throw e }
        }
    }
    fun stop() { feedJob?.cancel(); directoryJob?.cancel() }
}
