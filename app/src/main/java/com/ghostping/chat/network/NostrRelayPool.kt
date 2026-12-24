package com.ghostping.chat.network

import com.ghostping.chat.crypto.CryptoEngine
import com.ghostping.chat.crypto.CryptoEngine.toHex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class IncomingNostrEvent(
    val id: String,
    val pubKeyHex: String,
    val createdAtSec: Long,
    val content: String
)

class NostrRelayPool(
    private val onEventReceived: (IncomingNostrEvent) -> Unit
) {
    companion object {
        const val EPHEMERAL_KIND = 20420

        private val DEFAULT_RELAYS = listOf(
            "wss://nos.lol",
            "wss://relay.damus.io",
            "wss://relay.primal.net",
            "wss://relay.snort.social",
            "wss://nostr.mom"
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val activeSockets = ConcurrentHashMap<String, WebSocket>()
    private val connectedRelays = Collections.synchronizedSet(mutableSetOf<String>())
    private val reconnectJobs = ConcurrentHashMap<String, Job>()
    private val backoffAttempts = ConcurrentHashMap<String, Int>()
    private val seenEventIds = Collections.synchronizedSet(LinkedHashSet<String>())

    @Volatile
    private var currentInboxTag: String = ""

    @Volatile
    private var isShutdown: Boolean = false

    private val subId = "gp2-${UUID.randomUUID().toString().take(8)}"

    private val _connectedCount = MutableStateFlow(0)
    val connectedCount: StateFlow<Int> = _connectedCount.asStateFlow()

    val totalRelays: Int = DEFAULT_RELAYS.size

    fun start(inboxTag: String) {
        isShutdown = false
        currentInboxTag = inboxTag
        DEFAULT_RELAYS.forEach { url ->
            if (!activeSockets.containsKey(url)) {
                connectRelay(url)
            }
        }
    }

    fun updateSubscription(newInboxTag: String) {
        currentInboxTag = newInboxTag
        val closeFrame = "[\"CLOSE\",${CryptoEngine.jsonEscape(subId)}]"
        val subFrame = buildSubscribeFrame(newInboxTag)
        activeSockets.values.forEach { ws ->
            try {
                ws.send(closeFrame)
                ws.send(subFrame)
            } catch (_: Throwable) {
            }
        }
    }

    private fun buildSubscribeFrame(inboxTag: String): String {
        val escSub = CryptoEngine.jsonEscape(subId)
        val escTag = CryptoEngine.jsonEscape(inboxTag)
        return "[\"REQ\",$escSub,{\"kinds\":[$EPHEMERAL_KIND],\"#t\":[$escTag]}]"
    }

    private fun connectRelay(url: String) {
        if (isShutdown) return
        try {
            activeSockets.remove(url)?.cancel()
            val request = Request.Builder().url(url).build()
            val ws = httpClient.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    backoffAttempts[url] = 0
                    connectedRelays.add(url)
                    _connectedCount.value = connectedRelays.size
                    val tag = currentInboxTag
                    if (tag.isNotBlank()) {
                        try {
                            webSocket.send(buildSubscribeFrame(tag))
                        } catch (_: Throwable) {
                        }
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    scope.launch { handleRawFrame(text) }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    try {
                        webSocket.close(1000, null)
                    } catch (_: Throwable) {
                    }
                    markDisconnected(url)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    markDisconnected(url)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    markDisconnected(url)
                }
            })
            activeSockets[url] = ws
        } catch (_: Throwable) {
            markDisconnected(url)
        }
    }

    private fun markDisconnected(url: String) {
        connectedRelays.remove(url)
        activeSockets.remove(url)
        _connectedCount.value = connectedRelays.size
        if (isShutdown) return

        val attempt = (backoffAttempts[url] ?: 0) + 1
        backoffAttempts[url] = attempt
        val delayMs = (2000L * attempt).coerceAtMost(15000L)

        reconnectJobs[url]?.cancel()
        reconnectJobs[url] = scope.launch {
            delay(delayMs)
            if (!isShutdown) connectRelay(url)
        }
    }

    private fun handleRawFrame(raw: String) {
        try {
            val arr = JSONArray(raw)
            if (arr.length() < 3) return
            if (arr.optString(0) != "EVENT") return

            val evObj = arr.optJSONObject(2) ?: return
            val id = evObj.optString("id")
            val pubkey = evObj.optString("pubkey")
            val createdAt = evObj.optLong("created_at")
            val kind = evObj.optInt("kind")
            val sig = evObj.optString("sig")
            val content = evObj.optString("content")
            val tags = evObj.optJSONArray("tags") ?: JSONArray()

            if (kind != EPHEMERAL_KIND || id.length != 64 || pubkey.length != 64 || sig.length != 128) {
                return
            }

            synchronized(seenEventIds) {
                if (seenEventIds.contains(id)) return
                seenEventIds.add(id)
                if (seenEventIds.size > 3000) {
                    val it = seenEventIds.iterator()
                    repeat(600) {
                        if (it.hasNext()) {
                            it.next()
                            it.remove()
                        }
                    }
                }
            }

            val canonicalTags = serializeTags(tags)
            val serialized = "[0,${CryptoEngine.jsonEscape(pubkey)},$createdAt,$kind,$canonicalTags,${CryptoEngine.jsonEscape(content)}]"
            val computedIdBytes = CryptoEngine.sha256(serialized.toByteArray(Charsets.UTF_8))
            if (!computedIdBytes.toHex().equals(id, ignoreCase = true)) return
            if (!CryptoEngine.schnorrVerify(computedIdBytes, pubkey, sig)) return

            onEventReceived(
                IncomingNostrEvent(
                    id = id,
                    pubKeyHex = pubkey,
                    createdAtSec = createdAt,
                    content = content
                )
            )
        } catch (_: Throwable) {
        }
    }

    private fun serializeTags(tags: JSONArray): String {
        val sb = StringBuilder("[")
        for (i in 0 until tags.length()) {
            if (i > 0) sb.append(',')
            val inner = tags.optJSONArray(i) ?: continue
            sb.append('[')
            for (j in 0 until inner.length()) {
                if (j > 0) sb.append(',')
                sb.append(CryptoEngine.jsonEscape(inner.optString(j)))
            }
            sb.append(']')
        }
        sb.append(']')
        return sb.toString()
    }

    fun publishEphemeral(
        senderKeyPair: CryptoEngine.KeyPair,
        targetInboxTag: String,
        content: String
    ) {
        scope.launch {
            try {
                val createdAt = System.currentTimeMillis() / 1000L
                val pubHex = senderKeyPair.publicKeyHex
                val tagsJson = "[[\"t\",${CryptoEngine.jsonEscape(targetInboxTag)}]]"
                val escPub = CryptoEngine.jsonEscape(pubHex)
                val escContent = CryptoEngine.jsonEscape(content)

                val canonical = "[0,$escPub,$createdAt,$EPHEMERAL_KIND,$tagsJson,$escContent]"
                val idBytes = CryptoEngine.sha256(canonical.toByteArray(Charsets.UTF_8))
                val idHex = idBytes.toHex()
                val sigHex = CryptoEngine.schnorrSign(idBytes, senderKeyPair)

                val eventFrame =
                    "[\"EVENT\",{\"id\":${CryptoEngine.jsonEscape(idHex)}," +
                        "\"pubkey\":$escPub," +
                        "\"created_at\":$createdAt," +
                        "\"kind\":$EPHEMERAL_KIND," +
                        "\"tags\":$tagsJson," +
                        "\"content\":$escContent," +
                        "\"sig\":${CryptoEngine.jsonEscape(sigHex)}}]"

                activeSockets.values.forEach { ws ->
                    try {
                        ws.send(eventFrame)
                    } catch (_: Throwable) {
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun shutdownGracefully(delayMs: Long = 220L) {
        isShutdown = true
        reconnectJobs.values.forEach { it.cancel() }
        reconnectJobs.clear()
        scope.launch {
            delay(delayMs)
            activeSockets.values.forEach { ws ->
                try {
                    ws.close(1000, "User closed")
                } catch (_: Throwable) {
                }
            }
            activeSockets.clear()
            connectedRelays.clear()
            _connectedCount.value = 0
        }
    }
}
