package com.ghostping.chat

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ghostping.chat.ui.ChatScreen
import com.ghostping.chat.ui.GhostPingTheme
import com.ghostping.chat.ui.HomeScreen
import com.ghostping.chat.ui.OnboardingScreen
import com.ghostping.chat.viewmodel.ChatViewModel

class MainActivity : ComponentActivity() {

    private var privacyShieldEnabled by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            GhostPingTheme {
                val vm: ChatViewModel = viewModel()
                val needsOnboarding by vm.needsOnboarding.collectAsState()
                val identity by vm.identity.collectAsState()
                val sessionsMap by vm.sessions.collectAsState()
                val activePeerId by vm.activePeerNormalizedId.collectAsState()
                val relayHealth by vm.relayHealth.collectAsState()
                val statusBanner by vm.statusBanner.collectAsState()

                val currentIdentity = identity

                if (needsOnboarding || currentIdentity == null) {
                    OnboardingScreen(
                        onCreatePermanentAccount = { name, prefix, avatarUri ->
                            vm.completeOneTimeSetup(name, prefix, avatarUri)
                        }
                    )
                } else {
                    val activeSession = activePeerId?.let { sessionsMap[it] }

                    if (activeSession != null) {
                        BackHandler { vm.closeActiveChat() }
                        ChatScreen(
                            session = activeSession,
                            onBack = { vm.closeActiveChat() },
                            onSendMessage = { text, replyTo ->
                                vm.sendMessage(activeSession.normalizedId, text, replyTo)
                            },
                            onTyping = { vm.notifyTyping(activeSession.normalizedId) },
                            onReactMessage = { msgId, emoji ->
                                vm.reactToMessage(activeSession.normalizedId, msgId, emoji)
                            },
                            onDeleteForEveryone = { msgId ->
                                vm.deleteMessageForEveryone(activeSession.normalizedId, msgId)
                            },
                            onDeleteForMe = { msgId ->
                                vm.deleteMessageForMe(activeSession.normalizedId, msgId)
                            },
                            onSetTimer = { sec -> vm.setAutoDeleteTimer(activeSession.normalizedId, sec) },
                            onClearChatBoth = { vm.clearChatForBoth(activeSession.normalizedId) }
                        )
                    } else {
                        val sortedSessions = sessionsMap.values.sortedByDescending { session ->
                            session.messages.lastOrNull()?.timestampMs ?: session.lastSeenMs
                        }
                        HomeScreen(
                            identity = currentIdentity,
                            sessions = sortedSessions,
                            relayHealth = relayHealth,
                            statusBanner = statusBanner,
                            privacyShieldEnabled = privacyShieldEnabled,
                            onTogglePrivacyShield = { toggleScreenshotLock() },
                            onConnectPeer = { rawId -> vm.connectToPeer(rawId) },
                            onOpenChat = { normId -> vm.openChat(normId) },
                            onRemoveContact = { normId -> vm.removeContact(normId) },
                            onPickProfilePhoto = { uri -> vm.setProfilePicture(uri) },
                            onDeleteProfilePhoto = { vm.deleteProfilePicture() },
                            onUpdateName = { newName -> vm.updateDisplayName(newName) },
                            onResetAccount = { vm.resetAccountCompletely() }
                        )
                    }
                }
            }
        }
    }

    private fun toggleScreenshotLock() {
        privacyShieldEnabled = !privacyShieldEnabled
        if (privacyShieldEnabled) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
