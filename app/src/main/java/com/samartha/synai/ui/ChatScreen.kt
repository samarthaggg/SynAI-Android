package com.samartha.synai.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samartha.synai.R
import com.samartha.synai.ads.BannerAd
import com.samartha.synai.data.Msg
import com.samartha.synai.data.Role
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(vm: AppViewModel) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surface) {
                DrawerContent(vm, close = { scope.launch { drawer.close() } })
            }
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = { ChatTopBar(vm, onMenu = { scope.launch { drawer.open() } }) }
        ) { pad ->
            Column(
                Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize()
            ) {
                MessageList(vm, Modifier.weight(1f))
                vm.status?.let {
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    }
                }
                vm.error?.let { ErrorCard(it) { vm.error = null } }
                BannerAd(Modifier.padding(top = 6.dp, bottom = 8.dp))
                Composer(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatTopBar(vm: AppViewModel, onMenu: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        navigationIcon = { IconButton(onMenu) { Icon(Icons.Default.Menu, "Menu") } },
        title = {
            Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable { menu = true }.padding(vertical = 4.dp, horizontal = 6.dp)) {
                Text("SynAI", style = TextStyle(brush = BrandBrush, fontWeight = FontWeight.Black, fontSize = 20.sp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        vm.active?.name ?: "No connection – tap to add",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    )
                    Icon(Icons.Default.ArrowDropDown, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            DropdownMenu(menu, { menu = false }) {
                vm.engines.forEach { e ->
                    DropdownMenuItem(
                        text = { Text(e.name) },
                        leadingIcon = { if (e.id == vm.active?.id) Icon(Icons.Default.Check, null) },
                        onClick = { vm.selectEngine(e.id); menu = false },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Add connection…") },
                    leadingIcon = { Icon(Icons.Default.Add, null) },
                    onClick = { menu = false; vm.go(Screen.Connections) },
                )
            }
        },
        actions = {
            IconButton({ vm.newChat() }) { Icon(Icons.Default.Edit, "New chat") }
            IconButton({ vm.go(Screen.Settings) }) { Icon(Icons.Default.Settings, "Settings") }
        },
    )
}

@Composable
private fun DrawerContent(vm: AppViewModel, close: () -> Unit) {
    Column(Modifier.fillMaxHeight().padding(16.dp)) {
        Text("SynAI", style = TextStyle(brush = BrandBrush, fontWeight = FontWeight.Black, fontSize = 26.sp))
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { vm.newChat(); close() },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        ) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("New chat") }
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(vm.chats, key = { it.id }) { c ->
                val selected = c.id == vm.currentId
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .clickable { vm.openChat(c.id); close() }.padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (c.agent) Icon(Icons.Default.SmartToy, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                    if (c.agent) Spacer(Modifier.width(6.dp))
                    Text(c.title, Modifier.weight(1f).padding(vertical = 12.dp), maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                    IconButton({ vm.deleteChat(c.id) }) { Icon(Icons.Default.Delete, "Delete", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        TextButton({ vm.go(Screen.Settings); close() }, Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Settings, null); Spacer(Modifier.width(8.dp)); Text("Settings", Modifier.weight(1f)); 
        }
    }
}

@Composable
private fun MessageList(vm: AppViewModel, modifier: Modifier) {
    val msgs = vm.current?.messages.orEmpty()
    val state = rememberLazyListState()
    LaunchedEffect(msgs.size) { state.animateScrollToItem(0) }
    if (msgs.isEmpty() && !vm.busy) {
        EmptyState(vm, modifier)
        return
    }
    LazyColumn(modifier.fillMaxWidth(), state = state, reverseLayout = true, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        vm.streaming?.let { s -> item(key = "streaming") { StreamingBubble(s) } }
        items(msgs.asReversed(), key = { it.id }) { m -> MessageItem(m) }
    }
}

@Composable
private fun EmptyState(vm: AppViewModel, modifier: Modifier) {
    val suggestions = if (vm.agentMode)
        listOf("Research the latest news on electric cars and summarise it", "What's 18% of 2,450 plus 12 squared?", "Save a note: buy milk and call mom", "What's my phone's battery level?")
    else
        listOf("Explain quantum computing like I'm 12", "Write a polite email asking for a deadline extension", "Give me a 3-day workout plan", "Help me debug a Kotlin coroutine")
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(BrandBrush), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.AutoAwesome, null, Modifier.size(36.dp), tint = Color.White)
        }
        Spacer(Modifier.height(16.dp))
        Text(if (vm.agentMode) "Agent mode" else "What can I help with?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            if (vm.agentMode) "I can search the web, read pages, calculate and keep notes." else "Bring your own AI – or run one on your phone.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(20.dp))
        suggestions.forEach { s ->
            Surface(
                onClick = { vm.send(s) }, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) { Text(s, Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun MessageItem(m: Msg) {
    when (m.role) {
        Role.USER -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(
                Modifier.widthIn(max = 320.dp)
                    .background(BubbleBrush, RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp)).padding(horizontal = 14.dp, vertical = 10.dp)
            ) { SelectionContainer { Text(m.text, color = Color.White) } }
        }
        Role.TOOL -> ToolCard(m)
        Role.ASSISTANT -> AssistantBubble(m.text, actions = true)
    }
}

@Composable
private fun ToolCard(m: Msg) {
    var open by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), onClick = { open = !open },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Build, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.width(8.dp))
                Text("Used ${m.toolName}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, Modifier.size(18.dp))
            }
            Text(
                if (open) m.text else m.text.take(110).replace('\n', ' ') + if (m.text.length > 110) "…" else "",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun StreamingBubble(text: String) {
    if (text.contains("<tool>")) AssistantShell { Text("Using a tool…", color = MaterialTheme.colorScheme.secondary) }
    else if (text.isEmpty()) AssistantShell { TypingDots() }
    else AssistantBubble(text, actions = false)
}

@Composable
private fun AssistantShell(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(BrandBrush), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.AutoAwesome, null, Modifier.size(16.dp), tint = Color.White)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun AssistantBubble(text: String, actions: Boolean) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    AssistantShell {
        SelectionContainer { Column { Markdown(text) } }
        if (actions) Row {
            IconButton({ clip.setText(AnnotatedString(text)) }, Modifier.size(32.dp)) {
                Icon(Icons.Default.ContentCopy, "Copy", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton({ reportMessage(ctx, text) }, Modifier.size(32.dp)) {
                Icon(Icons.Default.Flag, "Report response", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Google Play's AI-generated-content policy requires an in-app way to report offensive output. */
private fun reportMessage(ctx: Context, text: String) {
    val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(ctx.getString(R.string.support_email)))
        putExtra(Intent.EXTRA_SUBJECT, "Report AI response – ${ctx.getString(R.string.app_name)}")
        putExtra(Intent.EXTRA_TEXT, "What was wrong with this response?\n\n\n---\n${text.take(1500)}")
    }
    runCatching { ctx.startActivity(Intent.createChooser(i, "Report via").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun TypingDots() {
    val t = rememberInfiniteTransition(label = "dots")
    Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { i ->
            val a by t.animateFloat(0.2f, 1f, infiniteRepeatable(tween(600, delayMillis = i * 150), RepeatMode.Reverse), label = "d$i")
            Box(Modifier.size(8.dp).alpha(a).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
    }
}

// ---------- tiny Markdown renderer: code fences, **bold**, `code`, # headings, - bullets ----------

@Composable
private fun Markdown(text: String) {
    val parts = text.split("```")
    parts.forEachIndexed { idx, part ->
        if (idx % 2 == 1) CodeBlock(part.substringAfter('\n', part).trimEnd())
        else if (part.isNotBlank()) {
            val cleaned = part.trim('\n').lines().joinToString("\n") { l ->
                val t = l.trimStart()
                when {
                    t.startsWith("#") -> "**" + t.trimStart('#').trim() + "**"
                    t.startsWith("- ") || t.startsWith("* ") -> "•  " + t.drop(2)
                    else -> l
                }
            }
            Text(inlineMd(cleaned, MaterialTheme.colorScheme.surfaceVariant), style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp))
        }
    }
}

private val inlineRe = Regex("(\\*\\*[^*]+\\*\\*)|(`[^`]+`)")

private fun inlineMd(text: String, codeBg: Color): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in inlineRe.findAll(text)) {
        append(text.substring(last, m.range.first))
        val t = m.value
        if (t.startsWith("**")) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(t.removeSurrounding("**")) }
        else withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) { append(t.removeSurrounding("`")) }
        last = m.range.last + 1
    }
    append(text.substring(last))
}

@Composable
private fun CodeBlock(code: String) {
    val clip = LocalClipboardManager.current
    Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF05050B), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Box {
            Text(
                code, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = Color(0xFFD7E3FF),
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 40.dp, top = 12.dp, bottom = 12.dp),
            )
            IconButton({ clip.setText(AnnotatedString(code)) }, Modifier.align(Alignment.TopEnd).size(36.dp)) {
                Icon(Icons.Default.ContentCopy, "Copy code", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ErrorCard(msg: String, dismiss: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.error.copy(alpha = 0.15f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(msg.take(300), Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            IconButton(dismiss) { Icon(Icons.Default.Close, "Dismiss", tint = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun Composer(vm: AppViewModel) {
    var text by rememberSaveable { mutableStateOf("") }
    Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
            item {
                FilterChip(!vm.agentMode, { vm.agentMode = false }, { Text("Chat") },
                    leadingIcon = { Icon(Icons.Default.Chat, null, Modifier.size(16.dp)) })
            }
            item {
                FilterChip(vm.agentMode, { vm.agentMode = true }, { Text("Agent") },
                    leadingIcon = { Icon(Icons.Default.SmartToy, null, Modifier.size(16.dp)) })
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            TextField(
                value = text, onValueChange = { text = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(if (vm.agentMode) "Give the agent a task…" else "Message SynAI…") },
                maxLines = 5, shape = RoundedCornerShape(26.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(if (vm.busy) Brush_stop else BrandBrush)
                    .clickable {
                        if (vm.busy) vm.stop()
                        else if (text.isNotBlank()) { vm.send(text); text = "" }
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(if (vm.busy) Icons.Default.Stop else Icons.AutoMirrored.Filled.Send, "Send", tint = Color.White) }
        }
    }
}

private val Brush_stop = androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFFF6B7A), Color(0xFFFF9A6B)))
