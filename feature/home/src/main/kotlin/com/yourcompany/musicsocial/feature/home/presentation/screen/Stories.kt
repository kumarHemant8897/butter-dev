package com.yourcompany.musicsocial.feature.home.presentation.screen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.yourcompany.musicsocial.core.ui.preview.previewString
import com.yourcompany.musicsocial.core.designsystem.component.Artwork
import com.yourcompany.musicsocial.core.designsystem.component.ArtworkTint
import com.yourcompany.musicsocial.core.designsystem.component.CircleIconButton
import com.yourcompany.musicsocial.core.designsystem.component.LoadingIndicator
import com.yourcompany.musicsocial.core.designsystem.component.PersonRow
import com.yourcompany.musicsocial.core.designsystem.component.UserAvatar
import com.yourcompany.musicsocial.core.designsystem.icon.AppIcons
import com.yourcompany.musicsocial.core.designsystem.theme.AppShapes
import com.yourcompany.musicsocial.core.designsystem.theme.ButterTheme
import com.yourcompany.musicsocial.core.designsystem.theme.Spacing
import com.yourcompany.musicsocial.core.domain.link.appleMusicUrl
import com.yourcompany.musicsocial.core.domain.model.DailySong
import com.yourcompany.musicsocial.core.domain.model.Song
import com.yourcompany.musicsocial.core.domain.model.UserSummary
import com.yourcompany.musicsocial.core.ui.error.toErrorCopy
import com.yourcompany.musicsocial.feature.home.R
import com.yourcompany.musicsocial.feature.home.presentation.viewmodel.StoriesUiState
import com.yourcompany.musicsocial.feature.home.presentation.viewmodel.StoryPlayerState
import java.time.Duration
import java.time.Instant

internal data class StoryActions(
    val onOpenMine: () -> Unit = {},
    val onOpenFriend: (String) -> Unit = {},
    /** Looking for a song to post. */
    val onFindSong: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onTimeUp: () -> Unit = {},
    val onHold: (Boolean) -> Unit = {},
    val onClose: () -> Unit = {},
    val onOpenViewers: () -> Unit = {},
    val onCloseViewers: () -> Unit = {},
    val onRemove: () -> Unit = {},
    val onOpenUrl: (String) -> Unit = {},
)

/** Circles at the top of Home: your story first, then your friends'. A coloured ring means not watched yet. */
@Composable
internal fun StoriesRow(state: StoriesUiState, actions: StoryActions, modifier: Modifier = Modifier) {
    val me = state.me ?: return
    var isHelpOpen by rememberSaveable { mutableStateOf(false) }
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item(key = "mine") {
            StoryCircle(
                user = me,
                label = stringResource(R.string.story_yours),
                ring = if (state.mine != null) Ring.UNSEEN else Ring.NONE,
                showPlus = state.mine == null,
                description = stringResource(if (state.mine != null) R.string.story_open_yours else R.string.story_add),
                onClick = { if (state.mine != null) actions.onOpenMine() else isHelpOpen = true },
            )
        }
        items(state.friends, key = { it.user.id }) { story ->
            StoryCircle(
                user = story.user,
                label = story.user.displayName.trim().substringBefore(' '),
                ring = if (story.isSeen) Ring.SEEN else Ring.UNSEEN,
                showPlus = false,
                description = stringResource(if (story.isSeen) R.string.story_open_seen else R.string.story_open_new, story.user.displayName),
                onClick = { actions.onOpenFriend(story.user.id) },
            )
        }
    }
    if (isHelpOpen) {
        AlertDialog(
            onDismissRequest = { isHelpOpen = false },
            title = { Text(stringResource(R.string.story_help_title)) },
            text = { Text(previewString(R.string.story_help_message, R.string.story_help_message_no_preview)) },
            confirmButton = {
                TextButton(onClick = {
                    isHelpOpen = false
                    actions.onFindSong()
                }) { Text(stringResource(R.string.story_help_find)) }
            },
            dismissButton = { TextButton(onClick = { isHelpOpen = false }) { Text(stringResource(R.string.story_help_close)) } },
        )
    }
}

private enum class Ring { NONE, SEEN, UNSEEN }

