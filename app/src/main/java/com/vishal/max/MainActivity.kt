package com.vishal.max

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.sin

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaxAssistantScreen()
        }
    }
}

@Composable
fun MaxAssistantScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { MaxPrefs(context) }

    var accentColor by remember {
        mutableStateOf(parseColorSafely(prefs.themeColorHex))
    }
    var isSpeaking by remember { mutableStateOf(false) }
    var isThinking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Tap the mic to start") }
    var replyText by remember { mutableStateOf("") }

    var bubbleActive by remember { mutableStateOf(prefs.isBubbleEnabled) }
    var screenReading by remember { mutableStateOf(prefs.isScreenReadingEnabled) }
    var screenControl by remember { mutableStateOf(prefs.isScreenControlEnabled) }
    var callAssistant by remember { mutableStateOf(prefs.isCallAssistantEnabled) }
    var notificationAccess by remember { mutableStateOf(prefs.isNotificationAccessEnabled) }

    var menuExpanded by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showColorDialog by remember { mutableStateOf(false) }

    val voicePlayer = remember {
        CartesiaVoicePlayer(
            context = context,
            prefs = prefs,
            onSpeakingChanged = { speaking ->
                isSpeaking = speaking
                if (speaking) {
                    statusText = "Speaking..."
                } else if (!isThinking) {
                    statusText = "Tap the mic to start"
                }
            }
        )
    }

    val brain = remember { GroqBrain(prefs) }

    DisposableEffect(Unit) {
        onDispose {
            voicePlayer.stopPlayback()
        }
    }

    fun handleUserSpeech(spoken: String) {
        val clean = spoken.trim()
        if (clean.isEmpty()) {
            statusText = "Tap the mic to start"
            return
        }

        if (prefs.isScreenControlEnabled) {
            when {
                clean.lowercase(Locale.getDefault()).contains("scroll down") ||
                    clean.contains("neeche") -> {
                    MaxAccessibilityService.scrollDown()
                }
            }
        }

        isThinking = true
        statusText = "Thinking..."

        scope.launch {
            val screenCtx = if (prefs.isScreenReadingEnabled) {
                MaxAccessibilityService.getCurrentScreenText()
            } else {
                ""
            }
            val answer = brain.ask(clean, screenCtx)
            replyText = answer
            isThinking = false
            voicePlayer.speak(answer) {
                isSpeaking = false
                statusText = "Tap the mic to start"
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == ComponentActivity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val text = matches?.firstOrNull().orEmpty()
            handleUserSpeech(text)
        } else {
            statusText = "Tap the mic to start"
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            statusText = "Listening..."
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            }
            speechLauncher.launch(intent)
        }
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(context)) {
            FloatingBubbleService.startBubble(context)
            bubbleActive = true
        }
    }

    fun startMicFlow() {
        if (isSpeaking) {
            voicePlayer.stopPlayback()
            isSpeaking = false
            statusText = "Tap the mic to start"
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            statusText = "Listening..."
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            }
            speechLauncher.launch(intent)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun toggleBubble(enable: Boolean) {
        if (enable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
                overlayPermissionLauncher.launch(intent)
            } else {
                FloatingBubbleService.startBubble(context)
                bubbleActive = true
            }
        } else {
            FloatingBubbleService.stopBubble(context)
            bubbleActive = false
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "max_motion")
    val motionPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSpeaking) 450 else 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "motion_phase"
    )
    val ringScale by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = if (isSpeaking) 1.07f else 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSpeaking) 420 else 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring_scale"
    )

    val characterBitmap = remember {
        val resId = context.resources.getIdentifier("max_character", "drawable", context.packageName)
        if (resId != 0) BitmapFactory.decodeResource(context.resources, resId)?.asImageBitmap() else null
    }

    val bodyOffsetY = if (isSpeaking) {
        (sin(motionPhase.toDouble()) * 5.0).toFloat()
    } else {
        (sin(motionPhase.toDouble()) * 2.0).toFloat()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF020B14),
                        Color(0xFF041729),
                        Color(0xFF020A12)
                    )
                )
            )
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar: Profile Icon | Glowing Max Badge | Three Dots Menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF0A1D2E),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier.size(44.dp)
                ) {
                    IconButton(onClick = { showProfileDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.PersonOutline,
                            contentDescription = "Profile",
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF071A2B),
                    border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.85f)),
                    shadowElevation = 8.dp
                ) {
                    Text(
                        text = "Max",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 34.dp, vertical = 8.dp)
                    )
                }

                Box {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0A1D2E),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                        modifier = Modifier.size(44.dp)
                    ) {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Menu",
                                tint = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(Color(0xFF0A1D2E))
                    ) {
                        DropdownMenuItem(
                            text = { Text("Bubble: ${if (bubbleActive) "On" else "Off"}", color = Color.White) },
                            onClick = {
                                menuExpanded = false
                                toggleBubble(!bubbleActive)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Colour", color = Color.White) },
                            onClick = {
                                menuExpanded = false
                                showColorDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Screen reading: ${if (screenReading) "On" else "Off"}",
                                    color = Color.White
                                )
                            },
                            onClick = {
                                screenReading = !screenReading
                                prefs.isScreenReadingEnabled = screenReading
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Screen control: ${if (screenControl) "On" else "Off"}",
                                    color = Color.White
                                )
                            },
                            onClick = {
                                screenControl = !screenControl
                                prefs.isScreenControlEnabled = screenControl
                                if (screenControl && MaxAccessibilityService.instance == null) {
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Call assistant: ${if (callAssistant) "On" else "Off"}",
                                    color = Color.White
                                )
                            },
                            onClick = {
                                callAssistant = !callAssistant
                                prefs.isCallAssistantEnabled = callAssistant
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Notification access: ${if (notificationAccess) "On" else "Off"}",
                                    color = Color.White
                                )
                            },
                            onClick = {
                                notificationAccess = !notificationAccess
                                prefs.isNotificationAccessEnabled = notificationAccess
                                if (notificationAccess) {
                                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                }
                            }
                        )
                    }
                }
            }

            // Center Character with Glowing Ring + Lip-Sync & Movement
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .size(290.dp)
                        .scale(ringScale)
                ) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = if (isSpeaking) 0.42f else 0.24f),
                                Color.Transparent
                            )
                        )
                    )
                    drawCircle(
                        color = accentColor.copy(alpha = if (isSpeaking) 0.95f else 0.72f),
                        radius = size.minDimension * 0.45f,
                        style = Stroke(width = if (isSpeaking) 6.dp.toPx() else 4.dp.toPx())
                    )
                }

                Box(
                    modifier = Modifier
                        .offset(y = bodyOffsetY.dp)
                        .size(270.dp)
                        .clip(RoundedCornerShape(135.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (characterBitmap != null) {
                        Image(
                            bitmap = characterBitmap,
                            contentDescription = "Max Character",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(170.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Max",
                                color = Color.White,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Lip-sync overlay animation when Max is speaking
                    if (isSpeaking) {
                        val lipOpenFactor = ((sin(motionPhase * 3.2) + 1.0) * 0.5).toFloat()
                        Canvas(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .offset(y = 14.dp)
                                .width(34.dp)
                                .height(18.dp)
                        ) {
                            val mouthHeight = (2.dp.toPx() + lipOpenFactor * 8.dp.toPx())
                            drawOval(
                                color = Color(0xFFD95B78).copy(alpha = 0.85f),
                                topLeft = Offset(size.width * 0.22f, size.height * 0.5f - mouthHeight / 2f),
                                size = androidx.compose.ui.geometry.Size(size.width * 0.56f, mouthHeight)
                            )
                        }
                    }
                }
            }

            // Bottom Waves + Status + Mic Button
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (replyText.isNotBlank() && isSpeaking) {
                    Text(
                        text = replyText,
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    WaveLine(
                        accentColor = accentColor,
                        active = isSpeaking || isThinking,
                        phase = motionPhase,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = statusText,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )
                    WaveLine(
                        accentColor = accentColor,
                        active = isSpeaking || isThinking,
                        phase = motionPhase + 1.4f,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    shape = CircleShape,
                    color = Color(0xFF28303D),
                    border = BorderStroke(1.5.dp, if (isSpeaking) accentColor else Color(0xFF4A5568)),
                    modifier = Modifier.size(72.dp)
                ) {
                    IconButton(onClick = { startMicFlow() }) {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = "Mic",
                            tint = if (isSpeaking) accentColor else Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showProfileDialog) {
        var nameInput by remember { mutableStateOf(prefs.userName) }
        var groqInput by remember { mutableStateOf(prefs.groqApiKey) }
        var cartesiaKeyInput by remember { mutableStateOf(prefs.cartesiaApiKey) }
        var voiceIdInput by remember { mutableStateOf(prefs.cartesiaVoiceId) }
        var memoryInput by remember { mutableStateOf(prefs.memoryNotes) }

        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            containerColor = Color(0xFF0A1D2E),
            title = { Text("Max Profile & API", color = Color.White) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Your Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = groqInput,
                        onValueChange = { groqInput = it },
                        label = { Text("Groq API Key") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = cartesiaKeyInput,
                        onValueChange = { cartesiaKeyInput = it },
                        label = { Text("Cartesia API Key") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = voiceIdInput,
                        onValueChange = { voiceIdInput = it },
                        label = { Text("Cartesia Voice ID") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = memoryInput,
                        onValueChange = { memoryInput = it },
                        label = { Text("Memory Notes") }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    prefs.userName = nameInput
                    prefs.groqApiKey = groqInput
                    prefs.cartesiaApiKey = cartesiaKeyInput
                    prefs.cartesiaVoiceId = voiceIdInput
                    prefs.memoryNotes = memoryInput
                    showProfileDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showProfileDialog = false }) {
                    Text("Cancel", color = Color.White)
                }
            }
        )
    }

    if (showColorDialog) {
        val presets = listOf(
            "#00B4FF" to "Cyan Blue",
            "#38BDF8" to "Sky Blue",
            "#A855F7" to "Purple",
            "#10B981" to "Emerald",
            "#F59E0B" to "Amber"
        )
        AlertDialog(
            onDismissRequest = { showColorDialog = false },
            containerColor = Color(0xFF0A1D2E),
            title = { Text("Theme Colour", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (hex, label) ->
                        val col = parseColorSafely(hex)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    prefs.themeColorHex = hex
                                    accentColor = col
                                    showColorDialog = false
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(col)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(label, color = Color.White)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showColorDialog = false }) {
                    Text("Close", color = Color.White)
                }
            }
        )
    }
}

@Composable
private fun WaveLine(
    accentColor: Color,
    active: Boolean,
    phase: Float,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .height(22.dp)
    ) {
        val path = Path()
        val steps = 24
        val amp = if (active) size.height * 0.36f else size.height * 0.14f
        val midY = size.height * 0.5f

        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = t * size.width
            val envelope = sin(t * Math.PI).toFloat()
            val y = midY + sin((t * 8f) + phase).toFloat() * amp * envelope
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = accentColor.copy(alpha = if (active) 0.95f else 0.65f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

private fun parseColorSafely(hex: String): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        Color(0xFF00B4FF)
    }
}
