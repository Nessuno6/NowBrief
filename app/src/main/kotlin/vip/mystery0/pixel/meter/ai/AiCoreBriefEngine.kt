package com.kakao.taxi.ai

import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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
 * Requires zero API keys and keeps all personal System Intelligence context on the device NPU.
 */
class AiCoreBriefEngine {

    companion object {
        private const val TAG = "AiCoreBriefEngine"
    }

    private val mutex = Mutex()
    private var client: GenerativeModel? = null
    private var warmedUp = false

    private val _status = MutableStateFlow(AiCoreStatus())
    val status: StateFlow<AiCoreStatus> = _status.asStateFlow()

    private fun getOrCreateClient(): GenerativeModel {
        return client ?: Generation.getClient().also { client = it }
    }

    /**
     * Checks whether Gemini Nano via Android AICore is AVAILABLE, DOWNLOADABLE, DOWNLOADING, or UNAVAILABLE.
     */
    suspend fun inspectStatus(): AiCoreStatus = withContext(Dispatchers.IO) {
        mutex.withLock {
            val result = runCatching {
                when (getOrCreateClient().checkStatus()) {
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
                    else -> AiCoreStatus(
                        availability = AiCoreAvailability.UNAVAILABLE,
                        label = "AICore unavailable on this device",
                    )
                }
            }.getOrElse { err ->
                Log.w(TAG, "inspectStatus failed: ${err.message}")
                AiCoreStatus(
                    availability = AiCoreAvailability.UNAVAILABLE,
                    label = "AICore unavailable",
                    lastError = err.message,
                )
            }
            _status.value = result
            result
        }
    }

    /**
     * Downloads Gemini Nano via Android AICore if the device reports FeatureStatus.DOWNLOADABLE.
     */
    suspend fun downloadModelIfNeeded(onBytesProgress: (Long) -> Unit = {}): Result<Unit> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                try {
                    val model = getOrCreateClient()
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
                            is DownloadStatus.DownloadStarted -> {
                                Log.d(TAG, "AICore Gemini Nano download started")
                            }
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
                }
            }
        }

    /**
     * Runs an on-device prompt against Gemini Nano via AICore.
     * Automatically warms up once and strips markdown fences if present.
     */
    suspend fun generate(
        systemInstruction: String,
        prompt: String,
        temperature: Float = 0.25f,
        topK: Int = 10,
        maxOutputTokens: Int = 512,
    ): Result<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val model = getOrCreateClient()
                val featureStatus = model.checkStatus()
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

                val response = model.generateContent(
                    generateContentRequest(TextPart(fullPrompt)) {
                        this.temperature = temperature
                        this.topK = topK
                        this.candidateCount = 1
                        this.maxOutputTokens = maxOutputTokens
                    },
                )

                val rawText = response.candidates.firstOrNull()?.text?.trim().orEmpty()
                if (rawText.isBlank()) {
                    Result.failure(IllegalStateException("AICore returned an empty response"))
                } else {
                    Result.success(stripCodeFences(rawText))
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(TAG, "AICore generate failed: ${t.message}")
                Result.failure(t)
            }
        }
    }

    /**
     * Releases the underlying AICore GenerativeModel client.
     * Call when the owning application/repository scope is torn down.
     */
    fun close() {
        val current = client
        client = null
        warmedUp = false
        if (current != null) {
            runCatching { current.close() }
        }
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
