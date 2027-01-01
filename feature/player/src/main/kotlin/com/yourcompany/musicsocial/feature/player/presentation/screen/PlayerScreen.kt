package com.yourcompany.musicsocial.feature.player.presentation.screen

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yourcompany.musicsocial.core.ui.preview.previewString
import com.yourcompany.musicsocial.core.ui.preview.LocalPreviewsEnabled
import com.yourcompany.musicsocial.core.designsystem.component.Artwork
import com.yourcompany.musicsocial.core.designsystem.component.ArtworkTint
import com.yourcompany.musicsocial.core.designsystem.component.ButtonSize
import com.yourcompany.musicsocial.core.designsystem.component.EmptyState
import com.yourcompany.musicsocial.core.designsystem.component.SecondaryButton
import com.yourcompany.musicsocial.core.designsystem.component.SeekBar
import com.yourcompany.musicsocial.core.designsystem.icon.AppIcons
import com.yourcompany.musicsocial.core.designsystem.theme.AppShapes
import com.yourcompany.musicsocial.core.designsystem.theme.ButterTheme
import com.yourcompany.musicsocial.core.designsystem.theme.Dimens
import com.yourcompany.musicsocial.core.designsystem.theme.Spacing
import androidx.compose.ui.semantics.stateDescription
import com.yourcompany.musicsocial.core.domain.model.LibraryKind
import com.yourcompany.musicsocial.core.domain.model.Song
import com.yourcompany.musicsocial.core.domain.result.AppError
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.yourcompany.musicsocial.core.ui.share.shareSongCard
import kotlinx.coroutines.launch
import com.yourcompany.musicsocial.core.ui.component.AddToPlaylistSheet
import com.yourcompany.musicsocial.core.ui.component.CreatePlaylistDialog
import com.yourcompany.musicsocial.core.domain.playback.PlaybackState
import com.yourcompany.musicsocial.core.domain.playback.RepeatMode
import com.yourcompany.musicsocial.core.ui.error.toErrorCopy
import com.yourcompany.musicsocial.core.ui.format.formatDuration
import com.yourcompany.musicsocial.core.designsystem.component.RowAction
import com.yourcompany.musicsocial.core.domain.link.AUDIUS_LICENSE_URL
import com.yourcompany.musicsocial.core.domain.link.audiusUrl
import com.yourcompany.musicsocial.core.designsystem.component.SongRow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import com.yourcompany.musicsocial.feature.player.R
import com.yourcompany.musicsocial.feature.player.presentation.viewmodel.PlayerViewModel
import com.yourcompany.musicsocial.feature.player.presentation.viewmodel.SimilarUi

