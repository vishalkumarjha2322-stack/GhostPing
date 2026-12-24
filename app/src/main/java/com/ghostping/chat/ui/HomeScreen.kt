package com.ghostping.chat.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostping.chat.model.PeerSession
import com.ghostping.chat.model.RelayHealth
import com.ghostping.chat.model.UserIdentity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    identity: UserIdentity,
    sessions: List<PeerSession>,
    relayHealth: RelayHealth,
    statusBanner: String?,
    privacyShieldEnabled: Boolean,
    onTogglePrivacyShield: () -> Unit,
    onConnectPeer: (String) -> Unit,
    onOpenChat: (String) -> Unit,
    onRemoveContact: (String) -> Unit,
    onPickProfilePhoto: (Uri) -> Unit,
    onDeleteProfilePhoto: () -> Unit,
    onUpdateName: (String) -> Unit,
    onResetAccount: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var peerIdInput by remember { mutableStateOf("") }
    var copiedNotice by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf(identity.displayName) }
    var contactToDelete by remember { mutableStateOf<PeerSession?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickProfilePhoto(uri)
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
                title = {
                    Column {
                        Text(
                            text = "GhostPing",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (relayHealth.connectedCount > 0) GhostColors.OnlineGreen
                                        else GhostColors.Danger
                                    )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (relayHealth.connectedCount > 0)
                                    "Online • ${relayHealth.connectedCount}/${relayHealth.totalCount} relays"
                                else "Connecting to network...",
                                fontSize = 11.sp,
                                color = GhostColors.TextSecondary
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onTogglePrivacyShield) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = "Screenshot Lock",
                            tint = if (privacyShieldEnabled) GhostColors.OnlineGreen else GhostColors.TextSecondary
                        )
                    }
                    IconButton(onClick = {
                        nameInput = identity.displayName
                        showProfileDialog = true
                    }) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Profile & DP Settings",
                            tint = GhostColors.Accent
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (statusBanner != null) {
                Surface(
                    color = GhostColors.OutgoingBubble,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusBanner,
                        color = GhostColors.TextPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // Permanent Profile + DP + ID Card
            Card(
                colors = CardDefaults.cardColors(containerColor = GhostColors.Surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Tap DP to Add / Change / Delete
                        Box(
                            modifier = Modifier.clickable {
                                nameInput = identity.displayName
                                showProfileDialog = true
                            }
                        ) {
                            UserAvatar(
                                displayName = identity.displayName,
                                avatarBase64 = identity.avatarBase64,
                                size = 56.dp,
                                showOnlineDot = true,
                                isOnline = relayHealth.connectedCount > 0,
                                dotBorderColor = GhostColors.Surface
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = identity.displayName,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GhostColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit Profile",
                                    tint = GhostColors.Accent,
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clickable {
                                            nameInput = identity.displayName
                                            showProfileDialog = true
                                        }
                                )
                            }
                            Text(
                                text = identity.prettyId,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = GhostColors.Accent
                            )
                            Text(
                                text = "Permanent ID • Tap DP to change/delete",
                                fontSize = 11.sp,
                                color = GhostColors.TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(identity.prettyId))
                                copiedNotice = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GhostColors.InputBg,
                                contentColor = GhostColors.TextPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (copiedNotice) "Copied!" else "Copy ID", fontSize = 13.sp)
                        }

                        Button(
                            onClick = {
                                val shareText = "GhostPing par private chat karne ke liye meri Permanent ID daalein:\n${identity.prettyId}"
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, "Apni ID Share Karein"))
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GhostColors.Accent,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share ID", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Connect with Friend Box
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = peerIdInput,
                    onValueChange = { peerIdInput = it },
                    placeholder = {
                        Text("Dost ki ID (e.g. Nova-7K9P-4M2X)", fontSize = 13.sp, color = GhostColors.TextSecondary)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GhostColors.Accent,
                        unfocusedBorderColor = GhostColors.InputBg,
                        focusedContainerColor = GhostColors.Surface,
                        unfocusedContainerColor = GhostColors.Surface,
                        focusedTextColor = GhostColors.TextPrimary,
                        unfocusedTextColor = GhostColors.TextPrimary
                    ),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (peerIdInput.isNotBlank()) {
                            onConnectPeer(peerIdInput)
                            peerIdInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GhostColors.Accent,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(54.dp)
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = "Add Friend")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "CHATS (LIVE E2EE • ZERO SERVER STORAGE)",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = GhostColors.TextSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )

            if (sessions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = GhostColors.TextSecondary.copy(alpha = 0.4f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Koi chat shuru nahi hui",
                            color = GhostColors.TextPrimary,
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Apni Permanent ID dost ko share karein ya upar dost ki ID daal kar WhatsApp jaisi fast encrypted chat shuru karein.",
                            color = GhostColors.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(sessions, key = { it.normalizedId }) { session ->
                        ChatListItem(
                            session = session,
                            onClick = { onOpenChat(session.normalizedId) },
                            onLongPress = { contactToDelete = session }
                        )
                        HorizontalDivider(
                            color = GhostColors.Divider,
                            modifier = Modifier.padding(start = 76.dp)
                        )
                    }
                }
            }
        }
    }

    // Profile, DP Add/Delete & Permanent ID Dialog
    if (showProfileDialog) {
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            containerColor = GhostColors.Surface,
            title = { Text("Profile & DP Settings", color = GhostColors.TextPrimary) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    UserAvatar(
                        displayName = identity.displayName,
                        avatarBase64 = identity.avatarBase64,
                        size = 86.dp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GhostColors.Accent,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(if (identity.avatarBase64 != null) "Change DP" else "Add DP", fontSize = 12.sp)
                        }

                        if (identity.avatarBase64 != null) {
                            Button(
                                onClick = { onDeleteProfilePhoto() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GhostColors.InputBg,
                                    contentColor = GhostColors.Danger
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Delete", fontSize = 12.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it.take(24) },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    TextButton(
                        onClick = {
                            showProfileDialog = false
                            showResetConfirm = true
                        }
                    ) {
                        Text(
                            text = "Permanent ID Reset / Naya Account Banayein",
                            color = GhostColors.Danger,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameInput.isNotBlank() && nameInput.trim() != identity.displayName) {
                            onUpdateName(nameInput)
                        }
                        showProfileDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GhostColors.Accent, contentColor = Color.Black)
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showProfileDialog = false }) {
                    Text("Close", color = GhostColors.TextSecondary)
                }
            }
        )
    }

    // Confirm Account Reset Dialog
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = GhostColors.Surface,
            title = { Text("Account Reset Karein?", color = GhostColors.Danger) },
            text = {
                Text(
                    text = "Aapki current Permanent ID (${identity.prettyId}), DP aur saved contacts hat jayenge aur aap nayi Permanent ID bana sakenge.",
                    color = GhostColors.TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GhostColors.Danger, contentColor = Color.White)
                ) {
                    Text("Haan, Reset Karein")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel", color = GhostColors.TextSecondary)
                }
            }
        )
    }

    // Long-press contact remove dialog
    val toRemove = contactToDelete
    if (toRemove != null) {
        AlertDialog(
            onDismissRequest = { contactToDelete = null },
            containerColor = GhostColors.Surface,
            title = { Text("${toRemove.displayName} ko list se hatayein?", color = GhostColors.TextPrimary) },
            text = {
                Text("Aap jab chahein unki ID (${toRemove.peerId}) dobara daal kar connect kar sakte hain.", color = GhostColors.TextSecondary, fontSize = 13.sp)
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveContact(toRemove.normalizedId)
                        contactToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GhostColors.Danger, contentColor = Color.White)
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { contactToDelete = null }) {
                    Text("Cancel", color = GhostColors.TextSecondary)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatListItem(
    session: PeerSession,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val lastMsg = session.messages.lastOrNull()
    val timeStr = remember(lastMsg?.timestampMs) {
        lastMsg?.let { SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(it.timestampMs)) } ?: ""
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UserAvatar(
            displayName = session.displayName,
            avatarBase64 = session.avatarBase64,
            size = 50.dp,
            showOnlineDot = true,
            isOnline = session.isOnline,
            dotBorderColor = GhostColors.Background
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = session.displayName,
                    color = GhostColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (timeStr.isNotEmpty()) {
                    Text(
                        text = timeStr,
                        color = if (session.unreadCount > 0) GhostColors.OnlineGreen else GhostColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(3.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val previewText = when {
                    session.isTyping -> "typing..."
                    lastMsg != null -> (if (lastMsg.isFromMe) "You: " else "") + lastMsg.text
                    session.isOnline -> "Online • Tap to chat"
                    else -> "${session.peerId} • Offline"
                }
                Text(
                    text = previewText,
                    color = if (session.isTyping) GhostColors.OnlineGreen else GhostColors.TextSecondary,
                    fontWeight = if (session.isTyping) FontWeight.Medium else FontWeight.Normal,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (session.unreadCount > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(GhostColors.OnlineGreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = session.unreadCount.coerceAtMost(99).toString(),
                            color = Color.Black,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
