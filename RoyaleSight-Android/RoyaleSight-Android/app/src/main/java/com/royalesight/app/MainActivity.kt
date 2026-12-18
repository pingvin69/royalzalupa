package com.royalesight.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.royalesight.app.service.RoyaleOverlayService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RoyaleSightAndroidScreen()
        }
    }
}

@Composable
fun RoyaleSightAndroidScreen() {
    val context = LocalContext.current
    val isOverlayRunning by RoyaleOverlayService.isRunning.collectAsState()

    var hasOverlayPermission by remember {
        mutableStateOf(Settings.canDrawOverlays(context))
    }
    var scanIntervalSec by remember { mutableIntStateOf(4) }
    var autoResetEnabled by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf("") }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasOverlayPermission = Settings.canDrawOverlays(context)
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val serviceIntent = Intent(context, RoyaleOverlayService::class.java).apply {
                action = RoyaleOverlayService.ACTION_START
                putExtra(RoyaleOverlayService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(RoyaleOverlayService.EXTRA_RESULT_DATA, result.data)
                putExtra(RoyaleOverlayService.EXTRA_INTERVAL_SEC, scanIntervalSec)
                putExtra(RoyaleOverlayService.EXTRA_AUTO_RESET, autoResetEnabled)
            }
            ContextCompat.startForegroundService(context, serviceIntent)
            statusMessage = "Оверлей запущен. Откройте Clash Royale и начните бой."
        } else {
            statusMessage = "Захват экрана отменён."
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val bgColor = Color(0xFF0B101B)
    val surfaceColor = Color(0xFF131A29)
    val borderColor = Color(0xFF243047)
    val goldAccent = Color(0xFFF59E0B)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "RoyaleSight",
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "Автоматическое определение колоды соперника в Clash Royale поверх игры через Gemini Vision.",
            color = Color(0xFF94A3B8),
            fontSize = 14.sp,
            lineHeight = 20.sp
        )

        // Step 1: Draw Over Apps permission
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(surfaceColor, RoundedCornerShape(14.dp))
                .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "1. Разрешение «Поверх других окон»",
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
            Text(
                text = if (hasOverlayPermission) {
                    "Выдано — оверлей может отображаться прямо поверх Clash Royale."
                } else {
                    "Необходимо для отображения 8 карт соперника поверх игры."
                },
                color = if (hasOverlayPermission) Color(0xFF34D399) else Color(0xFF94A3B8),
                fontSize = 13.sp
            )
            if (!hasOverlayPermission) {
                Button(
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        overlayPermissionLauncher.launch(intent)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1E293B),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Открыть настройки разрешения")
                }
            }
        }

        // Step 2: Scan Settings
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(surfaceColor, RoundedCornerShape(14.dp))
                .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "2. Частота сканирования Gemini",
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 4, 6, 8).forEach { sec ->
                    val selected = scanIntervalSec == sec
                    Button(
                        onClick = { scanIntervalSec = sec },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selected) goldAccent else Color(0xFF0B101B),
                            contentColor = if (selected) Color(0xFF0B101B) else Color(0xFFCBD5E1)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("${sec} с", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Автосброс колоды в начале боя",
                    color = Color(0xFFE2E8F0),
                    fontSize = 13.sp
                )
                Switch(
                    checked = autoResetEnabled,
                    onCheckedChange = { autoResetEnabled = it }
                )
            }
        }

        if (statusMessage.isNotBlank()) {
            Text(
                text = statusMessage,
                color = Color(0xFFFBBF24),
                fontSize = 13.sp
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = {
                if (isOverlayRunning) {
                    val stopIntent = Intent(context, RoyaleOverlayService::class.java).apply {
                        action = RoyaleOverlayService.ACTION_STOP
                    }
                    context.startService(stopIntent)
                    statusMessage = "Оверлей остановлен."
                } else {
                    hasOverlayPermission = Settings.canDrawOverlays(context)
                    if (!hasOverlayPermission) {
                        statusMessage = "Сначала выдайте разрешение «Поверх других окон»."
                        return@Button
                    }
                    val mpManager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                        as MediaProjectionManager
                    screenCaptureLauncher.launch(mpManager.createScreenCaptureIntent())
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isOverlayRunning) Color(0xFFDC2626) else goldAccent,
                contentColor = if (isOverlayRunning) Color.White else Color(0xFF0B101B)
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = if (isOverlayRunning) "Остановить оверлей" else "Запустить оверлей поверх Clash Royale",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
    }
}
