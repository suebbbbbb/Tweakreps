package com.example.mytweaker

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {

    private var refreshTrigger by mutableIntStateOf(0)

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            refreshTrigger++
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addRequestPermissionResultListener(permissionListener)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MyTweakerScreen(refreshTrigger = refreshTrigger) {
                        refreshTrigger++
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeRequestPermissionResultListener(permissionListener)
    }
}

@Composable
fun MyTweakerScreen(refreshTrigger: Int, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var logText by remember { mutableStateOf("Mode Hybrid siap digunakan...") }
    var performanceMode by remember { mutableStateOf(false) }
    var hasRoot by remember { mutableStateOf(false) }

    val hasSecureSettings = remember(refreshTrigger) { ShizukuHelper.hasWriteSecureSettings(context) }
    val isShizukuRunning = remember(refreshTrigger) { ShizukuHelper.isShizukuRunning() }
    val hasShizukuPerm = remember(refreshTrigger) { ShizukuHelper.hasShizukuPermission() }

    LaunchedEffect(refreshTrigger) {
        hasRoot = ShizukuHelper.isRootAvailable()
    }

    val canRunBasicTweaks = hasSecureSettings || hasShizukuPerm || hasRoot
    val canRunShellTweaks = hasShizukuPerm || hasRoot

    val adbCommand = "adb shell pm grant com.example.mytweaker android.permission.WRITE_SECURE_SETTINGS"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "MyTweaker (Hybrid)",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        // Kartu Status Hybrid
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(text = "Status Akses Hybrid", fontWeight = FontWeight.SemiBold)

                Text(
                    text = "• WRITE_SECURE_SETTINGS: ${if (hasSecureSettings) "Aktif" else "Belum Aktif"}",
                    color = if (hasSecureSettings) Color(0xFF66BB6A) else Color(0xFFFFCA28),
                    fontSize = 14.sp
                )
                Text(
                    text = "• Shizuku: ${
                        when {
                            hasShizukuPerm -> "Aktif & Siap"
                            isShizukuRunning -> "Butuh Izin"
                            else -> "Tidak Berjalan"
                        }
                    }",
                    color = when {
                        hasShizukuPerm -> Color(0xFF66BB6A)
                        isShizukuRunning -> Color(0xFFFFCA28)
                        else -> Color(0xFFEF5350)
                    },
                    fontSize = 14.sp
                )
                Text(
                    text = "• Root (Fallback): ${if (hasRoot) "Tersedia" else "Tidak Tersedia"}",
                    color = if (hasRoot) Color(0xFF66BB6A) else Color.Gray,
                    fontSize = 14.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!hasSecureSettings) {
                        Button(onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("ADB Command", adbCommand))
                            logText = "Perintah ADB disalin! Jalankan di PC:\n$adbCommand"
                        }) {
                            Text("Salin ADB")
                        }
                    }
                    if (isShizukuRunning && !hasShizukuPerm) {
                        Button(onClick = { ShizukuHelper.requestShizukuPermission() }) {
                            Text("Izin Shizuku")
                        }
                    }
                    OutlinedButton(onClick = onRefresh) {
                        Text("Refresh")
                    }
                }
            }
        }

        // Kartu Tweak 1: Animasi Sistem
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(text = "Skala Animasi (Secure Settings)", fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.0f, 0.5f, 1.0f).forEach { scale ->
                        Button(
                            onClick = {
                                scope.launch {
                                    logText = "Mengubah skala animasi ke ${scale}x..."
                                    logText = ShizukuHelper.setAnimationScale(context, scale)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            enabled = canRunBasicTweaks
                        ) {
                            Text("${scale}x")
                        }
                    }
                }
            }
        }

        // Kartu Tweak 2: Optimasi & Cache
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(text = "Optimasi & Cache", fontWeight = FontWeight.SemiBold)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Mode Performa (Secure Settings)")
                    Switch(
                        checked = performanceMode,
                        enabled = canRunBasicTweaks,
                        onCheckedChange = { isChecked ->
                            performanceMode = isChecked
                            scope.launch {
                                logText = "Mengubah Mode Performa..."
                                logText = ShizukuHelper.setPerformanceMode(context, isChecked)
                            }
                        }
                    )
                }

                Button(
                    onClick = {
                        scope.launch {
                            logText = "Menjalankan Trim Cache (Shizuku / Root)..."
                            logText = ShizukuHelper.trimCache()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = canRunShellTweaks
                ) {
                    Text("Trim Cache Sistem (Shizuku / Root)")
                }
            }
        }

        // Log Output
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF121212))
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(text = "Log Output:", fontSize = 12.sp, color = Color.Gray)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = logText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = Color(0xFF00E676)
                )
            }
        }
    }
}
