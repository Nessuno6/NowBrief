package com.kakao.taxi.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.kakao.taxi.data.RelevantBriefCard
import com.kakao.taxi.data.model.BriefState
import com.kakao.taxi.data.repository.HealthConnectRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 100% on-device Audio Brief narrator powered by Android TextToSpeech (zero API keys).
 * Matches Samsung One UI Now Brief's "Listen" audio briefing experience: composes a calm,
 * natural spoken summary from the active cards and reads it aloud cleanly.
 */
class BriefAudioPlayer(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pendingScript: String? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    fun toggleSpeak(
        heroTitle: String,
        heroSubtitle: String,
        cards: List<RelevantBriefCard>,
        state: BriefState,
        health: HealthConnectRepository.HealthSnapshot?,
    ) {
        if (_isSpeaking.value) {
            stop()
            return
        }
        val script = buildSpokenScript(heroTitle, heroSubtitle, cards, state, health)
        speak(script)
    }

    fun speak(script: String) {
        if (script.isBlank()) return
        if (tts == null) {
            pendingScript = script
            _isSpeaking.value = true
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.let { engine ->
                        val loc = Locale.getDefault()
                        val res = engine.setLanguage(loc)
                        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                            engine.setLanguage(Locale.US)
                        }
                        engine.setSpeechRate(1.02f)
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                _isSpeaking.value = true
                            }

                            override fun onDone(utteranceId: String?) {
                                _isSpeaking.value = false
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                _isSpeaking.value = false
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                _isSpeaking.value = false
                            }
                        })
                    }
                    ready = true
                    val toPlay = pendingScript
                    pendingScript = null
                    if (!toPlay.isNullOrBlank()) {
                        tts?.speak(toPlay, TextToSpeech.QUEUE_FLUSH, null, "nowbrief-audio")
                    }
                } else {
                    ready = false
                    pendingScript = null
                    _isSpeaking.value = false
                }
            }
            return
        }

        if (ready) {
            _isSpeaking.value = true
            tts?.speak(script, TextToSpeech.QUEUE_FLUSH, null, "nowbrief-audio")
        } else {
            pendingScript = script
            _isSpeaking.value = true
        }
    }

    fun stop() {
        pendingScript = null
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    fun shutdown() {
        pendingScript = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
        _isSpeaking.value = false
    }

    companion object {
        fun buildSpokenScript(
            heroTitle: String,
            heroSubtitle: String,
            cards: List<RelevantBriefCard>,
            state: BriefState,
            health: HealthConnectRepository.HealthSnapshot?,
        ): String {
            val parts = mutableListOf<String>()
            parts.add("$heroTitle. $heroSubtitle")

            val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
            for (card in cards.take(6)) {
                when (card) {
                    is RelevantBriefCard.Weather -> {
                        val w = state.weather
                        if (card.focusTomorrow && w.tomorrowCondition.isNotBlank() && w.tomorrowHighTemp != null && w.tomorrowLowTemp != null) {
                            parts.add("Weather in ${w.cityName}: currently ${w.temperature.toInt()} degrees and ${w.condition}. Tomorrow expect ${w.tomorrowCondition}, highs of ${w.tomorrowHighTemp.toInt()} and lows of ${w.tomorrowLowTemp.toInt()} degrees.")
                        } else {
                            parts.add("Weather in ${w.cityName}: ${w.temperature.toInt()} degrees and ${w.condition}, with a high of ${w.highTemp.toInt()} and a low of ${w.lowTemp.toInt()}.")
                        }
                    }
                    is RelevantBriefCard.Events -> {
                        val titles = card.events.take(3).joinToString(", ") { it.title }
                        parts.add("${card.leadSentence} $titles.")
                    }
                    is RelevantBriefCard.NextAlarm -> {
                        if (card.isSet && card.triggerTimeMs > 0L) {
                            parts.add("Your next alarm is set for ${timeFmt.format(Date(card.triggerTimeMs))}.")
                        } else {
                            parts.add(card.leadSentence)
                        }
                    }
                    is RelevantBriefCard.Sleep -> {
                        val h = card.breakdown.actualMinutes / 60
                        val m = card.breakdown.actualMinutes % 60
                        parts.add("You slept $h hours and $m minutes with ${card.breakdown.efficiency} percent efficiency.")
                    }
                    is RelevantBriefCard.Energy -> {
                        val bits = mutableListOf<String>()
                        val steps = health?.steps ?: card.health.steps
                        if (steps > 0L) bits.add("$steps steps")
                        val hr = health?.heartRate?.latestBpm ?: card.health.heartRate?.latestBpm
                        if (hr != null) bits.add("heart rate $hr beats per minute")
                        if (bits.isNotEmpty()) {
                            parts.add("Health update: ${bits.joinToString(", ")}.")
                        }
                    }
                    is RelevantBriefCard.FocusAndTasks -> {
                        val goal = card.focus?.goal.orEmpty()
                        val openTasks = card.tasks.count { !it.done }
                        if (goal.isNotBlank()) parts.add("Today's focus: $goal.")
                        if (openTasks > 0) parts.add("You have $openTasks open reminder${if (openTasks == 1) "" else "s"}.")
                    }
                    is RelevantBriefCard.DailyRecap -> {
                        if (card.daySummary.isNotBlank()) parts.add(card.daySummary)
                    }
                    is RelevantBriefCard.News -> {
                        val topHeadlines = state.news.filter { it.category != "System" }.take(2).joinToString(". ") { it.title }
                        if (topHeadlines.isNotBlank()) parts.add("Top headlines: $topHeadlines.")
                    }
                    is RelevantBriefCard.DeviceHealth -> {
                        parts.add(card.leadSentence)
                    }
                    else -> Unit
                }
            }
            return parts.joinToString(" ").trim()
        }
    }
}
