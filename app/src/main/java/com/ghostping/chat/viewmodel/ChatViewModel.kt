package com.ghostping.chat.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ghostping.chat.crypto.CryptoEngine
import com.ghostping.chat.crypto.IdentityGenerator
import com.ghostping.chat.data.LocalAccountStore
import com.ghostping.chat.data.SavedContact
import com.ghostping.chat.model.ChatMessage
import com.ghostping.chat.model.MessageStatus
import com.ghostping.chat.model.PeerSession
import com.ghostping.chat.model.RelayHealth
import com.ghostping.chat.model.UserIdentity
import com.ghostping.chat.network.IncomingNostrEvent
import com.ghostping.chat.network.NostrRelayPool
import com.ghostping.chat.util.AvatarUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val store = LocalAccountStore(application.applicationContext)

    private val _identity = MutableStateFlow<UserIdentity?>(null)
    val identity: StateFlow<UserIdentity?> = _identity.asStateFlow()

    private val _needsOnboarding = MutableStateFlow(!store.isAccountCreated())
    val needsOnboarding: StateFlow<Boolean> = _needsOnboarding.asStateFlow()

    private val _sessions = MutableStateFlow<Map<String, PeerSession>>(emptyMap())
    val sessions: StateFlow<Map<String, PeerSession>> = _sessions.asStateFlow()

    private val _activePeerNormalizedId = MutableStateFlow<String?>(null)
    val activePeerNormalizedId: StateFlow<String?> = _activePeerNormalizedId.asStateFlow()

    private val _relayHealth = MutableStateFlow(RelayHealth(0, 5))
    val relayHealth: StateFlow<RelayHealth> = _relayHealth.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val pendingQueue = ConcurrentHashMap<String, MutableList<ChatMessage>>()
    private val lastTypingSentMs = ConcurrentHashMap<String, Long>()

    private val relayPool = NostrRelayPool(
        onEventReceived = { event -> handleIncomingEvent(event) }
    )

    init {
        // Observe relay health
        viewModelScope.launch {
            relayPool.connectedCount.collect { count ->
                _relayHealth.value = RelayHealth(count, relayPool.totalRelays)
            }
        }

        // Auto-load permanent account if already created (WhatsApp style: Zero re-login!)
        val existing = store.loadPermanentIdentity()
        if (existing != null) {
            _identity.value = existing
            _needsOnboarding.value = false
            loadSavedContactsIntoMemory()
            relayPool.start(existing.inboxTag)
        }

        // Background ticker: Live Green Dot heartbeat + Typing timeout + Auto-delete expiry
        viewModelScope.launch(Dispatchers.Default) {
            var tick = 0
            while (isActive) {
                delay(1000L)
                tick++
                val now = System.currentTimeMillis()

                _sessions.update { map ->
                    var changed = false
                    val updated = map.mapValues { (_, session) ->
                        val newOnline = session.isOnline && (now - session.lastSeenMs) < 15_000L
                        val newTyping = session.isTyping && (now - session.lastTypingMs) < 3_500L
                        val filteredMsgs = session.messages.filter { msg ->
                            msg.expiresAtMs == null || msg.expiresAtMs > now
                        }
                        if (newOnline != session.isOnline ||
                            newTyping != session.isTyping ||
                            filteredMsgs.size != session.messages.size
                        ) {
                            changed = true
                            session.copy(
                                isOnline = newOnline,
                                isTyping = newTyping,
                                messages = filteredMsgs
                            )
                        } else {
                            session
                        }
                    }
                    if (changed) updated else map
                }

                // Every 5 seconds: heartbeat PING for online green dot & retry HELLO for saved friends
                val me = _identity.value
                if (me != null && tick % 5 == 0) {
                    _sessions.value.values.forEach { peer ->
                        if (peer.isEncryptedReady) {
                            sendEncryptedPacket(peer, JSONObject().put("t", "PING"))
                        } else {
                            sendHelloHandshake(me, peer.peerId, isAck = false)
                        }
                    }
                }
            }
        }
    }

    private fun loadSavedContactsIntoMemory() {
        val contacts = store.loadContacts()
        if (contacts.isEmpty()) return
        val restored = contacts.associate { c ->
            c.normalizedId to PeerSession(
                peerId = c.peerId,
                normalizedId = c.normalizedId,
                displayName = c.displayName,
                avatarBase64 = c.avatarBase64
            )
        }
        _sessions.value = restored
    }

    private fun persistContacts() {
        val list = _sessions.value.values.map { s ->
            SavedContact(
                peerId = s.peerId,
                normalizedId = s.normalizedId,
                displayName = s.displayName,
                avatarBase64 = s.avatarBase64
            )
        }
        store.saveContacts(list)
    }

    /**
     * One-Time Account Creation (Permanent ID stored on device — never asks to login again).
     */
    fun completeOneTimeSetup(displayName: String, customPrefix: String, avatarUri: Uri?) {
        viewModelScope.launch(Dispatchers.IO) {
            val cleanName = displayName.trim().take(24)
            val prettyId = IdentityGenerator.generatePrettyId(
                customPrefix.ifBlank { cleanName }.ifBlank { null }
            )
            val finalName = cleanName.ifBlank { prettyId.substringBefore("-") }
            val keyPair = CryptoEngine.generateKeyPair()
            val avatarB64 = avatarUri?.let {
                AvatarUtils.uriToCompactBase64(getApplication<Application>(), it)
            }

            val permanentId = UserIdentity(
                prettyId = prettyId,
                displayName = finalName,
                keyPair = keyPair,
                inboxTag = IdentityGenerator.inboxTagFor(prettyId),
                avatarBase64 = avatarB64
            )

            store.savePermanentIdentity(permanentId)
            _identity.value = permanentId
            _needsOnboarding.value = false
            relayPool.start(permanentId.inboxTag)
            showBanner("Aapki Permanent ID taiyar hai: ${permanentId.prettyId}")
        }
    }

    /**
     * Add or Change Profile Picture (DP) and sync live over E2EE to connected friends.
     */
    fun setProfilePicture(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val b64 = AvatarUtils.uriToCompactBase64(getApplication<Application>(), uri)
            if (b64 == null) {
                showBanner("Photo load nahi ho paayi — doosri photo try karein")
                return@launch
            }
            store.updateAvatar(b64)
            _identity.update { it?.copy(avatarBase64 = b64) }
            broadcastAvatarToAllPeers(b64)
            showBanner("Profile Picture update ho gayi!")
        }
    }

    /**
     * Delete Profile Picture (DP) locally and remove it live on friends' screens too.
     */
    fun deleteProfilePicture() {
        store.updateAvatar(null)
        _identity.update { it?.copy(avatarBase64 = null) }
        broadcastAvatarToAllPeers(null)
        showBanner("Profile Picture delete ho gayi")
    }

    private fun broadcastAvatarToAllPeers(avatarBase64: String?) {
        val packet = if (avatarBase64 != null) {
            JSONObject().put("t", "AVATAR").put("img", avatarBase64)
        } else {
            JSONObject().put("t", "AVATAR_DEL")
        }
        _sessions.value.values.forEach { peer ->
            if (peer.isEncryptedReady) {
                sendEncryptedPacket(peer, packet)
            }
        }
    }

    fun updateDisplayName(newName: String) {
        val cleaned = newName.trim().take(24)
        if (cleaned.isBlank()) return
        store.updateDisplayName(cleaned)
        _identity.update { it?.copy(displayName = cleaned) }
        val me = _identity.value ?: return
        _sessions.value.values.forEach { peer ->
            sendHelloHandshake(me, peer.peerId, isAck = true)
        }
        showBanner("Naam update ho gaya: $cleaned")
    }

    /**
     * Permanent Reset (only when user explicitly chooses "Create New Account" in Profile settings).
     */
    fun resetAccountCompletely() {
        _sessions.value.values.forEach { peer ->
            if (peer.isEncryptedReady) {
                sendEncryptedPacket(peer, JSONObject().put("t", "BYE"))
            }
        }
        pendingQueue.clear()
        _sessions.value = emptyMap()
        _activePeerNormalizedId.value = null
        store.clearEverything()
        _identity.value = null
        _needsOnboarding.value = true
    }

    fun connectToPeer(rawPeerId: String): Boolean {
        val me = _identity.value ?: return false
        val trimmed = rawPeerId.trim()
        if (!IdentityGenerator.isValidIdFormat(trimmed)) {
            showBanner("Sahi ID daalein (jaise Nova-7K9P-4M2X)")
            return false
        }
        val norm = IdentityGenerator.normalizeId(trimmed)
        if (norm == IdentityGenerator.normalizeId(me.prettyId)) {
            showBanner("Ye aapki apni ID hai — dost ki ID daalein")
            return false
        }

        _sessions.update { map ->
            if (map.containsKey(norm)) {
                map + (norm to map[norm]!!.copy(unreadCount = 0))
            } else {
                map + (norm to PeerSession(
                    peerId = trimmed,
                    normalizedId = norm,
                    displayName = trimmed.substringBefore("-")
                ))
            }
        }
        persistContacts()
        _activePeerNormalizedId.value = norm
        sendHelloHandshake(me, trimmed, isAck = false)
        return true
    }

    fun removeContact(normalizedId: String) {
        if (_activePeerNormalizedId.value == normalizedId) {
            _activePeerNormalizedId.value = null
        }
        _sessions.update { map -> map - normalizedId }
        persistContacts()
    }

    fun openChat(normalizedId: String) {
        _activePeerNormalizedId.value = normalizedId
        _sessions.update { map ->
            val target = map[normalizedId] ?: return@update map
            map + (normalizedId to target.copy(unreadCount = 0))
        }
    }

    fun closeActiveChat() {
        _activePeerNormalizedId.value = null
    }

    fun setAutoDeleteTimer(normalizedId: String, seconds: Int) {
        _sessions.update { map ->
            val target = map[normalizedId] ?: return@update map
            map + (normalizedId to target.copy(autoDeleteSeconds = seconds))
        }
    }

    fun notifyTyping(normalizedId: String) {
        val peer = _sessions.value[normalizedId] ?: return
        if (!peer.isEncryptedReady) return
        val now = System.currentTimeMillis()
        val last = lastTypingSentMs[normalizedId] ?: 0L
        if (now - last >= 2000L) {
            lastTypingSentMs[normalizedId] = now
            sendEncryptedPacket(peer, JSONObject().put("t", "TYPING"))
        }
    }

    fun sendMessage(
        normalizedId: String,
        rawText: String,
        replyTo: ChatMessage? = null
    ) {
        val me = _identity.value ?: return
        val text = rawText.trim()
        if (text.isBlank()) return
        val peer = _sessions.value[normalizedId] ?: return

        val now = System.currentTimeMillis()
        val ttlSec = peer.autoDeleteSeconds
        val expiresAt = if (ttlSec > 0) now + (ttlSec * 1000L) else null

        val replyText = replyTo?.text?.take(80)
        val replySender = replyTo?.let { if (it.isFromMe) me.displayName else peer.displayName }

        val msg = ChatMessage(
            id = UUID.randomUUID().toString(),
            text = text,
            isFromMe = true,
            timestampMs = now,
            status = if (peer.isEncryptedReady) MessageStatus.SENT else MessageStatus.SENDING,
            expiresAtMs = expiresAt,
            replyToText = replyText,
            replyToSender = replySender
        )

        _sessions.update { map ->
            val current = map[normalizedId] ?: return@update map
            map + (normalizedId to current.copy(messages = current.messages + msg))
        }

        if (peer.isEncryptedReady) {
            dispatchMessagePacket(peer, msg, ttlSec)
        } else {
            pendingQueue.getOrPut(normalizedId) { mutableListOf() }.add(msg)
            sendHelloHandshake(me, peer.peerId, isAck = false)
        }
    }

    private fun dispatchMessagePacket(peer: PeerSession, msg: ChatMessage, ttlSec: Int) {
        val payload = JSONObject()
            .put("t", "MSG")
            .put("mid", msg.id)
            .put("txt", msg.text)
            .put("ts", msg.timestampMs)
            .put("ttl", ttlSec)
        if (!msg.replyToText.isNullOrBlank()) {
            payload.put("rt", msg.replyToText)
            payload.put("rs", msg.replyToSender ?: "")
        }
        sendEncryptedPacket(peer, payload)
    }

    /**
     * Live Emoji Reaction on any message (synced instantly over E2EE).
     */
    fun reactToMessage(normalizedId: String, messageId: String, emoji: String) {
        val peer = _sessions.value[normalizedId] ?: return
        var chosenEmoji: String? = null
        _sessions.update { map ->
            val cur = map[normalizedId] ?: return@update map
            map + (normalizedId to cur.copy(
                messages = cur.messages.map { m ->
                    if (m.id == messageId) {
                        val next = if (m.myReaction == emoji) null else emoji
                        chosenEmoji = next
                        m.copy(myReaction = next)
                    } else m
                }
            ))
        }
        if (peer.isEncryptedReady) {
            sendEncryptedPacket(
                peer,
                JSONObject()
                    .put("t", "REACT")
                    .put("mid", messageId)
                    .put("em", chosenEmoji ?: "")
            )
        }
    }

    /**
     * Instant Delete for Everyone (Idhar se delete = Udhar se bhi turant delete).
     */
    fun deleteMessageForEveryone(normalizedId: String, messageId: String) {
        val peer = _sessions.value[normalizedId] ?: return
        removeMessageLocally(normalizedId, messageId)
        if (peer.isEncryptedReady) {
            sendEncryptedPacket(
                peer,
                JSONObject()
                    .put("t", "DEL")
                    .put("mid", messageId)
            )
        }
    }

    fun deleteMessageForMe(normalizedId: String, messageId: String) {
        removeMessageLocally(normalizedId, messageId)
    }

    fun clearChatForBoth(normalizedId: String) {
        val peer = _sessions.value[normalizedId] ?: return
        _sessions.update { map ->
            val current = map[normalizedId] ?: return@update map
            map + (normalizedId to current.copy(messages = emptyList()))
        }
        if (peer.isEncryptedReady) {
            sendEncryptedPacket(peer, JSONObject().put("t", "CLEAR"))
        }
    }

    private fun removeMessageLocally(normalizedId: String, messageId: String) {
        _sessions.update { map ->
            val current = map[normalizedId] ?: return@update map
            map + (normalizedId to current.copy(
                messages = current.messages.filterNot { it.id == messageId }
            ))
        }
    }

    private fun sendHelloHandshake(me: UserIdentity, targetPeerId: String, isAck: Boolean) {
        val json = JSONObject()
            .put("type", if (isAck) "HELLO_ACK" else "HELLO")
            .put("fromId", me.prettyId)
            .put("name", me.displayName)
            .toString()

        relayPool.publishEphemeral(
            senderKeyPair = me.keyPair,
            targetInboxTag = IdentityGenerator.inboxTagFor(targetPeerId),
            content = json
        )
    }

    private fun sendEncryptedPacket(peer: PeerSession, innerJson: JSONObject) {
        val me = _identity.value ?: return
        val aesKey = peer.sharedAesKey ?: return
        val encrypted = CryptoEngine.encryptAesGcm(innerJson.toString(), aesKey) ?: return
        val envelope = JSONObject()
            .put("v", 2)
            .put("fromId", me.prettyId)
            .put("enc", encrypted)
            .toString()

        relayPool.publishEphemeral(
            senderKeyPair = me.keyPair,
            targetInboxTag = IdentityGenerator.inboxTagFor(peer.peerId),
            content = envelope
        )
    }

    private fun handleIncomingEvent(event: IncomingNostrEvent) {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val me = _identity.value ?: return@launch
                if (event.pubKeyHex.equals(me.keyPair.publicKeyHex, ignoreCase = true)) return@launch

                val root = JSONObject(event.content)
                val handshakeType = root.optString("type")

                if (handshakeType == "HELLO" || handshakeType == "HELLO_ACK") {
                    handleHandshake(event.pubKeyHex, root, isAck = (handshakeType == "HELLO_ACK"))
                    return@launch
                }

                if (root.optInt("v") == 2 && root.has("enc")) {
                    handleEncryptedEnvelope(event.pubKeyHex, root)
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun handleHandshake(senderPubKey: String, json: JSONObject, isAck: Boolean) {
        val me = _identity.value ?: return
        val fromId = json.optString("fromId").trim()
        if (fromId.isBlank()) return
        val norm = IdentityGenerator.normalizeId(fromId)
        val senderName = json.optString("name").ifBlank { fromId.substringBefore("-") }

        val sharedKey = CryptoEngine.deriveSharedAesKey(me.keyPair, senderPubKey) ?: return
        val now = System.currentTimeMillis()

        var updatedPeer: PeerSession? = null
        _sessions.update { map ->
            val existing = map[norm]
            val peer = (existing ?: PeerSession(
                peerId = fromId,
                normalizedId = norm,
                displayName = senderName
            )).copy(
                peerId = fromId,
                displayName = senderName,
                peerPubKeyHex = senderPubKey,
                sharedAesKey = sharedKey,
                isOnline = true,
                lastSeenMs = now
            )
            updatedPeer = peer
            map + (norm to peer)
        }
        persistContacts()

        if (!isAck) {
            sendHelloHandshake(me, fromId, isAck = true)
        }

        val peerReady = updatedPeer ?: return

        // Share our DP securely over E2EE once handshake is established
        me.avatarBase64?.let { myDp ->
            sendEncryptedPacket(peerReady, JSONObject().put("t", "AVATAR").put("img", myDp))
        }

        // Flush any queued messages
        val queued = pendingQueue.remove(norm)
        if (!queued.isNullOrEmpty()) {
            queued.forEach { msg ->
                dispatchMessagePacket(peerReady, msg, peerReady.autoDeleteSeconds)
                markMessageStatus(norm, msg.id, MessageStatus.SENT)
            }
        }
    }

    private fun handleEncryptedEnvelope(senderPubKey: String, envelope: JSONObject) {
        val me = _identity.value ?: return
        val fromId = envelope.optString("fromId").trim()
        val encData = envelope.optString("enc")
        if (fromId.isBlank() || encData.isBlank()) return

        val norm = IdentityGenerator.normalizeId(fromId)
        val existingPeer = _sessions.value[norm]

        val sharedKey = if (existingPeer != null &&
            existingPeer.peerPubKeyHex.equals(senderPubKey, ignoreCase = true) &&
            existingPeer.sharedAesKey != null
        ) {
            existingPeer.sharedAesKey
        } else {
            CryptoEngine.deriveSharedAesKey(me.keyPair, senderPubKey) ?: return
        }

        val decrypted = CryptoEngine.decryptAesGcm(encData, sharedKey) ?: return
        val payload = JSONObject(decrypted)
        val type = payload.optString("t")
        val now = System.currentTimeMillis()

        _sessions.update { map ->
            val cur = map[norm] ?: PeerSession(
                peerId = fromId,
                normalizedId = norm,
                displayName = fromId.substringBefore("-"),
                peerPubKeyHex = senderPubKey,
                sharedAesKey = sharedKey
            )
            val isOfflineSignal = (type == "BYE")
            map + (norm to cur.copy(
                peerPubKeyHex = senderPubKey,
                sharedAesKey = sharedKey,
                isOnline = !isOfflineSignal,
                isTyping = if (isOfflineSignal || type == "MSG") false else cur.isTyping,
                lastSeenMs = if (isOfflineSignal) 0L else now
            ))
        }

        val activePeer = _sessions.value[norm] ?: return

        when (type) {
            "MSG" -> {
                val msgId = payload.optString("mid").ifBlank { UUID.randomUUID().toString() }
                val txt = payload.optString("txt")
                val ttl = payload.optInt("ttl", 0)
                val rt = payload.optString("rt").ifBlank { null }
                val rs = payload.optString("rs").ifBlank { null }
                if (txt.isBlank()) return

                val expiresAt = if (ttl > 0) now + (ttl * 1000L) else null
                val incomingMsg = ChatMessage(
                    id = msgId,
                    text = txt,
                    isFromMe = false,
                    timestampMs = now,
                    status = MessageStatus.DELIVERED,
                    expiresAtMs = expiresAt,
                    replyToText = rt,
                    replyToSender = rs
                )

                val isViewingThisChat = (_activePeerNormalizedId.value == norm)
                _sessions.update { map ->
                    val cur = map[norm] ?: return@update map
                    if (cur.messages.any { it.id == msgId }) return@update map
                    map + (norm to cur.copy(
                        messages = cur.messages + incomingMsg,
                        isTyping = false,
                        unreadCount = if (isViewingThisChat) 0 else cur.unreadCount + 1
                    ))
                }

                sendEncryptedPacket(activePeer, JSONObject().put("t", "ACK").put("mid", msgId))
            }

            "ACK" -> {
                val msgId = payload.optString("mid")
                if (msgId.isNotBlank()) markMessageStatus(norm, msgId, MessageStatus.DELIVERED)
            }

            "TYPING" -> {
                _sessions.update { map ->
                    val cur = map[norm] ?: return@update map
                    map + (norm to cur.copy(isTyping = true, lastTypingMs = now, isOnline = true, lastSeenMs = now))
                }
            }

            "DEL" -> {
                val msgId = payload.optString("mid")
                if (msgId.isNotBlank()) removeMessageLocally(norm, msgId)
            }

            "CLEAR" -> {
                _sessions.update { map ->
                    val cur = map[norm] ?: return@update map
                    map + (norm to cur.copy(messages = emptyList()))
                }
            }

            "REACT" -> {
                val msgId = payload.optString("mid")
                val em = payload.optString("em").ifBlank { null }
                if (msgId.isNotBlank()) {
                    _sessions.update { map ->
                        val cur = map[norm] ?: return@update map
                        map + (norm to cur.copy(
                            messages = cur.messages.map { m ->
                                if (m.id == msgId) m.copy(peerReaction = em) else m
                            }
                        ))
                    }
                }
            }

            "AVATAR" -> {
                val img = payload.optString("img").ifBlank { null }
                if (img != null && img.length <= 36_000) {
                    _sessions.update { map ->
                        val cur = map[norm] ?: return@update map
                        map + (norm to cur.copy(avatarBase64 = img))
                    }
                    persistContacts()
                }
            }

            "AVATAR_DEL" -> {
                _sessions.update { map ->
                    val cur = map[norm] ?: return@update map
                    map + (norm to cur.copy(avatarBase64 = null))
                }
                persistContacts()
            }

            "PING", "BYE" -> {
                // Already handled online dot above
            }
        }
    }

    private fun markMessageStatus(normalizedId: String, messageId: String, status: MessageStatus) {
        _sessions.update { map ->
            val cur = map[normalizedId] ?: return@update map
            map + (normalizedId to cur.copy(
                messages = cur.messages.map { m ->
                    if (m.id == messageId) m.copy(status = status) else m
                }
            ))
        }
    }

    private fun showBanner(message: String) {
        _statusBanner.value = message
        viewModelScope.launch {
            delay(3200L)
            if (_statusBanner.value == message) {
                _statusBanner.value = null
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        _sessions.value.values.forEach { peer ->
            if (peer.isEncryptedReady) {
                sendEncryptedPacket(peer, JSONObject().put("t", "BYE"))
            }
        }
        relayPool.shutdownGracefully()
    }
}