@Composable
internal fun PlayerRoute(contentPadding: PaddingValues, viewModel: PlayerViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val librarySongIds by viewModel.librarySongIds.collectAsStateWithLifecycle()
    val libraryError by viewModel.libraryError.collectAsStateWithLifecycle()
    val playlistUi by viewModel.playlistUi.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val songId = state.song?.id

    if (playlistUi.isSheetOpen) {
        AddToPlaylistSheet(
            playlists = playlistUi.playlists,
            onPick = viewModel::onPickPlaylist,
            onNewPlaylist = viewModel::onNewPlaylistFromSheet,
            onDismiss = viewModel::onDismissPlaylistSheet,
        )
    }
    if (playlistUi.isCreateOpen) {
        CreatePlaylistDialog(
            onCreate = viewModel::onCreatePlaylist,
            onDismiss = viewModel::onDismissCreatePlaylist,
            creating = playlistUi.isCreating,
        )
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shareUi by viewModel.shareUi.collectAsStateWithLifecycle()
    if (shareUi.isSheetOpen) {
        ShareSheet(
            conversations = shareUi.conversations,
            error = shareUi.error,
            onPick = viewModel::onShareTo,
            onSharePicture = {
                viewModel.onDismissShare()
                state.song?.let { song -> scope.launch { context.shareSongCard(song) } }
            },
            onDismiss = viewModel::onDismissShare,
        )
    }
    val myDailySongId by viewModel.myDailySongId.collectAsStateWithLifecycle()
    // The confirmation is a short note, not a permanent line.
    LaunchedEffect(playlistUi.addedTo, playlistUi.sharedWith) {
        if (playlistUi.addedTo != null || playlistUi.sharedWith != null) {
            kotlinx.coroutines.delay(ADDED_NOTE_MS)
            viewModel.onPlaylistMessageShown()
        }
    }

    val similar by viewModel.similar.collectAsStateWithLifecycle()

    PlayerScreen(
        state = state,
        contentPadding = contentPadding,
        similar = similar,
        library = PlayerLibraryState(
            isLiked = songId != null && songId in librarySongIds[LibraryKind.LIKED].orEmpty(),
            isSaved = songId != null && songId in librarySongIds[LibraryKind.SAVED].orEmpty(),
            isSongOfTheDay = songId != null && songId == myDailySongId,
            error = libraryError ?: playlistUi.error,
            addedTo = playlistUi.addedTo,
            sharedWith = playlistUi.sharedWith,
        ),
        actions = PlayerActions(
            onToggleLike = viewModel::onToggleLike,
            onToggleSave = viewModel::onToggleSave,
            onToggleDailySong = viewModel::onToggleDailySong,
            onAddToPlaylist = viewModel::onOpenAddToPlaylist,
            onShare = viewModel::onOpenShare,
            onTogglePlay = viewModel::onTogglePlay,
            onNext = viewModel::onNext,
            onPrevious = viewModel::onPrevious,
            onToggleShuffle = viewModel::onToggleShuffle,
            onCycleRepeat = viewModel::onCycleRepeat,
            onSeek = viewModel::onSeek,
            onOpenUrl = uriHandler::openUri,
            onSimilarSongClick = viewModel::onSimilarSongClick,
            onPlayAllSimilar = viewModel::onPlayAllSimilar,
            onRetrySimilar = viewModel::onRetrySimilar,
        ),
    )
}

private const val ADDED_NOTE_MS = 2_500L

internal data class PlayerActions(
    val onTogglePlay: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onToggleShuffle: () -> Unit = {},
    val onCycleRepeat: () -> Unit = {},
    val onSeek: (Float) -> Unit = {},
    val onOpenUrl: (String) -> Unit = {},
    val onToggleLike: () -> Unit = {},
    val onToggleSave: () -> Unit = {},
    val onToggleDailySong: () -> Unit = {},
    val onAddToPlaylist: () -> Unit = {},
    val onShare: () -> Unit = {},
    val onSimilarSongClick: (Int) -> Unit = {},
    val onPlayAllSimilar: () -> Unit = {},
    val onRetrySimilar: () -> Unit = {},
)

/** Whether the loaded song is in the user's liked and saved lists. */
internal data class PlayerLibraryState(
    val isLiked: Boolean = false,
    val isSaved: Boolean = false,
    val isSongOfTheDay: Boolean = false,
    val error: AppError? = null,
    /** Title of the playlist the song was just added to. */
    val addedTo: String? = null,
    /** Name of the chat the song was just shared into. */
    val sharedWith: String? = null,
)

@Composable
internal fun PlayerScreen(
    state: PlaybackState,
    contentPadding: PaddingValues,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    library: PlayerLibraryState = PlayerLibraryState(),
    similar: SimilarUi = SimilarUi.Hidden,
) {
    val previews = LocalPreviewsEnabled.current
    val song = state.song
    if (song == null) {
        EmptyState(
            icon = AppIcons.Player,
            title = previewString(R.string.player_idle_title, R.string.player_idle_title_no_preview),
            message = previewString(R.string.player_idle_message, R.string.player_idle_message_no_preview),
            modifier = modifier.padding(contentPadding),
        )
        return
    }

    val secondary = ButterTheme.colors.textSecondary
    val shareLabel = stringResource(R.string.player_share)
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenHorizontal),
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = Spacing.lg), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(previewString(R.string.player_eyebrow, R.string.player_eyebrow_no_preview).uppercase(), style = MaterialTheme.typography.labelSmall, color = secondary)
            song.albumTitle?.let {
                Text(it, style = MaterialTheme.typography.titleSmall, maxLines = 1, textAlign = TextAlign.Center)
            }
        }
        Artwork(
            imageUrl = song.artworkUrl,
            contentDescription = null,
            shape = AppShapes.ArtworkLarge,
            tint = ArtworkTint.forKey(song.id),
            modifier = Modifier.fillMaxWidth().aspectRatio(1.09f),
        )
        Spacer(Modifier.height(Spacing.xxl))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(song.title, style = MaterialTheme.typography.displaySmall, maxLines = 2)
                Spacer(Modifier.height(Spacing.xs))
                Text(song.artistNames, style = MaterialTheme.typography.bodyLarge, color = secondary, maxLines = 2)
            }
            // Test version: full songs only play. Liking, playlists and sharing would put them in front of
            // people whose app cannot play them yet.
            if (!song.isFullLength) IconButton(onClick = actions.onAddToPlaylist, modifier = Modifier.size(Dimens.minTouchTarget)) {
                Icon(
                    painterResource(AppIcons.Queue),
                    contentDescription = stringResource(R.string.player_add_to_playlist),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
            if (!song.isFullLength) LibraryButton(
                icon = AppIcons.Plus,
                label = stringResource(if (library.isSaved) R.string.player_unsave else R.string.player_save),
                active = library.isSaved,
                onClick = actions.onToggleSave,
            )
            if (!song.isFullLength) LibraryButton(
                icon = AppIcons.Favorite,
                label = stringResource(if (library.isLiked) R.string.player_unlike else R.string.player_like),
                active = library.isLiked,
                onClick = actions.onToggleLike,
            )
        }
        library.error?.let { error ->
            Text(
                stringResource(error.toErrorCopy().message),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        val note = library.addedTo?.let { stringResource(com.yourcompany.musicsocial.core.ui.R.string.playlist_added, it) }
            ?: library.sharedWith?.let { stringResource(R.string.player_share_sent, it) }
        note?.let { text ->
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = ButterTheme.colors.live,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(Modifier.height(Spacing.xl))

        if (previews) {
            SeekBar(
                progress = state.progress,
                onSeek = actions.onSeek,
                contentDescription = stringResource(if (song.isFullLength) R.string.player_progress_full else R.string.player_progress),
                enabled = !state.isLoading,
            )
            Spacer(Modifier.height(Spacing.sm))
            Row(Modifier.fillMaxWidth()) {
                Text(formatDuration(state.positionMs), style = MaterialTheme.typography.labelMedium, color = secondary)
                Spacer(Modifier.weight(1f))
                Text(formatDuration(state.durationMs), style = MaterialTheme.typography.labelMedium, color = secondary)
            }
            Spacer(Modifier.height(Spacing.lg))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ToggleIcon(AppIcons.Shuffle, stringResource(R.string.player_shuffle), state.shuffle, actions.onToggleShuffle)
                ControlIcon(AppIcons.SkipPrevious, stringResource(R.string.player_previous), actions.onPrevious)
                PlayPauseButton(state, actions.onTogglePlay)
                ControlIcon(AppIcons.SkipNext, stringResource(R.string.player_next), actions.onNext, enabled = state.hasNext)
                ToggleIcon(AppIcons.Repeat, stringResource(R.string.player_repeat), state.repeatMode != RepeatMode.OFF, actions.onCycleRepeat, badge = if (state.repeatMode == RepeatMode.ONE) "1" else null)
            }
            Spacer(Modifier.height(Spacing.lg))
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (previews) {
                Icon(painterResource(AppIcons.Headphones), null, tint = ButterTheme.colors.live, modifier = Modifier.size(Dimens.iconSmall))
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    stringResource(if (song.isFullLength) R.string.player_full_notice else R.string.player_preview_notice),
                    style = MaterialTheme.typography.labelMedium,
                    color = ButterTheme.colors.live,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (!song.isFullLength) SecondaryButton(
                text = stringResource(R.string.player_share_short),
                onClick = actions.onShare,
                leadingIcon = AppIcons.Share,
                size = ButtonSize.Compact,
                modifier = Modifier.semantics { contentDescription = shareLabel },
            )
        }

        if (!song.isFullLength) {
            Spacer(Modifier.height(Spacing.md))
            DailySongRow(library.isSongOfTheDay, actions.onToggleDailySong)
        }

        state.error?.let { error ->
            Spacer(Modifier.height(Spacing.md))
            Text(
                stringResource(error.toErrorCopy().message),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        Spacer(Modifier.height(Spacing.lg))
        if (song.isFullLength) AudiusCard(song, actions.onOpenUrl) else FullSongCard(song, actions.onOpenUrl)

        SimilarSection(similar, actions)
        Spacer(Modifier.height(Spacing.xl))
    }
}

/** Share the playing song with followers for 24 hours, or take it back. */
@Composable
private fun DailySongRow(isPicked: Boolean, onToggle: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(if (isPicked) R.string.player_daily_on else R.string.player_daily_off),
            style = MaterialTheme.typography.bodySmall,
            color = if (isPicked) MaterialTheme.colorScheme.primary else ButterTheme.colors.textSecondary,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        Spacer(Modifier.width(Spacing.md))
        SecondaryButton(
            text = stringResource(if (isPicked) R.string.player_daily_remove else R.string.player_daily_pick),
            onClick = onToggle,
            leadingIcon = if (isPicked) null else AppIcons.MusicNote,
            size = ButtonSize.Compact,
        )
    }
}

/** "More like this": songs of the same genre and artist, below everything else on the Player. */
@Composable
private fun SimilarSection(similar: SimilarUi, actions: PlayerActions) {
    if (similar is SimilarUi.Hidden) return
    Spacer(Modifier.height(Spacing.sectionGap))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.player_similar_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (LocalPreviewsEnabled.current && similar is SimilarUi.Content && similar.similar.songs.isNotEmpty()) {
            SecondaryButton(
                text = stringResource(R.string.player_similar_play_all),
                onClick = actions.onPlayAllSimilar,
                leadingIcon = AppIcons.Play,
                size = ButtonSize.Compact,
            )
        }
    }
    when (similar) {
        SimilarUi.Hidden -> Unit
        SimilarUi.Loading -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.5.dp)
        }
        is SimilarUi.Error -> Column(Modifier.padding(top = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                stringResource(similar.error.toErrorCopy().message),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            SecondaryButton(stringResource(R.string.player_similar_retry), onClick = actions.onRetrySimilar, size = ButtonSize.Compact)
        }
        is SimilarUi.Content -> {
            val data = similar.similar
            val genre = data.genre
            val artistName = data.artistName
            val subtitle = when {
                genre != null && artistName != null -> stringResource(R.string.player_similar_genre_and_artist, genre, artistName)
                genre != null -> stringResource(R.string.player_similar_genre, genre)
                artistName != null -> stringResource(R.string.player_similar_artist, artistName)
                else -> null
            }
            Text(
                subtitle ?: stringResource(R.string.player_similar_empty),
                style = MaterialTheme.typography.bodySmall,
                color = ButterTheme.colors.textSecondary,
                modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.sm),
            )
            // Rows bring their own side padding, so they span the full width like everywhere else.
            Column(Modifier.bleedHorizontal(Spacing.screenHorizontal)) {
                data.songs.forEachIndexed { index, item ->
                    SongRow(
                        title = item.title,
                        subtitle = item.artistNames,
                        artworkUrl = item.artworkUrl,
                        tint = ArtworkTint.forKey(item.id),
                        onClick = { actions.onSimilarSongClick(index) },
                        action = RowAction(
                            icon = AppIcons.Play,
                            contentDescription = stringResource(R.string.player_similar_play, item.title),
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = { actions.onSimilarSongClick(index) },
                        ).takeIf { LocalPreviewsEnabled.current },
                        // Apple's terms: a link to the song in Apple Music next to every preview.
                        secondaryAction = item.externalUrl?.let { url ->
                            RowAction(AppIcons.ArrowUpRight, stringResource(R.string.player_similar_open, item.title), onClick = { actions.onOpenUrl(url) })
                        },
                    )
                }
            }
        }
    }
}

