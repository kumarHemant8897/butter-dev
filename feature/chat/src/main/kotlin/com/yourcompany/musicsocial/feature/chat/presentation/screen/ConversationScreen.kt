package com.yourcompany.musicsocial.feature.chat.presentation.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.layout.height
import com.yourcompany.musicsocial.core.ui.preview.previewString
import com.yourcompany.musicsocial.core.ui.preview.LocalPreviewsEnabled
import com.yourcompany.musicsocial.core.designsystem.component.Artwork
import com.yourcompany.musicsocial.core.designsystem.component.ArtworkTint
import com.yourcompany.musicsocial.core.designsystem.component.CircleIconButton
import com.yourcompany.musicsocial.core.designsystem.component.LoadingIndicator
import com.yourcompany.musicsocial.core.designsystem.component.UserAvatar
import com.yourcompany.musicsocial.core.designsystem.icon.AppIcons
import com.yourcompany.musicsocial.core.designsystem.theme.ButterTheme
import com.yourcompany.musicsocial.core.designsystem.theme.Spacing
import com.yourcompany.musicsocial.core.domain.link.appleMusicUrl
import com.yourcompany.musicsocial.core.domain.model.DeliveryStatus
import com.yourcompany.musicsocial.core.domain.model.MessageContent
import com.yourcompany.musicsocial.core.domain.model.MessageReaction
import com.yourcompany.musicsocial.core.domain.result.AppError
import com.yourcompany.musicsocial.core.ui.error.AppErrorView
import com.yourcompany.musicsocial.core.ui.error.toErrorCopy
import com.yourcompany.musicsocial.feature.chat.R
import com.yourcompany.musicsocial.feature.chat.presentation.components.clockTime
import com.yourcompany.musicsocial.feature.chat.presentation.viewmodel.ConversationUiState
import com.yourcompany.musicsocial.feature.chat.presentation.viewmodel.ConversationViewModel
import com.yourcompany.musicsocial.feature.chat.presentation.viewmodel.ThreadMessage
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun ConversationRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onAddMembers: () -> Unit,
    viewModel: ConversationViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activeSong by viewModel.activeSong.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    LaunchedEffect(state.hasLeft) { if (state.hasLeft) onBack() }
    if (state.isMembersOpen) {
        MembersSheet(
            state = state,
            onOpenProfile = { id -> viewModel.onHideMembers(); onOpenProfile(id) },
            onAddMembers = { viewModel.onHideMembers(); onAddMembers() },
            onRename = viewModel::onRequestRename,
            onLeave = viewModel::onRequestLeave,
            onDismiss = viewModel::onHideMembers,
        )
    }
    state.renameDraft?.let { draft ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = viewModel::onDismissRename,
            title = { Text(stringResource(R.string.group_rename)) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = draft,
                    onValueChange = viewModel::onRenameChange,
                    singleLine = true,
                    label = { Text(stringResource(R.string.group_name_hint)) },
                    isError = state.isNameTooLong,
                    supportingText = if (state.isNameTooLong) ({ Text(stringResource(R.string.group_name_too_long)) }) else null,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = viewModel::onConfirmRename, enabled = state.canSaveName) {
                    Text(stringResource(R.string.group_save))
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = viewModel::onDismissRename) { Text(stringResource(R.string.group_cancel)) } },
        )
    }
    if (state.isConfirmingLeave) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = viewModel::onDismissLeave,
            title = { Text(stringResource(R.string.group_leave_title, state.title)) },
            text = { Text(stringResource(R.string.group_leave_message)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = viewModel::onConfirmLeave) {
                    Text(stringResource(R.string.group_leave), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = viewModel::onDismissLeave) { Text(stringResource(R.string.group_cancel)) } },
        )
    }
    // Only while the chat is really on screen: messages must not turn "Seen" with the phone locked.
    // The repeated refresh is a safety net under Realtime, whose socket can drop on Wi-Fi.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.onVisible()
            try {
                while (true) {
                    delay(REFRESH_EVERY_MS)
                    viewModel.refresh()
                }
            } finally {
                viewModel.onHidden()
            }
        }
    }
    ConversationScreen(
        state = state,
        contentPadding = contentPadding,
        actions = ConversationActions(
            onBack = onBack,
            // Direct chat: the other person's profile. Group: the member list.
            onOpenProfile = { if (state.isGroup) viewModel.onShowMembers() else state.otherUserId?.let(onOpenProfile) },
            onDraftChange = viewModel::onDraftChange,
            onSend = viewModel::onSend,
            onRetrySend = viewModel::onRetrySend,
            onDiscard = viewModel::onDiscard,
            onRetryLoad = viewModel::onRetryLoad,
            onPlaySong = viewModel::onPlaySong,
            onOpenUrl = uriHandler::openUri,
            onLoadOlder = viewModel::onLoadOlder,
            onReact = viewModel::onReact,
        ),
        activeSongId = activeSong.first,
        isActiveSongPlaying = activeSong.second,
    )
}

