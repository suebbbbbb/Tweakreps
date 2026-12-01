package com.example.mytweaker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import java.io.BufferedReader
import java.io.InputStreamReader

object ShizukuHelper {

    fun hasWriteSecureSettings(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isShizukuRunning(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (e: Exception) {
            false
        }
    }

    fun hasShizukuPermission(): Boolean {
        if (!isShizukuRunning()) return false
        return try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (e: Exception) {
            false
        }
    }

    fun requestShizukuPermission(requestCode: Int = 1001) {
        if (isShizukuRunning() && !hasShizukuPermission()) {
            Shizuku.requestPermission(requestCode)
        }
    }

    suspend fun isRootAvailable(): Boolean = withContext(Dispatchers.IO) {
        try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
            val exitCode = process.waitFor()
            exitCode == 0
        } catch (e: Exception) {
            false
        }
    }

    // 1. Tweak Animasi: Prioritas WRITE_SECURE_SETTINGS -> Fallback Shizuku/Root
    suspend fun setAnimationScale(context: Context, scale: Float): String = withContext(Dispatchers.IO) {
        if (hasWriteSecureSettings(context)) {
            return@withContext try {
                val cr = context.contentResolver
                Settings.Global.putFloat(cr, Settings.Global.WINDOW_ANIMATION_SCALE, scale)
                Settings.Global.putFloat(cr, Settings.Global.TRANSITION_ANIMATION_SCALE, scale)
                Settings.Global.putFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
                "Sukses [WRITE_SECURE_SETTINGS]: Skala animasi diubah ke ${scale}x"
            } catch (e: Exception) {
                "Gagal [WRITE_SECURE_SETTINGS]: ${e.message}"
            }
        }

        val cmd = "settings put global window_animation_scale $scale && " +
                  "settings put global transition_animation_scale $scale && " +
                  "settings put global animator_duration_scale $scale"
        runShellHybrid(cmd)
    }

    // 2. Mode Performa: Prioritas WRITE_SECURE_SETTINGS -> Fallback Shizuku/Root
    suspend fun setPerformanceMode(context: Context, enabled: Boolean): String = withContext(Dispatchers.IO) {
        val stateInt = if (enabled) 0 else 1 // 0 = Matikan Low Power (Performa), 1 = Hemat Daya
        val stateBool = if (enabled) "true" else "false"

        if (hasWriteSecureSettings(context)) {
            return@withContext try {
                val cr = context.contentResolver
                Settings.Global.putInt(cr, "low_power", stateInt)
                Settings.Global.putInt(cr, "cached_apps_freezer", if (enabled) 0 else 1)
                "Sukses [WRITE_SECURE_SETTINGS]: Mode Performa = ${if (enabled) "AKTIF" else "NONAKTIF"}"
            } catch (e: Exception) {
                "Gagal [WRITE_SECURE_SETTINGS]: ${e.message}"
            }
        }

        runShellHybrid("cmd power set-fixed-performance-mode-enabled $stateBool")
    }

    // 3. Trim Cache: Wajib Shell (Prioritas Shizuku -> Fallback Root)
    suspend fun trimCache(): String {
        return runShellHybrid("pm trim-caches 999G")
    }

    // Eksekutor Shell Hybrid (Shizuku -> Root)
    suspend fun runShellHybrid(command: String): String = withContext(Dispatchers.IO) {
        if (hasShizukuPermission()) {
            return@withContext runShizukuCommand(command)
        }
        if (isRootAvailable()) {
            return@withContext runRootCommand(command)
        }
        "Error: Butuh akses Shizuku atau Root untuk menjalankan perintah ini."
    }

    private fun runShizukuCommand(command: String): String {
        return try {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val process = method.invoke(
                null,
                arrayOf("sh", "-c", command),
                null,
                null
            ) as ShizukuRemoteProcess

            val output = BufferedReader(InputStreamReader(process.inputStream)).readText()
            val error = BufferedReader(InputStreamReader(process.errorStream)).readText()
            val exitCode = process.waitFor()

            when {
                exitCode == 0 && output.isBlank() -> "Sukses [Shizuku]: $command"
                exitCode == 0 -> "Sukses [Shizuku]:\n$output"
                else -> "Gagal [Shizuku] (Code $exitCode):\n$error"
            }
        } catch (e: Exception) {
            "Exception [Shizuku]: ${e.message}"
        }
    }

    private fun runRootCommand(command: String): String {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
            val output = BufferedReader(InputStreamReader(process.inputStream)).readText()
            val error = BufferedReader(InputStreamReader(process.errorStream)).readText()
            val exitCode = process.waitFor()

            when {
                exitCode == 0 && output.isBlank() -> "Sukses [Root]: $command"
                exitCode == 0 -> "Sukses [Root]:\n$output"
                else -> "Gagal [Root] (Code $exitCode):\n$error"
            }
        } catch (e: Exception) {
            "Exception [Root]: ${e.message}"
        }
    }
}
