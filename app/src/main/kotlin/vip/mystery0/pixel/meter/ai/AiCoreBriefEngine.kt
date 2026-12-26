package com.kakao.taxi.ai

import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class AiCoreAvailability {
    CHECKING,
    READY,
    DOWNLOADABLE,
    DOWNLOADING,
    UNAVAILABLE,
}

data class AiCoreStatus(
    val availability: AiCoreAvailability = AiCoreAvailability.CHECKING,
    val label: String = "Checking AICore…",
    val bytesDownloaded: Long = 0L,
    val lastError: String? = null,
) {
    val isReady: Boolean get() = availability == AiCoreAvailability.READY
    val isDownloadable: Boolean get() = availability == AiCoreAvailability.DOWNLOADABLE
    val isDownloading: Boolean get() = availability == AiCoreAvailability.DOWNLOADING
}

/**
 * 100% on-device generative AI engine backed by Android AICore (ML Kit GenAI Prompt API — Gemini Nano).
 *
 * Strict zero-idle-memory lifecycle:
 * - Status checks use a short-lived client closed immediately in `finally` (never warms up or pins weights).
 * - Inference loads/binds AICore strictly on-demand, schedules a 15-second idle auto-unload failsafe,
 *   and callers invoke [unload] immediately once generation finishes.
 * - Backgrounding (`ON_STOP` / `onTrimMemory`) also triggers immediate release so no model stays loaded.
 */
class AiCoreBriefEngine {

    companion object {
        private const val TAG = "AiCoreBriefEngine"
        private const val IDLE_UNLOAD_TIMEOUT_MS = 15_000L
    }

    private val mutex = Mutex()
    private val lifecycleScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var client: GenerativeModel? = null
    private var warmedUp = false
    private var idleUnloadJob: Job? = null

    private val _status = MutableStateFlow(AiCoreStatus())
    val status: StateFlow<AiCoreStatus> = _status.asStateFlow()

    val isModelLoaded: Boolean get() = client != null

    private fun getOrCreateClientLocked(): GenerativeModel {
        idleUnloadJob?.cancel()
        idleUnloadJob = null
        return client ?: Generation.getClient().also { client = it }
    }

    private fun closeClientLocked(reason: String) {
        idleUnloadJob?.cancel()
        idleUnloadJob = null
        val current = client
        client = null
        warmedUp = false
        if (current != null) {
            runCatching { current.close() }
            Log.d(TAG, "AICore model client released ($reason)")
        }
    }

    private fun scheduleIdleUnloadLocked() {
        idleUnloadJob?.cancel()
        idleUnloadJob = lifecycleScope.launch {
            delay(IDLE_UNLOAD_TIMEOUT_MS)
            mutex.withLock {
                closeClientLocked("idle timeout")
            }
        }
    }

