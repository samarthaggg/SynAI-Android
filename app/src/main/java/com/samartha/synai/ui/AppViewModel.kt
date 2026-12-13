package com.samartha.synai.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.samartha.synai.agent.Agent
import com.samartha.synai.data.*
import com.samartha.synai.llm.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

sealed interface Screen {
    data object Onboarding : Screen
    data object Chat : Screen
    data object Settings : Screen
    data object Connections : Screen
    data object OnDevice : Screen
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val llm = LlmClient()
    private val device = OnDeviceEngine(app)

    var screen by mutableStateOf<Screen>(if (store.onboarded) Screen.Chat else Screen.Onboarding); private set
    var connections by mutableStateOf(store.loadConnections()); private set
    var chats by mutableStateOf(store.loadChats()); private set
    var currentId by mutableStateOf<String?>(null); private set
    var activeId by mutableStateOf(store.activeConnectionId); private set
    var agentMode by mutableStateOf(false)
    var busy by mutableStateOf(false); private set
    var streaming by mutableStateOf<String?>(null); private set
    var status by mutableStateOf<String?>(null); private set
    var error by mutableStateOf<String?>(null)
    var modelPath by mutableStateOf(store.modelPath); private set
    var transfer by mutableStateOf<Float?>(null); private set // 0..1, -1 = unknown size
    var editing by mutableStateOf<Connection?>(null)
    var editingIsNew by mutableStateOf(false)
    var systemPrompt by mutableStateOf(store.systemPrompt); private set

    /** Hook used by MainActivity to show an interstitial after a finished reply. */
    var onReplyDone: (() -> Unit)? = null
    private var job: Job? = null

    val engines: List<Connection>
        get() = connections + listOfNotNull(modelPath?.let {
            Connection(id = ON_DEVICE_ID, name = "On-device · " + File(it).nameWithoutExtension.take(22), type = ProviderType.ON_DEVICE)
        })
    val active: Connection? get() = engines.firstOrNull { it.id == activeId } ?: engines.firstOrNull()
    val current: Conversation? get() = chats.firstOrNull { it.id == currentId }

    // ---------- navigation ----------
    fun go(s: Screen) { screen = s }
    fun back() {
        if (editing != null) { editing = null; return }
        screen = when (screen) {
            Screen.Connections, Screen.OnDevice -> Screen.Settings
            Screen.Settings -> Screen.Chat
            else -> screen
        }
    }
    fun finishOnboarding() { store.onboarded = true; screen = if (engines.isEmpty()) Screen.Connections else Screen.Chat
        if (engines.isEmpty()) { editing = Connection(name = "", baseUrl = ""); editingIsNew = true } }

    // ---------- chats ----------
    fun newChat() { currentId = null; error = null }
    fun openChat(id: String) { currentId = id; error = null; agentMode = current?.agent ?: false }
    fun deleteChat(id: String) {
        store.deleteChat(id); chats = chats.filterNot { it.id == id }
        if (currentId == id) currentId = null
    }
    private fun upsert(c: Conversation) {
        store.saveChat(c)
        chats = (listOf(c) + chats.filterNot { it.id == c.id }).sortedByDescending { it.updated }
    }

    // ---------- connections ----------
    fun selectEngine(id: String) { activeId = id; store.activeConnectionId = id }
    fun saveConnection(c: Connection) {
        connections = if (connections.any { it.id == c.id }) connections.map { if (it.id == c.id) c else it } else connections + c
        store.saveConnections(connections)
        if (activeId == null || editingIsNew) selectEngine(c.id)
        editing = null
    }
    fun deleteConnection(id: String) {
        connections = connections.filterNot { it.id == id }; store.saveConnections(connections)
        if (activeId == id) { activeId = null; store.activeConnectionId = null }
    }
    suspend fun testConnection(c: Connection) = llm.test(c)
    suspend fun fetchModels(c: Connection) = llm.listModels(c)
    fun updatePrompt(s: String) { systemPrompt = s; store.systemPrompt = s }

