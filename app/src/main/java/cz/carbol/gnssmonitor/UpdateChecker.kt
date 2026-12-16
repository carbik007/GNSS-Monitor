package cz.carbol.gnssmonitor

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal object UpdateChecker {
    private const val RELEASES = "https://github.com/carbik007/GNSS-Monitor/releases/latest"
    private const val API = "https://api.github.com/repos/carbik007/GNSS-Monitor/releases/latest"
    private var running = false
    private fun activity(c: Context): Activity? = when (c) {
        is Activity -> c
        is ContextWrapper -> activity(c.baseContext)
        else -> null
    }
    private fun version(s: String): List<Int>? {
        val match = Regex("^v?(\\d+)\\.(\\d+)\\.(\\d+)$").matchEntire(s) ?: return null
        return match.groupValues.drop(1).map { it.toIntOrNull() ?: return null }
    }
    private fun newer(a: List<Int>, b: List<Int>): Boolean {
        for (i in 0..2) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }
    fun check(context: Context, manual: Boolean) {
        val a = activity(context) ?: return
        val owner = a as? LifecycleOwner ?: return
        val cz = a.getSharedPreferences("gnss_monitor_settings", 0).getString("language", "CZ") in listOf("CZ", "SK")
        fun msg(cs: String, en: String) = if (cz) cs else en
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= 30) a.packageManager.getInstallSourceInfo(a.packageName).installingPackageName
            else a.packageManager.getInstallerPackageName(a.packageName)
        }.getOrNull()
        fun open(url: String) { runCatching { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
        if (installer == "com.android.vending") {
            if (manual) open("https://play.google.com/store/apps/details?id=${a.packageName}")
            return
        }
        if (running) return
        running = true
        owner.lifecycleScope.launch {
            try {
                val latest = withContext(Dispatchers.IO) {
                    val conn = URL(API).openConnection() as HttpsURLConnection
                    try {
                        conn.connectTimeout = 5000; conn.readTimeout = 5000
                        conn.instanceFollowRedirects = false
                        conn.setRequestProperty("Accept", "application/vnd.github+json")
                        conn.setRequestProperty("User-Agent", "GNSS-Monitor")
                        kotlin.check(conn.responseCode == 200)
                        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        kotlin.check(!json.optBoolean("draft") && !json.optBoolean("prerelease"))
                        json.getString("tag_name")
                    } finally { conn.disconnect() }
                }
                val current = a.packageManager.getPackageInfo(a.packageName, 0).versionName.orEmpty()
                val remote = version(latest) ?: error("Invalid release version")
                val local = version(current) ?: error("Invalid installed version")
                if (a.isFinishing || a.isDestroyed) return@launch
                if (newer(remote, local)) {
                    AlertDialog.Builder(a).setTitle(msg("Nová verze $latest", "New version $latest"))
                        .setMessage(msg("Aktualizace je dostupná na GitHubu.", "An update is available on GitHub."))
                        .setPositiveButton(msg("Stáhnout", "Download")) { _, _ -> open(RELEASES) }
                        .setNegativeButton(msg("Později", "Later"), null).show()
                } else if (manual) Toast.makeText(a, msg("Máte aktuální verzi.", "You are up to date."), Toast.LENGTH_SHORT).show()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { if (manual && !a.isFinishing && !a.isDestroyed) Toast.makeText(a, msg("Aktualizaci nelze ověřit.", "Unable to check for updates."), Toast.LENGTH_LONG).show() }
            finally { running = false }
        }
    }
}
