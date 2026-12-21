package com.example.peddelkey

import android.content.ClipboardManager
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

private enum class TopPanelMode { WAVE_VOICE, TRANSLATOR, CLIPBOARD }

class PeddelInputMethodService : InputMethodService(), LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val clipboardStore = ClipboardHistoryStore()
    private var shiftEnabled = mutableStateOf(false)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        pullCurrentClipboard()
    }

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }

    private fun pullCurrentClipboard() {
        val cm = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val item = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        if (!item.isNullOrBlank()) {
            clipboardStore.add(item)
        }
    }

    override fun onCreateInputView(): View {
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@PeddelInputMethodService)
            setViewTreeSavedStateRegistryOwner(this@PeddelInputMethodService)
            setContent {
                PeddelKeyboardUI(
                    onCommitText = { currentInputConnection?.commitText(it, 1) },
                    onBackspace = { currentInputConnection?.deleteSurroundingText(1, 0) },
                    onEnter = { currentInputConnection?.sendKeyEvent(
                        android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_ENTER)
                    ) },
                    onOpenSettings = {
                        val intent = Intent(this@PeddelInputMethodService, SettingsActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(intent)
                    },
                    clipboardStore = clipboardStore,
                    onRefreshClipboard = { pullCurrentClipboard() }
                )
            }
        }
        return view
    }
}

@Composable
private fun PeddelKeyboardUI(
    onCommitText: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onOpenSettings: () -> Unit,
    clipboardStore: ClipboardHistoryStore,
    onRefreshClipboard: () -> Unit
) {
    var mode by remember { mutableStateOf(TopPanelMode.WAVE_VOICE) }
    var recording by remember { mutableStateOf(false) }
    var isUpper by remember { mutableStateOf(false) }
    var fromLang by remember { mutableStateOf("DE") }
    var toLang by remember { mutableStateOf("EN") }
    var clipTick by remember { mutableIntStateOf(0) }

    val rows = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("z", "x", "c", "v", "b", "n", "m")
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF101113), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    when (mode) {
                        TopPanelMode.WAVE_VOICE -> BlueWaveBar(
                            recording = recording,
                            onClick = {
                                recording = !recording
                                if (!recording) {
                                    // Platzhalter bis Live-API-Antwort integriert ist
                                    onCommitText("")
                                }
                            }
                        )
                        TopPanelMode.TRANSLATOR -> TranslatorBar(
                            fromLang = fromLang,
                            toLang = toLang,
                            onSwap = {
                                val temp = fromLang
                                fromLang = toLang
                                toLang = temp
                            },
                            onClose = { mode = TopPanelMode.WAVE_VOICE }
                        )
                        TopPanelMode.CLIPBOARD -> ClipboardPanel(
                            items = remember(clipTick) { clipboardStore.visibleItems() },
                            onInsert = { onCommitText(it) },
                            onTogglePin = { id ->
                                clipboardStore.togglePin(id)
                                clipTick++
                            },
                            onClose = { mode = TopPanelMode.WAVE_VOICE }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF282A2E))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(onClick = {
                        mode = if (mode == TopPanelMode.TRANSLATOR) TopPanelMode.WAVE_VOICE else TopPanelMode.TRANSLATOR
                    }) {
                        Icon(Icons.Outlined.Translate, contentDescription = "Übersetzer", tint = Color.White)
                    }
                    IconButton(onClick = {
                        onRefreshClipboard()
                        clipTick++
                        mode = if (mode == TopPanelMode.CLIPBOARD) TopPanelMode.WAVE_VOICE else TopPanelMode.CLIPBOARD
                    }) {
                        Icon(Icons.Outlined.ContentPaste, contentDescription = "Zwischenablage", tint = Color.White)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Optionen", tint = Color.White)
                    }
                }
            }

            rows.forEachIndexed { rowIndex, keys ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
                ) {
                    if (rowIndex == 2) {
                        KeyCap(
                            label = "⇧",
                            modifier = Modifier.weight(1.4f),
                            containerColor = if (isUpper) Color(0xFF4A6FA5) else Color(0xFF2A2C30),
                            onClick = { isUpper = !isUpper }
                        )
                    }
                    keys.forEach { key ->
                        val text = if (isUpper) key.uppercase() else key
                        KeyCap(
                            label = text,
                            modifier = Modifier.weight(1f),
                            onClick = { onCommitText(text) }
                        )
                    }
                    if (rowIndex == 2) {
                        KeyCap(
                            label = "⌫",
                            modifier = Modifier.weight(1.4f),
                            containerColor = Color(0xFF2A2C30),
                            onClick = onBackspace
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                KeyCap(label = "?123", modifier = Modifier.weight(1.3f), containerColor = Color(0xFF2A2C30)) {
                    onCommitText("1")
                }
                KeyCap(label = "Leertaste", modifier = Modifier.weight(4.2f)) {
                    onCommitText(" ")
                }
                KeyCap(
                    label = "↵",
                    modifier = Modifier.weight(1.3f),
                    containerColor = Color(0xFF3A6EA5),
                    onClick = onEnter
                )
            }
        }
    }
}

@Composable
private fun BlueWaveBar(recording: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (recording) 650 else 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "phase"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(Color(0xFF2E5B9A), Color(0xFF6B9FD4), Color(0xFF9BC2E6))
                )
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = if (recording) "Hört zu… KI bereinigt Versprecher" else "AI Voice (tippen)",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TranslatorBar(fromLang: String, toLang: String, onSwap: () -> Unit, onClose: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xFF1F3A5F))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text("$fromLang → $toLang", color = Color.White, fontWeight = FontWeight.SemiBold)
        Row {
            TextButton(onClick = onSwap) { Text("Tauschen", color = Color(0xFFBDD7F5)) }
            TextButton(onClick = onClose) { Text("Fertig", color = Color.White) }
        }
    }
}

@Composable
private fun ClipboardPanel(
    items: List<ClipEntry>,
    onInsert: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp, max = 140.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF1E2025))
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Letzte 10 Min. (lang drücken = Pin)", color = Color(0xFFBFC4CC), fontSize = 12.sp)
            TextButton(onClick = onClose, contentPadding = PaddingValues(0.dp)) {
                Text("Zu", color = Color.White, fontSize = 12.sp)
            }
        }
        if (items.isEmpty()) {
            Text("Noch keine Kopien.", color = Color(0xFF7D838D), fontSize = 12.sp)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(items, key = { it.id }) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (entry.pinned) Color(0xFF2B3F59) else Color(0xFF2A2D34))
                            .pointerInput(entry.id) {
                                detectTapGestures(
                                    onTap = { onInsert(entry.text) },
                                    onLongPress = { onTogglePin(entry.id) }
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = entry.text,
                            color = Color.White,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (entry.pinned) {
                            Text("PIN", color = Color(0xFF9BC2E6), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyCap(
    label: String,
    modifier: Modifier = Modifier,
    containerColor: Color = Color(0xFF33363B),
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    }
}
