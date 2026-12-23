package com.tahaddi.aloqool.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.tahaddi.aloqool.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Enterprise In-App APK OTA Updater for direct APK distribution.
 * - Streams signed release APK over HTTPS with live MB + percentage progress.
 * - Verifies SHA-256 integrity hash (when provided) AND verifies the APK's package name,
 *   version code, and digital signing certificate against the installed app before install.
 * - Opens Android's official Package Installer via FileProvider (respecting Android's user consent flow).
 */
object InAppUpdater {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val r = fis.read(buf)
                if (r <= 0) break
                digest.update(buf, 0, r)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Suppress("DEPRECATION")
    private fun signingCertSha256Set(pkgInfo: PackageInfo?): Set<String> {
        if (pkgInfo == null) return emptySet()
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pkgInfo.signingInfo
            if (info == null) emptyArray()
            else if (info.hasMultipleSigners()) info.apkContentsSigners
            else info.signingCertificateHistory
        } else {
            pkgInfo.signatures ?: emptyArray()
        }
        val md = MessageDigest.getInstance("SHA-256")
        return sigs.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun verifyDownloadedApkSignature(context: Context, apkFile: File, expectedSha256: String) {
        if (expectedSha256.isNotBlank()) {
            val actualHash = computeFileSha256(apkFile)
            if (!actualHash.equals(expectedSha256.trim(), ignoreCase = true)) {
                apkFile.delete()
                throw SecurityException("فشل التحقق من سلامة الملف (SHA-256 غير مطابق) — تم رفض التثبيت لحمايتك")
            }
        }

        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }

        val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: run {
                apkFile.delete()
                throw SecurityException("ملف التحديث تالف أو غير صالح لنظام أندرويد")
            }

        if (archiveInfo.packageName != context.packageName) {
            apkFile.delete()
            throw SecurityException("معرّف الحزمة غير مطابق (${archiveInfo.packageName}) — تم رفض التثبيت")
        }

        val archiveVerCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            archiveInfo.versionCode.toLong()
        }
        if (archiveVerCode < BuildConfig.VERSION_CODE.toLong()) {
            apkFile.delete()
            throw SecurityException("إصدار الملف المحمّل أقدم من الإصدار المثبّت حالياً")
        }

        val installedInfo = pm.getPackageInfo(context.packageName, flags)
        val installedCerts = signingCertSha256Set(installedInfo)
        val archiveCerts = signingCertSha256Set(archiveInfo)
        if (installedCerts.isNotEmpty() && archiveCerts.isNotEmpty() && installedCerts.intersect(archiveCerts).isEmpty()) {
            apkFile.delete()
            throw SecurityException("التوقيع الرقمي لملف التحديث لا يطابق توقيع التطبيق الأصلي — تم رفض التثبيت")
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        apkUrl: String,
        expectedSha256: String = "",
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

            updatesDir.listFiles()?.forEach { f ->
                if (f.name != apkFile.name && f.name != partFile.name) f.delete()
            }

            val needsDownload = !apkFile.exists() || apkFile.length() < 5_000_000L
            if (needsDownload) {
                if (partFile.exists()) partFile.delete()
                withContext(Dispatchers.Main) { onProgress(1, "جاري الاتصال بسيرفر التحديث الآمن...") }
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
                                    val pct = ((downloaded * 100) / totalBytes).toInt().coerceIn(1, 96)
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

            withContext(Dispatchers.Main) { onProgress(98, "جاري التحقق من سلامة الملف والتوقيع الرقمي...") }
            verifyDownloadedApkSignature(context, apkFile, expectedSha256)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                withContext(Dispatchers.Main) {
                    onProgress(100, "التوقيع سليم ✓ — فعّل إذن التثبيت ثم اضغط تثبيت")
                    val permIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(permIntent)
                }
                throw IllegalStateException("تم التحقق من سلامة التحديث! فعّل (السماح بتثبيت التطبيقات من هذا المصدر) ثم ارجع واضغط تثبيت فوراً")
            }

            withContext(Dispatchers.Main) {
                onProgress(100, "التوقيع الرقمي مطابق 100% ✓ — جاري تشغيل مثبّت أندرويد...")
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