@Composable
private fun StoryCircle(user: UserSummary, label: String, ring: Ring, showPlus: Boolean, description: String, onClick: () -> Unit) {
    val ringBrush = when (ring) {
        Ring.UNSEEN -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, ButterTheme.colors.live))
        Ring.SEEN -> Brush.linearGradient(listOf(ButterTheme.colors.divider, ButterTheme.colors.divider))
        Ring.NONE -> null
    }
    Column(
        Modifier
            .width(72.dp)
            .clip(AppShapes.Card)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) {
            if (ringBrush != null) Box(Modifier.fillMaxSize().border(if (ring == Ring.UNSEEN) 2.5.dp else 1.5.dp, ringBrush, CircleShape))
            UserAvatar(name = user.displayName, imageUrl = user.avatarUrl, size = 58.dp)
            if (showPlus) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(AppIcons.Plus), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                }
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (ring == Ring.UNSEEN) MaterialTheme.colorScheme.onBackground else ButterTheme.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Spacing.xs),
        )
    }
}

/** The open story over the whole screen, above the bottom bar and the mini player. */
@Composable
internal fun StoryPlayerDialog(state: StoryPlayerState, actions: StoryActions) {
    // Leaving the app holds the story, so music does not go on unseen and nothing is skipped.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { actions.onHold(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { actions.onHold(false) }
    Dialog(
        onDismissRequest = { if (state.isViewerListOpen) actions.onCloseViewers() else actions.onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        StoryPlayer(state, actions)
    }
}

/** Tap right for the next story, left for the previous one, hold to pause. */
@Composable
internal fun StoryPlayer(state: StoryPlayerState, actions: StoryActions, modifier: Modifier = Modifier) {
    val story = state.story
    val song = story.song
    val current by rememberUpdatedState(actions)
    val nextLabel = stringResource(R.string.story_next)
    val previousLabel = stringResource(R.string.story_previous)

    Box(modifier.fillMaxSize().background(Color.Black)) {
        // The cover fills the screen, blurred where Android can (12 and newer) and darkened everywhere.
        Artwork(
            imageUrl = song.artworkUrl,
            contentDescription = null,
            shape = RectangleShape,
            tint = ArtworkTint.forKey(song.id),
            modifier = Modifier.fillMaxSize().blur(48.dp),
            fallbackIcon = null,
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)))
        Box(
            Modifier
                .fillMaxSize()
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(nextLabel) { current.onNext(); true },
                        CustomAccessibilityAction(previousLabel) { current.onPrevious(); true },
                    )
                }
                .pointerInput(Unit) {
                    var isHolding = false
                    detectTapGestures(
                        onPress = {
                            tryAwaitRelease()
                            if (isHolding) {
                                isHolding = false
                                current.onHold(false)
                            }
                        },
                        onLongPress = {
                            isHolding = true
                            current.onHold(true)
                        },
                        onTap = { if (it.x < size.width / 3) current.onPrevious() else current.onNext() },
                    )
                },
        )

        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
            StoryTimeBar(storyKey = state.startCount, isRunning = state.isRunning, onFinished = { current.onTimeUp() })
            Row(Modifier.fillMaxWidth().padding(top = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(name = story.user.displayName, imageUrl = story.user.avatarUrl, size = 36.dp)
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (state.isMine) stringResource(R.string.story_yours) else story.user.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).padding(start = Spacing.sm),
                    )
                    Text(
                        ago(story.pickedAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = Spacing.sm),
                    )
                }
                CircleIconButton(
                    icon = AppIcons.Plus,
                    contentDescription = stringResource(R.string.story_close),
                    onClick = actions.onClose,
                    tint = Color.White,
                    // A plus turned by 45 degrees is a cross.
                    modifier = Modifier.rotate(45f),
                )
            }

            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.weight(1f, fill = false).widthIn(max = 320.dp).fillMaxWidth(0.82f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                    Artwork(
                        imageUrl = song.artworkUrl,
                        contentDescription = null,
                        shape = AppShapes.Card,
                        tint = ArtworkTint.forKey(song.id),
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (state.isBuffering) LoadingIndicator()
                }
                Text(
                    song.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = Spacing.xl),
                )
                Text(
                    song.artistNames,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = Spacing.xs),
                )
                // Apple's terms: the credit and a link to the song next to every preview.
                Text(
                    previewString(R.string.story_preview_credit, R.string.home_apple_credit),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = Spacing.sm),
                )
                song.appleMusicUrl?.let { url ->
                    TextButton(onClick = { actions.onOpenUrl(url) }, modifier = Modifier.padding(top = Spacing.sm)) {
                        Text(stringResource(R.string.story_apple_music), color = Color.White)
                    }
                }
            }

            if (!state.isMine) {
                // The space is always taken, so the cover does not move when the hint appears.
                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                    if (state.isFinished) {
                        Text(
                            stringResource(if (state.index < state.stories.lastIndex) R.string.story_tap_next else R.string.story_tap_close),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.75f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            if (state.isMine) {
                val count = state.viewers?.size ?: story.viewCount
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = actions.onOpenViewers) {
                        Icon(painterResource(AppIcons.Profile), contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(
                            if (count == 0) stringResource(R.string.story_no_views) else pluralStringResource(R.plurals.story_views, count, count),
                            color = Color.White,
                            modifier = Modifier.padding(start = Spacing.sm),
                        )
                    }
                }
            }
        }

        if (state.isViewerListOpen) ViewerList(state, actions)
    }
}

