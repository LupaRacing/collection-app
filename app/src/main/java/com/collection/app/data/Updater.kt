package com.collection.app.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Mise à jour sans Play Store : les APK sont publiés comme releases GitHub (tag "v<versionCode>")
 * par tools/release.ps1. Android refuse tout APK qui n'est pas signé avec la même clé que
 * l'appli installée : un fichier modifié en route ne peut donc pas s'installer.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/LupaRacing/collection-app-releases/releases/latest"

    data class Release(val code: Long, val name: String, val notes: String, val apkUrl: String)

    /** La dernière release si elle est plus récente que l'appli installée ; null sinon ou hors ligne. */
    suspend fun findUpdate(context: Context): Release? = withContext(Dispatchers.IO) {
        runCatching {
            val json = JSONObject(open(LATEST).inputStream.use { it.readBytes().decodeToString() })
            val code = json.getString("tag_name").removePrefix("v").toLong()
            val installed = PackageInfoCompat.getLongVersionCode(
                context.packageManager.getPackageInfo(context.packageName, 0)
            )
            if (code <= installed) return@runCatching null
            val assets = json.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .first { it.getString("name").endsWith(".apk") }
            Release(code, json.optString("name"), json.optString("body"), apk.getString("browser_download_url"))
        }.getOrNull()
    }

    /** Télécharge l'APK dans le cache ; [onProgress] reçoit 0..1 (si la taille est connue). */
    suspend fun download(context: Context, release: Release, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val file = File(context.cacheDir, "updates/collection.apk")
            file.parentFile!!.mkdirs()
            val conn = open(release.apkUrl)
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
            file
        }

    /** Ouvre l'installateur Android (qui demande l'autorisation « sources inconnues » la 1re fois). */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            if (responseCode != HttpURLConnection.HTTP_OK) error("HTTP $responseCode pour $url")
        }
}