    /**
     * Checks whether Gemini Nano via Android AICore is AVAILABLE, DOWNLOADABLE, DOWNLOADING, or UNAVAILABLE.
     * Uses a temporary client closed immediately in `finally` so no model stays loaded just from a status probe.
     */
    suspend fun inspectStatus(): AiCoreStatus = withContext(Dispatchers.IO) {
        mutex.withLock {
            val existing = client
            val probe = existing ?: runCatching { Generation.getClient() }.getOrNull()
            val result = try {
                if (probe == null) {
                    AiCoreStatus(availability = AiCoreAvailability.UNAVAILABLE, label = "AICore unavailable")
                } else {
                    when (withTimeoutOrNull(5_000L) { probe.checkStatus() }) {
                        FeatureStatus.AVAILABLE -> AiCoreStatus(
                            availability = AiCoreAvailability.READY,
                            label = "Gemini Nano · AICore Ready",
                        )
                        FeatureStatus.DOWNLOADABLE -> AiCoreStatus(
                            availability = AiCoreAvailability.DOWNLOADABLE,
                            label = "Gemini Nano available to download",
                        )
                        FeatureStatus.DOWNLOADING -> AiCoreStatus(
                            availability = AiCoreAvailability.DOWNLOADING,
                            label = "Downloading Gemini Nano…",
                        )
                        null -> AiCoreStatus(
                            availability = AiCoreAvailability.UNAVAILABLE,
                            label = "AICore busy (timed out)",
                        )
                        else -> AiCoreStatus(
                            availability = AiCoreAvailability.UNAVAILABLE,
                            label = "AICore unavailable on this device",
                        )
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "inspectStatus failed: ${t.message}")
                AiCoreStatus(
                    availability = AiCoreAvailability.UNAVAILABLE,
                    label = "AICore unavailable",
                    lastError = t.message,
                )
            } finally {
                if (existing == null && probe != null) {
                    runCatching { probe.close() }
                }
            }
            _status.value = result
            result
        }
    }

    /**
     * Downloads Gemini Nano via Android AICore if the device reports FeatureStatus.DOWNLOADABLE,
     * then immediately releases the client when download completes or fails.
     */
    suspend fun downloadModelIfNeeded(onBytesProgress: (Long) -> Unit = {}): Result<Unit> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val model = try {
                    getOrCreateClientLocked()
                } catch (t: Throwable) {
                    return@withLock Result.failure(t)
                }
                try {
                    when (model.checkStatus()) {
                        FeatureStatus.AVAILABLE -> {
                            _status.value = AiCoreStatus(
                                availability = AiCoreAvailability.READY,
                                label = "Gemini Nano · AICore Ready",
                            )
                            return@withLock Result.success(Unit)
                        }
                        FeatureStatus.UNAVAILABLE -> {
                            val msg = "AICore is not supported on this device"
                            _status.value = AiCoreStatus(
                                availability = AiCoreAvailability.UNAVAILABLE,
                                label = "AICore unavailable",
                                lastError = msg,
                            )
                            return@withLock Result.failure(IllegalStateException(msg))
                        }
                        else -> Unit
                    }

                    _status.value = AiCoreStatus(
                        availability = AiCoreAvailability.DOWNLOADING,
                        label = "Downloading Gemini Nano…",
                    )

                    var failed: Throwable? = null
                    model.download().collect { downloadStatus ->
                        when (downloadStatus) {
                            is DownloadStatus.DownloadStarted -> Log.d(TAG, "AICore Gemini Nano download started")
                            is DownloadStatus.DownloadProgress -> {
                                val bytes = downloadStatus.totalBytesDownloaded
                                val mb = bytes / (1024L * 1024L)
                                _status.value = AiCoreStatus(
                                    availability = AiCoreAvailability.DOWNLOADING,
                                    label = if (mb > 0) "Downloading Gemini Nano (${mb} MB)…" else "Downloading Gemini Nano…",
                                    bytesDownloaded = bytes,
                                )
                                onBytesProgress(bytes)
                            }
                            is DownloadStatus.DownloadCompleted -> {
                                Log.d(TAG, "AICore Gemini Nano download completed")
                                _status.value = AiCoreStatus(
                                    availability = AiCoreAvailability.READY,
                                    label = "Gemini Nano · AICore Ready",
                                )
                            }
                            is DownloadStatus.DownloadFailed -> {
                                failed = downloadStatus.e
                                Log.e(TAG, "AICore download failed: ${downloadStatus.e.message}")
                            }
                        }
                    }

                    val downloadError = failed
                    if (downloadError != null) {
                        _status.value = AiCoreStatus(
                            availability = AiCoreAvailability.DOWNLOADABLE,
                            label = "Gemini Nano download failed",
                            lastError = downloadError.message,
                        )
                        Result.failure(downloadError)
                    } else {
                        _status.value = AiCoreStatus(
                            availability = AiCoreAvailability.READY,
                            label = "Gemini Nano · AICore Ready",
                        )
                        Result.success(Unit)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.e(TAG, "downloadModelIfNeeded error", t)
                    _status.value = AiCoreStatus(
                        availability = AiCoreAvailability.UNAVAILABLE,
                        label = "AICore download failed",
                        lastError = t.message,
                    )
                    Result.failure(t)
                } finally {
                    closeClientLocked("download finished")
                }
            }
        }