/** Fills up over [STORY_MS]; stands still while the story is held or its preview is loading. */
@Composable
private fun StoryTimeBar(storyKey: Int, isRunning: Boolean, onFinished: () -> Unit) {
    val progress = remember(storyKey) { Animatable(0f) }
    val finished by rememberUpdatedState(onFinished)
    LaunchedEffect(storyKey, isRunning) {
        if (!isRunning) return@LaunchedEffect
        progress.animateTo(1f, tween(durationMillis = ((1f - progress.value) * STORY_MS).toInt(), easing = LinearEasing))
        finished()
    }
    Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.value).background(Color.White))
    }
}

/** Who watched your story, from the bottom of the screen. Tapping outside goes back to the story. */
@Composable
private fun ViewerList(state: StoryPlayerState, actions: StoryActions) {
    val viewers = state.viewers
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable(onClickLabel = stringResource(R.string.story_close_viewers), onClick = actions.onCloseViewers),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.6f)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(ButterTheme.colors.card)
                // Taps inside the sheet must not reach the area behind it.
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = Spacing.screenHorizontal, end = Spacing.sm, top = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.story_seen_by),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = actions.onRemove, enabled = !state.isRemoving) {
                    Text(stringResource(R.string.story_remove), color = MaterialTheme.colorScheme.error)
                }
            }
            state.error?.let { error ->
                Text(
                    stringResource(error.toErrorCopy().message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.sm),
                )
            }
            when {
                viewers == null -> if (state.error == null) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 160.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                }
                viewers.isEmpty() -> Text(
                    stringResource(R.string.story_no_views_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ButterTheme.colors.textSecondary,
                    modifier = Modifier.padding(Spacing.screenHorizontal),
                )
                else -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = Spacing.sm)) {
                    items(viewers, key = { it.user.id }) { viewer ->
                        PersonRow(name = viewer.user.displayName, subtitle = "@${viewer.user.username}", avatarUrl = viewer.user.avatarUrl) {
                            Text(ago(viewer.viewedAt), style = MaterialTheme.typography.bodySmall, color = ButterTheme.colors.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

/** "now", "12m" or "3h". Stories live for a day, so nothing longer is needed. */
@Composable
private fun ago(time: Instant): String {
    val minutes = Duration.between(time, Instant.now()).toMinutes()
    return when {
        minutes < 1 -> stringResource(R.string.story_now)
        minutes < 60 -> stringResource(R.string.story_minutes, minutes.toInt())
        else -> stringResource(R.string.story_hours, (minutes / 60).toInt())
    }
}

/** Half of a 30-second preview, and as long as people know from other apps. */
private const val STORY_MS = 15_000

private fun previewStory(id: String, name: String, seen: Boolean = false) =
    DailySong(UserSummary(id, id, name, null), Song("itunes:1$id", "Straight Up", emptyList(), null, null, 0, null, null, null), Instant.now(), seen, 3)

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0F)
@Composable
private fun StoriesRowPreview() {
    ButterTheme {
        StoriesRow(
            StoriesUiState(me = UserSummary("1", "me", "Me", null), friends = listOf(previewStory("2", "Riya"), previewStory("3", "Arjun", seen = true))),
            StoryActions(),
        )
    }
}

@Preview(heightDp = 760, widthDp = 380)
@Composable
private fun StoryPlayerPreview() {
    ButterTheme { StoryPlayer(StoryPlayerState(listOf(previewStory("1", "Me")), 0, isMine = true), StoryActions()) }
}
