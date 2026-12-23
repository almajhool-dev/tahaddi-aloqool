package com.tahaddi.aloqool.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Real In-App APK Auto-Downloader & Installer.
 * Downloads signed release APKs directly over HTTPS with live 0..100% progress
 * and launches Android's native Package Installer via FileProvider (no manual file downloads needed!).
 */
object InAppUpdater {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun downloadAndInstall(
        context: Context,
        apkUrl: String,
        onProgress: (percent: Int, statusText: String) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = apkUrl.trim()
            if (!url.startsWith("https://", ignoreCase = true)) {
                throw IllegalArgumentException("رابط التحديث يجب أن يبدأ بـ https://")
            }

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val urlHash = url.hashCode().toUInt().toString(16)
            val apkFile = File(updatesDir, "tahaddi-$urlHash.apk")
            val partFile = File(updatesDir, "tahaddi-$urlHash.part")

            // Clean old cached updates from previous versions
            updatesDir.listFiles()?.forEach { f ->
                if (f.name != apkFile.name && f.name != partFile.name) f.delete()
            }

            val needsDownload = !apkFile.exists() || apkFile.length() < 5_000_000L
            if (needsDownload) {
                if (partFile.exists()) partFile.delete()
                withContext(Dispatchers.Main) { onProgress(1, "جاري الاتصال بسيرفر التحديث...") }
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("فشل تنزيل التحديث (HTTP ${resp.code})")
                    }
                    val body = resp.body ?: throw IllegalStateException("ملف التحديث فارغ")
                    val totalBytes = body.contentLength()
                    val totalMb = if (totalBytes > 0) totalBytes / (1024.0 * 1024.0) else 0.0
                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(32 * 1024)
                            var downloaded = 0L
                            var lastPct = -1
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (totalBytes > 0) {
                                    val pct = ((downloaded * 100) / totalBytes).toInt().coerceIn(1, 99)
                                    if (pct != lastPct) {
                                        lastPct = pct
                                        val dlMb = downloaded / (1024.0 * 1024.0)
                                        val label = String.format("%.1f / %.1f MB (%d%%)", dlMb, totalMb, pct)
                                        withContext(Dispatchers.Main) { onProgress(pct, label) }
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                    if (totalBytes > 0 && partFile.length() != totalBytes) {
                        partFile.delete()
                        throw IllegalStateException("انقطع التحميل قبل اكتماله، أعد المحاولة")
                    }
                }
                if (apkFile.exists()) apkFile.delete()
                if (!partFile.renameTo(apkFile)) {
                    partFile.copyTo(apkFile, overwrite = true)
                    partFile.delete()
                }
            }

            // Ensure permission to install from this app on Android 8+ (APK is already downloaded & ready!)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                withContext(Dispatchers.Main) {
                    onProgress(100, "تم التنزيل! فعّل إذن التثبيت ثم اضغط تثبيت")
                    val permIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(permIntent)
                }
                throw IllegalStateException("التحديث جاهز ومحمّل بالكامل! فعّل (السماح بتثبيت التطبيقات من هذا المصدر) ثم ارجع واضغط تثبيت فوراً")
            }

            withContext(Dispatchers.Main) {
                onProgress(100, "اكتمل التنزيل 100% — جاري فتح المثبّت...")
                val apkUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(installIntent)
            }
        }
    }
}
