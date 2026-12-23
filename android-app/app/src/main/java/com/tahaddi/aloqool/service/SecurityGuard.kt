package com.tahaddi.aloqool.service

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import com.tahaddi.aloqool.BuildConfig
import java.io.File
import java.security.MessageDigest

/**
 * Runtime Anti-Tamper, APK Signature Integrity & Anti-Hooking Shield.
 * Zero false positives on genuine user devices; immediately blocks:
 *  - Re-packaged / modified / re-signed APKs (Apktool, MT Manager, Lucky Patcher)
 *  - Debugger attachment or FLAG_DEBUGGABLE tampering on Release builds
 *  - Active Frida / Xposed / Substrate runtime memory hooks
 */
object SecurityGuard {

    // Split expected Release certificate SHA-256 to resist naive static patching
    private val expectedParts = arrayOf(
        "E86EB44A3DC74E1D",
        "DE1267765FC039E4",
        "D32F7DDFD0DA95F7",
        "068CB4FBDDB8F223"
    )

    fun verifyIntegrity(context: Context): String? {
        if (BuildConfig.DEBUG) return null

        // 1. Verify FLAG_DEBUGGABLE was not injected into Release manifest
        if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            return "ERR_DBG_FLAG"
        }

        // 2. Verify no active debugger is attached
        if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
            return "ERR_DBG_ATTACH"
        }

        // 3. Verify package name was not cloned/renamed
        if (context.packageName != "com.tahaddi.aloqool") {
            return "ERR_PKG_CLONE"
        }

        // 4. Cryptographic APK Signing Certificate SHA-256 verification
        val expectedSha256 = expectedParts.joinToString("")
        val actualSha256 = readSigningCertSha256(context)
        if (actualSha256.isNullOrBlank() || !actualSha256.equals(expectedSha256, ignoreCase = true)) {
            return "ERR_SIG_MISMATCH"
        }

        // 5. Scan process memory maps for Frida / Xposed / Substrate hooking frameworks
        if (detectRuntimeHooks()) {
            return "ERR_HOOK_DETECTED"
        }

        return null
    }

    @Suppress("DEPRECATION")
    private fun readSigningCertSha256(context: Context): String? {
        return runCatching {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo ?: return null
                if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
            }
            val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return null
            val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
            digest.joinToString("") { "%02X".format(it) }
        }.getOrNull()
    }

    private fun detectRuntimeHooks(): Boolean {
        return runCatching {
            val mapsFile = File("/proc/self/maps")
            if (!mapsFile.exists() || !mapsFile.canRead()) return false
            val text = mapsFile.readText().lowercase()
            text.contains("frida-agent") ||
                text.contains("frida-gadget") ||
                text.contains("re.frida.server") ||
                text.contains("libxposed") ||
                text.contains("libsubstrate")
        }.getOrDefault(false)
    }
}