private const val REFRESH_EVERY_MS = 5_000L

internal data class ConversationActions(
    val onBack: () -> Unit = {},
    val onOpenProfile: () -> Unit = {},
    val onDraftChange: (String) -> Unit = {},
    val onSend: () -> Unit = {},
    val onRetrySend: (String) -> Unit = {},
    val onDiscard: (String) -> Unit = {},
    val onRetryLoad: () -> Unit = {},
    val onPlaySong: (String) -> Unit = {},
    val onOpenUrl: (String) -> Unit = {},
    val onLoadOlder: () -> Unit = {},
    val onReact: (messageId: String, emoji: String) -> Unit = { _, _ -> },
)

@Composable
internal fun ConversationScreen(
    state: ConversationUiState,
    contentPadding: PaddingValues,
    actions: ConversationActions,
    modifier: Modifier = Modifier,
    activeSongId: String? = null,
    isActiveSongPlaying: Boolean = false,
) {
    // consumeWindowInsets: the navigation bar inset is already in contentPadding, so the keyboard
    // padding adds only what the keyboard covers beyond it.
    Column(modifier.fillMaxSize().padding(contentPadding).consumeWindowInsets(contentPadding).imePadding()) {
        Header(state, actions)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.isLoading && state.messages.isEmpty() -> LoadingIndicator(Modifier.align(Alignment.Center))
                state.loadError != null -> AppErrorView(error = state.loadError, onRetry = actions.onRetryLoad)
                state.messages.isEmpty() -> Text(
                    stringResource(if (state.isGroup) R.string.chat_empty_group else R.string.chat_empty_thread, state.title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ButterTheme.colors.textSecondary,
                    modifier = Modifier.align(Alignment.Center).padding(Spacing.xl),
                )
                // Newest at the bottom, and the list opens there.
                else -> Thread(state, actions, activeSongId, isActiveSongPlaying)
            }
        }
        state.sendError?.let { error ->
            Text(
                if (error is AppError.Validation) stringResource(R.string.chat_too_long) else stringResource(error.toErrorCopy().message),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = Spacing.screenHorizontal),
            )
        }
        Composer(state.draft, actions.onDraftChange, actions.onSend)
    }
}

@Composable
private fun Thread(state: ConversationUiState, actions: ConversationActions, activeSongId: String?, isActiveSongPlaying: Boolean) {
    val listState = rememberLazyListState()
    // The list keeps its place when a message is added below, which would hide the new message. Follow
    // it when it is mine or the user is already at the bottom; leave someone reading history alone.
    val newest = state.messages.firstOrNull()
    var lastNewestId by remember { mutableStateOf(newest?.id) }
    LaunchedEffect(newest?.id) {
        // Several can arrive at once: at the bottom means the previous newest is still the first one visible.
        val added = state.messages.indexOfFirst { it.id == lastNewestId }.coerceAtLeast(0)
        if (newest?.isMine == true || listState.firstVisibleItemIndex <= added) listState.scrollToItem(0)
        lastNewestId = newest?.id
    }
    // The message whose reaction picker is open.
    var reactingTo by remember { mutableStateOf<String?>(null) }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        reverseLayout = true,
        contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        val newestMineReadId = state.messages.firstOrNull { it.isMine && it.status == DeliveryStatus.READ }?.id
        itemsIndexed(state.messages, key = { _, message -> message.id }) { index, message ->
            // One Column per item: with reverseLayout, separate children would put the name under the bubble.
            Column(Modifier.fillMaxWidth()) {
                val older = state.messages.getOrNull(index + 1)
                if (older == null || localDate(older.sentAt) != localDate(message.sentAt)) DayLabel(localDate(message.sentAt))
                // In a group, name the sender above other people's messages.
                if (state.isGroup && !message.isMine) {
                    state.senderName(message.senderId)?.let { name ->
                        Text(
                            name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = Spacing.sm, top = Spacing.xs),
                        )
                    }
                }
                val openPicker: (() -> Unit)? = if (message.canReact) ({ reactingTo = message.id }) else null
                Box(Modifier.align(if (message.isMine) Alignment.End else Alignment.Start)) {
                    val shared = message.content as? MessageContent.SharedSong
                    if (shared != null) {
                        SongBubble(
                            message = message,
                            shared = shared,
                            isPlaying = shared.song.id == activeSongId && isActiveSongPlaying,
                            showSeen = message.id == newestMineReadId,
                            onPlay = { actions.onPlaySong(shared.song.id) },
                            onOpenUrl = actions.onOpenUrl,
                            onLongPress = openPicker,
                        )
                    } else {
                        Bubble(
                            message = message,
                            showSeen = message.id == newestMineReadId,
                            onRetry = { actions.onRetrySend(message.id) },
                            onDiscard = { actions.onDiscard(message.id) },
                            onLongPress = openPicker,
                        )
                    }
                    ReactionPicker(
                        expanded = reactingTo == message.id,
                        mine = message.reactions.firstOrNull { it.userId == state.myId }?.emoji,
                        onPick = { emoji ->
                            reactingTo = null
                            actions.onReact(message.id, emoji)
                        },
                        onDismiss = { reactingTo = null },
                    )
                }
                if (message.reactions.isNotEmpty()) {
                    ReactionChips(
                        message = message,
                        myId = state.myId,
                        onClick = { emoji -> actions.onReact(message.id, emoji) },
                        modifier = Modifier.align(if (message.isMine) Alignment.End else Alignment.Start),
                    )
                }
            }
        }
        if (state.hasOlder) {
            item(key = "older") {
                // Runs again for each page, because every page changes the number of messages.
                LaunchedEffect(state.messages.size) { actions.onLoadOlder() }
                Box(Modifier.fillMaxWidth().padding(Spacing.md), contentAlignment = Alignment.Center) { LoadingIndicator() }
            }
        }
    }
}

