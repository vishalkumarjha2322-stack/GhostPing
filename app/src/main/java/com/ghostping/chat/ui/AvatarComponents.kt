package com.ghostping.chat.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostping.chat.util.AvatarUtils

@Composable
fun UserAvatar(
    displayName: String,
    avatarBase64: String?,
    size: Dp,
    showOnlineDot: Boolean = false,
    isOnline: Boolean = false,
    dotBorderColor: Color = GhostColors.Background,
    onClick: (() -> Unit)? = null
) {
    val imageBitmap = remember(avatarBase64) { AvatarUtils.base64ToImageBitmap(avatarBase64) }

    Box(
        modifier = Modifier
            .size(size)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
    ) {
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .border(1.5.dp, GhostColors.Accent.copy(alpha = 0.45f), CircleShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(GhostColors.OutgoingBubble),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = displayName.firstOrNull()?.uppercase() ?: "?",
                    color = GhostColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.42f).sp
                )
            }
        }

        if (showOnlineDot) {
            val dotSize = (size.value * 0.28f).coerceIn(10f, 15f).dp
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(if (isOnline) GhostColors.OnlineGreen else Color(0xFF607078))
                    .border(2.dp, dotBorderColor, CircleShape)
            )
        }
    }
}
