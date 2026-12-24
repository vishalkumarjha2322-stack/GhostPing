package com.ghostping.chat.data

import android.content.Context
import com.ghostping.chat.crypto.CryptoEngine
import com.ghostping.chat.crypto.IdentityGenerator
import com.ghostping.chat.model.UserIdentity
import org.json.JSONArray
import org.json.JSONObject

data class SavedContact(
    val peerId: String,
    val normalizedId: String,
    val displayName: String,
    val avatarBase64: String?
)

/**
 * Local Private Store (WhatsApp-style One-Time Permanent Identity):
 * - Saves ONLY your permanent ID, Display Name, KeyPair, DP, and Contact List locally.
 * - NEVER saves any chat messages (messages stay 100% RAM-only and auto-delete).
 * - Zero cloud servers, zero external login, zero billing.
 */
class LocalAccountStore(context: Context) {

    private val prefs = context.getSharedPreferences("ghostping_permanent_v2", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_INITIALIZED = "initialized"
        private const val KEY_PRETTY_ID = "pretty_id"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_PRIV_HEX = "priv_hex"
        private const val KEY_AVATAR_B64 = "avatar_b64"
        private const val KEY_CONTACTS_JSON = "contacts_json"
    }

    fun isAccountCreated(): Boolean {
        return prefs.getBoolean(KEY_INITIALIZED, false) &&
            !prefs.getString(KEY_PRETTY_ID, null).isNullOrBlank() &&
            !prefs.getString(KEY_PRIV_HEX, null).isNullOrBlank()
    }

    fun loadPermanentIdentity(): UserIdentity? {
        if (!isAccountCreated()) return null
        val prettyId = prefs.getString(KEY_PRETTY_ID, null) ?: return null
        val privHex = prefs.getString(KEY_PRIV_HEX, null) ?: return null
        val keyPair = CryptoEngine.restoreKeyPair(privHex) ?: return null
        val name = prefs.getString(KEY_DISPLAY_NAME, null)?.ifBlank { prettyId.substringBefore("-") }
            ?: prettyId.substringBefore("-")
        val avatar = prefs.getString(KEY_AVATAR_B64, null)

        return UserIdentity(
            prettyId = prettyId,
            displayName = name,
            keyPair = keyPair,
            inboxTag = IdentityGenerator.inboxTagFor(prettyId),
            avatarBase64 = avatar
        )
    }

    fun savePermanentIdentity(identity: UserIdentity) {
        prefs.edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putString(KEY_PRETTY_ID, identity.prettyId)
            .putString(KEY_DISPLAY_NAME, identity.displayName)
            .putString(KEY_PRIV_HEX, identity.keyPair.privateKeyHex)
            .putString(KEY_AVATAR_B64, identity.avatarBase64)
            .apply()
    }

    fun updateDisplayName(name: String) {
        prefs.edit().putString(KEY_DISPLAY_NAME, name).apply()
    }

    fun updateAvatar(avatarBase64: String?) {
        prefs.edit().putString(KEY_AVATAR_B64, avatarBase64).apply()
    }

    fun saveContacts(contacts: List<SavedContact>) {
        val arr = JSONArray()
        contacts.forEach { c ->
            val obj = JSONObject()
                .put("id", c.peerId)
                .put("norm", c.normalizedId)
                .put("name", c.displayName)
            if (!c.avatarBase64.isNullOrBlank()) {
                obj.put("av", c.avatarBase64)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_CONTACTS_JSON, arr.toString()).apply()
    }

    fun loadContacts(): List<SavedContact> {
        val raw = prefs.getString(KEY_CONTACTS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<SavedContact>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val norm = obj.optString("norm")
                val name = obj.optString("name")
                val av = obj.optString("av").ifBlank { null }
                if (id.isNotBlank() && norm.isNotBlank()) {
                    list.add(SavedContact(id, norm, name.ifBlank { id.substringBefore("-") }, av))
                }
            }
            list
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun clearEverything() {
        prefs.edit().clear().apply()
    }
}
