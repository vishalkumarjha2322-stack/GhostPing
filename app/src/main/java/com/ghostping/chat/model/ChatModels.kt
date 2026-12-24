package com.ghostping.chat.model

import com.ghostping.chat.crypto.CryptoEngine

data class UserIdentity(
    val prettyId: String,
    val displayName: String,
    val keyPair: CryptoEngine.KeyPair,
    val inboxTag: String,
    val avatarBase64: String? = null
)

enum class MessageStatus {
    SENDING,
    SENT,
    DELIVERED
}

data class ChatMessage(
    val id: String,
    val text: String,
    val isFromMe: Boolean,
    val timestampMs: Long,
    val status: MessageStatus = MessageStatus.SENT,
    val expiresAtMs: Long? = null,
    val replyToText: String? = null,
    val replyToSender: String? = null,
    val myReaction: String? = null,
    val peerReaction: String? = null
)

data class PeerSession(
    val peerId: String,
    val normalizedId: String,
    val displayName: String,
    val avatarBase64: String? = null,
    val peerPubKeyHex: String? = null,
    val sharedAesKey: ByteArray? = null,
    val isOnline: Boolean = false,
    val isTyping: Boolean = false,
    val lastSeenMs: Long = 0L,
    val lastTypingMs: Long = 0L,
    val messages: List<ChatMessage> = emptyList(),
    val unreadCount: Int = 0,
    val autoDeleteSeconds: Int = 0
) {
    val isEncryptedReady: Boolean
        get() = sharedAesKey != null && peerPubKeyHex != null

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PeerSession) return false
        return peerId == other.peerId &&
            normalizedId == other.normalizedId &&
            displayName == other.displayName &&
            avatarBase64 == other.avatarBase64 &&
            peerPubKeyHex == other.peerPubKeyHex &&
            sharedAesKey.contentEquals(other.sharedAesKey) &&
            isOnline == other.isOnline &&
            isTyping == other.isTyping &&
            lastSeenMs == other.lastSeenMs &&
            lastTypingMs == other.lastTypingMs &&
            messages == other.messages &&
            unreadCount == other.unreadCount &&
            autoDeleteSeconds == other.autoDeleteSeconds
    }

    override fun hashCode(): Int {
        var result = peerId.hashCode()
        result = 31 * result + normalizedId.hashCode()
        result = 31 * result + displayName.hashCode()
        result = 31 * result + (avatarBase64?.hashCode() ?: 0)
        result = 31 * result + (peerPubKeyHex?.hashCode() ?: 0)
        result = 31 * result + (sharedAesKey?.contentHashCode() ?: 0)
        result = 31 * result + isOnline.hashCode()
        result = 31 * result + isTyping.hashCode()
        result = 31 * result + lastSeenMs.hashCode()
        result = 31 * result + lastTypingMs.hashCode()
        result = 31 * result + messages.hashCode()
        result = 31 * result + unreadCount
        result = 31 * result + autoDeleteSeconds
        return result
    }
}

data class RelayHealth(
    val connectedCount: Int = 0,
    val totalCount: Int = 5
)