/** "Today", "Yesterday" or a date, above the first message of each day. */
@Composable
private fun DayLabel(date: LocalDate) {
    val today = LocalDate.now()
    val label = when (date) {
        today -> stringResource(R.string.chat_today)
        today.minusDays(1) -> stringResource(R.string.chat_yesterday)
        else -> date.format(if (date.year == today.year) DAY else DAY_WITH_YEAR)
    }
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = ButterTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md),
    )
}

/** The six emojis in a row, next to the message that was pressed. */
@Composable
private fun ReactionPicker(expanded: Boolean, mine: String?, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, containerColor = ButterTheme.colors.surfaceSecondary, shape = CircleShape) {
        Row(Modifier.padding(horizontal = Spacing.sm)) {
            MessageReaction.CHOICES.forEach { emoji ->
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (emoji == mine) ButterTheme.colors.accentSoft else Color.Transparent)
                        .clickable(role = Role.Button) { onPick(emoji) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(emoji, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

/** One chip per emoji with its count. Tapping one adds or removes my own. */
@Composable
private fun ReactionChips(message: ThreadMessage, myId: String?, onClick: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(bottom = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        message.reactions.groupBy { it.emoji }.forEach { (emoji, reactions) ->
            val isMine = reactions.any { it.userId == myId }
            val description = pluralStringResource(R.plurals.chat_reaction_count, reactions.size, emoji, reactions.size)
            Text(
                if (reactions.size > 1) "$emoji ${reactions.size}" else emoji,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isMine) ButterTheme.colors.accentSoft else ButterTheme.colors.card)
                    .border(1.dp, if (isMine) MaterialTheme.colorScheme.primary else ButterTheme.colors.divider, CircleShape)
                    .clickable(role = Role.Button) { onClick(emoji) }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .semantics { contentDescription = description },
            )
        }
    }
}

@Composable
private fun Header(state: ConversationUiState, actions: ConversationActions) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(icon = AppIcons.Back, contentDescription = stringResource(R.string.chat_back), onClick = actions.onBack)
        Spacer(Modifier.width(Spacing.sm))
        val profileLabel = stringResource(if (state.isGroup) R.string.group_show_members else R.string.chat_open_profile, state.title)
        val clickable = state.isGroup || state.otherUserId != null
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .then(if (clickable) Modifier.clickable(role = Role.Button, onClickLabel = profileLabel, onClick = actions.onOpenProfile) else Modifier)
                .padding(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val other = state.members.firstOrNull { it.id == state.otherUserId }
            UserAvatar(
                name = state.title,
                imageUrl = other?.avatarUrl,
                size = 36.dp,
                shape = if (state.isGroup) com.yourcompany.musicsocial.core.designsystem.theme.AppShapes.GroupAvatar else CircleShape,
            )
            Spacer(Modifier.width(Spacing.sm))
            Column {
                Text(state.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (state.isGroup && state.members.isNotEmpty()) {
                    Text(
                        pluralStringResource(R.plurals.group_members, state.members.size, state.members.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = ButterTheme.colors.textSecondary,
                    )
                }
            }
        }
    }
    Box(Modifier.fillMaxWidth().padding(top = 1.dp).background(ButterTheme.colors.divider).heightIn(min = 1.dp, max = 1.dp))
}

@Composable
private fun Bubble(message: ThreadMessage, showSeen: Boolean, onRetry: () -> Unit, onDiscard: () -> Unit, onLongPress: (() -> Unit)?) {
    val mine = message.isMine
    val failed = message.status == DeliveryStatus.FAILED
    val unsent = failed || message.status == DeliveryStatus.QUEUED
    val shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (mine) 18.dp else 4.dp,
        bottomEnd = if (mine) 4.dp else 18.dp,
    )
    val text = when (val content = message.content) {
        is MessageContent.Text -> content.body
        is MessageContent.SharedSong -> stringResource(R.string.chat_shared_song)
        is MessageContent.SharedPlaylist -> stringResource(R.string.chat_shared_playlist)
        MessageContent.Deleted -> stringResource(R.string.chat_deleted)
    }
    val reactLabel = stringResource(R.string.chat_react)
    val retryLabel = stringResource(R.string.chat_retry)
    val discardLabel = stringResource(R.string.chat_discard)
    Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
        Box(
            Modifier
                .widthIn(max = 290.dp)
                .clip(shape)
                .background(if (mine) MaterialTheme.colorScheme.primary else ButterTheme.colors.card)
                .then(if (onLongPress != null) Modifier.combinedClickable(onLongClickLabel = reactLabel, onLongClick = onLongPress, onClick = {}) else Modifier)
                .then(if (failed) Modifier.border(1.dp, MaterialTheme.colorScheme.error, shape) else Modifier)
                .then(
                    if (unsent) {
                        Modifier.combinedClickable(
                            role = Role.Button,
                            onClickLabel = retryLabel,
                            onLongClickLabel = discardLabel,
                            onLongClick = onDiscard,
                            onClick = onRetry,
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 14.dp, vertical = 9.dp),
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            )
        }
        val meta = when (message.status) {
            DeliveryStatus.SENDING -> stringResource(R.string.chat_sending)
            DeliveryStatus.QUEUED -> stringResource(R.string.chat_queued)
            DeliveryStatus.FAILED -> stringResource(R.string.chat_failed)
            else -> clockTime(message.sentAt) + if (showSeen) " · " + stringResource(R.string.chat_seen) else ""
        }
        Text(
            meta,
            style = MaterialTheme.typography.labelSmall,
            color = if (failed) MaterialTheme.colorScheme.error else ButterTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = Spacing.xs, vertical = 2.dp),
        )
    }
}

