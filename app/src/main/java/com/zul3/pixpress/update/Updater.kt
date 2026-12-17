package com.zul3.pixpress.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.zul3.pixpress.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class Release(
    val buildNumber: Int,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
)

/**
 * Checks this app's public GitHub repo for a newer build.
 * CI puts every build on the release tagged "latest", titled "PixPress 1.0.N".
 */
object Updater {
    const val REPO = BuildConfig.GITHUB_REPO
    const val REPO_URL = "https://github.com/$REPO"

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val currentBuild: Int get() = BuildConfig.VERSION_CODE
    val currentVersion: String get() = BuildConfig.VERSION_NAME

    /** Returns the latest release, or throws with a readable message. */
    fun fetchLatest(): Release {
        val req = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases/tags/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "PixPress-Android")
            .build()
        http.newCall(req).execute().use { resp ->
            if (resp.code == 404) throw IOException("No release found. The GitHub repo may still be private.")
            if (!resp.isSuccessful) throw IOException("GitHub said ${resp.code}. Try again later.")
            val j = JSONObject(resp.body?.string().orEmpty())
            val title = j.optString("name")
            val build = Regex("""\d+\.\d+\.(\d+)""").find(title)?.groupValues?.get(1)?.toIntOrNull()
                ?: throw IOException("Couldn't read the version on GitHub")
            val assets = j.optJSONArray("assets")
            var url = ""
            var size = 0L
            if (assets != null) for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                if (a.optString("name").endsWith(".apk")) {
                    url = a.optString("browser_download_url"); size = a.optLong("size"); break
                }
            }
            if (url.isBlank()) throw IOException("The release has no APK yet")
            return Release(
                buildNumber = build,
                versionName = Regex("""\d+\.\d+\.\d+""").find(title)?.value ?: "1.0.$build",
                notes = j.optString("body"),
                apkUrl = url,
                apkSize = size,
            )
        }
    }

    /** Downloads the APK into the app's cache, calling [progress] with 0..1. */
    fun download(ctx: Context, r: Release, progress: (Float) -> Unit): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "pixpress-${r.versionName}.apk")
        val req = Request.Builder().url(r.apkUrl).header("User-Agent", "PixPress-Android").build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Download failed (${resp.code})")
            val body = resp.body ?: throw IOException("Empty download")
            val total = body.contentLength().takeIf { it > 0 } ?: r.apkSize
            body.byteStream().use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n)
                        read += n
                        if (total > 0) progress((read.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        }
        return out
    }

    /** True if Android lets PixPress open the installer. */
    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))

    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", apk)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }
}
