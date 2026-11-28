package com.ivor.openstream.presentation.player

import com.ivor.openstream.ui.theme.onScrim
import com.ivor.openstream.presentation.lists.AddToListSheet
import com.ivor.openstream.presentation.player.components.PlayerInfoSections
import androidx.compose.ui.unit.min
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import android.app.DownloadManager
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import com.ivor.openstream.presentation.tv.TvButton
import com.ivor.openstream.presentation.tv.TvOutlinedButton
import com.ivor.openstream.presentation.tv.TV_BACKDROP_BASE
import com.ivor.openstream.presentation.tv.TvPlayerLoading
import com.ivor.openstream.presentation.tv.TvPlayerLoadingStatus
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.collect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import coil3.compose.AsyncImage
import com.ivor.openstream.R
import com.ivor.openstream.data.remote.model.SubtitleDto
import com.ivor.openstream.presentation.catalog.VistaStreamMime
import com.ivor.openstream.presentation.player.components.ExoPlayerView
import com.ivor.openstream.presentation.player.components.MANUAL_SKIP_MS
import com.ivor.openstream.domain.model.forDuration
import com.ivor.openstream.domain.model.SkipSegment
import com.ivor.openstream.domain.model.SkipType
import com.ivor.openstream.domain.model.combineSkipSegments
import com.ivor.openstream.domain.model.activeAt
import com.ivor.openstream.data.recognition.*
import com.ivor.openstream.presentation.player.components.SmartSkipEditorModel
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.ivor.openstream.data.settings.PipAction
import com.ivor.openstream.presentation.player.components.CastDeviceSheet
import com.ivor.openstream.presentation.player.components.CastPlaybackView
import com.ivor.openstream.presentation.player.components.SourcesPageActions
import com.ivor.openstream.presentation.player.components.SourcesPanel
import com.ivor.openstream.presentation.player.components.UpNextOverlay
import com.ivor.openstream.presentation.player.components.PlayerInfoPanel
import com.ivor.openstream.presentation.components.ExpressiveBackButton
import com.ivor.openstream.presentation.components.ExpressiveMotion
import com.ivor.openstream.presentation.components.LocalWindowWidthClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import com.ivor.openstream.ui.theme.ExpressiveShapes
import androidx.compose.runtime.key

/**
 * How far into a title a resume has to be before the chip offers to start over. A few seconds in is
 * not a decision the viewer made, and a chip for it would only be in the way.
 */
private const val RESUME_CHIP_MIN_MS = 15_000L

