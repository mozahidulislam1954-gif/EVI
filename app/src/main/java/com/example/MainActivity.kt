package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.live.ZoyaState
import com.example.service.ZoyaBackgroundService
import com.example.ui.theme.MyApplicationTheme
import com.google.accompanist.permissions.*

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalPermissionsApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF050505)
                ) {
                    val permissions = mutableListOf(
                        Manifest.permission.RECORD_AUDIO,
                        Manifest.permission.READ_CONTACTS,
                        Manifest.permission.CALL_PHONE
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissions.add(Manifest.permission.POST_NOTIFICATIONS)
                    }

                    val permissionState = rememberMultiplePermissionsState(permissions)

                    if (permissionState.allPermissionsGranted) {
                        LaunchedEffect(Unit) {
                            startZoyaService()
                        }
                        ZoyaMainScreen()
                    } else {
                        PermissionsOnboardingScreen(
                            permissionState = permissionState,
                            onGrantClicked = { permissionState.launchMultiplePermissionRequest() }
                        )
                    }
                }
            }
        }
    }

    private fun startZoyaService() {
        val intent = Intent(this, ZoyaBackgroundService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun PermissionsOnboardingScreen(
    permissionState: MultiplePermissionsState,
    onGrantClicked: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Welcome to Zoya",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Zoya needs microphone access to hear you, contacts to make calls, and notifications to run in the background. Grant them all to awaken her.",
            color = Color.Gray,
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(48.dp))
        Button(
            onClick = onGrantClicked,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1))
        ) {
            Text(text = "Grant Permissions", color = Color.White)
        }
    }
}

@Composable
fun ZoyaMainScreen() {
    val zoyaState by AppState.zoyaState.collectAsState()
    val amplitude by AppState.amplitude.collectAsState()
    val errorMessage by AppState.errorMessage.collectAsState()
    val isMicMuted by AppState.isMicMuted.collectAsState()
    val context = LocalContext.current

    // UI Layout
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050505))
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
        // App Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(Color(0xFF6366F1), shape = CircleShape)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Zoya Assistant",
                    color = Color(0xFFE0E7FF),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(
                onClick = { Toast.makeText(context, "Settings coming soon", Toast.LENGTH_SHORT).show() },
                modifier = Modifier
                    .size(40.dp)
                    .background(Color(0x0DFFFFFF), shape = CircleShape)
                    .border(1.dp, Color(0x1AFFFFFF), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Settings",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Main AI Presence
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clickable {
                    if (zoyaState == ZoyaState.ERROR || zoyaState == ZoyaState.IDLE) {
                        context.startService(Intent(context, ZoyaBackgroundService::class.java).apply {
                            action = "RESTART_SESSION"
                        })
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            ZoyaOrb(state = zoyaState, amplitude = amplitude)

            // Sassy Status Display positioned below orb
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp, start = 32.dp, end = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "LIVE FEEDBACK",
                    color = Color(0xCC818CF8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = when(zoyaState) {
                        ZoyaState.IDLE -> "\"I'm just resting my eyes...\""
                        ZoyaState.LISTENING -> "\"Go ahead, sweetie.\nI'm listening.\""
                        ZoyaState.THINKING -> "\"Give me a sec,\nI'm thinking...\""
                        ZoyaState.SPEAKING -> "\"Here's what I think...\""
                        ZoyaState.ERROR -> "\"Ugh, something broke.\n${errorMessage ?: "Let's try again."}\""
                    },
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Light,
                    fontStyle = FontStyle.Italic,
                    textAlign = TextAlign.Center,
                    lineHeight = 32.sp
                )
            }
        }

        // Interaction Footer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp)
        ) {
            // Tool Indicators
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                ToolIndicator(icon = Icons.Outlined.Apps, label = "APPS", active = false)
                Spacer(modifier = Modifier.width(16.dp))
                ToolIndicator(icon = Icons.Outlined.Call, label = "CALL", active = zoyaState == ZoyaState.THINKING)
                Spacer(modifier = Modifier.width(16.dp))
                ToolIndicator(icon = Icons.Outlined.Email, label = "INBOX", active = false)
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Primary Control Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x0DFFFFFF), shape = CircleShape)
                    .border(1.dp, Color(0x1AFFFFFF), CircleShape)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { Toast.makeText(context, "Text input coming soon", Toast.LENGTH_SHORT).show() }) {
                    Icon(
                        imageVector = Icons.Outlined.Keyboard,
                        contentDescription = "Keyboard",
                        tint = Color(0xFF94A3B8)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (zoyaState == ZoyaState.THINKING || zoyaState == ZoyaState.SPEAKING) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(Color(0xFFEC4899), shape = CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = when(zoyaState) {
                            ZoyaState.IDLE -> "Zoya is inactive"
                            ZoyaState.LISTENING -> if (isMicMuted) "Microphone muted" else "Zoya is listening..."
                            ZoyaState.THINKING -> "Zoya is processing..."
                            ZoyaState.SPEAKING -> "Zoya is speaking..."
                            ZoyaState.ERROR -> "Connection error"
                        },
                        color = Color(0xFFFCE7F3),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                IconButton(
                    onClick = { AppState.isMicMuted.value = !isMicMuted },
                    modifier = Modifier
                        .size(48.dp)
                        .background(if (isMicMuted) Color(0xFFE91E63) else Color.White, shape = CircleShape)
                ) {
                    Icon(
                        imageVector = if (isMicMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                        contentDescription = "Mic Toggle",
                        tint = if (isMicMuted) Color.White else Color.Black
                    )
                }
            }
        }
    }
}

