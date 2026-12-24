package com.ghostping.chat.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostping.chat.model.ChatMessage
import com.ghostping.chat.model.MessageStatus
import com.ghostping.chat.model.PeerSession
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QUICK_REACTIONS = listOf("❤️", "😂", "😮", "😢", "🙏", "👍")

private val EMOJI_CATEGORIES = listOf(
    "😊" to listOf(
        "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣",
        "😊", "😇", "🙂", "😉", "😌", "😍", "🥰", "😘",
        "😋", "😜", "🤪", "😎", "🤩", "🥳", "😏", "😒",
        "😔", "😢", "😭", "😤", "😠", "🤯", "😳", "🥺",
        "🤔", "🤫", "🤭", "😴", "🤒", "🤗", "🫡", "🥹"
    ),
    "❤️" to listOf(
        "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍",
        "💖", "💘", "💝", "💔", "❤️‍🔥", "💕", "💞", "💓",
        "👍", "👎", "👌", "✌️", "🤞", "🤟", "🤙", "👏",
        "🙌", "🤝", "🙏", "💪", "🫶", "👋", "🫡", "👊"
    ),
    "🎉" to listOf(
        "🔥", "✨", "⭐", "🌟", "💯", "🎉", "🎊", "🎈",
        "🎁", "🏆", "🥇", "🎯", "🚀", "⚡", "💥", "🌈",
        "☀️", "🌙", "🌹", "🌺", "💐", "☕", "🍕", "🍔",
        "🎂", "🍰", "🍫", "🎵", "🎶", "📸", "💻", "📱"
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    session: PeerSession,
    onBack: () -> Unit,
    onSendMessage: (text: String, replyTo: ChatMessage?) -> Unit,
    onTyping: () -> Unit,
    onReactMessage: (msgId: String, emoji: String) -> Unit,
    onDeleteForEveryone: (String) -> Unit,
    onDeleteForMe: (String) -> Unit,
    onSetTimer: (Int) -> Unit,
    onClearChatBoth: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var emojiTabIndex by remember { mutableStateOf(0) }
    var showMenu by remember { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var showPeerDpPreview by remember { mutableStateOf(false) }

    LaunchedEffect(session.messages.size, session.isTyping) {
        if (session.messages.isNotEmpty()) {
            listState.animateScrollToItem(session.messages.size - 1)
        }
    }

    Scaffold(
        containerColor = GhostColors.Background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = GhostColors.Surface,
                    titleContentColor = GhostColors.TextPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = GhostColors.TextPrimary
                        )
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(
                            displayName = session.displayName,
                            avatarBase64 = session.avatarBase64,
                            size = 38.dp,
                            showOnlineDot = true,
                            isOnline = session.isOnline,
                            dotBorderColor = GhostColors.Surface,
                            onClick = { showPeerDpPreview = true }
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Column {
                            Text(
                                text = session.displayName,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = when {
                                session.isTyping -> "typing..."
                                session.isOnline -> "Online • E2EE"
                                session.isEncryptedReady -> "Offline (Online aate hi baat hogi)"
                                else -> "Connecting..."
                            }
                            Text(
                                text = subtitle,
                                fontSize = 12.sp,
                                color = if (session.isTyping || session.isOnline) GhostColors.OnlineGreen else GhostColors.TextSecondary,
                                fontWeight = if (session.isTyping) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showTimerDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = "Auto-Delete Timer",
                            tint = if (session.autoDeleteSeconds > 0) GhostColors.OnlineGreen else GhostColors.TextSecondary
                        )
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Menu",
                                tint = GhostColors.TextPrimary
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            containerColor = GhostColors.SurfaceElevated
                        ) {
                            DropdownMenuItem(
                                text = { Text("Copy Dost ki ID", color = GhostColors.TextPrimary) },
                                onClick = {
                                    clipboard.setText(AnnotatedString(session.peerId))
                                    showMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Auto-Delete Timer", color = GhostColors.TextPrimary) },
                                onClick = {
                                    showMenu = false
                                    showTimerDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Dono Side se Chat Saaf Karein", color = GhostColors.Danger) },
                                onClick = {
                                    showMenu = false
                                    onClearChatBoth()
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding()
        ) {
            // Security Badge
            Surface(
                color = Color(0xFF182229),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .align(Alignment.CenterHorizontally)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = Color(0xFFFFD279),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    val timerText = if (session.autoDeleteSeconds > 0) " • Timer: ${session.autoDeleteSeconds}s" else ""
                    Text(
                        text = "AES-256 E2EE • Zero Server Storage$timerText",
                        fontSize = 11.sp,
                        color = Color(0xFFFFD279)
                    )
                }
            }

            // Messages Stream
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(session.messages, key = { it.id }) { msg ->
                    MessageBubble(
                        message = msg,
                        onLongPress = { selectedMessage = msg }
                    )
                }

                if (session.isTyping) {
                    item(key = "typing_bubble") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Surface(
                                color = GhostColors.IncomingBubble,
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(
                                    text = "${session.displayName} typing...",
                                    color = GhostColors.OnlineGreen,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Reply Quote Preview Bar
            val activeReply = replyingTo
            if (activeReply != null) {
                Surface(
                    color = GhostColors.Surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(GhostColors.Accent)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeReply.isFromMe) "Replying to Yourself" else "Replying to ${session.displayName}",
                                color = GhostColors.Accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = activeReply.text,
                                color = GhostColors.TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { replyingTo = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel reply", tint = GhostColors.TextSecondary)
                        }
                    }
                }
            }

            // WhatsApp-style Message Input Bar with Emoji Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GhostColors.Background)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Surface(
                    color = GhostColors.Surface,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        IconButton(
                            onClick = {
                                showEmojiPicker = !showEmojiPicker
                                if (showEmojiPicker) keyboardController?.hide()
                            }
                        ) {
                            Icon(
                                imageVector = if (showEmojiPicker) Icons.Default.Keyboard else Icons.Default.EmojiEmotions,
                                contentDescription = "Emoji Picker",
                                tint = if (showEmojiPicker) GhostColors.Accent else GhostColors.TextSecondary
                            )
                        }

                        TextField(
                            value = inputText,
                            onValueChange = { newText ->
                                inputText = newText
                                if (newText.isNotBlank()) onTyping()
                            },
                            placeholder = {
                                Text("Message...", color = GhostColors.TextSecondary, fontSize = 15.sp)
                            },
                            maxLines = 4,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                focusedTextColor = GhostColors.TextPrimary,
                                unfocusedTextColor = GhostColors.TextPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onSendMessage(inputText, replyingTo)
                            inputText = ""
                            replyingTo = null
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(GhostColors.Accent)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = Color.Black,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Built-in WhatsApp-style Emoji Picker Drawer
            if (showEmojiPicker) {
                Surface(
                    color = GhostColors.Surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(GhostColors.SurfaceElevated)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            EMOJI_CATEGORIES.forEachIndexed { idx, (icon, _) ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (emojiTabIndex == idx) GhostColors.InputBg else Color.Transparent)
                                        .clickable { emojiTabIndex = idx }
                                        .padding(horizontal = 20.dp, vertical = 6.dp)
                                ) {
                                    Text(text = icon, fontSize = 20.sp)
                                }
                            }
                        }

                        LazyVerticalGrid(
                            columns = GridCells.Fixed(8),
                            contentPadding = PaddingValues(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(EMOJI_CATEGORIES[emojiTabIndex].second) { emoji ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            inputText += emoji
                                            onTyping()
                                        }
                                        .padding(6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = emoji, fontSize = 24.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Long-press Message Dialog: Quick Emoji Reactions + Reply + Copy + Instant Delete for Everyone
    val msgToAct = selectedMessage
    if (msgToAct != null) {
        AlertDialog(
            onDismissRequest = { selectedMessage = null },
            containerColor = GhostColors.Surface,
            title = {
                // Quick Emoji Reaction Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QUICK_REACTIONS.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (msgToAct.myReaction == emoji) GhostColors.InputBg else Color.Transparent
                                )
                                .clickable {
                                    onReactMessage(msgToAct.id, emoji)
                                    selectedMessage = null
                                }
                                .padding(6.dp)
                        ) {
                            Text(text = emoji, fontSize = 22.sp)
                        }
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = msgToAct.text.take(100),
                        color = GhostColors.TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            replyingTo = msgToAct
                            selectedMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null, tint = GhostColors.Accent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reply Karein", color = GhostColors.TextPrimary)
                    }
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(msgToAct.text))
                            selectedMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Copy Text", color = GhostColors.TextPrimary)
                    }
                    TextButton(
                        onClick = {
                            onDeleteForMe(msgToAct.id)
                            selectedMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Sirf Mere Phone se Delete Karein", color = GhostColors.TextPrimary)
                    }
                    TextButton(
                        onClick = {
                            onDeleteForEveryone(msgToAct.id)
                            selectedMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = GhostColors.Danger, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Dono Side se Turant Delete Karein",
                            color = GhostColors.Danger,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMessage = null }) {
                    Text("Close", color = GhostColors.TextSecondary)
                }
            }
        )
    }

    // Peer DP Preview Dialog
    if (showPeerDpPreview) {
        AlertDialog(
            onDismissRequest = { showPeerDpPreview = false },
            containerColor = GhostColors.Surface,
            title = { Text(session.displayName, color = GhostColors.TextPrimary) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    UserAvatar(
                        displayName = session.displayName,
                        avatarBase64 = session.avatarBase64,
                        size = 180.dp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = session.peerId,
                        color = GhostColors.Accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPeerDpPreview = false }) {
                    Text("Close", color = GhostColors.TextSecondary)
                }
            }
        )
    }

    // Disappearing Messages Timer Dialog
    if (showTimerDialog) {
        val options = listOf(
            0 to "Off (App band hone par delete)",
            30 to "30 Seconds",
            60 to "1 Minute",
            300 to "5 Minutes"
        )
        AlertDialog(
            onDismissRequest = { showTimerDialog = false },
            containerColor = GhostColors.Surface,
            title = { Text("Auto-Delete Timer", color = GhostColors.TextPrimary) },
            text = {
                Column {
                    options.forEach { (sec, label) ->
                        val isSelected = (session.autoDeleteSeconds == sec)
                        TextButton(
                            onClick = {
                                onSetTimer(sec)
                                showTimerDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = (if (isSelected) "●  " else "○  ") + label,
                                color = if (isSelected) GhostColors.OnlineGreen else GhostColors.TextPrimary,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTimerDialog = false }) {
                    Text("Close", color = GhostColors.TextSecondary)
                }
            }
        )
    }
}

private fun isEmojiOnlyShort(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed.length > 10) return false
    return trimmed.none { it.isLetterOrDigit() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: ChatMessage,
    onLongPress: () -> Unit
) {
    val timeStr = remember(message.timestampMs) {
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(message.timestampMs))
    }

    val bubbleShape = if (message.isFromMe) {
        RoundedCornerShape(topStart = 14.dp, topEnd = 4.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
    }

    val bigEmoji = isEmojiOnlyShort(message.text)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.isFromMe) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = if (message.isFromMe) GhostColors.OutgoingBubble else GhostColors.IncomingBubble,
            shape = bubbleShape,
            modifier = Modifier
                .widthIn(min = 86.dp, max = 305.dp)
                .clip(bubbleShape)
                .combinedClickable(onClick = {}, onLongClick = onLongPress)
        ) {
            Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)) {
                // Quote Reply Header inside Bubble
                if (!message.replyToText.isNullOrBlank()) {
                    Surface(
                        color = GhostColors.ReplyBg,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 5.dp)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(28.dp)
                                    .background(GhostColors.Accent)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                if (!message.replyToSender.isNullOrBlank()) {
                                    Text(
                                        text = message.replyToSender,
                                        color = GhostColors.Accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = message.replyToText,
                                    color = GhostColors.TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Text(
                    text = message.text,
                    color = GhostColors.TextPrimary,
                    fontSize = if (bigEmoji) 30.sp else 15.sp,
                    lineHeight = if (bigEmoji) 36.sp else 21.sp
                )

                Spacer(modifier = Modifier.height(3.dp))

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (message.expiresAtMs != null) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = "Auto-delete",
                            tint = GhostColors.TextSecondary,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                    }
                    Text(
                        text = timeStr,
                        color = GhostColors.TextSecondary,
                        fontSize = 10.sp
                    )
                    if (message.isFromMe) {
                        Spacer(modifier = Modifier.width(4.dp))
                        val (tickIcon, tickColor) = when (message.status) {
                            MessageStatus.SENDING -> Icons.Default.Schedule to GhostColors.TextSecondary
                            MessageStatus.SENT -> Icons.Default.Check to GhostColors.TextSecondary
                            MessageStatus.DELIVERED -> Icons.Default.DoneAll to GhostColors.TickBlue
                        }
                        Icon(
                            imageVector = tickIcon,
                            contentDescription = null,
                            tint = tickColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // Reaction Pill below Bubble
        val reactions = listOfNotNull(message.myReaction, message.peerReaction)
        if (reactions.isNotEmpty()) {
            Surface(
                color = GhostColors.SurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.padding(top = 2.dp, start = 6.dp, end = 6.dp)
            ) {
                Text(
                    text = reactions.joinToString(" "),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}
