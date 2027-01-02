package com.worddrill.app.util

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.worddrill.app.data.prefs.SettingsStore
import com.worddrill.app.domain.model.Accent
import com.worddrill.app.domain.next.AppMode
import java.util.Locale

class TtsManager(
    context: Context,
    private val settingsStore: SettingsStore,
) {
    private val app = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile var defaultErrorListener: ((String) -> Unit)? = null

    private var engine: TextToSpeech? = null
    private var enginePackage: String? = null
    private var ready = false
    private var failed: Int? = null
    private var pendingText: String? = null
    private var pendingRateMultiplier = 1.0f
    private var pendingError: ((String) -> Unit)? = null
    private var activeUtteranceId: String? = null
    private var activeUtteranceError: ((String) -> Unit)? = null
    private var utteranceSeq = 0L

    private var appliedAccent: Accent? = null
    private var appliedRate: Float = -1f
    private var missingAccent = false
    private var lastFallback: String? = null

    private fun isNextEn(): Boolean {
        val s = settingsStore.snapshot()
        return s.appMode == AppMode.NEXT && s.nextEnglishUi
    }

    private fun ttsText(zh: String, en: String): String = if (isNextEn()) en else zh

    private fun notifyError(onError: ((String) -> Unit)?, message: String) {
        mainHandler.post { (onError ?: defaultErrorListener)?.invoke(message) }
    }

    private fun initError(status: Int): String = ttsText(
        "系统未提供语音引擎（初始化返回 $status），请在系统设置中安装或启用「文字转语音」",
        "System TTS initialization failed (code $status). Install or enable text-to-speech in system settings.",
    )

    @Synchronized
    fun warmUp() {
        if (engine != null && enginePackage != desiredPackage()) resetEngine()
        if (failed != null || engine != null) return
        createEngine()
    }

    @Synchronized
    fun speak(text: String, rateMultiplier: Float = 1.0f, onError: ((String) -> Unit)? = null) {
        if (settingsStore.snapshot().ttsEnabled) speakIgnoringToggle(text, rateMultiplier, onError)
    }

    @Synchronized
    fun speakIgnoringToggle(text: String, rateMultiplier: Float = 1.0f, onError: ((String) -> Unit)? = null) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (engine != null && enginePackage != desiredPackage()) resetEngine()
        failed?.let {
            notifyError(onError, initError(it))
            return
        }
        val current = engine
        if (current != null && ready) {
            speakNow(current, clean, rateMultiplier, onError)
        } else {
            pendingText = clean
            pendingRateMultiplier = rateMultiplier
            pendingError = onError
            if (current == null) createEngine()
        }
    }

    @Synchronized
    fun refreshEngine() {
        resetEngine()
        failed = null
        ready = false
    }

    @Synchronized
    fun refreshVoice() {
        appliedAccent = null
        appliedRate = -1f
        val current = engine
        if (current != null && ready) runCatching { applyVoice(current) }
    }

    fun accentFallbackWarning(): String? =
        if (missingAccent) "未安装对应英语语音包，暂用通用发音" else null

    fun diagnose(): String {
        val snap = settingsStore.snapshot()
        val locale = if (snap.accent == Accent.UK) Locale.UK else Locale.US
        val langCode = runCatching { engine?.isLanguageAvailable(locale) }.getOrNull() ?: Int.MIN_VALUE
        val langText = when (langCode) {
            TextToSpeech.LANG_AVAILABLE -> "可用"
            TextToSpeech.LANG_COUNTRY_AVAILABLE -> "可用（国家变体）"
            TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE -> "可用（国家/变体）"
            TextToSpeech.LANG_MISSING_DATA -> "缺少语音数据"
            TextToSpeech.LANG_NOT_SUPPORTED -> "不支持"
            Int.MIN_VALUE -> "引擎未初始化"
            else -> "未知($langCode)"
        }
        val packVersion = TtsPack.installedVersion(app)
        return buildString {
            append("当前引擎：").append(if (ready) engineLabel() else "未就绪")
            append("\n离线语音包：")
            append(if (packVersion > 0) "已安装（versionCode $packVersion）" else "未安装")
            append("\n当前口音：").append(snap.accent.label)
            append("\n${snap.accent.label}英语：").append(langText)
            append("\n语速：").append(snap.speechRate).append("×")
            append("\n初始化状态：")
            append(
                when {
                    failed != null -> failed?.let(::initError)
                    ready -> "就绪"
                    engine == null -> "未创建"
                    else -> "初始化中"
                },
            )
            lastFallback?.let { append("\n最近一次回退：").append(it) }
            append("\n如显示「缺少语音数据」，可在设置里下载离线语音包，或在系统「文字转语音」中安装语音数据")
        }
    }

    private fun engineLabel(): String = when (enginePackage) {
        null -> "系统语音"
        TtsPack.ENGINE_PACKAGE -> "离线语音包"
        else -> enginePackage.orEmpty()
    }

    private fun desiredPackage(): String? {
        if (!settingsStore.snapshot().offlineTtsEnabled) return null
        if (!TtsPack.isSupported()) return null
        return if (TtsPack.isInstalled(app)) TtsPack.ENGINE_PACKAGE else null
    }

    private fun createEngine() {
        val wanted = desiredPackage()
        enginePackage = wanted
        val listener = TextToSpeech.OnInitListener { status -> onInit(status) }
        engine = if (wanted == null) {
            TextToSpeech(app, listener)
        } else {
            TextToSpeech(app, listener, wanted)
        }
    }

    @Synchronized
    private fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            engine?.let { configure(it) }
            return
        }

        if (enginePackage != null) {
            settingsStore.setOfflineTtsEnabled(false)
            lastFallback = ttsText(
                "离线语音初始化失败（$status），已切回系统语音",
                "Offline voice initialization failed (code $status). Switched back to system TTS.",
            )
            resetEngine()
            val callback = pendingError
            pendingError = null
            notifyError(callback, lastFallback.orEmpty())
            createEngine()
            return
        }

        fail(status)
    }

    private fun configure(current: TextToSpeech) {
        current.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                synchronized(this@TtsManager) {
                    if (utteranceId != null && utteranceId == activeUtteranceId) {
                        activeUtteranceId = null
                        activeUtteranceError = null
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val matched = synchronized(this@TtsManager) {
                    if (utteranceId != null && utteranceId == activeUtteranceId) {
                        val cb = activeUtteranceError
                        activeUtteranceId = null
                        activeUtteranceError = null
                        true to cb
                    } else {
                        false to null
                    }
                }
                if (matched.first) {
                    notifyError(matched.second, ttsText(
                        "语音生成失败，请检查系统文字转语音或离线语音包",
                        "Speech synthesis failed. Check system TTS or offline voice pack.",
                    ))
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                val matched = synchronized(this@TtsManager) {
                    if (utteranceId != null && utteranceId == activeUtteranceId) {
                        val cb = activeUtteranceError
                        activeUtteranceId = null
                        activeUtteranceError = null
                        true to cb
                    } else {
                        false to null
                    }
                }
                if (matched.first) {
                    notifyError(matched.second, ttsText(
                        "语音生成失败（错误码 $errorCode），请检查系统文字转语音或离线语音包",
                        "Speech synthesis failed (code $errorCode). Check system TTS or offline voice pack.",
                    ))
                }
            }
        })
        ready = true
        val text = pendingText
        val rateMultiplier = pendingRateMultiplier
        val onError = pendingError
        pendingText = null
        pendingRateMultiplier = 1.0f
        pendingError = null
        if (text != null) speakNow(current, text, rateMultiplier, onError) else applyVoice(current)
    }

    private fun applyVoice(current: TextToSpeech, rateMultiplier: Float = 1.0f) {
        val snap = settingsStore.snapshot()
        if (snap.accent != appliedAccent) {
            val preferred = if (snap.accent == Accent.UK) Locale.UK else Locale.US
            var result = runCatching { current.setLanguage(preferred) }
                .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                result = runCatching { current.setLanguage(Locale.ENGLISH) }.getOrDefault(result)
            }
            missingAccent = result == TextToSpeech.LANG_MISSING_DATA ||
                result == TextToSpeech.LANG_NOT_SUPPORTED
            appliedAccent = snap.accent
        }
        val rate = (snap.speechRate * rateMultiplier).coerceIn(0.4f, 2.0f)
        if (rate != appliedRate) {
            if (runCatching { current.setSpeechRate(rate) }.getOrNull() == TextToSpeech.SUCCESS) appliedRate = rate
        }
    }

    private fun speakNow(current: TextToSpeech, text: String, rateMultiplier: Float, onError: ((String) -> Unit)?) {
        val uid = "${UTTERANCE_ID}_${++utteranceSeq}"
        val code = runCatching {
            applyVoice(current, rateMultiplier)
            activeUtteranceId = uid
            activeUtteranceError = onError
            current.speak(text, TextToSpeech.QUEUE_FLUSH, null, uid)
        }.getOrElse { TextToSpeech.ERROR }
        if (code == TextToSpeech.ERROR) {
            activeUtteranceId = null
            activeUtteranceError = null
            notifyError(onError, ttsText(
                "播放失败：语音引擎没有发出声音，可在设置里换用离线语音包",
                "Playback failed: TTS engine produced no audio. Try the offline voice pack in Settings.",
            ))
        } else if (missingAccent) {
            notifyError(onError, ttsText(
                "缺少英语语音数据，可在设置中下载离线语音包或系统语音",
                "Missing English voice data. Install the offline voice pack or system TTS in Settings.",
            ))
        }
    }

    private fun fail(status: Int) {
        failed = status
        val callback = pendingError
        pendingText = null
        pendingRateMultiplier = 1.0f
        pendingError = null
        notifyError(callback, initError(status))
    }

    private fun resetEngine() {
        activeUtteranceId = null
        activeUtteranceError = null
        runCatching { engine?.stop() }
        runCatching { engine?.shutdown() }
        engine = null
        enginePackage = null
        ready = false
        appliedAccent = null
        appliedRate = -1f
    }

    companion object {
        private const val UTTERANCE_ID = "worddrill"
    }
}