    /**
     * Runs an on-device prompt against Gemini Nano via AICore.
     * Binds strictly on-demand and arms the 15s idle auto-unload failsafe
     * (callers should also invoke [unload] immediately when done).
     */
    suspend fun generate(
        systemInstruction: String,
        prompt: String,
        temperature: Float = 0.25f,
        topK: Int = 10,
        maxOutputTokens: Int = 512,
    ): Result<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            var keepIdleTimer = false
            try {
                val model = getOrCreateClientLocked()
                val featureStatus = withTimeoutOrNull(5_000L) { model.checkStatus() }
                if (featureStatus != FeatureStatus.AVAILABLE) {
                    val state = when (featureStatus) {
                        FeatureStatus.DOWNLOADABLE -> AiCoreStatus(
                            availability = AiCoreAvailability.DOWNLOADABLE,
                            label = "Gemini Nano not downloaded yet",
                        )
                        FeatureStatus.DOWNLOADING -> AiCoreStatus(
                            availability = AiCoreAvailability.DOWNLOADING,
                            label = "Downloading Gemini Nano…",
                        )
                        else -> AiCoreStatus(
                            availability = AiCoreAvailability.UNAVAILABLE,
                            label = "AICore unavailable on this device",
                        )
                    }
                    _status.value = state
                    closeClientLocked("feature unavailable")
                    return@withLock Result.failure(IllegalStateException(state.label))
                }

                _status.value = AiCoreStatus(
                    availability = AiCoreAvailability.READY,
                    label = "Gemini Nano · AICore Ready",
                )

                if (!warmedUp) {
                    runCatching { model.warmup() }
                    warmedUp = true
                }

                val fullPrompt = buildString {
                    if (systemInstruction.isNotBlank()) {
                        appendLine(systemInstruction.trim())
                        appendLine()
                    }
                    append(prompt.trim())
                }

                val response = withTimeoutOrNull(25_000L) {
                    model.generateContent(
                        generateContentRequest(TextPart(fullPrompt)) {
                            this.temperature = temperature
                            this.topK = topK
                            this.candidateCount = 1
                            this.maxOutputTokens = maxOutputTokens
                        },
                    )
                } ?: run {
                    closeClientLocked("generate timeout")
                    return@withLock Result.failure(IllegalStateException("AICore generation timed out"))
                }

                keepIdleTimer = true
                val rawText = response.candidates.firstOrNull()?.text?.trim().orEmpty()
                if (rawText.isBlank()) {
                    Result.failure(IllegalStateException("AICore returned an empty response"))
                } else {
                    Result.success(stripCodeFences(rawText))
                }
            } catch (ce: CancellationException) {
                closeClientLocked("cancelled")
                throw ce
            } catch (t: Throwable) {
                Log.w(TAG, "AICore generate failed: ${t.message}")
                closeClientLocked("error")
                Result.failure(t)
            } finally {
                if (keepIdleTimer && client != null) {
                    scheduleIdleUnloadLocked()
                }
            }
        }
    }

    /**
     * Immediately releases the AICore GenerativeModel client under lock so zero model
     * weights or NPU sessions remain bound while idle.
     */
    suspend fun unload(reason: String = "explicit unload") = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeClientLocked(reason)
        }
    }

    /**
     * Non-blocking release safe to call from Android lifecycle callbacks (`ON_STOP`, `onTrimMemory`).
     */
    fun unloadAsync(reason: String = "background/trim") {
        if (client == null && idleUnloadJob == null) return
        lifecycleScope.launch {
            mutex.withLock {
                closeClientLocked(reason)
            }
        }
    }

    /**
     * Synchronous release on teardown.
     */
    fun close() {
        closeClientLocked("teardown")
    }

    private fun stripCodeFences(raw: String): String {
        val stripped = raw
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val fenceStart = stripped.indexOf("```")
        return if (fenceStart >= 0) {
            val inner = stripped.substring(fenceStart)
                .removePrefix("```json")
                .removePrefix("```")
                .trim()
            inner.substringBefore("```").trim()
        } else {
            stripped
        }
    }
}
