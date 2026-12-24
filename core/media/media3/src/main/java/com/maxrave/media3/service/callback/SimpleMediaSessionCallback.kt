package com.maxrave.media3.service.callback

import com.maxrave.domain.data.model.searchResult.playlists.PlaylistsResult
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import android.provider.MediaStore
import android.os.SystemClock
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.media.AudioManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import android.content.Intent
import android.os.Build
import android.view.KeyEvent
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.data.model.streams.YouTubeWatchEndpoint
import com.maxrave.domain.repository.AlbumRepository
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Player.COMMAND_GET_TIMELINE
import androidx.media3.common.Player.COMMAND_SET_REPEAT_MODE
import androidx.media3.common.Player.COMMAND_SET_SHUFFLE_MODE
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.maxrave.common.Config
import com.maxrave.common.MEDIA_CUSTOM_COMMAND
import com.maxrave.domain.data.entities.SongEntity
import com.maxrave.domain.data.model.browse.album.Track
import com.maxrave.domain.data.model.home.HomeItem
import com.maxrave.domain.mediaservice.handler.MediaPlayerHandler
import com.maxrave.domain.mediaservice.handler.PlayerEvent
import com.maxrave.domain.mediaservice.handler.PlaylistType
import com.maxrave.domain.mediaservice.handler.QueueData
import com.maxrave.domain.repository.ArtistRepository
import com.maxrave.domain.repository.HomeRepository
import com.maxrave.domain.repository.LocalPlaylistRepository
import com.maxrave.domain.repository.PlaylistRepository
import com.maxrave.domain.repository.SearchRepository
import com.maxrave.domain.repository.SongRepository
import com.maxrave.domain.repository.StreamRepository
import com.maxrave.domain.utils.MusicVideoType
import com.maxrave.domain.utils.Resource
import com.maxrave.domain.utils.connectArtists
import com.maxrave.domain.utils.toArrayListTrack
import com.maxrave.domain.utils.toListName
import com.maxrave.domain.data.model.searchResult.songs.Thumbnail
import com.maxrave.domain.utils.toListTrack
import com.maxrave.domain.utils.toPlaylistEntity
import com.maxrave.domain.utils.toSongEntity
import com.maxrave.domain.utils.toTrack
import com.maxrave.logger.Logger
import com.maxrave.media3.R
import com.maxrave.media3.service.CarConnection
import com.maxrave.media3.extension.toMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch

private const val TAG = "AndroidAuto"

