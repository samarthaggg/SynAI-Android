package com.samartha.synai.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** API keys are encrypted with an Android Keystore AES-GCM key; they never leave the device. */
object Crypto {
    private const val ALIAS = "synai_api_keys"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(plain.toByteArray())
        return Base64.encodeToString(c.iv + ct, Base64.NO_WRAP)
    }

    fun decrypt(enc: String): String {
        if (enc.isEmpty()) return ""
        return runCatching {
            val raw = Base64.decode(enc, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw.copyOfRange(0, 12)))
            String(c.doFinal(raw, 12, raw.size - 12))
        }.getOrDefault("")
    }
}

class Store(ctx: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val connFile = File(ctx.filesDir, "connections.json")
    private val chatDir = File(ctx.filesDir, "chats").apply { mkdirs() }
    private val prefs = ctx.getSharedPreferences("synai", Context.MODE_PRIVATE)

    fun loadConnections(): List<Connection> = runCatching {
        json.decodeFromString<List<Connection>>(connFile.readText())
            .map { it.copy(apiKey = Crypto.decrypt(it.apiKey)) }
    }.getOrDefault(emptyList())

    fun saveConnections(list: List<Connection>) {
        connFile.writeText(json.encodeToString(list.map { it.copy(apiKey = Crypto.encrypt(it.apiKey)) }))
    }

    fun loadChats(): List<Conversation> =
        chatDir.listFiles()?.mapNotNull { f ->
            runCatching { json.decodeFromString<Conversation>(f.readText()) }.getOrNull()
        }?.sortedByDescending { it.updated } ?: emptyList()

    fun saveChat(c: Conversation) { File(chatDir, "${c.id}.json").writeText(json.encodeToString(c)) }
    fun deleteChat(id: String) { File(chatDir, "$id.json").delete() }

    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(v) = prefs.edit().putBoolean("onboarded", v).apply()

    var activeConnectionId: String?
        get() = prefs.getString("active", null)
        set(v) = prefs.edit().putString("active", v).apply()

    var modelPath: String?
        get() = prefs.getString("model_path", null)?.takeIf { File(it).exists() }
        set(v) = prefs.edit().putString("model_path", v).apply()

    var systemPrompt: String
        get() = prefs.getString("system_prompt", DEFAULT_PROMPT) ?: DEFAULT_PROMPT
        set(v) = prefs.edit().putString("system_prompt", v).apply()

    companion object {
        const val DEFAULT_PROMPT =
            "You are SynAI, a friendly, concise and accurate AI assistant. " +
                "Use Markdown for code blocks. If you are unsure, say so instead of guessing."
    }
}