/** Lets a child ignore the parent's [amount] of horizontal padding on both sides. */
private fun Modifier.bleedHorizontal(amount: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val extra = (amount * 2).roundToPx()
    val placeable = measurable.measure(
        constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra),
    )
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}

/** Previews are for promoting the song: a link to it in Apple Music and the provider credit sit with the player. */
@Composable
private fun FullSongCard(song: Song, onOpenUrl: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(AppShapes.Card)
            .background(ButterTheme.colors.surfaceSecondary)
            .border(1.dp, ButterTheme.colors.divider, AppShapes.Card)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(previewString(R.string.player_full_song_title, R.string.player_full_song_title_no_preview), style = MaterialTheme.typography.titleSmall)
        Text(
            previewString(R.string.player_credit, R.string.player_credit_no_preview),
            style = MaterialTheme.typography.labelMedium,
            color = ButterTheme.colors.textSecondary,
        )
        song.externalUrl?.let { url ->
            SecondaryButton(
                text = stringResource(R.string.player_open_apple_music),
                onClick = { onOpenUrl(url) },
                leadingIcon = AppIcons.ArrowUpRight,
                size = ButtonSize.Compact,
            )
        }
    }
}

/** What the Audius licence asks for next to the song: the artist, the rights, the licence and a link. */
@Composable
private fun AudiusCard(song: Song, onOpenUrl: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(AppShapes.Card)
            .background(ButterTheme.colors.surfaceSecondary)
            .border(1.dp, ButterTheme.colors.divider, AppShapes.Card)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(stringResource(R.string.player_audius_title), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.player_audius_credit, song.artistNames),
            style = MaterialTheme.typography.labelMedium,
            color = ButterTheme.colors.textSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            song.audiusUrl?.let { url ->
                SecondaryButton(
                    text = stringResource(R.string.player_open_audius),
                    onClick = { onOpenUrl(url) },
                    leadingIcon = AppIcons.ArrowUpRight,
                    size = ButtonSize.Compact,
                )
            }
            SecondaryButton(stringResource(R.string.player_audius_license), onClick = { onOpenUrl(AUDIUS_LICENSE_URL) }, size = ButtonSize.Compact)
        }
    }
}