@androidx.annotation.OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(
    mediaType: String,
    tmdbId: Int,
    season: Int,
    episode: Int,
    downloadId: String? = null,
    localMediaId: Long? = null,
    onBackClick: () -> Unit,
    onEpisodeClick: (season: Int, episode: Int) -> Unit,
    onEpisodeDetailsClick: (season: Int, episode: Int) -> Unit = onEpisodeClick,
    onOpenDetails: (mediaType: String, id: Int) -> Unit = { _, _ -> },
    onOpenTitle: (id: Int, mediaType: String) -> Unit = { _, _ -> },
    /** Android TV: the player gets D-pad controls, media notifications and a leanback start. */
    tvControls: Boolean = false,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity
    
    // Collect specific state updates
    val nextEpisodes by viewModel.nextEpisodes.collectAsState()
    val isLoadingEpisodes by viewModel.isLoadingEpisodes.collectAsState()
    val remoteSubtitles by viewModel.remoteSubtitles.collectAsState()
    val mediaDetails by viewModel.mediaDetails.collectAsState()
    val currentEpisode by viewModel.currentEpisode.collectAsState()
    val captionSettings by viewModel.captionSettings.collectAsState()
    val videoShaders by viewModel.videoShaders.collectAsState()
    val serversState by viewModel.serversState.collectAsState()
    val activeServer by viewModel.activeServer.collectAsState()
    val currentDownload by viewModel.currentDownload.collectAsState()
    val startPositionMs by viewModel.startPositionMs.collectAsState()
    val nextEpisode by viewModel.nextEpisode.collectAsState()
    val preferredAudioLanguage by viewModel.preferredAudioLanguage.collectAsState()
    val seasonEpisodes by viewModel.seasonEpisodes.collectAsState()
    val episodeProgress by viewModel.episodeProgress.collectAsState()
    val isSaved by viewModel.isSaved.collectAsState()
    val saveLists by viewModel.lists.collectAsState()
    val memberOf by viewModel.memberOf.collectAsState()
    var showListSheet by remember { mutableStateOf(false) }
    val sleepTimer by viewModel.sleepTimer.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val preferredSubtitleLanguage by viewModel.preferredSubtitleLanguage.collectAsState()
    val castStatus by viewModel.castStatus.collectAsState()
    val castError by viewModel.castError.collectAsState()
    val castLoading by viewModel.castLoading.collectAsState()
    val castSubtitles by viewModel.castSubtitles.collectAsState()
    val isCasting = castStatus.isCasting
    // Back leaves TV playback entirely; next-episode navigation must NOT call this.
    val exitPlayer: () -> Unit = {
        if (tvControls) viewModel.stopPlaybackOnTvExit()
        onBackClick()
    }
    var showCastSheet by remember { mutableStateOf(false) }
    val enterPictureInPicture = rememberEnterPictureInPicture()

    val isLocalOrDownloaded = downloadId != null || localMediaId != null
    var localVideoUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var downloadMimeType by rememberSaveable { mutableStateOf<String?>(null) }
    var isResolvingLocalUri by remember { mutableStateOf(isLocalOrDownloaded) }
    var showServerPicker by rememberSaveable { mutableStateOf(false) }
    var resumePositionMs by rememberSaveable(tmdbId, season, episode, downloadId, localMediaId) {
        mutableLongStateOf(0L)
    }
    // The position this session actually resumed from, for the chip that offers to start over. Not
    // saveable on purpose: after a rotation the chip has had its chance, and the position itself is
    // kept by [resumePositionMs].
    var resumedFromMs by remember(tmdbId, season, episode, downloadId, localMediaId) {
        mutableStateOf<Long?>(null)
    }
    var sessionPlaybackSpeed by rememberSaveable(tmdbId, season, episode, downloadId, localMediaId) {
        mutableFloatStateOf(viewModel.appSettings.value.defaultSpeed)
    }
    val snackbarHostState = remember { SnackbarHostState() }

    val providerSubtitles = remember(activeServer) {
        activeServer?.subtitles.orEmpty().mapIndexed { index, subtitle ->
            SubtitleDto(
                id = "provider_${activeServer?.id}_$index",
                url = subtitle.url,
                display = subtitle.label,
                language = subtitle.language,
                source = activeServer?.providerName
            )
        }
    }
    val allSubtitles = remember(remoteSubtitles, providerSubtitles) {
        (providerSubtitles + remoteSubtitles).distinctBy { it.url }
    }
    // The TV gets the same subtitles, starting with the remembered language.
    LaunchedEffect(allSubtitles, preferredSubtitleLanguage) {
        viewModel.setCastSubtitleCandidates(allSubtitles, preferredSubtitleLanguage)
    }
    // Source verification runs only for online URLs whose format is unknown. This
    // prevents Media3 treating extensionless HLS as progressive MP4 and immediately
    // failing over to another source before its actual format can be identified.
    val sourceToInspect = activeServer
    val sourceNeedsInspection = sourceToInspect != null && !isLocalOrDownloaded &&
        // Media3 already recognises .m3u8/.mp4/.mpd and explicit MIME hints.
        // Do not block the first playable TV stream on unnecessary HTTP probes.
        sourceToInspect.mimeType == null && sourceToInspect.streamType == "STREAM"
    var inspectingSource by remember(activeServer?.url, isLocalOrDownloaded) {
        mutableStateOf(sourceNeedsInspection)
    }
    var inspectedMime by remember(activeServer?.url, isLocalOrDownloaded) {
        mutableStateOf<String?>(null)
    }
    LaunchedEffect(activeServer?.url, isLocalOrDownloaded) {
        val selected = activeServer
        if (!sourceNeedsInspection || selected == null) {
            inspectingSource = false
            return@LaunchedEffect
        }
        val report = VistaStreamMime.inspect(selected)
        if (report.unsupportedReason != null) {
            inspectingSource = false
            viewModel.onSourcePreflightFailed(report.unsupportedReason)
        } else {
            inspectedMime = report.mime
            inspectingSource = false
        }
    }
    // Hold playback until the saved position and source format are known.
    val videoUrl = (localVideoUrl ?: activeServer?.url)
        ?.takeIf { startPositionMs != null && !inspectingSource }
    var showUpNext by remember(tmdbId, season, episode, videoUrl) { mutableStateOf(false) }
    var timedCreditsActive by remember(tmdbId, season, episode, videoUrl) { mutableStateOf(false) }
    var measuredDuration by remember(tmdbId, season, episode, videoUrl) { mutableStateOf(0L) }
    var catalogSegments by remember(tmdbId, season, episode, videoUrl, measuredDuration) { mutableStateOf<List<SkipSegment>>(emptyList()) }
    val recognitionStore = remember(context) { RecognitionStore(context) }
    val recognitionScope = rememberCoroutineScope()
    val safePhone = !tvControls && !com.ivor.openstream.presentation.tv.TvDetect.isTv(context)
    var recognitionEnabled by remember { mutableStateOf(recognitionStore.enabled) }
    val markerKey = remember(mediaType, tmdbId, season, episode, videoUrl, measuredDuration) {
        videoUrl?.let { MarkerKey.create(mediaType, tmdbId, season, episode, it, measuredDuration) }
    }
    var savedMarkers by remember(markerKey) { mutableStateOf<List<SavedMarker>>(emptyList()) }
    var visualTemplates by remember(markerKey) { mutableStateOf<List<IntroTemplate>>(emptyList()) }
    var audioStatus by remember(markerKey) { mutableStateOf("") }
    var audioRequested by remember(markerKey) { mutableStateOf(false) }
    var pendingSync by remember(markerKey) { mutableStateOf(0) }
    val baseSegments = remember(activeServer?.skipSegments, catalogSegments, measuredDuration) {
        combineSkipSegments(activeServer?.skipSegments.orEmpty(), catalogSegments, measuredDuration)
    }
    val skipSegments = remember(baseSegments, savedMarkers, measuredDuration) {
        applyMarkers(baseSegments, savedMarkers, measuredDuration)
    }
    LaunchedEffect(markerKey, pendingSync) {
        val key = markerKey ?: return@LaunchedEffect
        savedMarkers = recognitionStore.load(key, sync = false)
        // Never compete with startup for bandwidth on the TV.
        kotlinx.coroutines.delay(3_000L)
        savedMarkers = recognitionStore.load(key)
    }
    LaunchedEffect(markerKey, safePhone) {
        val key = markerKey ?: return@LaunchedEffect
        if (safePhone && mediaType == "tv") visualTemplates = recognitionStore.templates(key, "vision")
    }
    val visualMatcher = remember(markerKey, visualTemplates, recognitionEnabled) { RecognitionMatcher(episode, visualTemplates) }
    val knownIntro = skipSegments.firstOrNull { it.type == SkipType.INTRO }
        ?.takeUnless { savedMarkers.any { marker -> marker.type == SkipType.INTRO && marker.mode == "learned" } }
    val hiddenIntro = savedMarkers.any { it.type == SkipType.INTRO && it.mode == "hide" }
    val saveMarker: (SkipType, String, Long, Long) -> Unit = { type, mode, start, end ->
        val key = markerKey
        if (key != null) recognitionScope.launch {
            try {
                val result = recognitionStore.save(key, type, mode, start, end)
                savedMarkers = result
                pendingSync++
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { android.widget.Toast.makeText(context, "Marcação inválida.", android.widget.Toast.LENGTH_SHORT).show() }
        }
    }
    val recognitionEditor = markerKey?.let {
        SmartSkipEditorModel(measuredDuration, 0, skipSegments, recognitionEnabled,
            safePhone && mediaType == "tv", safePhone && mediaType == "tv" &&
                android.net.Uri.parse(videoUrl ?: "").scheme in setOf("file", "content"),
            audioStatus, { enabled -> recognitionEnabled = enabled; recognitionStore.enabled = enabled },
            { audioRequested = true }, saveMarker)
    }
    LaunchedEffect(tmdbId, season, episode, videoUrl, measuredDuration, mediaDetails?.id, isCasting) {
        val details = mediaDetails ?: return@LaunchedEffect
        if (videoUrl == null || measuredDuration <= 0L || details.id != tmdbId || isCasting || localMediaId != null) return@LaunchedEffect
        kotlinx.coroutines.delay(3_000L)
        catalogSegments = viewModel.loadSkipSegments(details, mediaType, season, episode, measuredDuration)
    }
    var upNextDismissed by remember(tmdbId, season, episode) { mutableStateOf(false) }

    LaunchedEffect(videoUrl) {
        videoUrl?.let { viewModel.onMediaLoaded(it, downloadId) }
    }

    LaunchedEffect(startPositionMs) {
        val saved = startPositionMs ?: return@LaunchedEffect
        if (resumePositionMs == 0L && saved > 0L) {
            resumePositionMs = saved
            if (saved >= RESUME_CHIP_MIN_MS) resumedFromMs = saved
        }
    }

    // Fullscreen state
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var isRotationLocked by rememberSaveable { mutableStateOf(false) }
    val isInPictureInPicture = rememberIsInPictureInPicture()
    // Picture-in-picture shows the bare video, exactly like fullscreen minus the chrome.
    // A TV never shows the phone's info panel under the video, not even while a source is found.
    val isImmersive = isFullscreen || isInPictureInPicture || tvControls
    var isVideoPlaying by remember { mutableStateOf(false) }
    LaunchedEffect(markerKey, audioRequested, isVideoPlaying) {
        val key = markerKey ?: return@LaunchedEffect
        val url = videoUrl ?: return@LaunchedEffect
        if (!audioRequested || !safePhone || mediaType != "tv" || isCasting || isVideoPlaying || hiddenIntro ||
            android.net.Uri.parse(url).scheme !in setOf("file", "content")) return@LaunchedEffect
        audioStatus = "A analisar áudio local..."
        try {
            val refs = recognitionStore.templates(key, "audio")
            val matcher = RecognitionMatcher(episode, refs)
            val intro = knownIntro
            val samples = LocalAudioScanner.scan(context, url, intro?.startMs ?: 0L, intro?.endMs ?: SCAN_LIMIT_MS)
            var found = false
            for (sample in samples) {
                val (template, candidate) = matcher.add(sample, intro, measuredDuration)
                if (template != null) {
                    recognitionStore.learn(key, "audio", template)
                    audioStatus = "Assinatura de abertura aprendida."
                    found = true; break
                }
                if (candidate != null && intro == null) {
                    saveMarker(SkipType.INTRO, "learned", candidate.startMs, candidate.endMs)
                    audioStatus = "Abertura semelhante encontrada."
                    found = true; break
                }
            }
            if (!found) audioStatus = "Sem correspondência confiável neste ficheiro."
        } finally { audioRequested = false }
    }
    var togglePlaybackSignal by remember { mutableIntStateOf(0) }

    PictureInPictureEffect(
        enabled = videoUrl != null && !isCasting,
        isPlaying = isVideoPlaying,
        onTogglePlayback = { togglePlaybackSignal++ },
        leftAction = appSettings.pipLeftAction,
        rightAction = appSettings.pipRightAction,
        seekStepSeconds = appSettings.seekStepSeconds,
        canGoNext = nextEpisode != null,
        onAction = { action ->
            val player = viewModel.player
            val position = player.currentPosition.coerceAtLeast(0L)
            val stepMs = appSettings.seekStepSeconds * 1_000L
            when (action) {
                PipAction.REWIND -> player.seekTo((position - stepMs).coerceAtLeast(0L))
                PipAction.FORWARD -> player.seekTo(position + stepMs)
                PipAction.NEXT_EPISODE -> nextEpisode?.let { onEpisodeClick(it.season, it.episode) }
                PipAction.SKIP_INTRO -> {
                    skipSegments.forDuration(player.duration.coerceAtLeast(0L))
                        .activeAt(position)?.takeIf { it.type == SkipType.INTRO || it.type == SkipType.RECAP }
                        ?.let { player.seekTo(it.endMs) }
                }
            }
        }
    )

    // Trigger data fetch
    LaunchedEffect(tmdbId, season, episode, downloadId, localMediaId) {
        if (localMediaId != null) {
            isResolvingLocalUri = true
            val item = viewModel.getLocalMedia(localMediaId)
            if (item != null) {
                localVideoUrl = item.uri
            }
            isResolvingLocalUri = false
            viewModel.loadLocalMedia(localMediaId)
        } else {
            if (downloadId != null) {
                isResolvingLocalUri = true
                val uri = viewModel.getPlaybackUri(downloadId)
                downloadMimeType = viewModel.getPlaybackMimeType(downloadId)
                if (uri != null) {
                    localVideoUrl = uri
                }
                isResolvingLocalUri = false
            }
            viewModel.loadSeasonDetails(
                mediaType = mediaType,
                tmdbId = tmdbId,
                seasonNumber = season,
                currentEpisodeNumber = episode,
                resolveStreams = downloadId == null
            )
        }
    }

    // Read in composition: the snackbar is shown from a coroutine where stringResource is unavailable.
    val sourcesActionLabel = stringResource(R.string.sheet_sources)
    val noHealthyMessage = stringResource(R.string.player_no_healthy_action)
    LaunchedEffect(Unit) {
        viewModel.playerEvents.collect { message ->
            val needsSourceAction = message == noHealthyMessage
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = if (needsSourceAction) sourcesActionLabel else null,
                duration = if (needsSourceAction) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                showServerPicker = true
            }
        }
    }
    
    // Dynamic Title for Player HUD
    val playerTitle = if (localMediaId != null) {
        mediaDetails?.name ?: stringResource(R.string.local_file)
    } else if (mediaType == "movie") {
        mediaDetails?.name ?: stringResource(R.string.details_movie)
    } else {
        mediaDetails?.name ?: stringResource(R.string.player_show_fallback)
    }
    val playerSubtitle = if (localMediaId != null || mediaType == "movie") "" else {
        val epName = currentEpisode?.name ?: stringResource(R.string.misc_episode_number, episode)
        "S$season:E$episode • $epName"
    }

    // Fullscreen management
    fun enterFullscreen() {
        activity?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            val window = act.window
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            setCutoutMode(window, drawIntoCutout = true)
        }
        isFullscreen = true
    }

    // Fullscreen follows the sensor between both landscape sides; locking pins the current side.
    fun toggleRotationLock() {
        val act = activity ?: return
        isRotationLocked = !isRotationLocked
        act.requestedOrientation = if (isRotationLocked) {
            @Suppress("DEPRECATION")
            val rotation = act.windowManager.defaultDisplay.rotation
            if (rotation == android.view.Surface.ROTATION_270) {
                ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    fun exitFullscreen() {
        isRotationLocked = false
        activity?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            val window = act.window
            WindowCompat.setDecorFitsSystemWindows(window, true)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.systemBars())
            setCutoutMode(window, drawIntoCutout = false)
        }
        isFullscreen = false
    }

    // The video is on the TV: the phone shows remote controls inline, not a fullscreen player.
    LaunchedEffect(isCasting) {
        if (isCasting && isFullscreen) exitFullscreen()
    }

    // On a TV the player opens immersive: a 10-foot screen has no use for the surrounding chrome.
    LaunchedEffect(tvControls) {
        if (tvControls && !isFullscreen) enterFullscreen()
    }

    // Handle back press in fullscreen -- exit fullscreen instead of navigating back
    BackHandler(enabled = !tvControls && isFullscreen) {
        exitFullscreen()
    }
    // Android TV: closing an open source picker leaves the player.
    BackHandler(enabled = tvControls && showServerPicker) {
        showServerPicker = false
    }

    // The current NavBackStackEntry reaches STOP when another TV screen covers it,
    // sometimes before its transition removes it from composition.
    val playerLifecycle = LocalLifecycleOwner.current
    DisposableEffect(playerLifecycle, tvControls, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (tvControls && event == Lifecycle.Event.ON_STOP) {
                viewModel.stopPlaybackOnTvExit()
            }
        }
        playerLifecycle.lifecycle.addObserver(observer)
        onDispose { playerLifecycle.lifecycle.removeObserver(observer) }
    }

    // The TV player must release its shared Media3 session on *every* navigation
    // away (system Back, replacement route, episode details, Home). Explicit back
    // callbacks alone miss the NavController's own pop and leave audio behind.
    DisposableEffect(tvControls, viewModel) {
        onDispose {
            if (tvControls) viewModel.stopPlaybackOnTvExit()
        }
    }

    // Clean up on dispose
    DisposableEffect(Unit) {
        onDispose {
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val window = act.window
                WindowCompat.setDecorFitsSystemWindows(window, true)
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
                setCutoutMode(window, drawIntoCutout = false)
                // Hand brightness back to the system after the player's swipe gesture.
                window.attributes = window.attributes.apply {
                    screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
    }

    val onNextClick: (() -> Unit)? = nextEpisode?.let { target ->
        { onEpisodeClick(target.season, target.episode) }
    }

    // Ask before a stream runs on mobile data, once per app run, with a way out of the dialog.
    val dataWarningMessage = stringResource(R.string.st_data_mobile_now_hint)
    var showDataWarning by remember { mutableStateOf(false) }
    LaunchedEffect(videoUrl, appSettings.warnBeforeMeteredStream) {
        if (videoUrl != null && appSettings.warnBeforeMeteredStream) {
            if (viewModel.shouldWarnBeforeStreaming()) showDataWarning = true
        }
    }
    if (showDataWarning) {
        if (tvControls) {
            // TV: the same question as an in-place overlay with a focus ring on each
            // answer, instead of an AlertDialog — a remote cannot dismiss a dialog
            // window, and focus would be trapped behind the video surface.
            val dataWarningTitle = stringResource(R.string.st_data_mobile_now)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.widthIn(max = 520.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                Icons.Default.DataUsage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(dataWarningTitle, style = MaterialTheme.typography.headlineSmall)
                        }
                        Text(dataWarningMessage, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvButton(onClick = {
                                viewModel.markDataWarningAnswered()
                                showDataWarning = false
                            }) {
                                Text(stringResource(R.string.action_continue_anyway))
                            }
                            TvOutlinedButton(onClick = {
                                // Lower the ceiling for this playback and stop asking on this network.
                                viewModel.markDataWarningAnswered()
                                viewModel.setWarnBeforeMeteredStream(false)
                                viewModel.capVideoHeight(480)
                                showDataWarning = false
                            }) {
                                Text(stringResource(R.string.action_play_small, 480))
                            }
                        }
                    }
                }
            }
        } else {
            // Phone only (guarded above by the tvControls branch): an AlertDialog
            // window works under touch, and a TV never reaches this branch.
            AlertDialog(
            onDismissRequest = { viewModel.markDataWarningAnswered(); showDataWarning = false },
            icon = { Icon(Icons.Default.DataUsage, contentDescription = null) },
            title = { Text(stringResource(R.string.st_data_mobile_now)) },
            text = { Text(dataWarningMessage) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.markDataWarningAnswered()
                    showDataWarning = false
                }) { Text(stringResource(R.string.action_continue_anyway)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    // Lower the ceiling for this playback and stop asking on this network.
                    viewModel.markDataWarningAnswered()
                    viewModel.setWarnBeforeMeteredStream(false)
                    viewModel.capVideoHeight(480)
                    showDataWarning = false
                }) { Text(stringResource(R.string.action_play_small, 480)) }
            }
        )
        }
    }

    val sourceActions = SourcesPageActions(
        onSelect = { server ->
            viewModel.selectServer(server.id)
            showServerPicker = false
        },
        onRetry = viewModel::retryResolution,
        onDownload = { server ->
            viewModel.downloadVideo(server)
        }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // One Box for every layout, so switching between them (rotation, fullscreen) only changes
        // sizes and never recreates the video view.
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isImmersive) PaddingValues(0.dp) else WindowInsets.statusBars.asPaddingValues())
        ) {
            // Wide windows (tablets in landscape, desktop) use YouTube's desktop layout: the video in
            // the top-left corner with what's playing under it, and the queue in a column on the right.
            // Narrower ones stack everything under a full-width 16:9 video.
            // Expanded starts at 840.dp, matching the previous hand-rolled breakpoint exactly.
            val wide = LocalWindowWidthClass.current == WindowWidthSizeClass.Expanded
            val sideBySide = !isImmersive && wide
            val gutter = if (wide) 16.dp else 0.dp
            val queueWidth = if (wide) (maxWidth * 0.32f).coerceIn(340.dp, 420.dp) else 0.dp
            val columnWidth = maxWidth - queueWidth - gutter
            val videoHeight = if (wide) {
                // Leaves room under the video for the title and actions.
                min((columnWidth - gutter) * 9f / 16f, maxHeight * 0.66f)
            } else {
                // Tall tablets in portrait would otherwise give the video half the screen.
                min(maxWidth * 9f / 16f, maxHeight * 0.45f)
            }
            val videoWidth = if (wide) videoHeight * 16f / 9f else maxWidth

            // 1. Video Player Area - Always present, size depends on isFullscreen
            // Fades follow the theme (instant with reduced motion).
            val videoFade = ExpressiveMotion.finiteEffectsSpec()
            val videoModifier = if (isImmersive) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .align(if (sideBySide) Alignment.TopStart else Alignment.TopCenter)
                    .padding(start = gutter, top = gutter)
                    .size(width = videoWidth, height = videoHeight)
            }

            Box(
                modifier = videoModifier
                    .background(MaterialTheme.colorScheme.scrim)
            ) {
            AnimatedContent(
                targetState = videoUrl != null,
                transitionSpec = {
                    fadeIn(videoFade) togetherWith
                    fadeOut(videoFade)
                },
                label = "PlayerState"
            ) { hasUrl ->
                // Capture the live url so the exiting transition frame (where
                // targetState still says "has url" but it was just cleared on an
                // episode switch) can't dereference a null and crash.
                val currentUrl = videoUrl
                if (hasUrl && currentUrl != null && isCasting) {
                    CastPlaybackView(
                        castPlayer = viewModel.castPlayer ?: return@AnimatedContent,
                        deviceName = castStatus.deviceName.orEmpty(),
                        title = playerTitle,
                        subtitle = playerSubtitle,
                        artworkUrl = (currentEpisode?.stillPath ?: mediaDetails?.backdropPath)
                            ?.let { "https://image.tmdb.org/t/p/w1280$it" },
                        isLoading = castLoading,
                        error = castError,
                        subtitles = castSubtitles,
                        seekStepSeconds = appSettings.seekStepSeconds,
                        onSelectSubtitle = viewModel::selectCastSubtitle,
                        onRetry = viewModel::retryCast,
                        onChooseSource = { showServerPicker = true }.takeIf { !isLocalOrDownloaded },
                        onNextClick = onNextClick,
                        onBackClick = exitPlayer,
                        onCastClick = { showCastSheet = true }.takeIf { !tvControls },
                        onPlaybackEnded = {
                            val stoppedBySleepTimer = viewModel.consumeEndedBySleepTimer()
                            showUpNext = nextEpisode != null && appSettings.autoPlayNext && !stoppedBySleepTimer && !upNextDismissed
                        },
                        onPlaybackReady = viewModel::onPlaybackReady,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (hasUrl && currentUrl != null) {
                    key(activeServer?.id ?: currentUrl) {
                        ExoPlayerView(
                            videoUrl = currentUrl,
                            title = playerTitle,
                            subtitle = playerSubtitle,
                            requestHeaders = activeServer?.headers.orEmpty(),
                            exoPlayer = viewModel.player,
                            smoothMotion = viewModel.smoothMotion,
                            applyRequestHeaders = viewModel::applyRequestHeaders,
                            isFullscreen = isFullscreen,
                            onFullscreenToggle = {
                                if (isFullscreen) exitFullscreen() else enterFullscreen()
                            },
                            onBackClick = {
                                if (tvControls) exitPlayer()
                                else if (isFullscreen) exitFullscreen()
                                else onBackClick()
                            },
                            modifier = Modifier.fillMaxSize(),
                            remoteSubtitles = allSubtitles,
                            sourceLabel = when {
                                localMediaId != null -> stringResource(R.string.local_file)
                                downloadId != null -> stringResource(R.string.dl_offline_copy)
                                else -> activeServer?.name
                            },
                            sourceSummary = when {
                                localMediaId != null || downloadId != null -> stringResource(R.string.dl_stored_device)
                                else -> activeServer?.let { "${it.providerName} · ${it.sourceSummary(LocalContext.current)}" }
                            },
                            serversState = serversState,
                            canChangeSource = !isLocalOrDownloaded,
                            initialPositionMs = resumePositionMs,
                            onPositionChanged = { resumePositionMs = it },
                            onProgressChanged = { positionMs, durationMs ->
                                viewModel.recordVisiblePlayback(currentUrl, positionMs, durationMs)
                                if (durationMs > 0L && positionMs < durationMs - 1_000L) showUpNext = false
                            },
                            onTimelineDuration = { duration ->
                                if (duration > 0L && (measuredDuration == 0L || kotlin.math.abs(measuredDuration - duration) > 1_000L)) {
                                    measuredDuration = duration
                                }
                            },
                            onTimedCreditsChanged = { active -> timedCreditsActive = active },
                            autoNextAtCredits = nextEpisode != null && appSettings.autoPlayNext &&
                                !upNextDismissed && sleepTimer == null,
                            onPlaybackEnded = {
                                // Always consumed, so a sleep-timer stop never leaks into the next ending.
                                val stoppedBySleepTimer = viewModel.consumeEndedBySleepTimer()
                                showUpNext = nextEpisode != null && appSettings.autoPlayNext && !stoppedBySleepTimer && !upNextDismissed
                            },
                            isRotationLocked = isRotationLocked,
                            onRotationLockToggle = { toggleRotationLock() },
                            sleepTimer = sleepTimer,
                            onSleepTimerChange = viewModel::setSleepTimer,
                            seekStepSeconds = appSettings.seekStepSeconds,
                            preferredSubtitleLanguage = preferredSubtitleLanguage,
                            onSubtitleLanguageChosen = viewModel::setPreferredSubtitleLanguage,
                            // Times from the source itself beat AniSkip's crowd-sourced ones.
                            skipSegments = skipSegments,
                            smartSkip = recognitionEditor,
                            visualRecognition = safePhone && recognitionEnabled && markerKey != null &&
                                mediaType == "tv" && !hiddenIntro && !isCasting && !audioRequested &&
                                savedMarkers.none { it.type == SkipType.INTRO && it.mode == "learned" },
                            onVisualSample = { sample ->
                                val key = markerKey
                                if (key != null) {
                                    val (template, candidate) = visualMatcher.add(sample, knownIntro, measuredDuration)
                                    if (template != null) recognitionScope.launch { recognitionStore.learn(key, "vision", template) }
                                    if (candidate != null && knownIntro == null)
                                        saveMarker(SkipType.INTRO, "learned", candidate.startMs, candidate.endMs)
                                }
                            },
                            showSkipButton = appSettings.showSkipButton,
                            episodes = if (mediaType == "movie") emptyList() else seasonEpisodes,
                            currentEpisodeNumber = episode,
                            episodeProgress = episodeProgress,
                            onEpisodeSelected = { picked ->
                                if (tvControls) onEpisodeDetailsClick(picked.seasonNumber, picked.episodeNumber)
                                else onEpisodeClick(picked.seasonNumber, picked.episodeNumber)
                            },
                            onIsPlayingChanged = { isVideoPlaying = it },
                            isInPictureInPicture = isInPictureInPicture,
                            togglePlaybackSignal = togglePlaybackSignal,
                            initialPlaybackSpeed = sessionPlaybackSpeed,
                            onPlaybackSpeedChanged = { sessionPlaybackSpeed = it },
                            sourceActions = sourceActions,
                            onNextClick = onNextClick,
                            captionSettings = captionSettings,
                            originalLanguage = mediaDetails?.originalLanguage,
                            preferredAudioLanguage = preferredAudioLanguage,
                            onAudioLanguageChosen = viewModel::setPreferredAudioLanguage,
                            onCaptionSettingsChange = viewModel::updateCaptionSettings,
                            onPlaybackError = { error ->
                                if (!isLocalOrDownloaded && viewModel.activeServer.value?.url == currentUrl) {
                                    viewModel.onPlaybackError(error)
                                    showServerPicker = viewModel.activeServer.value == null
                                }
                            },
                            onPlaybackReady = viewModel::onPlaybackReady,
                            // TV: no cast sheet (a ModalBottomSheet a remote cannot operate);
                            // casting starts on the phone, and ''play here'' is the TV answer.
                            onCastClick = { showCastSheet = true }.takeIf { castStatus.supported && !tvControls },
                            onPictureInPictureClick = enterPictureInPicture,
                            loadSubtitleText = viewModel::loadSubtitleText,
                            keepPlayingInBackground = !tvControls && appSettings.keepPlayingInBackground,
                            volumeBoostPercent = appSettings.volumeBoostPercent,
                            onVolumeBoostChange = viewModel::setVolumeBoostPercent,
                            // No shader stage in this player: the row would change nothing until a restart.
                            videoShaders = if (viewModel.shadersApplyNow) videoShaders else videoShaders.copy(masterEnabled = false),
                            onPreviewVideoShaders = viewModel::previewVideoShaders,
                            onVideoShadersChange = viewModel::setVideoShaders,
                            videoGestures = appSettings.videoGestures,
                            resumedFromMs = resumedFromMs,
                            onPlayFromStart = {
                                resumedFromMs = null
                                resumePositionMs = 0L
                                viewModel.player.seekTo(0L)
                                viewModel.player.play()
                            },
                            // Downloads and local files have no stream another app could open.
                            onOpenExternalPlayer = if (activeServer != null) {
                                { viewModel.openInExternalPlayer(context) }
                            } else {
                                null
                            },
                            dpadControls = tvControls,
                            artworkUri = (currentEpisode?.stillPath ?: mediaDetails?.backdropPath)
                                ?.let { "https://image.tmdb.org/t/p/w1280$it" },
                            mimeType = if (isLocalOrDownloaded) {
                                downloadMimeType
                            } else if (activeServer?.isHls == true) {
                                com.ivor.openstream.domain.model.HLS_MIME_TYPE
                            } else inspectedMime ?: activeServer?.mimeType
                        )
                    }
                } else if (tvControls) {
                    val isMovie = mediaType == "movie" || localMediaId != null
                    val runtime = if (isMovie) mediaDetails?.runtime else currentEpisode?.runtime
                    val rating = (if (isMovie) mediaDetails?.voteAverage else currentEpisode?.voteAverage)
                        ?.takeIf { it > 0 }
                    TvPlayerLoading(
                        showName = mediaDetails?.name.takeIf { !isMovie },
                        title = if (isMovie) playerTitle else {
                            currentEpisode?.name ?: stringResource(R.string.misc_episode_number, episode)
                        },
                        meta = listOfNotNull(
                            if (isMovie) mediaDetails?.date?.take(4)?.takeIf { it.isNotBlank() }
                            else stringResource(R.string.li_episode_code, season, episode),
                            runtime?.let { stringResource(R.string.misc_runtime_min, it) },
                            rating?.let { "★ %.1f".format(it) }
                        ).joinToString("  ·  "),
                        overview = (if (isMovie) mediaDetails?.overview else currentEpisode?.overview)
                            ?.takeIf { it.isNotBlank() } ?: mediaDetails?.overview,
                        imageUrl = (currentEpisode?.stillPath?.takeIf { !isMovie } ?: mediaDetails?.backdropPath)
                            ?.let { "$TV_BACKDROP_BASE$it" },
                        status = if (isResolvingLocalUri) TvPlayerLoadingStatus.OpeningOffline else when (val state = serversState) {
                            is ServersState.Resolving -> TvPlayerLoadingStatus.Searching(
                                found = state.servers.size,
                                checked = state.completedProviders,
                                total = state.totalProviders
                            )
                            // A picked source is only waiting for the saved position.
                            is ServersState.Ready -> if (activeServer == null) {
                                TvPlayerLoadingStatus.ChooseSource
                            } else {
                                TvPlayerLoadingStatus.Preparing
                            }
                            is ServersState.Empty -> TvPlayerLoadingStatus.NothingFound
                            ServersState.Idle -> TvPlayerLoadingStatus.Preparing
                        },
                        onChooseSource = { showServerPicker = true },
                        onRetry = viewModel::retryResolution
                    )
                } else {
                    Box(Modifier.fillMaxSize()) {
                        // Resolution / Loading Overlay (Cinematic)
                        AnimatedContent(
                            targetState = true,
                            label = "LoadingOverlay"
                        ) { _ ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.scrim)
                            ) {
                                // Blurred Backdrop
                                val backdropPath = mediaDetails?.backdropPath
                                // Hoisted: draw blocks aren't composable and can't read the theme.
                                val backdropScrim = MaterialTheme.colorScheme.scrim
                                if (backdropPath != null) {
                                    AsyncImage(
                                        model = "https://image.tmdb.org/t/p/${if (tvControls) "w780" else "w1280"}$backdropPath",
                                        contentDescription = null,
                                        modifier = (if (tvControls) Modifier.fillMaxSize()
                                            else Modifier.fillMaxSize().blur(20.dp))
                                            .drawWithContent {
                                                drawContent()
                                                drawRect(
                                                    brush = Brush.verticalGradient(
                                                        colors = listOf(
                                                            backdropScrim.copy(alpha = 0.5f),
                                                            backdropScrim.copy(alpha = 0.8f)
                                                        )
                                                    ),
                                                    blendMode = BlendMode.SrcOver
                                                )
                                            },
                                        contentScale = ContentScale.Crop,
                                        alpha = 0.7f
                                    )
                                }

                                // Centered loading content. Inline it has to fit a 16:9 box about
                                // 200dp tall, so type and spacing stay compact there.
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(horizontal = 64.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(if (isFullscreen) 12.dp else 6.dp)
                                ) {
                                    if (serversState !is ServersState.Empty) {
                                        LoadingIndicator(
                                            modifier = Modifier.size(if (isFullscreen) 56.dp else 40.dp),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = playerTitle,
                                        color = MaterialTheme.colorScheme.onScrim,
                                        style = if (isFullscreen) {
                                            MaterialTheme.typography.headlineSmall
                                        } else {
                                            MaterialTheme.typography.titleMedium
                                        },
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (playerSubtitle.isNotEmpty()) {
                                        Text(
                                            text = playerSubtitle,
                                            color = MaterialTheme.colorScheme.onScrim.copy(alpha = 0.7f),
                                            style = if (isFullscreen) {
                                                MaterialTheme.typography.titleSmall
                                            } else {
                                                MaterialTheme.typography.bodySmall
                                            },
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = when (val state = serversState) {
                                            is ServersState.Resolving ->
                                                stringResource(
                                                    R.string.src_progress,
                                                    state.servers.size,
                                                    state.completedProviders,
                                                    state.totalProviders
                                                )
                                            is ServersState.Empty -> when {
                                                state.totalProviders == 0 ->
                                                    "Nenhuma fonte de reprodução ativa. Verifica Extensões > Instaladas."
                                                state.failedProviders.isNotEmpty() ->
                                                    "Fontes indisponíveis (${state.failedProviders.size} erros). Verifica Extensões e tenta novamente."
                                                else -> stringResource(R.string.player_no_servers)
                                            }
                                            is ServersState.Ready -> stringResource(R.string.player_choose_server)
                                            ServersState.Idle -> if (isResolvingLocalUri) {
                                                stringResource(R.string.player_opening_offline)
                                            } else {
                                                stringResource(R.string.player_preparing_sources)
                                            }
                                        },
                                        color = MaterialTheme.colorScheme.onScrim.copy(alpha = 0.6f),
                                        style = MaterialTheme.typography.labelMedium,
                                        textAlign = TextAlign.Center
                                    )
                                    if (serversState is ServersState.Empty) {
                                        Button(
                                            onClick = viewModel::retryResolution,
                                            shape = ExpressiveShapes.medium
                                        ) {
                                            Text(stringResource(R.string.action_retry_sources))
                                        }
                                    } else if (serversState is ServersState.Ready) {
                                        Button(
                                            onClick = { showServerPicker = true },
                                            shape = ExpressiveShapes.medium
                                        ) {
                                            Text(stringResource(R.string.player_choose_source))
                                        }
                                    }
                                }

                                // Back button
                                Box(modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(if (isFullscreen) 16.dp else 12.dp)
                                ) {
                                    ExpressiveBackButton(
                                        onClick = exitPlayer,
                                        containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.1f),
                                        contentColor = MaterialTheme.colorScheme.onScrim
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val target = nextEpisode
            val creditsOffer = timedCreditsActive && !isCasting && appSettings.autoPlayNext &&
                !upNextDismissed && sleepTimer == null
            if ((showUpNext || creditsOffer) && target != null && !isInPictureInPicture) {
                UpNextOverlay(
                    target = target,
                    onPlayNow = {
                        showUpNext = false
                        onEpisodeClick(target.season, target.episode)
                    },
                    onCancel = {
                        upNextDismissed = true
                        showUpNext = false
                    },
                    autoAdvance = showUpNext || (creditsOffer && isVideoPlaying),
                    tvControls = tvControls,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(if (isFullscreen) 32.dp else 12.dp)
                )
            }

            // Once a stream plays, Sources is a page inside the player's settings panel.
            SourcesPanel(
                // While casting there is no in-player settings panel, so sources open here too.
                visible = showServerPicker && (videoUrl == null || isCasting) && !isLocalOrDownloaded,
                isFullscreen = isFullscreen,
                // TV: the side-panel rendering instead of a ModalBottomSheet.
                tvControls = tvControls,
                state = serversState,
                actions = sourceActions,
                onDismiss = { showServerPicker = false }
            )
        }

            // Under the video: what's playing, what's next, and the rest of the season. Wide windows
            // split it: the "about" part under the video, the queue in the right-hand column.
            val infoPanel: @Composable (Modifier, PlayerInfoSections) -> Unit = { panelModifier, sections ->
                val infoFade = ExpressiveMotion.finiteEffectsSpec()
                val infoSlide = ExpressiveMotion.finiteSpatialSpec()
                AnimatedVisibility(
                    visible = !isImmersive,
                    modifier = panelModifier,
                    enter = fadeIn(infoFade) +
                        slideInVertically(infoSlide) { it / 4 },
                    exit = fadeOut(infoFade) +
                        slideOutVertically(infoSlide) { it / 4 }
                ) {
                    PlayerInfoPanel(
                        mediaType = mediaType,
                        season = season,
                        episode = episode,
                        details = mediaDetails,
                        currentEpisode = currentEpisode,
                        seasonEpisodes = seasonEpisodes,
                        isLoadingEpisodes = isLoadingEpisodes,
                        episodeProgress = episodeProgress,
                        nextEpisode = nextEpisode,
                        download = currentDownload,
                        canDownload = !isLocalOrDownloaded && activeServer?.isDownloadable == true,
                        isSaved = isSaved || memberOf.isNotEmpty(),
                        onPlayEpisode = onEpisodeClick,
                        onDownload = { activeServer?.let(viewModel::downloadVideo) },
                        onRemoveDownload = { currentDownload?.let { viewModel.removeDownload(it.downloadId) } },
                        onSave = {
                            // TV: the tile toggles saved in place; the "Save to" sheet
                            // (a ModalBottomSheet) is a phone affordance.
                            if (tvControls) viewModel.toggleSaved() else showListSheet = true
                        },
                        onOpenDetails = {
                            if (tvControls) viewModel.stopPlaybackOnTvExit()
                            onOpenDetails(mediaType, tmdbId)
                        },
                        onOpenTitle = { id, type ->
                            if (tvControls) viewModel.stopPlaybackOnTvExit()
                            onOpenTitle(id, type)
                        },
                        sections = sections
                    )
                }
            }
            if (wide) {
                infoPanel(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(top = gutter + videoHeight)
                        .width(columnWidth)
                        .fillMaxHeight(),
                    PlayerInfoSections.About
                )
                infoPanel(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = gutter)
                        .width(queueWidth)
                        .fillMaxHeight(),
                    PlayerInfoSections.Queue
                )
            } else {
                infoPanel(
                    Modifier
                        .fillMaxSize()
                        .padding(top = videoHeight),
                    PlayerInfoSections.All
                )
            }
        }

        val listTitle = mediaDetails?.name
        if (showListSheet && listTitle != null) {
            AddToListSheet(
                titleName = listTitle,
                lists = saveLists,
                memberOf = memberOf,
                isInWatchLater = isSaved,
                onToggleWatchLater = viewModel::toggleSaved,
                onToggleList = viewModel::setInList,
                onCreateList = viewModel::createListWithTitle,
                onDismiss = { showListSheet = false }
            )
        }

        if (showCastSheet) {
            CastDeviceSheet(
                selector = viewModel.castRouteSelector,
                status = castStatus,
                onStopCasting = viewModel::stopCasting,
                onDismiss = { showCastSheet = false }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 16.dp)
        )
    }
}

/**
 * Lets fullscreen video use the area beside a notch or punch-hole instead of letterboxing around it.
 * Android 15+ already draws there for edge-to-edge apps; this covers older versions.
 */
private fun setCutoutMode(window: android.view.Window, drawIntoCutout: Boolean) {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) return
    val mode = when {
        !drawIntoCutout -> android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R ->
            android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        else -> android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
    window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = mode }
}