/** Group members (tap someone to open their profile), Add people, Rename (owner) and Leave group. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MembersSheet(
    state: ConversationUiState,
    onOpenProfile: (String) -> Unit,
    onAddMembers: () -> Unit,
    onRename: () -> Unit,
    onLeave: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ButterTheme.colors.surfaceSecondary) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = Spacing.lg)) {
            Text(
                stringResource(R.string.group_members_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.sm),
            )
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(state.members, key = { it.id }) { member ->
                    val isMe = member.id == state.myId
                    com.yourcompany.musicsocial.core.designsystem.component.PersonRow(
                        name = if (isMe) stringResource(R.string.group_you, member.displayName) else member.displayName,
                        subtitle = "@${member.username}",
                        avatarUrl = member.avatarUrl,
                        onClick = if (isMe) null else ({ onOpenProfile(member.id) }),
                    )
                }
            }
            androidx.compose.material3.TextButton(onClick = onAddMembers, modifier = Modifier.padding(horizontal = Spacing.md)) {
                Text(stringResource(R.string.group_add_people))
            }
            if (state.canRename) {
                androidx.compose.material3.TextButton(onClick = onRename, modifier = Modifier.padding(horizontal = Spacing.md)) {
                    Text(stringResource(R.string.group_rename))
                }
            }
            androidx.compose.material3.TextButton(onClick = onLeave, modifier = Modifier.padding(horizontal = Spacing.md)) {
                Text(stringResource(R.string.group_leave), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** A shared song: artwork, title and artist, a play button, and the optional comment under it. */
