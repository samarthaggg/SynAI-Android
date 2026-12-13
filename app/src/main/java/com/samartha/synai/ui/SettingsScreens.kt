package com.samartha.synai.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.samartha.synai.BuildConfig
import com.samartha.synai.R
import com.samartha.synai.ads.ConsentGate
import com.samartha.synai.data.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreenScaffold(title: String, onBack: () -> Unit, fab: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = { fab?.invoke() },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().imePadding(), content = content)
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel, consent: ConsentGate) {
    val ctx = LocalContext.current
    ScreenScaffold("Settings", vm::back) {
        SettingsRow(Icons.Default.Key, "AI connections", "${vm.connections.size} configured – API keys & custom endpoints") { vm.go(Screen.Connections) }
        SettingsRow(Icons.Default.PhoneAndroid, "On-device model", if (vm.modelPath != null) "Installed – runs offline" else "Download a small model to run offline") { vm.go(Screen.OnDevice) }
        Spacer(Modifier.height(12.dp))
        Text("System prompt", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
        OutlinedTextField(
            value = vm.systemPrompt, onValueChange = vm::updatePrompt,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp), minLines = 3, maxLines = 8, shape = RoundedCornerShape(14.dp),
        )
        TextButton({ vm.updatePrompt(Store.DEFAULT_PROMPT) }) { Text("Reset to default") }
        Spacer(Modifier.height(8.dp))
        if (consent.privacyOptionsRequired)
            SettingsRow(Icons.Default.PrivacyTip, "Ad privacy choices", "Review your consent for personalised ads") { consent.showPrivacyOptions() }
        SettingsRow(Icons.Default.Policy, "Privacy policy", "Opens in your browser") {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ctx.getString(R.string.privacy_url)))) }
        }
        SettingsRow(Icons.Default.Info, "About", "SynAI v${BuildConfig.VERSION_NAME} · Keys are stored encrypted on this device only") {}
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------- Connections

@Composable
fun ConnectionsScreen(vm: AppViewModel) {
    val editing = vm.editing
    if (editing != null) {
        ConnectionEditor(vm, editing, vm.editingIsNew)
        return
    }
    ScreenScaffold(
        "AI connections", vm::back,
        fab = {
            ExtendedFloatingActionButton(
                onClick = { vm.editingIsNew = true; vm.editing = Connection(name = "", baseUrl = "") },
                icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add") },
                containerColor = MaterialTheme.colorScheme.primary,
            )
        },
    ) {
        if (vm.connections.isEmpty()) {
            Text(
                "Add any endpoint that speaks the OpenAI chat format (OpenAI, Gemini, Groq, OpenRouter, DeepSeek, Ollama, LM Studio, vLLM…) or Anthropic's API. You only need a URL, a model name and – for cloud services – an API key.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp),
            )
        }
        vm.connections.forEach { c ->
            Surface(
                shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (c.id == vm.active?.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
            ) {
                Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium)
                        Text("${c.model.ifBlank { "no model set" }} · ${c.type.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(c.baseUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    IconButton({ vm.editingIsNew = false; vm.editing = c }) { Icon(Icons.Default.Edit, "Edit") }
                    IconButton({ vm.deleteConnection(c.id) }) { Icon(Icons.Default.Delete, "Delete") }
                }
            }
        }
        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun ConnectionEditor(vm: AppViewModel, initial: Connection, isNew: Boolean) {
    var c by remember(initial.id) { mutableStateOf(initial) }
    var showKey by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var pickModel by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    ScreenScaffold(if (isNew) "New connection" else "Edit connection", vm::back) {
        if (isNew) {
            Text("Quick start", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                items(PRESETS) { p ->
                    AssistChip(onClick = { c = c.copy(name = if (p.name == "Custom") "" else p.name, type = p.type, baseUrl = p.url, model = p.model) }, label = { Text(p.name) })
                }
            }
        }
        Field("Name", c.name, "e.g. My GPT") { c = c.copy(name = it) }
        Text("API style", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(ProviderType.OPENAI, ProviderType.ANTHROPIC).forEach { t ->
                FilterChip(c.type == t, { c = c.copy(type = t) }, { Text(t.label) })
            }
        }
        Field("Endpoint URL", c.baseUrl, "https://api.openai.com/v1", keyboard = KeyboardType.Uri) { c = c.copy(baseUrl = it.trim()) }
        Field(
            "API key (optional for local servers)", c.apiKey, "sk-…",
            visual = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailing = { IconButton({ showKey = !showKey }) { Icon(if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility, null) } },
        ) { c = c.copy(apiKey = it.trim()) }
        Field("Model", c.model, "gpt-4o-mini") { c = c.copy(model = it.trim()) }

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = {
                    loading = true; note = null
                    scope.launch {
                        vm.fetchModels(c).onSuccess { models = it; pickModel = it.isNotEmpty(); note = "Found ${it.size} models" }
                            .onFailure { note = "✗ ${it.message?.take(160)}" }
                        loading = false
                    }
                },
                enabled = c.baseUrl.isNotBlank() && !loading,
            ) { Text("Fetch models") }
            Box {
                DropdownMenu(pickModel, { pickModel = false }) {
                    models.take(60).forEach { m -> DropdownMenuItem(text = { Text(m) }, onClick = { c = c.copy(model = m); pickModel = false }) }
                }
            }
            if (loading) CircularProgressIndicator(Modifier.padding(start = 12.dp).size(20.dp), strokeWidth = 2.dp)
        }

        Text("Creativity: ${"%.1f".format(c.temperature)}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
        Slider(c.temperature, { c = c.copy(temperature = it) }, valueRange = 0f..1.5f)

        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.startsWith("✗")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(vertical = 4.dp)) }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = {
                    loading = true; note = "Testing…"
                    scope.launch {
                        vm.testConnection(c).onSuccess { note = "✓ Connected – model replied: $it" }.onFailure { note = "✗ ${it.message?.take(200)}" }
                        loading = false
                    }
                },
                enabled = c.baseUrl.isNotBlank() && c.model.isNotBlank() && !loading,
                modifier = Modifier.weight(1f),
            ) { Text("Test") }
            Button(
                onClick = { vm.saveConnection(c.copy(name = c.name.ifBlank { "My AI" })) },
                enabled = c.baseUrl.isNotBlank() && c.model.isNotBlank(),
                modifier = Modifier.weight(1f),
            ) { Text("Save") }
        }
        Text(
            "Your API key is encrypted with the Android Keystore and sent only to the endpoint above.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
        )
    }
}

