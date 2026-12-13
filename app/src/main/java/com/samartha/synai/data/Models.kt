package com.samartha.synai.data

import kotlinx.serialization.Serializable
import java.util.UUID

enum class ProviderType(val label: String) {
    OPENAI("OpenAI-compatible"),
    ANTHROPIC("Anthropic"),
    ON_DEVICE("On-device")
}

enum class Role { USER, ASSISTANT, TOOL }

const val ON_DEVICE_ID = "on-device"

@Serializable
data class Connection(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: ProviderType = ProviderType.OPENAI,
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
    val temperature: Float = 0.7f,
)

@Serializable
data class Msg(
    val id: String = UUID.randomUUID().toString(),
    val role: Role,
    val text: String,
    val toolName: String? = null,
    val toolArgs: String? = null,
    val time: Long = System.currentTimeMillis(),
)

@Serializable
data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New chat",
    val agent: Boolean = false,
    val messages: List<Msg> = emptyList(),
    val updated: Long = System.currentTimeMillis(),
)

data class Preset(val name: String, val type: ProviderType, val url: String, val model: String)

val PRESETS = listOf(
    Preset("OpenAI", ProviderType.OPENAI, "https://api.openai.com/v1", "gpt-4o-mini"),
    Preset("OpenRouter", ProviderType.OPENAI, "https://openrouter.ai/api/v1", ""),
    Preset("Groq", ProviderType.OPENAI, "https://api.groq.com/openai/v1", ""),
    Preset("Gemini", ProviderType.OPENAI, "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.0-flash"),
    Preset("DeepSeek", ProviderType.OPENAI, "https://api.deepseek.com/v1", "deepseek-chat"),
    Preset("Anthropic", ProviderType.ANTHROPIC, "https://api.anthropic.com", ""),
    Preset("Ollama (LAN)", ProviderType.OPENAI, "http://192.168.1.10:11434/v1", ""),
    Preset("LM Studio (LAN)", ProviderType.OPENAI, "http://192.168.1.10:1234/v1", ""),
    Preset("Custom", ProviderType.OPENAI, "", ""),
)