@Composable
private fun SongBubble(
    message: ThreadMessage,
    shared: MessageContent.SharedSong,
    isPlaying: Boolean,
    showSeen: Boolean,
    onPlay: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onLongPress: (() -> Unit)?,
) {
    val mine = message.isMine
    val song = shared.song
    val previews = LocalPreviewsEnabled.current
    val playLabel = if (previews) {
        stringResource(if (isPlaying) R.string.chat_pause_song else R.string.chat_play_song, song.title)
    } else {
        stringResource(R.string.chat_open_apple_music)
    }
    Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
        Column(
            Modifier
                .widthIn(max = 290.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(ButterTheme.colors.card)
                .border(1.dp, if (mine) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else ButterTheme.colors.divider, RoundedCornerShape(18.dp))
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = playLabel,
                    onLongClickLabel = stringResource(R.string.chat_react),
                    onLongClick = onLongPress,
                    onClick = {
                        // Also selects the song, so it can be liked or saved on the song page.
                        onPlay()
                        if (!previews) song.appleMusicUrl?.let(onOpenUrl)
                    },
                )
                .padding(Spacing.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(song.artworkUrl, null, RoundedCornerShape(10.dp), ArtworkTint.forKey(song.id), Modifier.size(56.dp))
                Spacer(Modifier.width(Spacing.sm))
                Column(Modifier.weight(1f, fill = false).widthIn(max = 160.dp)) {
                    Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        song.artistNames,
                        style = MaterialTheme.typography.labelMedium,
                        color = ButterTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (previews) {
                    Spacer(Modifier.width(Spacing.sm))
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(if (isPlaying) AppIcons.Pause else AppIcons.Play),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            shared.comment?.let {
                Spacer(Modifier.height(Spacing.xs))
                Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = Spacing.xs))
            }
            // Apple's terms: the credit and a link to the song in Apple Music next to every preview.
            Spacer(Modifier.height(Spacing.xs))
            Text(
                previewString(R.string.chat_preview_credit, R.string.chat_apple_credit),
                style = MaterialTheme.typography.labelSmall,
                color = ButterTheme.colors.textSecondary,
                modifier = Modifier.padding(horizontal = Spacing.xs),
            )
            song.appleMusicUrl?.let { url ->
                androidx.compose.material3.TextButton(onClick = { onOpenUrl(url) }) {
                    Text(stringResource(R.string.chat_open_apple_music))
                }
            }
        }
        Text(
            when (message.status) {
                DeliveryStatus.SENDING -> stringResource(R.string.chat_sending)
                else -> clockTime(message.sentAt) + if (showSeen) " · " + stringResource(R.string.chat_seen) else ""
            },
            style = MaterialTheme.typography.labelSmall,
            color = ButterTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = Spacing.xs, vertical = 2.dp),
        )
    }
}

@Composable
private fun Composer(draft: String, onDraftChange: (String) -> Unit, onSend: () -> Unit) {
    val canSend = draft.isNotBlank()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(ButterTheme.colors.card)
                .border(1.dp, ButterTheme.colors.divider, RoundedCornerShape(22.dp))
                .padding(horizontal = Spacing.lg, vertical = 11.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (draft.isEmpty()) {
                Text(stringResource(R.string.chat_message_hint), style = MaterialTheme.typography.bodyMedium, color = ButterTheme.colors.textSecondary)
            }
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.width(Spacing.sm))
        val sendLabel = stringResource(R.string.chat_send)
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (canSend) MaterialTheme.colorScheme.primary else ButterTheme.colors.card)
                .clickable(enabled = canSend, role = Role.Button, onClick = onSend)
                .semantics { contentDescription = sendLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(AppIcons.Send),
                contentDescription = null,
                tint = if (canSend) MaterialTheme.colorScheme.onPrimary else ButterTheme.colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
private val DAY_WITH_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

private fun localDate(instant: Instant): LocalDate = instant.atZone(ZoneId.systemDefault()).toLocalDate()

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0F, heightDp = 700)
@Composable
private fun ConversationScreenPreview() {
    val now = Instant.parse("2026-11-11T10:00:00Z")
    ButterTheme {
        ConversationScreen(
            state = ConversationUiState(
                title = "Luna Waves",
                otherUserId = "u2",
                isLoading = false,
                messages = listOf(
                    ThreadMessage("3", null, true, MessageContent.Text("on my way"), now.plusSeconds(60), DeliveryStatus.READ),
                    ThreadMessage(
                        "2", null, false, MessageContent.Text("this song is a vibe"), now.plusSeconds(30), DeliveryStatus.SENT,
                        reactions = listOf(MessageReaction("me", "🔥")),
                    ),
                    ThreadMessage("1", null, true, MessageContent.Text("hey!"), now, DeliveryStatus.READ),
                ),
            ),
            contentPadding = PaddingValues(),
            actions = ConversationActions(),
        )
    }
}