@Composable
fun ToolIndicator(icon: ImageVector, label: String, active: Boolean) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.alpha(if (active) 1f else 0.4f)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(
                    if (active) Color(0x1A6366F1) else Color(0x0DFFFFFF),
                    shape = RoundedCornerShape(16.dp)
                )
                .border(
                    1.dp,
                    if (active) Color(0x4D6366F1) else Color(0x1AFFFFFF),
                    shape = RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color(0xFF818CF8) else Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            color = if (active) Color(0xFF818CF8) else Color.White,
            letterSpacing = 1.sp
        )
    }
}

@Composable
fun ZoyaOrb(state: ZoyaState, amplitude: Float) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_anim")

    val baseRadius = 120f

    val breathing by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "breathing"
    )

    Box(
        modifier = Modifier.size(320.dp),
        contentAlignment = Alignment.Center
    ) {
        // Outer halo
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x33312E81), Color(0x00581C87)),
                    center = Offset(size.width / 2, size.height / 2),
                    radius = size.width / 2
                )
            )
        }

        // Animated Orb Representation
        Canvas(modifier = Modifier.size(256.dp)) {
            val center = Offset(size.width / 2, size.height / 2)
            val dynamicRadius = baseRadius + breathing + (if (state == ZoyaState.LISTENING || state == ZoyaState.SPEAKING) amplitude * 80f else 0f)

            // Gradient Border
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(Color(0xFF4F46E5), Color(0xFF9333EA), Color(0xFFEC4899), Color(0xFF4F46E5)),
                    center = center
                ),
                radius = dynamicRadius + 4f,
                style = Stroke(width = 8f)
            )

            // Inner Background
            drawCircle(
                color = Color(0xFF050505),
                radius = dynamicRadius
            )

            // Waveform mockup inside
            if (state == ZoyaState.SPEAKING || state == ZoyaState.LISTENING) {
                val waveCount = 5
                val waveWidth = 8f
                val spacing = 16f
                val totalWidth = (waveCount * waveWidth) + ((waveCount - 1) * spacing)
                val startX = center.x - totalWidth / 2

                val colors = listOf(Color(0xFF818CF8), Color(0xFFA5B4FC), Color(0xFFC084FC), Color(0xFFF472B6), Color(0xFFA5B4FC))

                for (i in 0 until waveCount) {
                    val h = if (state == ZoyaState.LISTENING) {
                         40f + (Math.random().toFloat() * 60f * amplitude)
                    } else {
                         40f + (Math.random().toFloat() * 80f)
                    }
                    drawLine(
                        color = colors[i % colors.size],
                        start = Offset(startX + (i * (waveWidth + spacing)), center.y - h / 2),
                        end = Offset(startX + (i * (waveWidth + spacing)), center.y + h / 2),
                        strokeWidth = waveWidth,
                        cap = StrokeCap.Round
                    )
                }
            } else if (state == ZoyaState.THINKING) {
                drawCircle(
                    color = Color(0xFF9333EA).copy(alpha = 0.5f),
                    radius = dynamicRadius * 0.5f + (Math.random().toFloat() * 20f)
                )
            }
        }
    }
}