@UnstableApi
internal class SimpleMediaSessionCallback(
    private val context: Context,
    private val scope: CoroutineScope,
    private val mediaPlayerHandler: MediaPlayerHandler,
    private val searchRepository: SearchRepository,
    private val songRepository: SongRepository,
    private val localPlaylistRepository: LocalPlaylistRepository,
    private val playlistRepository: PlaylistRepository,
    private val homeRepository: HomeRepository,
    private val artistRepository: ArtistRepository,
    private val streamRepository: StreamRepository,
    private val albumRepository: AlbumRepository,
    private val dataStoreManager: DataStoreManager,
    private val carConnection: CarConnection,
) : MediaLibrarySession.Callback {
    private val externalStartAllowed =
        dataStoreManager.allowExternalStartPlayback.stateIn(scope, SharingStarted.Eagerly, true)

    @Volatile private var listeningSession = false

    init {
        scope.launch { mediaPlayerHandler.controlState.collect { if (it.isPlaying) listeningSession = true } }
        scope.launch {
            var wasConnected = false
            carConnection.connected.collect { connected ->
                if (wasConnected && !connected) mediaPlayerHandler.cancelAutoResume()
                wasConnected = connected
            }
        }
        ContextCompat.registerReceiver(
            context,
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context?,
                    intent: Intent?,
                ) {
                    listeningSession = false
                    mediaPlayerHandler.cancelAutoResume()
                }
            },
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }
    var toggleLike: () -> Unit = {
        mediaPlayerHandler.toggleLike()
    }
    var toggleRadio: () -> Unit = {
        mediaPlayerHandler.toggleRadio()
    }
    private val searchResults = java.util.concurrent.ConcurrentHashMap<String, List<MediaItem>>()

    private class OnlinePlaylist(
        val tracks: List<Track>,
        val continuation: String?,
    )

    private val onlinePlaylistCache = java.util.concurrent.ConcurrentHashMap<String, OnlinePlaylist>()

    @Volatile private var latestSearch: String? = null

    private val homeLoad = Mutex()

    @Volatile private var homeLoadedAt = 0L

    @Volatile private var homeAccount: String? = null

    private val playlistsLoad = Mutex()

    @Volatile private var onlinePlaylists: List<PlaylistsResult> = emptyList()

    @Volatile private var onlinePlaylistsLoadedAt = 0L

    @Volatile private var onlinePlaylistsAccount: String? = null

    private val artworkBackfill = Mutex()

    private val artistSongCache = java.util.concurrent.ConcurrentHashMap<String, List<Track>>()

    private val albumCache = java.util.concurrent.ConcurrentHashMap<String, List<Track>>()

    @Volatile
    private var recentTracks: List<Track> = emptyList()

    // The Home shelves last served; replaced whole, never mutated, since browse runs on IO threads.
    @Volatile
    private var listHomeItem: List<HomeItem> = emptyList()

    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.ConnectionResult {
        Logger.w(TAG, "onConnect: ${controller.packageName}")
        if (controller.isCar(session)) carConnection.refresh()
        val sessionCommands =
            MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                .buildUpon()
                .add(SessionCommand(MEDIA_CUSTOM_COMMAND.LIKE, Bundle()))
                .add(SessionCommand(MEDIA_CUSTOM_COMMAND.REPEAT, Bundle()))
                .add(SessionCommand(MEDIA_CUSTOM_COMMAND.RADIO, Bundle()))
                .add(SessionCommand(MEDIA_CUSTOM_COMMAND.SHUFFLE, Bundle()))
                .add(SessionCommand(MEDIA_CUSTOM_COMMAND.GET_PLATFORM_TOKEN, Bundle()))
                .build()
        return MediaSession.ConnectionResult
            .AcceptedResultBuilder(session)
            .setAvailableSessionCommands(sessionCommands)
            .setAvailablePlayerCommands(
                Player.Commands
                    .Builder()
                    .addAllCommands()
                    .remove(COMMAND_GET_TIMELINE)
                    .build(),
            ).build()
    }

    override fun onDisconnected(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ) {
        if (controller.isCar(session)) carConnection.refresh()
    }

    private fun MediaSession.ControllerInfo.isCar(session: MediaSession): Boolean =
        packageName == ANDROID_AUTO_PACKAGE || session.isAutoCompanionController(this) || session.isAutomotiveController(this)

    override fun onPlayerCommandRequest(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        playerCommand: Int,
    ): Int {
        Logger.d(TAG, "Player Command $playerCommand")
        return super.onPlayerCommandRequest(session, controller, playerCommand)
    }

    @UnstableApi
    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle,
    ): ListenableFuture<SessionResult> {
        when (customCommand.customAction) {
            MEDIA_CUSTOM_COMMAND.LIKE -> {
                (session.player as? com.maxrave.media3.service.RemoteSessionPlayer)?.toggleLike() ?: toggleLike()
            }

            MEDIA_CUSTOM_COMMAND.REPEAT -> {
                val player = session.player
                if (player !is com.maxrave.media3.service.RemoteSessionPlayer) {
                    scope.launch { mediaPlayerHandler.onPlayerEvent(PlayerEvent.Repeat) }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                player.repeatMode =
                    when (player.repeatMode) {
                        ExoPlayer.REPEAT_MODE_OFF -> ExoPlayer.REPEAT_MODE_ONE
                        ExoPlayer.REPEAT_MODE_ONE -> ExoPlayer.REPEAT_MODE_ALL
                        else -> ExoPlayer.REPEAT_MODE_OFF
                    }
            }

            MEDIA_CUSTOM_COMMAND.RADIO -> {
                if (session.player !is com.maxrave.media3.service.RemoteSessionPlayer) toggleRadio()
            }

            MEDIA_CUSTOM_COMMAND.SHUFFLE -> {
                (session.player as? com.maxrave.media3.service.RemoteSessionPlayer)?.let {
                    it.toggleShuffle()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                scope.launch {
                    mediaPlayerHandler.onPlayerEvent(PlayerEvent.Shuffle)
                }
            }

            MEDIA_CUSTOM_COMMAND.GET_PLATFORM_TOKEN -> {
                return Futures.immediateFuture(
                    SessionResult(
                        SessionResult.RESULT_SUCCESS,
                        Bundle().apply {
                            putParcelable(MEDIA_CUSTOM_COMMAND.KEY_PLATFORM_TOKEN, session.platformToken)
                        },
                    ),
                )
            }
        }
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        isForPlayback: Boolean,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        Logger.w(TAG, "onPlaybackResumption: ${controller.packageName}, isForPlayback=$isForPlayback")
        if (isForPlayback && externalStartAllowed.value) resumeSavedQueue()
        return Futures.immediateFuture(
            MediaSession.MediaItemsWithStartPosition(emptyList(), C.INDEX_UNSET, C.TIME_UNSET),
        )
    }

    override fun onMediaButtonEvent(
        session: MediaSession,
        controllerInfo: MediaSession.ControllerInfo,
        intent: Intent,
    ): Boolean {
        val player = session.player
        val nothingLoaded = player.mediaItemCount == 0 || player.playbackState == Player.STATE_IDLE
        if (!externalStartAllowed.value &&
            !session.isMediaNotificationController(controllerInfo) &&
            !player.isPlaying &&
            (nothingLoaded || !listeningSession)
        ) {
            val keyCode =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)?.keyCode
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)?.keyCode
                }
            if (keyCode in PLAY_KEYS) {
                Logger.w(TAG, "Ignoring external play key $keyCode from ${controllerInfo.packageName}")
                return true
            }
        }
        return super.onMediaButtonEvent(session, controllerInfo, intent)
    }

    private fun resumeSavedQueue() {
        scope.launch {
            if (!mediaPlayerHandler.restoreQueueAndPlay()) {
                Logger.w(TAG, "onPlaybackResumption: nothing to resume")
            }
        }
    }

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> {
        if (params?.isRecent == true) {
            return Futures.immediateFuture(
                LibraryResult.ofItem(
                    MediaItem
                        .Builder()
                        .setMediaId(RECENT_ROOT)
                        .setMediaMetadata(
                            MediaMetadata
                                .Builder()
                                .setIsPlayable(false)
                                .setIsBrowsable(true)
                                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                                .build(),
                        ).build(),
                    MediaLibraryService.LibraryParams
                        .Builder()
                        .setRecent(true)
                        .build(),
                ),
            )
        }
        return Futures.immediateFuture(
            LibraryResult.ofItem(
                MediaItem
                    .Builder()
                    .setMediaId(ROOT)
                    .setMediaMetadata(
                        MediaMetadata
                            .Builder()
                            .setIsPlayable(false)
                            .setIsBrowsable(true)
                            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                            .build(),
                    ).build(),
                MediaLibraryService.LibraryParams
                    .Builder()
                    .setExtras(
                        Bundle().apply {
                            putBoolean(MEDIA_SEARCH_SUPPORTED, true)
                            putBoolean(CONTENT_STYLE_SUPPORTED, true)
                            putBoolean(AUTO_TABS_OPT_IN_HINT, true)
                            putInt(CONTENT_STYLE_BROWSABLE_HINT, CONTENT_STYLE_GRID_ITEM)
                            putInt(CONTENT_STYLE_PLAYABLE_HINT, CONTENT_STYLE_LIST_ITEM)
                        },
                    ).build(),
            ),
        )
    }

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<Void>> =
        scope.future(Dispatchers.IO) {
            latestSearch = query
            if (searchResults[query].isNullOrEmpty()) {
                delay(SEARCH_SETTLE_MS)
                if (latestSearch != query) return@future LibraryResult.ofVoid()
            }
            val items = searchResults[query]?.takeIf { it.isNotEmpty() } ?: searchItems(query)
            searchResults[query] = items
            if (searchResults.size > 8) searchResults.keys.firstOrNull { it != query }?.let(searchResults::remove)
            session.notifySearchResultChanged(browser, query, items.size, params)
            LibraryResult.ofVoid()
        }

    private suspend fun searchSongs(
        query: String,
        limit: Int,
    ): List<Track> =
        (searchRepository.getSearchDataSong(query).firstOrNull() as? Resource.Success)
            ?.data
            ?.toListTrack()
            ?.filter { MusicVideoType.isPlayableSong(it.videoType) }
            .orEmpty()
            .take(limit)
            .onEach { songRepository.insertSong(it.toSongEntity()).first() }

    private suspend fun searchItems(query: String): List<MediaItem> =
        coroutineScope {
            val songs = async { searchSongs(query, SEARCH_SONGS) }
            val artists = async { (searchRepository.getSearchDataArtist(query).firstOrNull() as? Resource.Success)?.data.orEmpty() }
            val albums = async { (searchRepository.getSearchDataAlbum(query).firstOrNull() as? Resource.Success)?.data.orEmpty() }
            val playlists = async { (searchRepository.getSearchDataPlaylist(query).firstOrNull() as? Resource.Success)?.data.orEmpty() }
            val songsTitle = context.getString(R.string.car_songs)
            val artistsTitle = context.getString(R.string.car_artists)
            val albumsTitle = context.getString(R.string.albums)
            val playlistsTitle = context.getString(R.string.playlists)
            songs.await().map { it.toMediaItemWithoutPath().inSection(songsTitle, CONTENT_STYLE_LIST_ITEM) } +
                artists.await().take(SEARCH_COLLECTIONS).map {
                    browsableMediaItem("$ARTIST/${it.browseId}", it.artist, null, it.thumbnails.artwork(), MediaMetadata.MEDIA_TYPE_ARTIST)
                        .inSection(artistsTitle, CONTENT_STYLE_GRID_ITEM)
                } +
                albums.await().take(SEARCH_COLLECTIONS).map { album ->
                    browsableMediaItem(
                        "$ALBUM/${album.browseId}",
                        album.title,
                        album.artists.joinToString(", ") { it.name }.ifBlank { null },
                        album.thumbnails.artwork(),
                        MediaMetadata.MEDIA_TYPE_ALBUM,
                    ).inSection(albumsTitle, CONTENT_STYLE_GRID_ITEM)
                } +
                playlists.await().take(SEARCH_COLLECTIONS).map {
                    browsableMediaItem(
                        "$ONLINE_PLAYLIST/${it.browseId.removePrefix("VL")}",
                        it.title,
                        it.author.ifBlank { null },
                        it.thumbnails.artwork(),
                        MediaMetadata.MEDIA_TYPE_PLAYLIST,
                    ).inSection(playlistsTitle, CONTENT_STYLE_GRID_ITEM)
                }
        }

    private suspend fun homeShelves(session: MediaLibrarySession): List<HomeItem> {
        val account = dataStoreManager.dataSyncId.first()
        if (homeAccount != account) {
            homeAccount = account
            homeLoadedAt = 0L
            listHomeItem = emptyList()
        }
        if (listHomeItem.isEmpty()) {
            listHomeItem =
                homeRepository
                    .getCachedHome()
                    ?.first
                    .orEmpty()
                    .filter { it.title.isNotBlank() }
        }
        if (listHomeItem.isEmpty()) {
            loadHome()
        } else if (SystemClock.elapsedRealtime() - homeLoadedAt > BROWSE_FRESH_MS || homeLoadedAt == 0L) {
            scope.launch(Dispatchers.IO) {
                val before = listHomeItem
                loadHome()
                if (listHomeItem != before) notifyChanged(session, HOME, listHomeItem.sumOf { minOf(it.contents.size, HOME_ITEMS_PER_SHELF) })
            }
        }
        return listHomeItem
    }

    private suspend fun loadHome() =
        homeLoad.withLock {
            if (homeLoadedAt != 0L && SystemClock.elapsedRealtime() - homeLoadedAt <= BROWSE_FRESH_MS) return@withLock
            val first =
                homeRepository
                    .getHomeData(
                        viewString = context.getString(R.string.view_count),
                        songString = context.getString(R.string.song),
                    ).lastOrNull()
                    ?.data
            val shelves = ArrayList(first?.second.orEmpty())
            var continueParam = first?.first
            var pages = 0
            while (!continueParam.isNullOrEmpty() && pages < HOME_CONTINUATION_PAGES) {
                val more =
                    homeRepository
                        .getHomeDataContinue(
                            continueParam,
                            viewString = context.getString(R.string.view_count),
                            songString = context.getString(R.string.song),
                        ).lastOrNull()
                        ?.data
                shelves.addAll(more?.second.orEmpty())
                continueParam = more?.first
                pages++
            }
            val named = shelves.filter { it.title.isNotBlank() }
            if (named.isNotEmpty()) {
                listHomeItem = named
                homeLoadedAt = SystemClock.elapsedRealtime()
            }
        }

    private suspend fun notifyChanged(
        session: MediaLibrarySession,
        parentId: String,
        count: Int,
    ) = withContext(Dispatchers.Main) { session.notifyChildrenChanged(parentId, count, null) }

    private suspend fun loadOnlinePlaylists() =
        playlistsLoad.withLock {
            val account = dataStoreManager.dataSyncId.first()
            val fresh = onlinePlaylistsLoadedAt != 0L && SystemClock.elapsedRealtime() - onlinePlaylistsLoadedAt <= BROWSE_FRESH_MS
            if (fresh && onlinePlaylistsAccount == account) return@withLock
            if (onlinePlaylistsAccount != account) onlinePlaylists = emptyList()
            try {
                val rows =
                    (playlistRepository.getLibraryPlaylist().lastOrNull().orEmpty() + playlistRepository.getMixedForYou().lastOrNull().orEmpty())
                        .distinctBy { it.browseId }
                if (rows.isNotEmpty()) {
                    onlinePlaylists = rows
                    onlinePlaylistsLoadedAt = SystemClock.elapsedRealtime()
                }
                onlinePlaylistsAccount = account
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(TAG, "Could not load YouTube playlists: ${e.message}")
            }
        }

    private suspend fun onlinePlaylist(playlistId: String): OnlinePlaylist {
        onlinePlaylistCache[playlistId]?.let { return it }
        val page =
            playlistRepository
                .getPlaylistData(playlistId, context.getString(R.string.view_count))
                .lastOrNull()
                ?.data
        val playlist =
            OnlinePlaylist(
                page
                    ?.first
                    ?.tracks
                    .orEmpty()
                    .filter { MusicVideoType.isPlayableSong(it.videoType) },
                page?.second,
            )
        if (playlist.tracks.isNotEmpty()) onlinePlaylistCache[playlistId] = playlist
        return playlist
    }

    private suspend fun backfillArtistArtwork(session: MediaLibrarySession) {
        if (!artworkBackfill.tryLock()) return
        try {
            val missing =
                artistRepository
                    .getFollowedArtists()
                    .first()
                    .filter { it.thumbnails.isNullOrBlank() }
                    .take(ARTWORK_BACKFILL_PER_BROWSE)
            var found = false
            missing.forEach { artist ->
                try {
                    artistRepository
                        .getArtistData(artist.channelId)
                        .lastOrNull()
                        ?.data
                        ?.thumbnails
                        ?.lastOrNull()
                        ?.url
                        ?.let { url ->
                            artistRepository.updateArtistImage(artist.channelId, url)
                            found = true
                        }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.w(TAG, "artwork backfill failed for ${artist.name}: ${e.message}")
                }
            }
            if (found) notifyChanged(session, "$HOME/$ARTIST", artistRepository.getFollowedArtists().first().size)
        } finally {
            artworkBackfill.unlock()
        }
    }

    private fun withPlayAll(
        parentId: String,
        children: List<MediaItem>,
    ): List<MediaItem> {
        val list =
            parentId == FAVORITE ||
                parentId == DOWNLOADED ||
                parentId == "$HOME/$RECENT" ||
                parentId.startsWith("$ONLINE_PLAYLIST/") ||
                parentId.startsWith("$ALBUM/") ||
                parentId.startsWith("$PLAYLIST/")
        if (!list || children.size < 2) return children
        val first = children.firstOrNull { it.mediaMetadata.isPlayable == true } ?: return children
        val row =
            MediaItem
                .Builder()
                .setMediaId("$PLAY_ALL/${first.mediaId}")
                .setMediaMetadata(
                    MediaMetadata
                        .Builder()
                        .setTitle(context.getString(R.string.car_play_all))
                        .setArtworkUri(drawableUri(R.drawable.baseline_play_all_24))
                        .setIsPlayable(true)
                        .setIsBrowsable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
                        .setExtras(contentStyle(playable = CONTENT_STYLE_LIST_ITEM))
                        .build(),
                ).build()
        return listOf(row) + children
    }

    private fun List<Thumbnail>.artwork(): Uri? = lastOrNull()?.url?.asSquareArtwork()?.toUri()

    @UnstableApi
    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
        scope.future(Dispatchers.IO) {
            val items = searchResults[query].orEmpty()
            val window = if (pageSize in 1 until Int.MAX_VALUE) items.drop(page * pageSize).take(pageSize) else items
            LibraryResult.ofItemList(window, params)
        }

    @UnstableApi
    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: MediaLibraryService.LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
        scope.future(Dispatchers.IO) {
            val rootExtras =
                Bundle().apply {
                    putBoolean(
                        MEDIA_SEARCH_SUPPORTED,
                        true,
                    )
                }
            val libraryParams =
                MediaLibraryService.LibraryParams
                    .Builder()
                    .setExtras(rootExtras)
                    .build()
            val children: List<MediaItem> =
                when (parentId) {
                    RECENT_ROOT -> {
                        if (!externalStartAllowed.value) {
                            emptyList()
                        } else {
                            val lastId = dataStoreManager.recentMediaId.first()
                            listOfNotNull(
                                lastId.takeIf { it.isNotBlank() }?.let { songRepository.getSongById(it).first() }?.toMediaItem(RESUME),
                            )
                        }
                    }

                    ROOT -> {
                        listOf(
                            browsableMediaItem(
                                HOME,
                                context.getString(R.string.home),
                                null,
                                drawableUri(R.drawable.home_android_auto),
                                MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                            ),
                            browsableMediaItem(
                                "$HOME/$RECENT",
                                context.getString(R.string.recently_played),
                                null,
                                drawableUri(R.drawable.baseline_album_24),
                                MediaMetadata.MEDIA_TYPE_PLAYLIST,
                            ),
                            browsableMediaItem(
                                LIBRARY,
                                context.getString(R.string.library),
                                null,
                                drawableUri(R.drawable.baseline_playlist_add_24),
                                MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                                childStyle = CONTENT_STYLE_LIST_ITEM,
                            ),
                        )
                    }

                    LIBRARY -> {
                        listOf(
                            folderRow(FAVORITE, context.getString(R.string.liked_music), R.drawable.baseline_favorite_24),
                            folderRow(DOWNLOADED, context.getString(R.string.downloaded), R.drawable.baseline_downloaded),
                            folderRow(PLAYLIST, context.getString(R.string.playlists), R.drawable.baseline_playlist_add_24),
                            folderRow(ALBUM, context.getString(R.string.albums), R.drawable.baseline_album_24),
                            folderRow("$HOME/$ARTIST", context.getString(R.string.your_artists), R.drawable.baseline_album_24),
                        )
                    }

                    ALBUM -> {
                        albumRepository
                            .getLikedAlbums()
                            .first()
                            .map { album ->
                                browsableMediaItem(
                                    id = "$ALBUM/${album.browseId}",
                                    title = album.title,
                                    subtitle = album.artistName?.joinToString(", "),
                                    iconUri = album.thumbnails?.asSquareArtwork()?.toUri(),
                                    mediaType = MediaMetadata.MEDIA_TYPE_ALBUM,
                                )
                            }
                    }

                    SONG -> {
                        songRepository
                            .getAllSongs(1000)
                            .last()
                            .sortedBy { it.inLibrary }
                            .map { it.toMediaItem(parentId) }
                    }

                    FAVORITE -> {
                        songRepository
                            .getLikedSongs()
                            .first()
                            .map { it.toMediaItem(parentId, asTile = true) }
                    }

                    DOWNLOADED -> {
                        songRepository
                            .getDownloadedSongs()
                            .first()
                            ?.map { it.toMediaItem(parentId, asTile = true) }
                            ?: emptyList()
                    }

                    PLAYLIST -> {
                        val local =
                            localPlaylistRepository
                                .getAllLocalPlaylists()
                                .first()
                                .sortedBy { it.inLibrary }
                                .map {
                                    browsableMediaItem(
                                        "$PLAYLIST/${it.id}",
                                        it.title,
                                        "${it.tracks?.size ?: 0} ${context.getString(R.string.track)}",
                                        it.thumbnail?.toUri(),
                                        MediaMetadata.MEDIA_TYPE_PLAYLIST,
                                    )
                                }
                        if (onlinePlaylistsAccount != dataStoreManager.dataSyncId.first()) onlinePlaylists = emptyList()
                        if (local.isEmpty() && onlinePlaylists.isEmpty()) {
                            loadOnlinePlaylists()
                        } else {
                            scope.launch(Dispatchers.IO) {
                                val before = onlinePlaylists
                                loadOnlinePlaylists()
                                if (onlinePlaylists != before) notifyChanged(session, PLAYLIST, local.size + onlinePlaylists.size)
                            }
                        }
                        local +
                            onlinePlaylists.map { yt ->
                                browsableMediaItem(
                                    "$ONLINE_PLAYLIST/${yt.browseId}",
                                    yt.title,
                                    yt.author.takeIf { a -> a.isNotBlank() } ?: yt.itemCount,
                                    yt.thumbnails
                                        .lastOrNull()
                                        ?.url
                                        ?.toUri(),
                                    MediaMetadata.MEDIA_TYPE_PLAYLIST,
                                )
                            }
                    }

                    HOME -> {
                        homeShelves(session).flatMap { shelf ->
                            shelfItems(shelf)
                                .take(HOME_ITEMS_PER_SHELF)
                                .map { it.withGroupTitle(shelf.title) }
                        }
                    }

                    "$HOME/$RECENT" -> {
                        val history =
                            (songRepository.getYouTubeHistory().lastOrNull() as? Resource.Success)
                                ?.data
                                ?.flatMap { it.second }
                                .orEmpty()
                                .distinctBy { it.videoId }
                                .take(RECENT_LIMIT)
                        recentTracks =
                            history.ifEmpty {
                                songRepository
                                    .getMostPlayedSongs()
                                    .first()
                                    .take(RECENT_LIMIT)
                                    .map { it.toTrack() }
                            }
                        recentTracks.map { it.toMediaItemWithoutPath(RECENT, asTile = true) }
                    }

                    "$HOME/$ARTIST" -> {
                        scope.launch(Dispatchers.IO) { backfillArtistArtwork(session) }
                        artistRepository
                            .getFollowedArtists()
                            .first()
                            .map { artist ->
                                val uri = artist.thumbnails?.asSquareArtwork()?.toUri()
                                browsableMediaItem(
                                    id = "$ARTIST/${artist.channelId}",
                                    title = artist.name,
                                    subtitle = null,
                                    iconUri = uri,
                                    mediaType = MediaMetadata.MEDIA_TYPE_ARTIST,
                                )
                            }
                    }

                    else -> {
                        when {
                            parentId.startsWith("$ONLINE_PLAYLIST/") -> {
                                val playlistId = parentId.substringAfter("$ONLINE_PLAYLIST/")
                                if (page == 0) onlinePlaylistCache.remove(playlistId)
                                onlinePlaylist(playlistId).tracks.map { track ->
                                    track
                                        .toSongEntity()
                                        .also { songRepository.insertSong(it).first() }
                                        .toMediaItem("$ONLINE_PLAYLIST/$playlistId")
                                }
                            }

                            parentId.startsWith("$ALBUM/") -> {
                                val browseId = parentId.substringAfter("$ALBUM/")
                                val tracks =
                                    albumRepository
                                        .getAlbumData(browseId)
                                        .lastOrNull()
                                        ?.data
                                        ?.tracks
                                        .orEmpty()
                                albumCache[browseId] = tracks
                                tracks.map { it.toMediaItemWithoutPath("$ALBUM/$browseId") }
                            }

                            parentId.startsWith("$ARTIST/") -> {
                                val channelId = parentId.substringAfter("$ARTIST/")
                                val artist = artistRepository.getArtistData(channelId).lastOrNull()?.data
                                val tracks = artist?.songs?.results?.map { it.toTrack() }.orEmpty()
                                artistSongCache[channelId] = tracks
                                val songsTitle = context.getString(R.string.car_songs)
                                val albumsTitle = context.getString(R.string.albums)
                                val singlesTitle = context.getString(R.string.car_singles)
                                tracks.map { it.toMediaItemWithoutPath("$ARTIST/$channelId").inSection(songsTitle, CONTENT_STYLE_LIST_ITEM) } +
                                    artist?.albums?.results.orEmpty().map {
                                        browsableMediaItem("$ALBUM/${it.browseId}", it.title, it.year, it.thumbnails.artwork(), MediaMetadata.MEDIA_TYPE_ALBUM)
                                            .inSection(albumsTitle, CONTENT_STYLE_GRID_ITEM)
                                    } +
                                    artist?.singles?.results.orEmpty().map {
                                        browsableMediaItem("$ALBUM/${it.browseId}", it.title, it.year, it.thumbnails.artwork(), MediaMetadata.MEDIA_TYPE_ALBUM)
                                            .inSection(singlesTitle, CONTENT_STYLE_GRID_ITEM)
                                    }
                            }

                            parentId.startsWith("$HOME/") -> {
                                if (parentId.split("/").size == 2) {
                                    listHomeItem
                                        .find { it.title == Uri.decode(parentId.split("/")[1]) }
                                        ?.let { shelfItems(it) }
                                        .orEmpty()
                                } else {
                                    val playlistId = parentId.split("/").getOrNull(3)
                                    if (playlistId != null) {
                                        val playlist =
                                            playlistRepository
                                                .getFullPlaylistData(playlistId, context.getString(R.string.view_count))
                                                .lastOrNull()
                                        if (playlist?.data?.tracks.isNullOrEmpty()) {
                                            emptyList()
                                        } else {
                                            playlist.data?.toPlaylistEntity()?.let { playlistRepository.insertAndReplacePlaylist(it) }
                                            playlist.data?.tracks?.map { track ->
                                                track
                                                    .toSongEntity()
                                                    .also {
                                                        songRepository.insertSong(it).first()
                                                    }.toMediaItem(parentId)
                                            } ?: emptyList()
                                        }
                                    } else {
                                        emptyList()
                                    }
                                }
                            }

                            parentId.startsWith("$PLAYLIST/") -> {
                                val playlistId = parentId.split("/").getOrNull(1)
                                if (playlistId != null) {
                                    val playlist =
                                        localPlaylistRepository.getLocalPlaylist(playlistId.toLong()).lastOrNull()?.data
                                    if (playlist != null) {
                                        Logger.w(TAG, "onGetChildren: $playlist")
                                        val tracks = playlist.tracks
                                        if (tracks.isNullOrEmpty()) {
                                            emptyList()
                                        } else {
                                            songRepository
                                                .getSongsByListVideoId(tracks)
                                                .lastOrNull()
                                                ?.map { it.toMediaItem(parentId) } ?: emptyList()
                                        }
                                    } else {
                                        emptyList()
                                    }
                                } else {
                                    emptyList()
                                }
                            }

                            else -> {
                                emptyList()
                            }
                        }
                    }
                }
            val rows = withPlayAll(parentId, children)
            val paged =
                if (pageSize in 1 until Int.MAX_VALUE) {
                    rows.drop(page * pageSize).take(pageSize)
                } else {
                    rows
                }
            return@future LibraryResult.ofItemList(paged, libraryParams)
        }

    private fun shelfItems(shelf: HomeItem): List<MediaItem> {
        val shelfKey = Uri.encode(shelf.title)
        return shelf.contents.filterNotNull().mapNotNull { content ->
            val art = content.thumbnails.lastOrNull()?.url?.asSquareArtwork()?.toUri()
            val browseId = content.browseId.orEmpty()
            val artists = content.artists?.joinToString(", ") { a -> a.name }?.takeIf { n -> n.isNotBlank() }
            when {
                !content.videoId.isNullOrEmpty() ->
                    if (MusicVideoType.isPlayableSong(content.videoType) || MusicVideoType.isOfficialVideo(content.videoType)) {
                        content
                            .toTrack()
                            .toSongEntity()
                            .toMediaItem("$HOME/$shelfKey/$SONG", asTile = true)
                    } else {
                        playableMediaItem("$RADIO/${content.videoId}", content.title, artists, art)
                    }

                browseId.startsWith("MPRE") || browseId.startsWith("OLAK") ->
                    browsableMediaItem("$ALBUM/$browseId", content.title, artists, art, MediaMetadata.MEDIA_TYPE_ALBUM)

                browseId.startsWith("UC") && content.playlistId.isNullOrEmpty() ->
                    browsableMediaItem("$ARTIST/$browseId", content.title, null, art, MediaMetadata.MEDIA_TYPE_ARTIST)

                !content.playlistId.isNullOrEmpty() || browseId.startsWith("VL") ->
                    browsableMediaItem(
                        "$ONLINE_PLAYLIST/${(content.playlistId ?: browseId).removePrefix("VL")}",
                        content.title,
                        content.description ?: artists,
                        art,
                        MediaMetadata.MEDIA_TYPE_PLAYLIST,
                    )

                else -> null
            }
        }
    }

    private fun playableMediaItem(
        id: String,
        title: String,
        subtitle: String?,
        iconUri: Uri?,
    ) = MediaItem
        .Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata
                .Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setArtist(subtitle)
                .setArtworkUri(iconUri)
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
                .setExtras(contentStyle(playable = CONTENT_STYLE_GRID_ITEM))
                .build(),
        ).build()

    private fun MediaItem.withGroupTitle(title: String): MediaItem {
        val extras = Bundle(mediaMetadata.extras ?: Bundle()).apply { putString(CONTENT_STYLE_GROUP_TITLE_HINT, title) }
        return buildUpon()
            .setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build())
            .build()
    }

    private fun MediaItem.inSection(
        title: String,
        style: Int,
    ): MediaItem {
        val extras =
            Bundle(mediaMetadata.extras ?: Bundle()).apply {
                putString(CONTENT_STYLE_GROUP_TITLE_HINT, title)
                putInt(CONTENT_STYLE_SINGLE_ITEM_HINT, style)
            }
        return buildUpon()
            .setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build())
            .build()
    }

    private fun folderRow(
        id: String,
        title: String,
        @DrawableRes icon: Int,
    ) = MediaItem
        .Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata
                .Builder()
                .setTitle(title)
                .setArtworkUri(drawableUri(icon))
                .setIsPlayable(false)
                .setIsBrowsable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .setExtras(contentStyle(browsable = CONTENT_STYLE_GRID_ITEM, playable = CONTENT_STYLE_LIST_ITEM))
                .build(),
        ).build()

    @UnstableApi
    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> =
        scope.future(Dispatchers.IO) {
            songRepository.getSongById(mediaId).first()?.let {
                LibraryResult.ofItem(it.toMediaItem(), null)
            } ?: streamRepository.getFullMetadata(mediaId).lastOrNull()?.data?.let {
                LibraryResult.ofItem(it.toMediaItemWithoutPath(), null)
            } ?: LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
        }

    private suspend fun startSongRadio(track: Track) {
        mediaPlayerHandler.setQueueData(
            QueueData.Data(
                listTracks = arrayListOf(track),
                firstPlayedTrack = track,
                playlistId = "RDAMVM${track.videoId}",
                playlistName = "\"${track.title}\" Radio",
                playlistType = PlaylistType.RADIO,
                continuation = null,
            ),
        )
        mediaPlayerHandler.loadMediaItem(track, Config.SONG_CLICK, 0)
    }

    @UnstableApi
    private fun stagedQueue(
        mediaSession: MediaSession,
        startIndex: Int,
        startPositionMs: Long,
    ): MediaSession.MediaItemsWithStartPosition {
        val player = mediaSession.player
        val items = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
        return if (items.isEmpty()) {
            MediaSession.MediaItemsWithStartPosition(emptyList(), startIndex, startPositionMs)
        } else {
            MediaSession.MediaItemsWithStartPosition(
                items,
                player.currentMediaItemIndex,
                player.currentPosition,
            )
        }
    }

    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
        scope.future {
            loadRequested(mediaSession, mediaItems, startIndex, startPositionMs) ?: run {
                val message = context.getString(R.string.car_nothing_to_play)
                Logger.w(TAG, "Nothing to play for ${mediaItems.firstOrNull()?.mediaId}")
                mediaSession.sendError(SessionError(SessionError.ERROR_UNKNOWN, message))
                throw IllegalStateException(message)
            }
        }

    private suspend fun playLiked(): Boolean {
        val songs = songRepository.getLikedSongs().first()
        val first = songs.firstOrNull()?.toTrack() ?: return false
        mediaPlayerHandler.setQueueData(
            QueueData.Data(
                listTracks = songs.toArrayListTrack(),
                firstPlayedTrack = first,
                playlistId = null,
                playlistName = context.getString(R.string.favorites),
                playlistType = PlaylistType.LOCAL_PLAYLIST,
                continuation = null,
            ),
        )
        mediaPlayerHandler.loadMediaItem(first, Config.PLAYLIST_CLICK, 0)
        return true
    }

    private suspend fun spokenCollection(item: MediaItem): String? {
        val query = item.requestMetadata.searchQuery ?: return null
        val focus =
            @Suppress("DEPRECATION")
            item.requestMetadata.extras
                ?.getString(MediaStore.EXTRA_MEDIA_PLAYLIST)
        val local = localPlaylistRepository.getAllLocalPlaylists().first()
        if (matchSpokenRequest(query, focus, emptyList()) == null && (focus != null || query.contains("playlist", ignoreCase = true))) {
            withTimeoutOrNull(VOICE_LOOKUP_MS) { withContext(Dispatchers.IO) { loadOnlinePlaylists() } }
        }
        val online = onlinePlaylists
        return when (val match = matchSpokenRequest(query, focus, local.map { it.title } + online.map { it.title })) {
            SpokenRequest.Liked -> {
                songRepository
                    .getLikedSongs()
                    .first()
                    .firstOrNull()
                    ?.let { "$FAVORITE/${it.videoId}" }
            }

            SpokenRequest.Downloads -> {
                songRepository
                    .getDownloadedSongs()
                    .first()
                    ?.firstOrNull()
                    ?.let { "$DOWNLOADED/${it.videoId}" }
            }

            is SpokenRequest.Named -> {
                if (match.index < local.size) {
                    val playlist = local[match.index]
                    playlist.tracks?.firstOrNull()?.let { "$PLAYLIST/${playlist.id}/$it" }
                } else {
                    val id = online[match.index - local.size].browseId
                    onlinePlaylist(id).tracks.firstOrNull()?.let { "$ONLINE_PLAYLIST/$id/${it.videoId}" }
                }
            }

            null -> null
        }
    }

    private suspend fun loadRequested(
        mediaSession: MediaSession,
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): MediaSession.MediaItemsWithStartPosition? {
        val item = mediaItems.firstOrNull() ?: return null
        if (item.mediaId.isEmpty() && item.requestMetadata.mediaUri == null) {
            val spoken = item.requestMetadata.searchQuery
            if (spoken.isNullOrBlank()) {
                if (!mediaPlayerHandler.restoreQueueAndPlay() && !playLiked()) return null
                return stagedQueue(mediaSession, startIndex, startPositionMs)
            }
            spokenCollection(item)?.let { firstId ->
                loadRequested(mediaSession, listOf(MediaItem.Builder().setMediaId(firstId).build()), startIndex, startPositionMs)?.let { return it }
            }
            val top = searchSongs(spoken, 1).firstOrNull() ?: return null
            startSongRadio(top)
            return stagedQueue(mediaSession, startIndex, startPositionMs)
        }
        val path =
            item.mediaId.removePrefix("$PLAY_ALL/").split("/")
        return when (path.firstOrNull()) {
            SONG -> {
                val songId = path.getOrNull(1) ?: return null
                val firstQueue = songRepository.getSongById(songId).first()?.toTrack() ?: return null
                startSongRadio(firstQueue)
                stagedQueue(mediaSession, startIndex, startPositionMs)
            }

            ONLINE_PLAYLIST -> {
                val playlistId = path.getOrNull(1) ?: return null
                val songId = path.getOrNull(2) ?: return null
                val playlist = onlinePlaylist(playlistId)
                val tracks = playlist.tracks
                val clicked = tracks.firstOrNull { it.videoId == songId } ?: return null
                mediaPlayerHandler.setQueueData(
                    QueueData.Data(
                        listTracks = ArrayList(tracks),
                        firstPlayedTrack = clicked,
                        playlistId = playlistId,
                        playlistName = onlinePlaylists.find { it.browseId.removePrefix("VL") == playlistId.removePrefix("VL") }?.title ?: clicked.album?.name.orEmpty(),
                        playlistType = PlaylistType.PLAYLIST,
                        continuation = playlist.continuation,
                    ),
                )
                mediaPlayerHandler.loadMediaItem(clicked, Config.PLAYLIST_CLICK, tracks.indexOf(clicked))
                stagedQueue(mediaSession, startIndex, startPositionMs)
            }

            RESUME -> {
                if (!mediaPlayerHandler.restoreQueueAndPlay()) return null
                stagedQueue(mediaSession, startIndex, startPositionMs)
            }

            RECENT -> {
                val songId = path.getOrNull(1) ?: return null
                val recent = recentTracks
                val clicked = recent.firstOrNull { it.videoId == songId } ?: return null
                val index = recent.indexOf(clicked)
                recent.forEach { songRepository.insertSong(it.toSongEntity()).first() }
                mediaPlayerHandler.setQueueData(
                    QueueData.Data(
                        listTracks = ArrayList(recent),
                        firstPlayedTrack = clicked,
                        playlistId = RECENT,
                        playlistName = context.getString(R.string.recently_played),
                        playlistType = PlaylistType.PLAYLIST,
                        continuation = null,
                    ),
                )
                mediaPlayerHandler.loadMediaItem(clicked, Config.PLAYLIST_CLICK, index)
                stagedQueue(mediaSession, startIndex, startPositionMs)
            }

            ALBUM -> {
                val browseId = path.getOrNull(1) ?: return null
                val songId = path.getOrNull(2) ?: return null
                val album = albumRepository.getAlbumData(browseId).lastOrNull()?.data
                val tracks =
                    albumCache[browseId]
                        ?: album?.tracks.orEmpty().also { albumCache[browseId] = it }
                val clicked = tracks.firstOrNull { it.videoId == songId } ?: return null
                tracks.forEach { songRepository.insertSong(it.toSongEntity()).first() }
                mediaPlayerHandler.setQueueData(
                    QueueData.Data(
                        listTracks = ArrayList(tracks),
                        firstPlayedTrack = clicked,
                        playlistId = album?.audioPlaylistId ?: browseId,
                        playlistName = album?.title ?: clicked.album?.name.orEmpty(),
                        playlistType = PlaylistType.PLAYLIST,
                        continuation = null,
                    ),
                )
                mediaPlayerHandler.loadMediaItem(clicked, Config.PLAYLIST_CLICK, tracks.indexOf(clicked))
                stagedQueue(mediaSession, startIndex, startPositionMs)
            }

            RADIO -> {
                val videoId = path.getOrNull(1) ?: return null
                val radio =
                    (songRepository.getRadioFromEndpoint(YouTubeWatchEndpoint(videoId = videoId, playlistId = "RDAMVM$videoId")).lastOrNull() as? Resource.Success)
                        ?.data
                val tracks = radio?.first.orEmpty()
                val first = tracks.firstOrNull() ?: return null
                tracks.forEach { songRepository.insertSong(it.toSongEntity()).first() }
                mediaPlayerHandler.setQueueData(
                    QueueData.Data(
                        listTracks = ArrayList(tracks),
                        firstPlayedTrack = first,
                        playlistId = "RDAMVM$videoId",
                        playlistName = context.getString(R.string.radio),
                        playlistType = PlaylistType.RADIO,
                        continuation = radio?.second,
                    ),
                )
                mediaPlayerHandler.loadMediaItem(first, Config.PLAYLIST_CLICK, 0)
                stagedQueue(mediaSession, startIndex, startPositionMs)
            }

            ARTIST -> {
                val channelId = path.getOrNull(1) ?: return null
                val songId = path.getOrNull(2) ?: return null
                val tracks =
                    artistSongCache[channelId]
                        ?: artistRepository
                            .getArtistData(channelId)
                            .lastOrNull()
                            ?.data
                            ?.songs
                            ?.results
                            ?.map { it.toTrack() }
                            .orEmpty()
                            .also { artistSongCache[channelId] = it }
                val clicked = tracks.firstOrNull { it.videoId == songId } ?: return null
                tracks.forEach { songRepository.insertSong(it.toSongEntity()).first() }
                mediaPlayerHandler.setQueueData(
                    QueueData.Data(
                        listTracks = ArrayList(tracks),
                        firstPlayedTrack = clicked,
                        playlistId = channelId,
                        playlistName = clicked.artists?.firstOrNull()?.name.orEmpty(),
                        playlistType = PlaylistType.PLAYLIST,
                        continuation = null,
                    ),
                )
                mediaPlayerHandler.loadMediaItem(clicked, Config.PLAYLIST_CLICK, tracks.indexOf(clicked))
                stagedQueue(mediaSession, startIndex, startPositionMs)
            }

            FAVORITE -> {
                val songId = path.getOrNull(1) ?: return null
                val likedSongs = songRepository.getLikedSongs().first()
                if (likedSongs.isEmpty()) {
                    null
                } else {
                    var index = 0
                    val clickedSong =
                        likedSongs
                            .firstOrNull { it.videoId == songId }
                            ?.also {
                                index = likedSongs.indexOf(it)
                            }?.toTrack() ?: return null
                    mediaPlayerHandler.setQueueData(
                        QueueData.Data(
                            listTracks = likedSongs.toArrayListTrack(),
                            firstPlayedTrack = clickedSong,
                            playlistId = null,
                            playlistName = context.getString(R.string.favorites),
                            playlistType = PlaylistType.LOCAL_PLAYLIST,
                            continuation = null,
                        ),
                    )
                    mediaPlayerHandler.loadMediaItem(
                        clickedSong,
                        Config.PLAYLIST_CLICK,
                        index,
                    )
                    stagedQueue(mediaSession, startIndex, startPositionMs)
                }
            }

            DOWNLOADED -> {
                val songId = path.getOrNull(1) ?: return null
                val downloadedSongs = songRepository.getDownloadedSongs().first().orEmpty()
                if (downloadedSongs.isEmpty()) {
                    null
                } else {
                    var index = 0
                    val clickedSong =
                        downloadedSongs
                            .firstOrNull { it.videoId == songId }
                            ?.also {
                                index = downloadedSongs.indexOf(it)
                            }?.toTrack() ?: return null
                    mediaPlayerHandler.setQueueData(
                        QueueData.Data(
                            listTracks = downloadedSongs.toArrayListTrack(),
                            firstPlayedTrack = clickedSong,
                            playlistId = null,
                            playlistName = context.getString(R.string.downloaded),
                            playlistType = PlaylistType.LOCAL_PLAYLIST,
                            continuation = null,
                        ),
                    )
                    mediaPlayerHandler.loadMediaItem(
                        clickedSong,
                        Config.PLAYLIST_CLICK,
                        index,
                    )
                    stagedQueue(mediaSession, startIndex, startPositionMs)
                }
            }

            PLAYLIST -> {
                val songId = path.getOrNull(2) ?: return null
                val playlistId = path.getOrNull(1) ?: return null
                Logger.d(TAG, "onSetMediaItems playlistId: $playlistId")
                var title = ""
                val songs =
                    localPlaylistRepository
                        .getLocalPlaylist(playlistId.toLong())
                        .lastOrNull()
                        ?.data
                        ?.also {
                            title = it.title
                        }?.tracks
                        ?.let {
                            songRepository.getSongsByListVideoId(it)
                        }?.lastOrNull()
                Logger.w(TAG, "onSetMediaItems songs: $songs")
                if (songs.isNullOrEmpty()) {
                    null
                } else {
                    var index = 0
                    val clickedSong =
                        songs
                            .firstOrNull { it.videoId == songId }
                            ?.also {
                                index = songs.indexOf(it)
                            }?.toTrack() ?: return null
                    mediaPlayerHandler.setQueueData(
                        QueueData.Data(
                            listTracks = songs.toArrayListTrack(),
                            firstPlayedTrack = clickedSong,
                            playlistId = playlistId,
                            playlistName = "${
                                context.getString(
                                    R.string.playlists,
                                )
                            } \"${title}\"",
                            playlistType = PlaylistType.LOCAL_PLAYLIST,
                            continuation = null,
                        ),
                    )
                    mediaPlayerHandler.loadMediaItem(
                        clickedSong,
                        Config.PLAYLIST_CLICK,
                        index,
                    )
                    stagedQueue(mediaSession, startIndex, startPositionMs)
                }
            }

            HOME -> {
                val type = path.getOrNull(2) ?: return null
                val shelfTitle = path.getOrNull(1)?.let(Uri::decode)
                val content = listHomeItem.find { it.title == shelfTitle }?.contents
                if (type == SONG) {
                    val songId = path.getOrNull(3) ?: return null
                    val songs =
                        content
                            ?.filter {
                                !it?.videoId.isNullOrEmpty() &&
                                    (MusicVideoType.isPlayableSong(it?.videoType) || MusicVideoType.isOfficialVideo(it?.videoType))
                            }?.mapNotNull { it?.toTrack() }
                    if (songs.isNullOrEmpty()) {
                        null
                    } else {
                        songs.forEach {
                            songRepository.insertSong(it.toSongEntity()).first()
                        }
                        val firstQueue = songs.firstOrNull { it.videoId == songId } ?: return null
                        mediaPlayerHandler.setQueueData(
                            QueueData.Data(
                                listTracks = songs,
                                firstPlayedTrack = firstQueue,
                                playlistId = "RDAMVM$songId",
                                playlistName = "\"${firstQueue.title}\" Radio",
                                playlistType = PlaylistType.RADIO,
                                continuation = null,
                            ),
                        )
                        mediaPlayerHandler.loadMediaItem(
                            firstQueue,
                            Config.SONG_CLICK,
                            0,
                        )
                        stagedQueue(mediaSession, startIndex, startPositionMs)
                    }
                } else if (type == PLAYLIST) {
                    val songId = path.getOrNull(4) ?: return null
                    val playlistId = path.getOrNull(3) ?: return null
                    Logger.d(TAG, "onSetMediaItems playlistId: $playlistId")
                    val playlistEntity = playlistRepository.getPlaylist(playlistId).first()
                    Logger.w(TAG, "onSetMediaItems playlistEntity: $playlistEntity")
                    val tracks = playlistEntity?.tracks
                    if (tracks.isNullOrEmpty()) {
                        null
                    } else if (tracks.isNotEmpty()) {
                        val songs =
                            tracks
                                .let {
                                    songRepository
                                        .getSongsByListVideoId(tracks)
                                        .first()
                                        .sortedBy {
                                            tracks.indexOf(it.videoId)
                                        }.also {
                                            Logger.w(TAG, "onSetMediaItems list songs: $it")
                                        }
                                }
                        var index = 0
                        val clickedSong =
                            songs
                                .firstOrNull { it.videoId == songId }
                                ?.also {
                                    index = songs.indexOf(it)
                                }?.toTrack() ?: return null
                        mediaPlayerHandler.setQueueData(
                            QueueData.Data(
                                listTracks = songs.toArrayListTrack(),
                                firstPlayedTrack = clickedSong,
                                playlistId = playlistId,
                                playlistName = "${
                                    context.getString(
                                        R.string.playlists,
                                    )
                                } \"${playlistEntity.title}\"",
                                playlistType = PlaylistType.LOCAL_PLAYLIST,
                                continuation = null,
                            ),
                        )
                        mediaPlayerHandler.loadMediaItem(
                            clickedSong,
                            Config.PLAYLIST_CLICK,
                            index,
                        )
                        stagedQueue(mediaSession, startIndex, startPositionMs)
                    } else {
                        null
                    }
                } else {
                    return null
                }
            }

            else -> {
                null
            }
        }
    }

    private fun drawableUri(
        @DrawableRes id: Int,
    ) = Uri
        .Builder()
        .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
        .authority(context.resources.getResourcePackageName(id))
        .appendPath(context.resources.getResourceTypeName(id))
        .appendPath(context.resources.getResourceEntryName(id))
        .build()

    private fun browsableMediaItem(
        id: String,
        title: String,
        subtitle: String?,
        iconUri: Uri?,
        mediaType: Int = MediaMetadata.MEDIA_TYPE_MUSIC,
        childStyle: Int? = null,
    ) = MediaItem
        .Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata
                .Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setArtist(subtitle)
                .setArtworkUri(iconUri)
                .setIsPlayable(false)
                .setIsBrowsable(true)
                .setMediaType(mediaType)
                .setExtras(
                    contentStyle(
                        browsable = childStyle ?: if (iconUri != null) CONTENT_STYLE_GRID_ITEM else CONTENT_STYLE_LIST_ITEM,
                    ),
                ).build(),
        ).build()

    private fun SongEntity.toMediaItem(
        path: String,
        asTile: Boolean = false,
    ) = MediaItem
        .Builder()
        .setMediaId("$path/${this.videoId}")
        .setMediaMetadata(
            MediaMetadata
                .Builder()
                .setTitle(this.title)
                .setSubtitle(this.artistName?.joinToString(", "))
                .setArtist(this.artistName?.joinToString(" "))
                .setArtworkUri(this.thumbnails?.asSquareArtwork()?.toUri())
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .setExtras(
                    contentStyle(
                        playable = if (asTile) CONTENT_STYLE_GRID_ITEM else CONTENT_STYLE_LIST_ITEM,
                    ),
                ).build(),
        ).build()

    private fun String.asSquareArtwork(size: Int = ARTWORK_SQUARE_PX): String {
        if (!contains("googleusercontent.com") && !contains("ggpht.com")) return this
        val base = replace(RENDITION_TOKEN_SUFFIX, "")
        return when {
            WIDTH_HEIGHT_SUFFIX.containsMatchIn(base) -> base.replace(WIDTH_HEIGHT_SUFFIX, "=w$size-h$size-c")
            SIZE_SUFFIX.containsMatchIn(base) -> base.replace(SIZE_SUFFIX, "=s$size")
            else -> base
        }
    }

    private fun contentStyle(
        browsable: Int? = null,
        playable: Int? = null,
    ) = Bundle().apply {
        browsable?.let { putInt(CONTENT_STYLE_BROWSABLE_HINT, it) }
        playable?.let { putInt(CONTENT_STYLE_PLAYABLE_HINT, it) }
    }

    private fun Track.toMediaItemWithoutPath(
        path: String? = SONG,
        asTile: Boolean = false,
    ) =
        MediaItem
            .Builder()
            .setMediaId(if (path == null) this.videoId else "$path/${this.videoId}")
            .setMediaMetadata(
                MediaMetadata
                    .Builder()
                    .setTitle(this.title)
                    .setSubtitle(this.artists?.toListName()?.connectArtists())
                    .setArtist(this.artists?.toListName()?.connectArtists())
                    .setArtworkUri(
                        this.thumbnails
                            ?.lastOrNull()
                            ?.url
                            ?.asSquareArtwork()
                            ?.toUri(),
                    ).setIsPlayable(true)
                    .setIsBrowsable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .setExtras(contentStyle(playable = if (asTile) CONTENT_STYLE_GRID_ITEM else CONTENT_STYLE_LIST_ITEM))
                    .build(),
            ).build()

    companion object {
        const val ROOT = "root"
        const val SONG = "song"
        const val HOME = "home"

        const val CONTENT_STYLE_SUPPORTED = "android.media.browse.CONTENT_STYLE_SUPPORTED"
        const val AUTO_TABS_OPT_IN_HINT = "android.media.browse.AUTO_TABS_OPT_IN_HINT"
        const val CONTENT_STYLE_BROWSABLE_HINT = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
        const val CONTENT_STYLE_PLAYABLE_HINT = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
        const val CONTENT_STYLE_GROUP_TITLE_HINT = "android.media.browse.CONTENT_STYLE_GROUP_TITLE_HINT"
        const val CONTENT_STYLE_SINGLE_ITEM_HINT = "android.media.browse.CONTENT_STYLE_SINGLE_ITEM_HINT"
        const val CONTENT_STYLE_LIST_ITEM = 1
        const val CONTENT_STYLE_GRID_ITEM = 2

        const val LIBRARY = "library"

        private const val HOME_CONTINUATION_PAGES = 2

        private const val HOME_ITEMS_PER_SHELF = 10

        const val RECENT = "__recent"

        const val RECENT_ROOT = "__recent_root"

        const val RESUME = "__resume"

        private const val RECENT_LIMIT = 50

        private const val SEARCH_SONGS = 8

        private const val SEARCH_SETTLE_MS = 800L

        private const val BROWSE_FRESH_MS = 10 * 60_000L

        private const val VOICE_LOOKUP_MS = 5_000L

        const val PLAY_ALL = "__play_all"

        private const val SEARCH_COLLECTIONS = 6

        private const val ARTWORK_BACKFILL_PER_BROWSE = 5

        private const val ARTWORK_SQUARE_PX = 544

        private val WIDTH_HEIGHT_SUFFIX = Regex("""=w\d+-h\d+(-[pc])?""")
        private val SIZE_SUFFIX = Regex("""=s\d+""")

        private val RENDITION_TOKEN_SUFFIX = Regex("""-dc[A-Za-z0-9]+$""")

        const val ARTIST = "__artist"
        const val ONLINE_PLAYLIST = "online_playlist"
        const val ALBUM = "album"
        const val RADIO = "radio"
        const val PLAYLIST = "playlist"
        const val FAVORITE = "favorite"
        const val DOWNLOADED = "downloaded"
        const val MEDIA_SEARCH_SUPPORTED = "android.media.browse.SEARCH_SUPPORTED"
        private const val ANDROID_AUTO_PACKAGE = "com.google.android.projection.gearhead"
    }
}

private val PLAY_KEYS = setOf(KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK)
