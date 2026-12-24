package com.ghostping.chat.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghostping.chat.util.AvatarUtils

@Composable
fun OnboardingScreen(
    onCreatePermanentAccount: (displayName: String, customPrefix: String, avatarUri: Uri?) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var prefix by remember { mutableStateOf("") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var previewBase64 by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            previewBase64 = AvatarUtils.uriToCompactBase64(context, uri)
        }
    }

    Surface(
        color = GhostColors.Background,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "GhostPing Pro",
                color = GhostColors.Accent,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Sirf ek baar apni Permanent Private ID banayein — dobara kabhi login nahi karna padega.",
                color = GhostColors.TextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )

            Spacer(modifier = Modifier.height(26.dp))

            // Profile Picture Picker Circle
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .clickable {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (previewBase64 != null) {
                    UserAvatar(
                        displayName = name.ifBlank { "G" },
                        avatarBase64 = previewBase64,
                        size = 110.dp
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(110.dp)
                            .clip(CircleShape)
                            .background(GhostColors.Surface)
                            .border(2.dp, GhostColors.Accent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.AddAPhoto,
                                contentDescription = "Add DP",
                                tint = GhostColors.Accent,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Add DP", color = GhostColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }

            if (previewBase64 != null) {
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(onClick = {
                    selectedUri = null
                    previewBase64 = null
                }) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = GhostColors.Danger, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("DP Hatayein", color = GhostColors.Danger, fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(24) },
                label = { Text("Aapka Naam (Profile Name)") },
                placeholder = { Text("Jaise: Rahul, Priya, Aman") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = GhostColors.Accent,
                    unfocusedBorderColor = GhostColors.InputBg,
                    focusedContainerColor = GhostColors.Surface,
                    unfocusedContainerColor = GhostColors.Surface,
                    focusedTextColor = GhostColors.TextPrimary,
                    unfocusedTextColor = GhostColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = prefix,
                onValueChange = { prefix = it.take(8) },
                label = { Text("ID Style Word (Optional)") },
                placeholder = { Text("Khali chhodein ya likhein: Nova, Tiger, Sky") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = GhostColors.Accent,
                    unfocusedBorderColor = GhostColors.InputBg,
                    focusedContainerColor = GhostColors.Surface,
                    unfocusedContainerColor = GhostColors.Surface,
                    focusedTextColor = GhostColors.TextPrimary,
                    unfocusedTextColor = GhostColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = { onCreatePermanentAccount(name, prefix, selectedUri) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = GhostColors.Accent,
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text(
                    text = "Permanent ID Banayein & Start Karein",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = GhostColors.TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "100% End-to-End Encrypted • Zero Server Database",
                    color = GhostColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }
    }
}
