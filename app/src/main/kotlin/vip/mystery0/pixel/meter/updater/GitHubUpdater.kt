package com.kakao.taxi.updater

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kakao.taxi.BuildConfig
import com.kakao.taxi.MainActivity
import com.kakao.taxi.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

data class ReleaseUpdateInfo(
    val versionName: String,
    val displayVersion: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val htmlUrl: String,
    val isBeta: Boolean = false,
    val hasUpdate: Boolean = false,
)

/**
 * In-app auto-updater targeting the public GitHub repository (`Nessuno6/NowBrief`).
 * Checks GitHub Releases every 24 hours via WorkManager and supports manual checks on demand.
 */
object GitHubUpdater {
    private const val UPDATE_WORK_NAME = "nowbrief_daily_update_check"
    const val CHANNEL_UPDATES = "nowbrief_updates"
    private const val NOTIF_ID_UPDATE = 4302

    val repoReleasesUrl: String
        get() = "https://github.com/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases"

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_UPDATES) == null) {
                val channel = NotificationChannel(
                    CHANNEL_UPDATES,
                    "App Updates",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Notifies when a new NowBrief release is available on GitHub"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun scheduleDailyUpdateCheck(context: Context) {
        ensureNotificationChannel(context)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UPDATE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME,
        betaMode: Boolean = false,
    ): Result<ReleaseUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val owner = BuildConfig.GITHUB_OWNER
            val repo = BuildConfig.GITHUB_REPO
            val apiUrl = if (betaMode) {
                "https://api.github.com/repos/$owner/$repo/releases"
            } else {
                "https://api.github.com/repos/$owner/$repo/releases/latest"
            }

            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "NowBrief/$currentVersion")
            }

            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@runCatching ReleaseUpdateInfo(
                    versionName = currentVersion,
                    displayVersion = currentVersion,
                    releaseNotes = "No GitHub releases published yet.",
                    apkDownloadUrl = "",
                    htmlUrl = repoReleasesUrl,
                    hasUpdate = false,
                )
            }
            if (code !in 200..299) {
                throw IllegalStateException("GitHub API returned HTTP $code")
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json: JSONObject = if (betaMode) {
                val arr = JSONArray(body)
                if (arr.length() == 0) {
                    return@runCatching ReleaseUpdateInfo(
                        versionName = currentVersion,
                        displayVersion = currentVersion,
                        releaseNotes = "No releases found.",
                        apkDownloadUrl = "",
                        htmlUrl = repoReleasesUrl,
                        hasUpdate = false,
                    )
                }
                arr.getJSONObject(0)
            } else {
                JSONObject(body)
            }

            val tagName = json.optString("tag_name", "")
            val cleanedTag = tagName.trimStart('v', 'V')
            val isPrerelease = json.optBoolean("prerelease", false)
            val htmlUrl = json.optString("html_url", "").ifBlank { repoReleasesUrl }
            val notes = json.optString("body", "").trim().ifBlank { "Bug fixes and improvements." }

            var apkUrl = ""
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        break
                    }
                }
            }

            val hasUpdate = cleanedTag.isNotBlank() && isNewerVersion(cleanedTag, currentVersion)
            ReleaseUpdateInfo(
                versionName = cleanedTag.ifBlank { currentVersion },
                displayVersion = if (isPrerelease && cleanedTag.isNotBlank()) "$cleanedTag (beta)" else cleanedTag.ifBlank { currentVersion },
                releaseNotes = notes,
                apkDownloadUrl = apkUrl.ifBlank { htmlUrl },
                htmlUrl = htmlUrl,
                isBeta = isPrerelease,
                hasUpdate = hasUpdate,
            )
        }
    }

    fun postUpdateNotification(context: Context, info: ReleaseUpdateInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureNotificationChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val firstLine = info.releaseNotes.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() && !it.startsWith("#") }
            .orEmpty()
            .ifBlank { "Tap to download and install the update." }

        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_nowbrief)
            .setContentTitle("NowBrief ${info.displayVersion} available")
            .setContentText(firstLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(info.releaseNotes.take(400)))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIF_ID_UPDATE, notification)
    }

    /**
     * Compares semver strings (stripping leading 'v' and pre-release suffixes).
     * A stable release with the same base version is considered newer than a pre-release.
     */
    fun isNewerVersion(latest: String, current: String): Boolean {
        val cleanLatest = latest.trimStart('v', 'V')
        val cleanCurrent = current.trimStart('v', 'V')
        fun base(v: String) = v.substringBefore("-").substringBefore("+")
        val latestParts = base(cleanLatest).split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val currentParts = base(cleanCurrent).split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        val latestIsPre = cleanLatest.contains("-") || cleanLatest.contains(".dev")
        val currentIsPre = cleanCurrent.contains("-") || cleanCurrent.contains(".dev")
        return !latestIsPre && currentIsPre
    }
}

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val result = GitHubUpdater.checkForUpdate(BuildConfig.VERSION_NAME, betaMode = false)
        result.getOrNull()?.let { info ->
            if (info.hasUpdate) {
                GitHubUpdater.postUpdateNotification(applicationContext, info)
            }
        }
        return Result.success()
    }
}