@Composable
private fun PlayPauseButton(state: PlaybackState, onClick: () -> Unit) {
    val description = stringResource(
        when {
            state.isLoading -> R.string.player_loading
            state.isPlaying -> R.string.player_pause
            else -> R.string.player_play
        },
    )
    Box(
        Modifier
            .size(Dimens.playButtonLarge)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .clickable(enabled = !state.isLoading, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (state.isLoading) {
            CircularProgressIndicator(Modifier.size(26.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.5.dp)
        } else {
            Icon(
                painterResource(if (state.isPlaying) AppIcons.Pause else AppIcons.Play),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

/** Heart / save toggle: violet when the song is in the list. [label] describes what a tap does. */
@Composable
private fun LibraryButton(@DrawableRes icon: Int, label: String, active: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(Dimens.minTouchTarget).semantics { stateDescription = if (active) "on" else "off" }) {
        Icon(
            painterResource(icon),
            contentDescription = label,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun ControlIcon(@DrawableRes icon: Int, contentDescription: String, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(Dimens.minTouchTarget)) {
        Icon(
            painterResource(icon),
            contentDescription,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface else ButterTheme.colors.textSecondary.copy(alpha = 0.4f),
            modifier = Modifier.size(26.dp),
        )
    }
}

/** Shuffle/repeat: violet with a dot underneath when on, white when off. [badge] is a small label such as "1". */
@Composable
private fun ToggleIcon(@DrawableRes icon: Int, contentDescription: String, active: Boolean, onClick: () -> Unit, badge: String? = null) {
    val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier
            .size(Dimens.minTouchTarget)
            .clip(CircleShape)
            .clickable(role = Role.Switch, onClick = onClick)
            .semantics { this.contentDescription = contentDescription + if (active) ", on" else ", off" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            if (badge != null) Text(badge, style = MaterialTheme.typography.labelSmall, color = tint)
        }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.size(3.dp).clip(CircleShape).background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent))
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0F, heightDp = 900)
@Composable
private fun PlayerScreenPreview() {
    ButterTheme {
        PlayerScreen(
            state = PlaybackState(
                song = Song("itunes:1", "Sample Song", listOf(), "Sample Album", null, 200_000, null, "https://music.apple.com/in/album/x", null),
                status = PlaybackState.Status.PLAYING,
                positionMs = 12_000,
                durationMs = 30_000,
                hasNext = true,
            ),
            contentPadding = PaddingValues(),
            actions = PlayerActions(),
        )
    }
}