    // ---------- on-device model ----------
    fun importModel(uri: Uri) = transferJob { ModelFiles.import(getApplication(), uri) { transfer = it } }
    fun downloadModel(url: String, token: String) = transferJob { ModelFiles.download(getApplication(), url.trim(), token) { transfer = it } }
    private fun transferJob(block: suspend () -> File) {
        error = null; transfer = 0f
        job = viewModelScope.launch {
            try {
                device.release()
                val f = block()
                store.modelPath = f.absolutePath; modelPath = f.absolutePath
                selectEngine(ON_DEVICE_ID)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Failed" }
            finally { transfer = null }
        }
    }
    fun cancelTransfer() { job?.cancel(); transfer = null }
    fun removeModel() {
        device.release(); ModelFiles.delete(getApplication())
        store.modelPath = null; modelPath = null
        if (activeId == ON_DEVICE_ID) { activeId = null; store.activeConnectionId = null }
    }

    // ---------- sending ----------
    fun send(text: String) {
        val conn = active
        if (busy || text.isBlank()) return
        if (conn == null) { error = "Add an AI connection first (Settings → Connections)."; return }
        val base = current ?: Conversation()
        val convo = base.copy(
            agent = agentMode,
            title = if (base.messages.isEmpty()) text.trim().take(40) else base.title,
            messages = base.messages + Msg(role = Role.USER, text = text.trim()),
            updated = System.currentTimeMillis(),
        )
        currentId = convo.id
        upsert(convo)
        job = viewModelScope.launch { runTurn(conn, convo) }
    }

    fun stop() { job?.cancel() }

    private suspend fun runTurn(conn: Connection, start: Conversation) {
        var convo = start
        val maxSteps = if (convo.agent) 6 else 1
        busy = true; error = null
        try {
            var step = 0
            while (step < maxSteps) {
                step++
                status = if (step > 1) "Thinking…" else null
                val reply = generate(conn, buildTurns(convo)).trim()
                val call = if (convo.agent) Agent.parse(reply) else null
                if (call != null && step < maxSteps) {
                    status = "Using ${call.name}…"
                    val result = Agent.run(getApplication(), call)
                    convo = convo.copy(
                        messages = convo.messages + Msg(role = Role.TOOL, text = result.take(4000), toolName = call.name, toolArgs = call.args.toString()),
                        updated = System.currentTimeMillis(),
                    )
                    upsert(convo)
                } else {
                    val text = reply.replace(Agent.toolStripRe, "").trim().ifEmpty { reply.ifEmpty { "(no response)" } }
                    convo = convo.copy(messages = convo.messages + Msg(role = Role.ASSISTANT, text = text), updated = System.currentTimeMillis())
                    upsert(convo)
                    onReplyDone?.invoke()
                    break
                }
            }
        } catch (e: CancellationException) {
            streaming?.takeIf { it.isNotBlank() && !it.contains("<tool>") }?.let {
                upsert(convo.copy(messages = convo.messages + Msg(role = Role.ASSISTANT, text = it)))
            }
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
        } finally {
            busy = false; status = null; streaming = null
        }
    }

    private suspend fun generate(conn: Connection, turns: List<ChatTurn>): String {
        val sb = StringBuilder()
        streaming = ""
        val flow = if (conn.type == ProviderType.ON_DEVICE)
            device.stream(modelPath ?: throw IllegalStateException("No on-device model installed"), turns)
        else llm.stream(conn, turns)
        flow.collect { sb.append(it); streaming = sb.toString() }
        return sb.toString()
    }

    private fun buildTurns(c: Conversation): List<ChatTurn> {
        val sys = if (c.agent) Agent.systemPrompt(systemPrompt) else systemPrompt
        val out = mutableListOf(ChatTurn("system", sys))
        for (m in c.messages) when (m.role) {
            Role.USER -> out += ChatTurn("user", m.text)
            Role.ASSISTANT -> out += ChatTurn("assistant", m.text)
            Role.TOOL -> {
                out += ChatTurn("assistant", "<tool>{\"name\":\"${m.toolName}\",\"args\":${m.toolArgs ?: "{}"}}</tool>")
                out += ChatTurn("user", "Tool result for ${m.toolName}:\n${m.text}\n\nContinue.")
            }
        }
        return listOf(out.first()) + out.drop(1).takeLast(30)
    }

    override fun onCleared() { device.release() }
}
