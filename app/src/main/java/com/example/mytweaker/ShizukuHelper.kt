package com.example.mytweaker

import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

enum class ShizukuStatus {
    ACTIVE,
    NOT_RUNNING,
    NEEDS_PERMISSION,
    UNSUPPORTED
}

data class ShellResult(
    val command: String,
    val output: String,
    val exitCode: Int,
    val isSuccess: Boolean
)

object ShizukuHelper {

    const val PERMISSION_REQUEST_CODE = 1001

    /**
     * Memeriksa status layanan dan izin Shizuku saat ini.
     */
    fun checkStatus(): ShizukuStatus {
        return try {
            if (!Shizuku.pingBinder()) {
                ShizukuStatus.NOT_RUNNING
            } else if (Shizuku.isPreV11()) {
                ShizukuStatus.UNSUPPORTED
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuStatus.ACTIVE
            } else {
                ShizukuStatus.NEEDS_PERMISSION
            }
        } catch (e: Exception) {
            ShizukuStatus.NOT_RUNNING
        }
    }

    /**
     * Meminta izin akses Shizuku ke pengguna.
     */
    fun requestPermission(): Boolean {
        return try {
            if (!Shizuku.pingBinder() || Shizuku.isPreV11()) {
                false
            } else if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
                true
            } else {
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Mengeksekusi perintah shell melalui Shizuku.newProcess di thread IO.
     * Pada Shizuku API 13.1.5, metode newProcess bersifat private sehingga diakses via refleksi.
     */
    suspend fun executeCommand(command: String): ShellResult = withContext(Dispatchers.IO) {
        if (checkStatus() != ShizukuStatus.ACTIVE) {
            return@withContext ShellResult(
                command = command,
                output = "Gagal: Shizuku belum aktif atau izin belum diberikan.",
                exitCode = -1,
                isSuccess = false
            )
        }

        var process: Process? = null
        try {
            val newProcessMethod = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply {
                isAccessible = true
            }

            process = newProcessMethod.invoke(
                null,
                arrayOf("sh", "-c", command),
                null,
                null
            ) as Process

            val stdOut = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val stdErr = BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
            val exitCode = process.waitFor()

            val combinedOutput = buildString {
                if (stdOut.isNotBlank()) append(stdOut.trim())
                if (stdErr.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(stdErr.trim())
                }
                if (isEmpty()) {
                    append(if (exitCode == 0) "Berhasil (exit code 0)" else "Gagal (exit code $exitCode)")
                }
            }

            ShellResult(
                command = command,
                output = combinedOutput,
                exitCode = exitCode,
                isSuccess = exitCode == 0
            )
        } catch (e: Exception) {
            ShellResult(
                command = command,
                output = "Error eksekusi: ${e.cause?.message ?: e.message ?: "Unknown error"}",
                exitCode = -1,
                isSuccess = false
            )
        } finally {
            process?.destroy()
        }
    }
}
