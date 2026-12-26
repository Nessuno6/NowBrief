package com.kakao.taxi.si

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.util.Log
import androidx.core.content.ContextCompat
import com.kakao.taxi.data.model.SiConnectionStatus
import com.kakao.taxi.data.model.SiContextItem
import com.kakao.taxi.data.model.SiStats
import com.kakao.taxi.data.model.SystemIntelligenceSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/**
 * Client bridge into the user's System Intelligence app (`com.nessuno6.systemintelligence`).
 * Queries `content://com.nessuno6.systemintelligence.provider` guarded by
 * `com.nessuno6.systemintelligence.permission.ACCESS_INDEXED_FILES` and respects
 * System Intelligence's Zero-Trust Privacy allowlist.
 *
 * All Binder IPC calls run on a dedicated daemon executor with strict timeouts and
 * [CancellationSignal] so a busy or deadlocked remote SQLite pool can NEVER hang NowBrief.
 */
class SystemIntelligenceClient(private val context: Context) {

    private val ipcExecutor = Executors.newCachedThreadPool { r ->
        Thread(r, "SI-IPC").apply { isDaemon = true }
    }

    fun isInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo(PACKAGE_NAME, 0)
        true
    }.getOrDefault(false)

    fun hasRuntimePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, PERMISSION_ACCESS_INDEXED_FILES) ==
            PackageManager.PERMISSION_GRANTED

    fun openSystemIntelligenceApp(): Boolean = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(PACKAGE_NAME)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    private suspend fun <T> runTimedIpc(
        timeoutMs: Long,
        block: (CancellationSignal) -> T,
    ): T? = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { runCatching { signal.cancel() } }
            ipcExecutor.execute {
                try {
                    val value = block(signal)
                    if (cont.isActive) cont.resume(value)
                } catch (e: SecurityException) {
                    if (cont.isActive) cont.resumeWith(Result.failure(e))
                } catch (e: Throwable) {
                    Log.w(TAG, "SI IPC failed: ${e.message}")
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    suspend fun probeStatusAndStats(): Pair<SiConnectionStatus, SiStats?> = withContext(Dispatchers.IO) {
        if (!isInstalled()) return@withContext SiConnectionStatus.NOT_INSTALLED to null
        if (!hasRuntimePermission()) return@withContext SiConnectionStatus.PERMISSION_REQUIRED to null

        try {
            val uri = Uri.parse("content://$AUTHORITY/stats")
            val result = runTimedIpc(IPC_TIMEOUT_MS) { signal ->
                context.contentResolver.query(uri, null, null, null, null, signal)?.use { c ->
                    if (c.moveToFirst()) {
                        return@runTimedIpc SiConnectionStatus.CONNECTED to SiStats(
                            totalItems = c.getIntOrDefault("total_items", 0),
                            embeddedItems = c.getIntOrDefault("embedded_items", 0),
                            lastRunMs = c.getLongOrDefault("last_run_ms", 0L),
                            lastRunSummary = c.getStringOrEmpty("last_run_summary"),
                            modelSignature = c.getStringOrEmpty("model_signature"),
                        )
                    }
                }
                SiConnectionStatus.CONNECTED to SiStats()
            }
            if (result == null) {
                Log.w(TAG, "System Intelligence stats query timed out after ${IPC_TIMEOUT_MS}ms (provider busy/locked)")
                SiConnectionStatus.CONNECTED to null
            } else {
                result
            }
        } catch (_: SecurityException) {
            SiConnectionStatus.LOCKED_IN_SI to null
        } catch (_: Exception) {
            SiConnectionStatus.LOCKED_IN_SI to null
        }
    }

    /**
     * Collects a privacy-preserving on-device snapshot from System Intelligence for NowBrief:
     * upcoming/today calendar events, recent 24h notifications, and recent indexed files/photos.
     */
    suspend fun fetchBriefSnapshot(): SystemIntelligenceSnapshot = withContext(Dispatchers.IO) {
        val (status, stats) = probeStatusAndStats()
        if (status != SiConnectionStatus.CONNECTED) {
            return@withContext SystemIntelligenceSnapshot(
                status = status,
                stats = stats,
            )
        }
        // If stats itself timed out (stats == null), skip heavy queries so we never stall the brief
        if (stats == null) {
            return@withContext SystemIntelligenceSnapshot(
                status = SiConnectionStatus.CONNECTED,
                stats = null,
                fetchedAtMs = System.currentTimeMillis(),
            )
        }

        val nowMs = System.currentTimeMillis()
        val windowStartMs = nowMs - 2 * 60 * 60 * 1000L       // 2 hours ago (in-progress events)
        val windowEndMs = nowMs + 7L * 24 * 60 * 60 * 1000L   // next 7 days only (no far-future holidays)
        val notifCutoffMs = nowMs - 24 * 60 * 60 * 1000L      // last 24 hours

        // Query a large batch because System Intelligence orders by timestamp DESC (far-future holidays first)
        val allCalendar = runCatching { queryItemsByType("CALENDAR", 250) }.getOrDefault(emptyList())
        val relevantCalendar = allCalendar
            .filter { it.timestampMs in windowStartMs..windowEndMs }
            .sortedBy { it.timestampMs }
            .distinctBy { "${it.title.lowercase()}|${it.timestampMs / 3_600_000L}" }
            .take(6)

        val notifications = runCatching { queryItemsByType("NOTIFICATION", 40) }
            .getOrDefault(emptyList())
            .filter { it.timestampMs == 0L || it.timestampMs >= notifCutoffMs }
            .distinctBy { "${it.title}|${it.subtitle}".lowercase() }
            .take(15)

        val recentFiles = runCatching { queryItemsByType("FILE", 12) }
            .getOrDefault(emptyList())
            .take(6)

        val recentPhotos = runCatching { queryItemsByType("PHOTO", 30) }
            .getOrDefault(emptyList())
            .filter { it.uri.isNotBlank() }
            .take(24)

        val (llmReady, llmName) = probeLocalLlmStatus()

        SystemIntelligenceSnapshot(
            status = SiConnectionStatus.CONNECTED,
            stats = stats,
            calendarEvents = relevantCalendar,
            recentNotifications = notifications,
            recentFiles = recentFiles,
            recentPhotos = recentPhotos,
            localLlmReady = llmReady,
            localLlmName = llmName,
            fetchedAtMs = nowMs,
        )
    }

    suspend fun search(
        query: String,
        type: String? = null,
        semantic: Boolean = true,
        limit: Int = 15,
    ): Result<List<SiContextItem>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext Result.success(emptyList())
        if (!isInstalled() || !hasRuntimePermission()) return@withContext Result.success(emptyList())

        runCatching {
            val builder = Uri.parse("content://$AUTHORITY/search").buildUpon()
                .appendQueryParameter("q", clean)
                .appendQueryParameter("semantic", if (semantic) "true" else "false")
                .appendQueryParameter("limit", limit.coerceIn(1, 50).toString())
            if (!type.isNullOrBlank()) {
                builder.appendQueryParameter("type", type)
            }
            queryItemsCursor(builder.build())
        }
    }

    suspend fun probeLocalLlmStatus(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (!isInstalled() || !hasRuntimePermission()) return@withContext false to ""
        runCatching {
            runTimedIpc(IPC_TIMEOUT_MS) {
                val bundle = context.contentResolver.call(
                    Uri.parse("content://$AUTHORITY"),
                    METHOD_LOCAL_LLM_STATUS,
                    null,
                    null,
                )
                val ready = bundle?.getBoolean("ready", false) == true
                val modelName = bundle?.getString("model_name").orEmpty()
                ready to modelName
            } ?: (false to "")
        }.getOrDefault(false to "")
    }

    /**
     * Runs an on-device prompt through System Intelligence's local LLM bridge
     * (Gemini Nano via AICore or LiteRT-LM Qwen) as a zero-API-key local fallback.
     */
    suspend fun runLocalLlm(system: String, prompt: String): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            if (!isInstalled()) {
                return@withContext Result.failure(IllegalStateException("System Intelligence is not installed"))
            }
            if (!hasRuntimePermission()) {
                return@withContext Result.failure(SecurityException("System Intelligence permission required"))
            }
            runCatching {
                val extras = Bundle().apply {
                    putString("system", system)
                    putString("prompt", prompt)
                    putBoolean("prefer_overnight", false)
                }
                val bundle = runTimedIpc(LLM_IPC_TIMEOUT_MS) {
                    context.contentResolver.call(
                        Uri.parse("content://$AUTHORITY"),
                        METHOD_RUN_LOCAL_LLM,
                        prompt,
                        extras,
                    )
                } ?: throw IllegalStateException("System Intelligence on-device LLM timed out")
                val ok = bundle.getBoolean("ok", false)
                val reply = bundle.getString("reply").orEmpty().trim()
                val modelName = bundle.getString("model_name").orEmpty().ifBlank { "System Intelligence AI" }
                if (!ok || reply.isBlank()) {
                    val err = bundle.getString("error").orEmpty().ifBlank { "On-device model unavailable" }
                    throw IllegalStateException(err)
                }
                reply to modelName
            }
        }

    private suspend fun queryItemsByType(type: String, limit: Int): List<SiContextItem> {
        val uri = Uri.parse("content://$AUTHORITY/items").buildUpon()
            .appendQueryParameter("type", type)
            .appendQueryParameter("limit", limit.coerceIn(1, 500).toString())
            .build()
        return queryItemsCursor(uri)
    }

    private suspend fun queryItemsCursor(uri: Uri): List<SiContextItem> {
        return runTimedIpc(IPC_TIMEOUT_MS) { signal ->
            val list = mutableListOf<SiContextItem>()
            context.contentResolver.query(uri, null, null, null, null, signal)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getStringOrEmpty("id")
                    if (id.isBlank()) continue
                    list.add(
                        SiContextItem(
                            id = id,
                            type = c.getStringOrEmpty("type").ifBlank { "FILE" },
                            title = c.getStringOrEmpty("title"),
                            subtitle = c.getStringOrEmpty("subtitle"),
                            shortDescription = c.getStringOrEmpty("short_description"),
                            bodyText = c.getStringOrEmpty("body_text"),
                            tags = c.getStringOrEmpty("tags"),
                            uri = c.getStringOrEmpty("uri"),
                            timestampMs = c.getLongOrDefault("timestamp_ms", 0L),
                        ),
                    )
                }
            }
            list
        }.orEmpty()
    }

    private fun Cursor.getStringOrEmpty(col: String): String {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getString(idx).orEmpty() else ""
    }

    private fun Cursor.getIntOrDefault(col: String, fallback: Int): Int {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getInt(idx) else fallback
    }

    private fun Cursor.getLongOrDefault(col: String, fallback: Long): Long {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getLong(idx) else fallback
    }

    companion object {
        private const val TAG = "SystemIntelligenceClient"
        private const val IPC_TIMEOUT_MS = 3_000L
        private const val LLM_IPC_TIMEOUT_MS = 20_000L
        const val PACKAGE_NAME = "com.nessuno6.systemintelligence"
        const val AUTHORITY = "com.nessuno6.systemintelligence.provider"
        const val PERMISSION_ACCESS_INDEXED_FILES =
            "com.nessuno6.systemintelligence.permission.ACCESS_INDEXED_FILES"
        const val METHOD_LOCAL_LLM_STATUS = "local_llm_status"
        const val METHOD_RUN_LOCAL_LLM = "run_local_llm"
    }
}