@Composable
private fun Field(
    label: String, value: String, hint: String = "", keyboard: KeyboardType = KeyboardType.Text,
    visual: VisualTransformation = VisualTransformation.None, trailing: @Composable (() -> Unit)? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, placeholder = { Text(hint) },
        singleLine = true, visualTransformation = visual, trailingIcon = trailing, shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
    )
}

// ---------------------------------------------------------------- On-device model

@Composable
fun OnDeviceScreen(vm: AppViewModel) {
    var url by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importModel) }

    ScreenScaffold("On-device model", vm::back) {
        Text(
            "Run a small language model entirely on this phone – private, free and works offline. Use a MediaPipe “.task” model (Gemma-family works best). Models are large (≈0.5–4 GB), so use Wi-Fi and make sure you have free storage.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp),
        )
        vm.modelPath?.let { p ->
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Model installed", style = MaterialTheme.typography.titleMedium)
                        Text(p.substringAfterLast('/'), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(vm::removeModel) { Text("Remove") }
                }
            }
        }
        vm.transfer?.let { t ->
            Spacer(Modifier.height(12.dp))
            if (t >= 0f) LinearProgressIndicator(progress = { t }, modifier = Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (t >= 0f) "${(t * 100).toInt()}%" else "Working…", Modifier.weight(1f))
                TextButton(vm::cancelTransfer) { Text("Cancel") }
            }
        }
        vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp)) }

        Spacer(Modifier.height(16.dp))
        Button({ picker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp), enabled = vm.transfer == null) {
            Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(8.dp)); Text("Pick a model file from storage")
        }
        Spacer(Modifier.height(20.dp))
        Text("…or download from a direct link", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
        Field("Model URL (.task)", url, "https://…/gemma-….task", KeyboardType.Uri) { url = it }
        Field("Access token (optional, e.g. Hugging Face)", token, "hf_…", visual = PasswordVisualTransformation()) { token = it }
        OutlinedButton(
            { vm.downloadModel(url, token) }, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = url.startsWith("http") && vm.transfer == null,
        ) { Icon(Icons.Default.Download, null); Spacer(Modifier.width(8.dp)); Text("Download") }
        Text(
            "Many models (e.g. Gemma) require you to accept their licence on the model host before downloading. Responses from small models can be less accurate; Agent mode works best with larger cloud models.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp),
        )
    }
}
