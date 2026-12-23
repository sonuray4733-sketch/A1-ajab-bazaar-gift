package com.example.data.ai

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.model.AppLanguage
import com.google.firebase.ai.type.InlineData
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.LiveServerContent
import com.google.firebase.ai.type.LiveServerGoAway
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.sqrt

enum class VoiceCallPhase {
  IDLE,
  RINGING,
  SPEAKING,
  LISTENING,
  THINKING,
  PAUSED,
}

data class VoiceCallUiState(
  val isActive: Boolean = false,
  val assistantName: String = "Riya",
  val roleTitle: String = "Support Desk",
  val phase: VoiceCallPhase = VoiceCallPhase.IDLE,
  val elapsedSeconds: Int = 0,
  val isMuted: Boolean = false,
  val isSpeakerOn: Boolean = true,
  val partialTranscript: String = "",
  val lastSpokenReply: String = "",
  val statusMessage: String = "",
  val micLevel: Float = 0f,
  val isDeviceMediaMuted: Boolean = false,
  val hasMicPermission: Boolean = true,
  val isSpeechRecognitionAvailable: Boolean = true,
)

@OptIn(PublicPreviewAPI::class)
class AiVoiceCallManager(
  private val appContext: Context,
  private val scope: CoroutineScope,
  private val onProcessSpokenText: suspend (String) -> String,
  private val onProcessSpokenAudio: suspend (ByteArray) -> VoiceAudioTurnResult,
  private val onStreamCloudSpeech: suspend (String, AppLanguage, (ByteArray) -> Unit) -> Boolean,
  private val onConnectLiveSession: suspend (AppLanguage) -> LiveSession?,
  private val onRecordVoiceTurn: (String, String) -> Unit,
  private val onGetLastSpeechError: () -> String? = { null },
) {
  companion object {
    private const val TAG = "AiVoiceCall"
    private const val OUTPUT_SAMPLE_RATE = 24_000
    private const val INPUT_SAMPLE_RATE = 16_000
    private const val FRAME_SAMPLES = 640 // 40ms @ 16kHz
    private const val MAX_TURN_RECORD_MS = 10_000L
    private const val SILENCE_END_MS = 650L
    private const val IDLE_LISTEN_TIMEOUT_MS = 28_000L
  }

  private val mainHandler = Handler(Looper.getMainLooper())
  private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

  private val _state = MutableStateFlow(VoiceCallUiState())
  val state: StateFlow<VoiceCallUiState> = _state.asStateFlow()

  private var currentLanguage: AppLanguage = AppLanguage.EN
  private var currentShopName: String = "A1 AJAB BAZAAR GIFT"
  private var callJob: Job? = null
  private var timerJob: Job? = null
  private var speakJob: Job? = null
  private var listenJob: Job? = null
  private var liveReceiveJob: Job? = null
  private var liveMicJob: Job? = null
  private var toneGenerator: ToneGenerator? = null

  @Volatile
  private var liveSession: LiveSession? = null

  @Volatile
  private var isLiveModeActive = false

  @Volatile
  private var activeAudioTrack: AudioTrack? = null

  @Volatile
  private var activeAudioRecord: AudioRecord? = null

  private val forceFinishRecording = AtomicBoolean(false)
  private val speechStartedInCurrentListen = AtomicBoolean(false)
  private val lastModelAudioWriteMs = AtomicLong(0L)
  private val liveTurnReceivedCount = AtomicLong(0L)

  private var audioFocusRequest: AudioFocusRequest? = null

  // Offline safety-net Android TTS only used if cloud TTS fails
  private var fallbackTts: TextToSpeech? = null
  @Volatile
  private var fallbackTtsReady = false

  private fun hasRecordPermission(): Boolean =
    ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED

  private fun refreshVolumeWarning(): Boolean {
    val vol = runCatching { audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1 }.getOrDefault(1)
    val muted = vol <= 0
    if (_state.value.isDeviceMediaMuted != muted) {
      _state.value = _state.value.copy(isDeviceMediaMuted = muted)
    }
    return muted
  }

  private fun requestCallAudioFocus() {
    val am = audioManager ?: return
    runCatching {
      am.mode = AudioManager.MODE_NORMAL
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val req =
          AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
              AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            )
            .setAcceptsDelayedFocusGain(false)
            .build()
        audioFocusRequest = req
        am.requestAudioFocus(req)
      } else {
        @Suppress("DEPRECATION")
        am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
      }
    }
  }

  private fun abandonCallAudioFocus() {
    val am = audioManager ?: return
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
      } else {
        @Suppress("DEPRECATION")
        am.abandonAudioFocus(null)
      }
    }
    audioFocusRequest = null
  }

  private fun ensureFallbackTtsInit() {
    if (fallbackTts != null) return
    runCatching {
      fallbackTts =
        TextToSpeech(appContext) { status ->
          fallbackTtsReady = (status == TextToSpeech.SUCCESS)
        }
    }
  }

  fun startCall(
    assistantName: String,
    roleTitle: String,
    shopName: String,
    language: AppLanguage,
    greetingOverride: String? = null,
  ) {
    endCall()
    currentLanguage = language
    currentShopName = shopName
    ensureFallbackTtsInit()
    requestCallAudioFocus()
    val micPerm = hasRecordPermission()
    val deviceMuted = refreshVolumeWarning()

    _state.value =
      VoiceCallUiState(
        isActive = true,
        assistantName = assistantName,
        roleTitle = roleTitle,
        phase = VoiceCallPhase.RINGING,
        elapsedSeconds = 0,
        isMuted = false,
        isSpeakerOn = true,
        statusMessage =
          if (language == AppLanguage.BN) "$assistantName-কে কল করা হচ্ছে..."
          else "Calling $assistantName...",
        micLevel = 0f,
        isDeviceMediaMuted = deviceMuted,
        hasMicPermission = micPerm,
        isSpeechRecognitionAvailable = true,
      )

    callJob =
      scope.launch {
        val greeting =
          greetingOverride
            ?: if (language == AppLanguage.BN) {
              "হ্যালো! আমি $assistantName বলছি $shopName থেকে। বলুন, আজ আপনাকে কীভাবে সাহায্য করতে পারি?"
            } else {
              "Hello! This is $assistantName calling from $shopName. Tell me, how can I help you today?"
            }

        runCatching {
          toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
          toneGenerator?.startTone(ToneGenerator.TONE_SUP_RINGTONE, 650)
        }
        delay(720L)
        runCatching { toneGenerator?.release() }
        toneGenerator = null

        if (!_state.value.isActive) {
          return@launch
        }

        timerJob =
          scope.launch {
            while (_state.value.isActive) {
              delay(1000L)
              _state.value = _state.value.copy(elapsedSeconds = _state.value.elapsedSeconds + 1)
            }
          }

        val session = withContext(Dispatchers.IO) { runCatching { onConnectLiveSession(language) }.getOrNull() }
        if (!_state.value.isActive) {
          runCatching { session?.close() }
          return@launch
        }

        if (session != null) {
          val startedLiveOk = runLiveBidirectionalCall(session, greeting, assistantName, shopName, language)
          if (startedLiveOk || !_state.value.isActive) {
            return@launch
          }
          Log.w(TAG, "Live session closed early without audio; seamlessly falling back to fast turn mode")
        }

        // Studio Gemini 3.8 Aoede Voice + Auto-Gain AudioRecord
        if (_state.value.isActive) {
          speakTextInternal(greeting)
        }
      }
  }

  private suspend fun runLiveBidirectionalCall(
    session: LiveSession,
    greeting: String,
    assistantName: String,
    shopName: String,
    language: AppLanguage,
  ): Boolean {
    liveSession = session
    isLiveModeActive = true
    liveTurnReceivedCount.set(0L)

    val track = createPcmAudioTrack()
    if (track == null) {
      cleanupLiveSession()
      return false
    }
    activeAudioTrack = track
    runCatching {
      track.setVolume(if (_state.value.isSpeakerOn) 1.0f else 0.38f)
      track.play()
    }.onFailure {
      cleanupLiveSession()
      return false
    }

    val inputTranscriptBuf = StringBuilder()
    val outputTranscriptBuf = StringBuilder()
    var pendingOddByte: Byte? = null

    fun writeLivePcm(bytes: ByteArray) {
      if (bytes.isEmpty() || !_state.value.isActive) return
      val toWrite: ByteArray
      val leftover = pendingOddByte
      if (leftover != null) {
        val combined = ByteArray(bytes.size + 1)
        combined[0] = leftover
        System.arraycopy(bytes, 0, combined, 1, bytes.size)
        pendingOddByte = null
        toWrite = combined
      } else {
        toWrite = bytes
      }
      val alignedLen =
        if (toWrite.size % 2 == 1) {
          pendingOddByte = toWrite[toWrite.size - 1]
          toWrite.size - 1
        } else {
          toWrite.size
        }
      if (alignedLen <= 0) return

      var offset = 0
      while (offset < alignedLen && _state.value.isActive && isLiveModeActive) {
        val written = track.write(toWrite, offset, alignedLen - offset, AudioTrack.WRITE_BLOCKING)
        if (written < 0) break
        offset += written
      }
    }

    _state.value =
      _state.value.copy(
        phase = VoiceCallPhase.SPEAKING,
        lastSpokenReply = greeting,
        statusMessage =
          if (language == AppLanguage.BN) "$assistantName কথা বলছেন..."
          else "$assistantName is speaking...",
      )

    liveReceiveJob =
      scope.launch(Dispatchers.IO) {
        try {
          session.receive().collect { serverMsg ->
            if (!_state.value.isActive || !isLiveModeActive) return@collect
            when (serverMsg) {
              is LiveServerContent -> {
                if (serverMsg.interrupted) {
                  runCatching {
                    track.pause()
                    track.flush()
                    track.play()
                  }
                  pendingOddByte = null
                  if (outputTranscriptBuf.isNotEmpty()) {
                    val uText = inputTranscriptBuf.toString().trim()
                    val mText = outputTranscriptBuf.toString().trim()
                    if (uText.isNotBlank() || mText.isNotBlank()) {
                      onRecordVoiceTurn(uText, mText)
                    }
                    inputTranscriptBuf.clear()
                    outputTranscriptBuf.clear()
                  }
                  _state.value =
                    _state.value.copy(
                      phase = VoiceCallPhase.LISTENING,
                      statusMessage =
                        if (currentLanguage == AppLanguage.BN) "শুনছি... বলুন"
                        else "Listening... go ahead",
                    )
                }

                serverMsg.inputTranscription?.text?.let { chunk ->
                  if (chunk.isNotBlank()) {
                    inputTranscriptBuf.append(chunk)
                    val preview = inputTranscriptBuf.toString().trim()
                    _state.value = _state.value.copy(partialTranscript = preview)
                  }
                }

                serverMsg.outputTranscription?.text?.let { chunk ->
                  if (chunk.isNotBlank()) {
                    outputTranscriptBuf.append(chunk)
                    val replyPreview = outputTranscriptBuf.toString().trim()
                    _state.value = _state.value.copy(lastSpokenReply = replyPreview)
                  }
                }

                val audioParts = serverMsg.content?.parts?.filterIsInstance<InlineDataPart>().orEmpty()
                for (part in audioParts) {
                  if (part.inlineData.isNotEmpty()) {
                    liveTurnReceivedCount.incrementAndGet()
                    lastModelAudioWriteMs.set(System.currentTimeMillis())
                    if (_state.value.phase != VoiceCallPhase.SPEAKING) {
                      _state.value =
                        _state.value.copy(
                          phase = VoiceCallPhase.SPEAKING,
                          statusMessage =
                            if (currentLanguage == AppLanguage.BN) "${_state.value.assistantName} কথা বলছেন..."
                            else "${_state.value.assistantName} is speaking...",
                        )
                    }
                    writeLivePcm(part.inlineData)
                  }
                }

                if (serverMsg.turnComplete) {
                  val uText = inputTranscriptBuf.toString().trim()
                  val mText = outputTranscriptBuf.toString().trim()
                  if (uText.isNotBlank() && mText.isNotBlank()) {
                    onRecordVoiceTurn(uText, mText)
                  }
                  inputTranscriptBuf.clear()
                  outputTranscriptBuf.clear()

                  // Brief pause for AudioTrack buffer tail to finish playing cleanly
                  delay(260L)
                  if (_state.value.isActive && isLiveModeActive) {
                    _state.value =
                      _state.value.copy(
                        phase = if (_state.value.isMuted) VoiceCallPhase.PAUSED else VoiceCallPhase.LISTENING,
                        statusMessage =
                          when {
                            _state.value.isMuted ->
                              if (currentLanguage == AppLanguage.BN) "মাইক মিউট করা হয়েছে" else "Microphone muted"
                            !_state.value.hasMicPermission ->
                              if (currentLanguage == AppLanguage.BN) "মাইক পারমিশন দিন বা নিচে টাইপ করে বলুন।" else "Allow mic permission or type below."
                            else ->
                              if (currentLanguage == AppLanguage.BN) "শুনছি... এখন সরাসরি কথা বলুন" else "Listening... speak naturally now"
                          },
                      )
                  }
                }
              }
              is LiveServerGoAway -> {
                Log.w(TAG, "LiveServerGoAway received")
              }
              else -> Unit
            }
          }
        } catch (c: CancellationException) {
          throw c
        } catch (e: Exception) {
          Log.w(TAG, "Live receive loop ended: ${e.message}")
        }
      }

    // Start streaming live hardware microphone audio continuously
    if (hasRecordPermission()) {
      startLiveMicStreamingJob(session)
    }

    // Trigger warm greeting immediately over the live socket
    val greetingTrigger =
      if (language == AppLanguage.BN) {
        "কলটি রিসিভ হয়েছে। এখনই বাংলায় হাসিমুখে বলুন: হ্যালো! আমি $assistantName বলছি $shopName থেকে। বলুন, আজ আপনাকে কীভাবে সাহায্য করতে পারি?"
      } else {
        "The call just connected. Greet the caller warmly now: Hello! This is $assistantName from $shopName. How can I help you today?"
      }
    runCatching {
      session.send(greetingTrigger, turnComplete = true)
    }.onFailure {
      Log.w(TAG, "Live greeting trigger failed", it)
      cleanupLiveSession()
      return false
    }

    // Wait briefly to confirm Live server actually starts streaming audio; if not, fail over cleanly to Turn Mode
    var waitedMs = 0L
    while (waitedMs < 5_500L && _state.value.isActive && isLiveModeActive) {
      if (liveTurnReceivedCount.get() > 0L) break
      if (liveReceiveJob?.isCompleted == true) break
      delay(120L)
      waitedMs += 120L
    }

    if (liveTurnReceivedCount.get() == 0L && _state.value.isActive) {
      Log.w(TAG, "Live session produced no initial audio within 5.5s; switching to fast turn mode")
      cleanupLiveSession()
      return false
    }

    return true
  }

  @SuppressLint("MissingPermission")
  private fun startLiveMicStreamingJob(session: LiveSession) {
    liveMicJob?.cancel()
    liveMicJob =
      scope.launch(Dispatchers.IO) {
        var recorder: AudioRecord? = null
        var aec: AcousticEchoCanceler? = null
        var ns: NoiseSuppressor? = null
        try {
          val minBuf =
            AudioRecord.getMinBufferSize(
              INPUT_SAMPLE_RATE,
              AudioFormat.CHANNEL_IN_MONO,
              AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(FRAME_SAMPLES * 4)
          recorder = createBestAudioRecord(maxOf(minBuf * 2, INPUT_SAMPLE_RATE)) ?: return@launch
          activeAudioRecord = recorder

          var hasHardwareAec = false
          if (AcousticEchoCanceler.isAvailable()) {
            aec = runCatching {
              AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
            }.getOrNull()
            hasHardwareAec = (aec?.enabled == true)
          }
          if (NoiseSuppressor.isAvailable()) {
            ns = runCatching {
              NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
            }.getOrNull()
          }

          recorder.startRecording()
          val shortBuf = ShortArray(FRAME_SAMPLES)
          var lastUiLevelMs = 0L

          while (isActive && _state.value.isActive && isLiveModeActive) {
            val readCount = recorder.read(shortBuf, 0, shortBuf.size)
            if (readCount <= 0) {
              delay(15L)
              continue
            }

            if (_state.value.isMuted) {
              if (_state.value.micLevel != 0f) {
                _state.value = _state.value.copy(micLevel = 0f)
              }
              continue
            }

            var sumSq = 0.0
            for (i in 0 until readCount) {
              val s = shortBuf[i].toDouble()
              sumSq += s * s
            }
            val rms = sqrt(sumSq / readCount)
            val now = System.currentTimeMillis()

            if (now - lastUiLevelMs >= 75L) {
              lastUiLevelMs = now
              val level = ((rms - 120.0) / 2400.0).toFloat().coerceIn(0.05f, 1.0f)
              if (_state.value.phase == VoiceCallPhase.LISTENING) {
                _state.value = _state.value.copy(micLevel = level)
              }
            }

            // Echo gate: if speaker is actively outputting Riya's audio without hardware AEC,
            // only pass loud deliberate barge-in speech (> 1150 RMS) so speaker echo doesn't cut her off.
            val recentlySpokeModelAudio =
              _state.value.phase == VoiceCallPhase.SPEAKING || (now - lastModelAudioWriteMs.get() < 320L)
            if (recentlySpokeModelAudio && !hasHardwareAec && rms < 1150.0) {
              continue
            }

            // Gentle automatic gain boost if phone mic picks up soft speech (common on OEM bottom mics)
            val gain =
              if (rms in 45.0..1800.0) {
                (3400.0 / rms).toFloat().coerceIn(1.2f, 3.8f)
              } else {
                1.0f
              }
            val byteBuf = ByteBuffer.allocate(readCount * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until readCount) {
              val boosted = (shortBuf[i] * gain).toInt().coerceIn(-32767, 32767).toShort()
              byteBuf.putShort(boosted)
            }

            runCatching {
              session.sendAudioRealtime(InlineData(byteBuf.array(), "audio/pcm"))
            }.onFailure { err ->
              Log.w(TAG, "sendAudioRealtime failed: ${err.message}")
            }
          }
        } catch (c: CancellationException) {
          throw c
        } catch (e: Exception) {
          Log.e(TAG, "Live mic streaming error", e)
        } finally {
          runCatching { aec?.release() }
          runCatching { ns?.release() }
          releaseAudioRecord(recorder)
          if (activeAudioRecord == recorder) activeAudioRecord = null
        }
      }
  }

  private fun cleanupLiveSession() {
    isLiveModeActive = false
    liveMicJob?.cancel()
    liveMicJob = null
    liveReceiveJob?.cancel()
    liveReceiveJob = null
    val sess = liveSession
    liveSession = null
    if (sess != null) {
      scope.launch(Dispatchers.IO) {
        runCatching { sess.close() }
      }
    }
    releaseAudioRecord(activeAudioRecord)
    activeAudioRecord = null
    releaseActiveAudioTrack()
  }

  fun onMicPermissionResult(granted: Boolean) {
    _state.value = _state.value.copy(hasMicPermission = granted)
    if (granted && _state.value.isActive) {
      val sess = liveSession
      if (isLiveModeActive && sess != null) {
        startLiveMicStreamingJob(sess)
        if (!_state.value.isMuted && _state.value.phase == VoiceCallPhase.PAUSED) {
          _state.value =
            _state.value.copy(
              phase = VoiceCallPhase.LISTENING,
              statusMessage =
                if (currentLanguage == AppLanguage.BN) "শুনছি... এখন বলুন"
                else "Listening... speak now",
            )
        }
      } else if (!_state.value.isMuted && _state.value.phase == VoiceCallPhase.PAUSED) {
        startTurnListeningInternal()
      }
    }
  }

  fun updateLanguage(language: AppLanguage) {
    currentLanguage = language
    val sess = liveSession
    if (isLiveModeActive && sess != null && _state.value.isActive) {
      scope.launch(Dispatchers.IO) {
        val hint =
          if (language == AppLanguage.BN) "[Caller selected Bengali (বাংলা). Speak in warm natural Bengali from now on.]"
          else "[Caller selected Indian English. Speak in warm natural English from now on.]"
        runCatching { sess.send(hint, turnComplete = false) }
      }
    }
  }

  fun toggleMute() {
    val nextMuted = !_state.value.isMuted
    _state.value = _state.value.copy(isMuted = nextMuted, micLevel = 0f)
    if (isLiveModeActive) {
      if (nextMuted && _state.value.phase == VoiceCallPhase.LISTENING) {
        _state.value =
          _state.value.copy(
            phase = VoiceCallPhase.PAUSED,
            statusMessage = if (currentLanguage == AppLanguage.BN) "মাইক মিউট করা হয়েছে" else "Microphone muted",
          )
      } else if (!nextMuted && _state.value.phase == VoiceCallPhase.PAUSED) {
        _state.value =
          _state.value.copy(
            phase = VoiceCallPhase.LISTENING,
            statusMessage = if (currentLanguage == AppLanguage.BN) "শুনছি... এখন বলুন" else "Listening... speak now",
          )
      }
      return
    }

    if (nextMuted) {
      stopTurnListeningInternal()
      if (_state.value.phase == VoiceCallPhase.LISTENING) {
        _state.value =
          _state.value.copy(
            phase = VoiceCallPhase.PAUSED,
            statusMessage = if (currentLanguage == AppLanguage.BN) "মাইক মিউট করা হয়েছে" else "Microphone muted",
          )
      }
    } else if (_state.value.isActive && _state.value.phase != VoiceCallPhase.SPEAKING && _state.value.phase != VoiceCallPhase.THINKING) {
      startTurnListeningInternal()
    }
  }

  fun toggleSpeaker() {
    val nextSpeaker = !_state.value.isSpeakerOn
    _state.value = _state.value.copy(isSpeakerOn = nextSpeaker)
    runCatching {
      activeAudioTrack?.setVolume(if (nextSpeaker) 1.0f else 0.38f)
      audioManager?.isSpeakerphoneOn = nextSpeaker
    }
  }

  fun tapMicToTalk() {
    if (!_state.value.isActive) return
    val currentPhase = _state.value.phase

    if (isLiveModeActive) {
      if (_state.value.isMuted) {
        _state.value = _state.value.copy(isMuted = false)
      }
      if (currentPhase == VoiceCallPhase.SPEAKING) {
        runCatching {
          activeAudioTrack?.pause()
          activeAudioTrack?.flush()
          activeAudioTrack?.play()
        }
      }
      _state.value =
        _state.value.copy(
          phase = VoiceCallPhase.LISTENING,
          statusMessage = if (currentLanguage == AppLanguage.BN) "শুনছি... সরাসরি বলুন" else "Listening... speak now",
        )
      return
    }

    if (currentPhase == VoiceCallPhase.LISTENING && speechStartedInCurrentListen.get()) {
      forceFinishRecording.set(true)
      return
    }
    if (currentPhase == VoiceCallPhase.SPEAKING) {
      stopTurnSpeakingInternal()
    }
    if (_state.value.isMuted) {
      _state.value = _state.value.copy(isMuted = false)
    }
    if (currentPhase != VoiceCallPhase.THINKING) {
      startTurnListeningInternal()
    }
  }

  fun sendManualSpokenFallback(text: String) {
    val clean = text.trim()
    if (!_state.value.isActive || clean.isBlank()) return
    val sess = liveSession
    if (isLiveModeActive && sess != null) {
      _state.value =
        _state.value.copy(
          phase = VoiceCallPhase.THINKING,
          partialTranscript = clean,
          statusMessage =
            if (currentLanguage == AppLanguage.BN) "${_state.value.assistantName} উত্তর দিচ্ছেন..."
            else "${_state.value.assistantName} is replying...",
        )
      scope.launch(Dispatchers.IO) {
        runCatching { sess.send(clean, turnComplete = true) }
      }
      return
    }

    stopTurnSpeakingInternal()
    stopTurnListeningInternal()
    submitTextToAi(clean)
  }

  private fun stopTurnSpeakingInternal() {
    speakJob?.cancel()
    speakJob = null
    releaseActiveAudioTrack()
    runCatching { fallbackTts?.stop() }
  }

  private fun speakTextInternal(text: String) {
    val clean = text.trim()
    if (clean.isBlank() || !_state.value.isActive) return

    stopTurnListeningInternal()
    stopTurnSpeakingInternal()
    refreshVolumeWarning()

    _state.value =
      _state.value.copy(
        phase = VoiceCallPhase.SPEAKING,
        lastSpokenReply = clean,
        partialTranscript = "",
        micLevel = 0f,
        statusMessage =
          if (currentLanguage == AppLanguage.BN) "${_state.value.assistantName} কথা বলছেন..."
          else "${_state.value.assistantName} is speaking...",
      )

    speakJob =
      scope.launch(Dispatchers.IO) {
        var interrupted = false
        try {
          val playedViaCloud =
            withTimeoutOrNull(30_000L) {
              playCloudSpeech(clean)
            } ?: false

          if (!playedViaCloud && isActive && _state.value.isActive) {
            val cloudErr = onGetLastSpeechError().orEmpty().lowercase()
            val isAppCheckBlocked = "app check" in cloudErr || "403" in cloudErr || "attestation" in cloudErr
            _state.value =
              _state.value.copy(
                statusMessage =
                  if (isAppCheckBlocked) {
                    if (currentLanguage == AppLanguage.BN) "App Check টোকেন ইনভ্যালিড — ডিভাইস ভয়েসে কথা বলা হচ্ছে"
                    else "Firebase App Check invalid — using device voice backup"
                  } else {
                    if (currentLanguage == AppLanguage.BN) "${_state.value.assistantName} কথা বলছেন (অফলাইন ভয়েস ব্যাকআপ)..."
                    else "${_state.value.assistantName} is speaking (device voice backup)..."
                  },
              )
            withTimeoutOrNull(maxOf(7_500L, clean.length * 140L)) {
              speakWithAndroidTtsSuspending(clean)
            }
          }
        } catch (c: CancellationException) {
          interrupted = true
          throw c
        } catch (e: Exception) {
          Log.e(TAG, "Speech output error", e)
        } finally {
          releaseActiveAudioTrack()
          if (!interrupted && _state.value.isActive && _state.value.phase == VoiceCallPhase.SPEAKING) {
            if (!_state.value.isMuted) {
              startTurnListeningInternal()
            } else {
              _state.value =
                _state.value.copy(
                  phase = VoiceCallPhase.PAUSED,
                  statusMessage =
                    if (currentLanguage == AppLanguage.BN) "মাইক মিউট আছে — কথা বলতে আনমিউট করুন।"
                    else "Microphone muted — tap Unmute to talk.",
                )
            }
          }
        }
      }
  }

  private suspend fun playCloudSpeech(text: String): Boolean {
    val track = createPcmAudioTrack() ?: return false
    activeAudioTrack = track
    var totalBytesWritten = 0L
    var pendingOddByte: Byte? = null

    fun writeAlignedPcm(bytes: ByteArray) {
      if (bytes.isEmpty()) return
      val toWrite: ByteArray
      val leftover = pendingOddByte
      if (leftover != null) {
        val combined = ByteArray(bytes.size + 1)
        combined[0] = leftover
        System.arraycopy(bytes, 0, combined, 1, bytes.size)
        pendingOddByte = null
        toWrite = combined
      } else {
        toWrite = bytes
      }

      val alignedLen =
        if (toWrite.size % 2 == 1) {
          pendingOddByte = toWrite[toWrite.size - 1]
          toWrite.size - 1
        } else {
          toWrite.size
        }
      if (alignedLen <= 0) return

      var offset = 0
      while (offset < alignedLen && (speakJob?.isActive != false) && _state.value.isActive) {
        val written = track.write(toWrite, offset, alignedLen - offset, AudioTrack.WRITE_BLOCKING)
        if (written < 0) break
        offset += written
        totalBytesWritten += written
      }
    }

    runCatching {
      track.setVolume(if (_state.value.isSpeakerOn) 1.0f else 0.38f)
      track.play()
    }.onFailure {
      releaseActiveAudioTrack()
      return false
    }

    val ok = onStreamCloudSpeech(text, currentLanguage) { chunk -> writeAlignedPcm(chunk) }
    if (!ok || totalBytesWritten <= 0L) {
      releaseActiveAudioTrack()
      return false
    }

    val totalSamples = totalBytesWritten / 2L
    val maxExpectedMs = ((totalSamples * 1000L) / OUTPUT_SAMPLE_RATE) + 700L
    val startWait = System.currentTimeMillis()
    while (currentCoroutineContext().isActive && _state.value.isActive) {
      val head = runCatching { track.playbackHeadPosition.toLong() }.getOrDefault(totalSamples)
      if (head >= totalSamples) break
      if (System.currentTimeMillis() - startWait >= maxExpectedMs) break
      delay(40L)
    }
    delay(60L)
    return true
  }

  private fun createPcmAudioTrack(): AudioTrack? =
    runCatching {
      val minBuf =
        AudioTrack.getMinBufferSize(
          OUTPUT_SAMPLE_RATE,
          AudioFormat.CHANNEL_OUT_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(8192)
      AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(OUTPUT_SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        )
        .setTransferMode(AudioTrack.MODE_STREAM)
        .setBufferSizeInBytes(minBuf * 2)
        .build()
    }.getOrNull()

  private fun releaseActiveAudioTrack() {
    val t = activeAudioTrack
    activeAudioTrack = null
    if (t != null) {
      runCatching {
        if (t.playState == AudioTrack.PLAYSTATE_PLAYING) {
          t.pause()
          t.flush()
          t.stop()
        }
        t.release()
      }
    }
  }

  private suspend fun speakWithAndroidTtsSuspending(text: String) {
    ensureFallbackTtsInit()
    val engine = fallbackTts ?: return
    var waited = 0L
    while (!fallbackTtsReady && waited < 1600L && currentCoroutineContext().isActive) {
      delay(80L)
      waited += 80L
    }
    if (!fallbackTtsReady) return
    suspendCancellableCoroutine { cont ->
      val uttId = "ai_fb_${UUID.randomUUID()}"
      engine.setOnUtteranceProgressListener(
        object : UtteranceProgressListener() {
          override fun onStart(utteranceId: String?) {}
          override fun onDone(utteranceId: String?) {
            if (utteranceId == uttId && cont.isActive) cont.resume(Unit)
          }

          @Deprecated("Deprecated in Java")
          override fun onError(utteranceId: String?) {
            if (utteranceId == uttId && cont.isActive) cont.resume(Unit)
          }
        }
      )
      mainHandler.post {
        val candidates =
          if (currentLanguage == AppLanguage.BN) {
            listOf(Locale("bn", "IN"), Locale("bn", "BD"), Locale("en", "IN"), Locale.US)
          } else {
            listOf(Locale("en", "IN"), Locale.US, Locale("bn", "IN"))
          }
        var chosenLoc = Locale.US
        for (loc in candidates) {
          val res = engine.setLanguage(loc)
          if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
            chosenLoc = loc
            break
          }
        }
        runCatching {
          val targetLang = chosenLoc.language
          val bestVoice =
            engine.voices
              ?.filter { v ->
                v.locale?.language.equals(targetLang, ignoreCase = true) && !v.isNetworkConnectionRequired
              }
              ?.sortedByDescending { v ->
                var score = v.quality
                if (v.locale?.country.equals("IN", ignoreCase = true)) score += 200
                val n = v.name.lowercase()
                if (n.contains("female") || n.contains("sfg") || n.contains("bnf") || n.contains("iob")) score += 150
                score
              }
              ?.firstOrNull()
          if (bestVoice != null) engine.voice = bestVoice
        }
        engine.setSpeechRate(0.98f)
        engine.setPitch(1.06f)
        val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), uttId)
        if (res != TextToSpeech.SUCCESS && cont.isActive) {
          cont.resume(Unit)
        }
      }
      cont.invokeOnCancellation { runCatching { engine.stop() } }
    }
  }

  @SuppressLint("MissingPermission")
  private fun startTurnListeningInternal() {
    if (!_state.value.isActive) return
    if (_state.value.isMuted) {
      _state.value =
        _state.value.copy(
          phase = VoiceCallPhase.PAUSED,
          micLevel = 0f,
          statusMessage = if (currentLanguage == AppLanguage.BN) "মাইক মিউট আছে — কথা বলতে আনমিউট করুন।" else "Microphone muted — tap Unmute to talk.",
        )
      return
    }

    val permGranted = hasRecordPermission()
    _state.value = _state.value.copy(hasMicPermission = permGranted)
    if (!permGranted) {
      _state.value =
        _state.value.copy(
          phase = VoiceCallPhase.PAUSED,
          micLevel = 0f,
          statusMessage = if (currentLanguage == AppLanguage.BN) "মাইক পারমিশন দিন বা নিচে টাইপ করে বলুন।" else "Allow microphone permission or type below to talk.",
        )
      return
    }

    stopTurnListeningInternal()
    forceFinishRecording.set(false)
    speechStartedInCurrentListen.set(false)

    _state.value =
      _state.value.copy(
        phase = VoiceCallPhase.LISTENING,
        partialTranscript = "",
        micLevel = 0.08f,
        statusMessage = if (currentLanguage == AppLanguage.BN) "শুনছি... এখন বলুন" else "Listening... speak now",
      )

    listenJob =
      scope.launch(Dispatchers.IO) {
        var recorder: AudioRecord? = null
        var aec: AcousticEchoCanceler? = null
        var ns: NoiseSuppressor? = null
        try {
          val minBuf =
            AudioRecord.getMinBufferSize(
              INPUT_SAMPLE_RATE,
              AudioFormat.CHANNEL_IN_MONO,
              AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(FRAME_SAMPLES * 4)
          recorder =
            createBestAudioRecord(maxOf(minBuf * 2, INPUT_SAMPLE_RATE))
              ?: run {
                _state.value =
                  _state.value.copy(
                    phase = VoiceCallPhase.PAUSED,
                    micLevel = 0f,
                    isSpeechRecognitionAvailable = false,
                    statusMessage =
                      if (currentLanguage == AppLanguage.BN) "মাইক্রোফোন চালু করা যায়নি — নিচে টাইপ করে কথা বলুন।"
                      else "Mic unavailable — type below to speak.",
                  )
                return@launch
              }

          if (AcousticEchoCanceler.isAvailable()) {
            aec = runCatching { AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true } }.getOrNull()
          }
          if (NoiseSuppressor.isAvailable()) {
            ns = runCatching { NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true } }.getOrNull()
          }

          activeAudioRecord = recorder
          recorder.startRecording()

          val shortBuf = ShortArray(FRAME_SAMPLES)
          val preRoll = ArrayDeque<ByteArray>(16) // 600ms pre-roll so "Hello" / first words never clip
          val capturedPcm = ByteArrayOutputStream()

          var minNoiseRms = Double.MAX_VALUE
          var calibrationFrames = 0
          var speechStarted = false
          var speechStartMs = 0L
          var lastVoiceMs = 0L
          val listenStartMs = System.currentTimeMillis()
          var lastUiLevelMs = 0L

          while (isActive && _state.value.isActive && !_state.value.isMuted) {
            val readCount = recorder.read(shortBuf, 0, shortBuf.size)
            if (readCount <= 0) {
              delay(15L)
              continue
            }

            var sumSq = 0.0
            val byteBuf = ByteBuffer.allocate(readCount * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until readCount) {
              val s = shortBuf[i]
              sumSq += s.toDouble() * s.toDouble()
              byteBuf.putShort(s)
            }
            val rms = sqrt(sumSq / readCount)
            val rawFrameBytes = byteBuf.array()
            val now = System.currentTimeMillis()

            if (now - lastUiLevelMs >= 75L) {
              lastUiLevelMs = now
              val normalized = ((rms - 100.0) / 2200.0).toFloat().coerceIn(0.05f, 1.0f)
              if (_state.value.phase == VoiceCallPhase.LISTENING) {
                _state.value = _state.value.copy(micLevel = normalized)
              }
            }

            // Use MINIMUM observed ambient noise across first 4 frames (capped strictly <= 420)
            // so speaker tail never hikes the speech threshold.
            if (calibrationFrames < 4) {
              if (rms < minNoiseRms) minNoiseRms = rms
              calibrationFrames++
              if (preRoll.size >= 15) preRoll.removeFirst()
              preRoll.addLast(rawFrameBytes)
              continue
            }

            val noiseFloor = minNoiseRms.coerceIn(85.0, 400.0)
            val triggerThreshold = maxOf(noiseFloor * 1.55, 190.0)
            val continueThreshold = maxOf(noiseFloor * 1.25, 145.0)

            if (!speechStarted) {
              if (preRoll.size >= 15) preRoll.removeFirst()
              preRoll.addLast(rawFrameBytes)

              if (rms >= triggerThreshold) {
                speechStarted = true
                speechStartedInCurrentListen.set(true)
                speechStartMs = now
                lastVoiceMs = now
                for (pre in preRoll) {
                  capturedPcm.write(pre)
                }
                preRoll.clear()
                _state.value =
                  _state.value.copy(
                    statusMessage =
                      if (currentLanguage == AppLanguage.BN) "শুনছি... কথা বলুন"
                      else "Hearing you... keep speaking",
                  )
              } else if (now - listenStartMs >= IDLE_LISTEN_TIMEOUT_MS) {
                _state.value =
                  _state.value.copy(
                    phase = VoiceCallPhase.PAUSED,
                    micLevel = 0f,
                    statusMessage =
                      if (currentLanguage == AppLanguage.BN) "কিছু শোনা যায়নি — কথা বলতে নিচের মাইক চাপুন।"
                      else "No voice detected — tap Mic when ready.",
                  )
                return@launch
              }
            } else {
              capturedPcm.write(rawFrameBytes)
              if (rms >= continueThreshold) {
                lastVoiceMs = now
              }

              val speechDuration = now - speechStartMs
              val silenceDuration = now - lastVoiceMs
              val userForcedEnd = forceFinishRecording.get()

              if ((silenceDuration >= SILENCE_END_MS && speechDuration >= 360L) ||
                speechDuration >= MAX_TURN_RECORD_MS ||
                (userForcedEnd && speechDuration >= 240L)
              ) {
                break
              }
            }
          }

          val rawPcm = capturedPcm.toByteArray()
          releaseAudioRecord(recorder)
          activeAudioRecord = null

          if (!_state.value.isActive || _state.value.isMuted) return@launch

          if (rawPcm.size >= INPUT_SAMPLE_RATE * 2 * 28 / 100) {
            val boostedPcm = autoNormalizePcmGain(rawPcm)
            val wavBytes = wrapPcmAsWav(boostedPcm, INPUT_SAMPLE_RATE, 1, 16)
            submitAudioToAi(wavBytes)
          } else {
            _state.value =
              _state.value.copy(
                phase = VoiceCallPhase.PAUSED,
                micLevel = 0f,
                statusMessage =
                  if (currentLanguage == AppLanguage.BN) "একটু স্পষ্ট করে আবার বলুন বা মাইক চাপুন।"
                  else "Speak a bit louder or tap Mic to talk.",
              )
          }
        } catch (c: CancellationException) {
          throw c
        } catch (e: Exception) {
          Log.e(TAG, "AudioRecord loop error", e)
          if (_state.value.isActive) {
            _state.value =
              _state.value.copy(
                phase = VoiceCallPhase.PAUSED,
                micLevel = 0f,
                statusMessage =
                  if (currentLanguage == AppLanguage.BN) "মাইক রেডি আছে — কথা বলতে মাইক বাটনে চাপুন।"
                  else "Mic ready — tap Mic to speak.",
              )
          }
        } finally {
          speechStartedInCurrentListen.set(false)
          runCatching { aec?.release() }
          runCatching { ns?.release() }
          releaseAudioRecord(recorder)
          if (activeAudioRecord == recorder) activeAudioRecord = null
        }
      }
  }

  // Boost quiet bottom-mic PCM up to clear studio speaking level (~22,000 peak, max 12x gain)
  private fun autoNormalizePcmGain(pcmBytes: ByteArray): ByteArray {
    if (pcmBytes.size < 2) return pcmBytes
    val numSamples = pcmBytes.size / 2
    val samples = ShortArray(numSamples)
    ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)

    var peak = 0
    for (s in samples) {
      val a = abs(s.toInt())
      if (a > peak) peak = a
    }
    if (peak < 80 || peak >= 15_000) return pcmBytes

    val gain = (22_000.0 / peak).coerceAtMost(12.0)
    val out = ByteBuffer.allocate(numSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
    for (s in samples) {
      val scaled = (s * gain).toInt().coerceIn(-32767, 32767).toShort()
      out.putShort(scaled)
    }
    return out.array()
  }

  @SuppressLint("MissingPermission")
  private fun createBestAudioRecord(bufferSize: Int): AudioRecord? {
    // MIC reads primary sensitive bottom mic cleanly on ColorOS/OPPO/Realme; VOICE_COMMUNICATION as backup.
    val sources = listOf(MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_COMMUNICATION)
    for (src in sources) {
      val rec =
        runCatching {
          AudioRecord(
            src,
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize,
          )
        }.getOrNull()
      if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
        return rec
      }
      runCatching { rec?.release() }
    }
    return null
  }

  private fun releaseAudioRecord(recorder: AudioRecord?) {
    if (recorder == null) return
    runCatching {
      if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
        recorder.stop()
      }
      recorder.release()
    }
  }

  private fun stopTurnListeningInternal() {
    listenJob?.cancel()
    listenJob = null
    speechStartedInCurrentListen.set(false)
    forceFinishRecording.set(false)
    releaseAudioRecord(activeAudioRecord)
    activeAudioRecord = null
    _state.value = _state.value.copy(micLevel = 0f)
  }

  private fun wrapPcmAsWav(pcm: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
    val totalAudioLen = pcm.size
    val totalDataLen = totalAudioLen + 36
    val byteRate = sampleRate * channels * bitsPerSample / 8
    val blockAlign = channels * bitsPerSample / 8

    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    header.put("RIFF".toByteArray(Charsets.US_ASCII))
    header.putInt(totalDataLen)
    header.put("WAVE".toByteArray(Charsets.US_ASCII))
    header.put("fmt ".toByteArray(Charsets.US_ASCII))
    header.putInt(16)
    header.putShort(1.toShort())
    header.putShort(channels.toShort())
    header.putInt(sampleRate)
    header.putInt(byteRate)
    header.putShort(blockAlign.toShort())
    header.putShort(bitsPerSample.toShort())
    header.put("data".toByteArray(Charsets.US_ASCII))
    header.putInt(totalAudioLen)

    val out = ByteArray(44 + pcm.size)
    System.arraycopy(header.array(), 0, out, 0, 44)
    System.arraycopy(pcm, 0, out, 44, pcm.size)
    return out
  }

  private fun submitAudioToAi(wavBytes: ByteArray) {
    _state.value =
      _state.value.copy(
        phase = VoiceCallPhase.THINKING,
        micLevel = 0f,
        partialTranscript = "",
        statusMessage =
          if (currentLanguage == AppLanguage.BN) "${_state.value.assistantName} উত্তর দিচ্ছেন..."
          else "${_state.value.assistantName} is answering...",
      )
    scope.launch {
      try {
        val result = withContext(Dispatchers.IO) { onProcessSpokenAudio(wavBytes) }
        if (!_state.value.isActive) return@launch
        if (result.heardTranscript.isNotBlank()) {
          _state.value = _state.value.copy(partialTranscript = result.heardTranscript)
        }
        speakTextInternal(result.spokenReply)
      } catch (c: CancellationException) {
        throw c
      } catch (e: Exception) {
        Log.e(TAG, "Audio turn Gemini error", e)
        if (_state.value.isActive) {
          val msgLower = e.message.orEmpty().lowercase()
          val isAppCheckErr = "app check" in msgLower || "403" in msgLower || "attestation" in msgLower
          if (isAppCheckErr) {
            _state.value =
              _state.value.copy(
                phase = VoiceCallPhase.PAUSED,
                micLevel = 0f,
                statusMessage =
                  if (currentLanguage == AppLanguage.BN) "Firebase App Check token is invalid — এই APK-র ভয়েস AI ব্লক হয়েছে।"
                  else "Firebase App Check token is invalid — voice AI blocked on this APK.",
              )
          } else {
            val errReply =
              if (currentLanguage == AppLanguage.BN) "দুঃখিত, নেটওয়ার্ক একটু স্লো লাগছে। আরেকবার বলুন?"
              else "Sorry, the network seemed slow there. Could you repeat that?"
            speakTextInternal(errReply)
          }
        }
      }
    }
  }

  private fun submitTextToAi(spokenText: String) {
    _state.value =
      _state.value.copy(
        phase = VoiceCallPhase.THINKING,
        micLevel = 0f,
        partialTranscript = spokenText,
        statusMessage =
          if (currentLanguage == AppLanguage.BN) "${_state.value.assistantName} উত্তর দিচ্ছেন..."
          else "${_state.value.assistantName} is replying...",
      )
    scope.launch {
      try {
        val aiReply = withContext(Dispatchers.IO) { onProcessSpokenText(spokenText) }
        if (_state.value.isActive && aiReply.isNotBlank()) {
          speakTextInternal(aiReply)
        } else if (_state.value.isActive) {
          _state.value =
            _state.value.copy(
              phase = VoiceCallPhase.PAUSED,
              statusMessage = if (currentLanguage == AppLanguage.BN) "দুঃখিত, আরেকবার বলুন?" else "Sorry, could you say that again?",
            )
        }
      } catch (c: CancellationException) {
        throw c
      } catch (e: Exception) {
        Log.e(TAG, "Text turn Gemini error", e)
        if (_state.value.isActive) {
          val msgLower = e.message.orEmpty().lowercase()
          val isAppCheckErr = "app check" in msgLower || "403" in msgLower || "attestation" in msgLower
          if (isAppCheckErr) {
            _state.value =
              _state.value.copy(
                phase = VoiceCallPhase.PAUSED,
                micLevel = 0f,
                statusMessage =
                  if (currentLanguage == AppLanguage.BN) "Firebase App Check token is invalid — এই APK-র ভয়েস AI ব্লক হয়েছে।"
                  else "Firebase App Check token is invalid — voice AI blocked on this APK.",
              )
          } else {
            val errReply =
              if (currentLanguage == AppLanguage.BN) "দুঃখিত, সংযোগ একটু স্লো হয়েছে। অনুগ্রহ করে আবার বলুন।"
              else "Sorry, connection is a bit slow. Please try saying that again."
            speakTextInternal(errReply)
          }
        }
      }
    }
  }

  fun endCall() {
    callJob?.cancel()
    callJob = null
    timerJob?.cancel()
    timerJob = null
    cleanupLiveSession()
    stopTurnSpeakingInternal()
    stopTurnListeningInternal()
    runCatching { toneGenerator?.release() }
    toneGenerator = null
    runCatching { audioManager?.isSpeakerphoneOn = false }
    abandonCallAudioFocus()
    _state.value = VoiceCallUiState(isActive = false)
  }

  fun shutdown() {
    endCall()
    runCatching { fallbackTts?.shutdown() }
    fallbackTts = null
    fallbackTtsReady = false
  }
}
