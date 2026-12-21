package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

data class AudioInputDeviceOption(
  val id: Int,
  val label: String,
  val isExternal: Boolean,
  val typeName: String,
  val deviceInfo: AudioDeviceInfo? = null,
)

enum class AudioCaptureStatus {
  IDLE,
  RUNNING,
  PAUSED,
  PERMISSION_REQUIRED,
  UNAVAILABLE,
  ERROR,
}

data class AudioCaptureSnapshot(
  val status: AudioCaptureStatus = AudioCaptureStatus.IDLE,
  val samples: FloatArray = FloatArray(0),
  val sampleRateHz: Int = 44100,
  val peakAbs: Float = 0f,
  val rms: Float = 0f,
  val isClipping: Boolean = false,
  val activeDeviceLabel: String = "",
  val isExternalDevice: Boolean = false,
  val errorMessage: String? = null,
)

data class AudioOutputState(
  val isPlaying: Boolean = false,
  val waveform: String = "Sine",
  val frequencyHz: Double = 440.0,
  val gain: Float = DEFAULT_SAFE_GAIN,
  val dutyCyclePct: Double = 50.0,
  val sampleRateHz: Int = 44100,
  val errorMessage: String? = null,
) {
  companion object {
    const val DEFAULT_SAFE_GAIN = 0.15f
    const val MAX_SAFE_GAIN = 0.85f
    const val MIN_AUDIBLE_HZ = 20.0
    const val MAX_AUDIBLE_HZ = 20_000.0
  }
}

/**
 * Pure PCM waveform synthesizer shared by [VoltLabAudioEngine] and unit tests.
 * Output values are strictly normalized in [-1.0, 1.0].
 */
object AudioWaveformSynth {
  fun sample(
    waveform: String,
    phase: Double,
    dutyCyclePct: Double = 50.0,
  ): Double {
    val norm = ((phase % 1.0) + 1.0) % 1.0
    val duty = (dutyCyclePct / 100.0).coerceIn(0.05, 0.95)
    return when (waveform) {
      "Square" -> if (norm < 0.5) 1.0 else -1.0
      "Pulse" -> if (norm < duty) 1.0 else -1.0
      "Triangle" -> if (norm < 0.5) (-1.0 + 4.0 * norm) else (1.0 - 4.0 * (norm - 0.5))
      "Sawtooth" -> -1.0 + 2.0 * norm
      "DC" -> 0.0 // Hardware audio paths are AC-coupled; DC cannot be reliably output.
      else -> sin(2.0 * PI * norm)
    }
  }

  fun fillPcm16(
    buffer: ShortArray,
    waveform: String,
    frequencyHz: Double,
    sampleRateHz: Int,
    gain: Float,
    dutyCyclePct: Double,
    startPhase: Double,
  ): Double {
    val safeGain = gain.coerceIn(0f, AudioOutputState.MAX_SAFE_GAIN).toDouble()
    val safeFreq = frequencyHz.coerceIn(AudioOutputState.MIN_AUDIBLE_HZ, minOf(AudioOutputState.MAX_AUDIBLE_HZ, sampleRateHz * 0.45))
    val phaseInc = safeFreq / sampleRateHz.coerceAtLeast(8000)
    var ph = startPhase
    for (i in buffer.indices) {
      val s = sample(waveform, ph, dutyCyclePct) * safeGain
      buffer[i] = (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
      ph += phaseInc
      if (ph >= 1.0) ph -= kotlin.math.floor(ph)
    }
    return ph
  }
}

/**
 * Manages real Android AudioRecord capture (Oscilloscope/FFT live audio mode)
 * and real AudioTrack playback (Function Generator audio output mode).
 *
 * Audio hardware is strictly AC-coupled acoustic/line audio — NOT a calibrated voltage probe
 * or precision DC/low-frequency laboratory signal generator.
 */
class VoltLabAudioEngine(
  context: Context,
) {
  private val appContext = context.applicationContext
  private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _captureState = MutableStateFlow(AudioCaptureSnapshot())
  val captureState: StateFlow<AudioCaptureSnapshot> = _captureState.asStateFlow()

  private val _outputState = MutableStateFlow(AudioOutputState())
  val outputState: StateFlow<AudioOutputState> = _outputState.asStateFlow()

  private var captureJob: Job? = null
  @Volatile private var audioRecord: AudioRecord? = null
  @Volatile private var capturePaused = false

  private var outputJob: Job? = null
  @Volatile private var audioTrack: AudioTrack? = null
  @Volatile private var activeOutputWaveform: String = "Sine"
  @Volatile private var activeOutputFreqHz: Double = 440.0
  @Volatile private var activeOutputGain: Float = AudioOutputState.DEFAULT_SAFE_GAIN
  @Volatile private var activeOutputDutyPct: Double = 50.0
  private var focusRequest: AudioFocusRequest? = null

  fun listInputDevices(): List<AudioInputDeviceOption> {
    val result = mutableListOf<AudioInputDeviceOption>()
    val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS).orEmpty()
    for (dev in devices) {
      val (typeName, external) =
        when (dev.type) {
          AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Built-in Mic" to false
          AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset Mic" to true
          AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Audio Input" to true
          AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth Mic" to true
          AudioDeviceInfo.TYPE_LINE_ANALOG -> "Line In (Analog)" to true
          AudioDeviceInfo.TYPE_AUX_LINE -> "Aux Line In" to true
          else -> continue
        }
      val prod = dev.productName?.toString()?.takeIf { it.isNotBlank() }
      val label = if (prod != null && external) "$typeName ($prod)" else typeName
      result += AudioInputDeviceOption(id = dev.id, label = label, isExternal = external, typeName = typeName, deviceInfo = dev)
    }
    if (result.isEmpty()) {
      result += AudioInputDeviceOption(id = -1, label = "Default Microphone", isExternal = false, typeName = "Built-in Mic", deviceInfo = null)
    }
    return result
  }

  private fun pickSupportedCaptureSampleRate(): Int {
    val candidates = intArrayOf(44100, 48000, 16000)
    for (rate in candidates) {
      val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
      if (minBuf > 0) return rate
    }
    return -1
  }

  @SuppressLint("MissingPermission")
  fun startCapture(preferredDeviceId: Int? = null, ringSize: Int = 4096) {
    stopCapture()
    val sampleRate = pickSupportedCaptureSampleRate()
    if (sampleRate <= 0) {
      _captureState.value =
        AudioCaptureSnapshot(
          status = AudioCaptureStatus.UNAVAILABLE,
          errorMessage = "Audio capture is not supported on this device.",
        )
      return
    }
    val minBufBytes = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val bufferBytes = max(minBufBytes * 2, 4096)
    val deviceOpt = preferredDeviceId?.let { id -> listInputDevices().firstOrNull { it.id == id } } ?: listInputDevices().firstOrNull()

    val recorder =
      try {
        AudioRecord(
          MediaRecorder.AudioSource.MIC,
          sampleRate,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          bufferBytes,
        )
      } catch (se: SecurityException) {
        _captureState.value =
          AudioCaptureSnapshot(
            status = AudioCaptureStatus.PERMISSION_REQUIRED,
            errorMessage = "Microphone permission is required.",
          )
        return
      } catch (t: Throwable) {
        _captureState.value =
          AudioCaptureSnapshot(
            status = AudioCaptureStatus.ERROR,
            errorMessage = t.message ?: "Unable to initialize AudioRecord.",
          )
        return
      }

    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
      recorder.release()
      _captureState.value =
        AudioCaptureSnapshot(
          status = AudioCaptureStatus.UNAVAILABLE,
          errorMessage = "Microphone hardware failed to initialize.",
        )
      return
    }

    if (deviceOpt?.deviceInfo != null) {
      runCatching { recorder.preferredDevice = deviceOpt.deviceInfo }
    }

    audioRecord = recorder
    capturePaused = false
    val safeRingSize = ringSize.coerceIn(512, 8192)
    val ring = FloatArray(safeRingSize)
    var ringCursor = 0
    val readBuf = ShortArray(1024)

    try {
      recorder.startRecording()
    } catch (t: Throwable) {
      recorder.release()
      audioRecord = null
      _captureState.value =
        AudioCaptureSnapshot(
          status = AudioCaptureStatus.ERROR,
          errorMessage = t.message ?: "Unable to start audio recording.",
        )
      return
    }

    _captureState.value =
      AudioCaptureSnapshot(
        status = AudioCaptureStatus.RUNNING,
        sampleRateHz = sampleRate,
        activeDeviceLabel = deviceOpt?.label ?: "Microphone",
        isExternalDevice = deviceOpt?.isExternal == true,
      )

    captureJob =
      scope.launch {
        try {
          while (isActive) {
            val read = recorder.read(readBuf, 0, readBuf.size)
            if (read <= 0) {
              if (read == AudioRecord.ERROR_INVALID_OPERATION || read == AudioRecord.ERROR_BAD_VALUE) {
                break
              }
              continue
            }
            if (capturePaused) continue
            var peak = 0f
            var sumSq = 0.0
            for (i in 0 until read) {
              val v = (readBuf[i].toFloat() / 32768f).coerceIn(-1f, 1f)
              ring[ringCursor] = v
              ringCursor = (ringCursor + 1) % safeRingSize
              val av = abs(v)
              if (av > peak) peak = av
              sumSq += v * v
            }
            val ordered = FloatArray(safeRingSize)
            val tailLen = safeRingSize - ringCursor
            System.arraycopy(ring, ringCursor, ordered, 0, tailLen)
            System.arraycopy(ring, 0, ordered, tailLen, ringCursor)
            val rms = kotlin.math.sqrt(sumSq / read.coerceAtLeast(1)).toFloat()
            _captureState.value =
              AudioCaptureSnapshot(
                status = AudioCaptureStatus.RUNNING,
                samples = ordered,
                sampleRateHz = sampleRate,
                peakAbs = peak,
                rms = rms,
                isClipping = peak >= 0.985f,
                activeDeviceLabel = deviceOpt?.label ?: "Microphone",
                isExternalDevice = deviceOpt?.isExternal == true,
              )
          }
        } catch (_: Throwable) {
          // Stop cleanly
        } finally {
          runCatching { recorder.stop() }
          runCatching { recorder.release() }
          if (audioRecord === recorder) audioRecord = null
        }
      }
  }

  fun setCapturePaused(paused: Boolean) {
    capturePaused = paused
    val cur = _captureState.value
    if (cur.status == AudioCaptureStatus.RUNNING || cur.status == AudioCaptureStatus.PAUSED) {
      _captureState.value = cur.copy(status = if (paused) AudioCaptureStatus.PAUSED else AudioCaptureStatus.RUNNING)
    }
  }

  fun stopCapture() {
    capturePaused = false
    captureJob?.cancel()
    captureJob = null
    audioRecord?.let { r ->
      runCatching { r.stop() }
      runCatching { r.release() }
    }
    audioRecord = null
    if (_captureState.value.status == AudioCaptureStatus.RUNNING || _captureState.value.status == AudioCaptureStatus.PAUSED) {
      _captureState.value = _captureState.value.copy(status = AudioCaptureStatus.IDLE, isClipping = false)
    }
  }

  fun updateOutputParams(
    waveform: String,
    frequencyHz: Double,
    gain: Float,
    dutyCyclePct: Double,
  ) {
    val safeGain = gain.coerceIn(0f, AudioOutputState.MAX_SAFE_GAIN)
    val safeFreq = frequencyHz.coerceIn(AudioOutputState.MIN_AUDIBLE_HZ, AudioOutputState.MAX_AUDIBLE_HZ)
    val safeDuty = dutyCyclePct.coerceIn(5.0, 95.0)
    activeOutputWaveform = waveform
    activeOutputFreqHz = safeFreq
    activeOutputGain = safeGain
    activeOutputDutyPct = safeDuty
    _outputState.value =
      _outputState.value.copy(
        waveform = waveform,
        frequencyHz = safeFreq,
        gain = safeGain,
        dutyCyclePct = safeDuty,
      )
  }

  fun startOutput(
    waveform: String,
    frequencyHz: Double,
    gain: Float = AudioOutputState.DEFAULT_SAFE_GAIN,
    dutyCyclePct: Double = 50.0,
  ) {
    stopOutput()
    updateOutputParams(waveform, frequencyHz, gain, dutyCyclePct)
    if (waveform == "DC") {
      _outputState.value =
        _outputState.value.copy(
          isPlaying = false,
          errorMessage = "Audio output is AC-coupled and cannot reproduce DC offsets.",
        )
      return
    }
    val sampleRate = 44100
    val minBufBytes = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
    if (minBufBytes <= 0) {
      _outputState.value =
        _outputState.value.copy(isPlaying = false, errorMessage = "Audio output is unavailable on this device.")
      return
    }
    requestAudioFocus()
    val attrs =
      AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    val format =
      AudioFormat.Builder()
        .setSampleRate(sampleRate)
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
        .build()
    val track =
      try {
        AudioTrack(
          attrs,
          format,
          max(minBufBytes * 2, 4096),
          AudioTrack.MODE_STREAM,
          AudioManager.AUDIO_SESSION_ID_GENERATE,
        )
      } catch (t: Throwable) {
        abandonAudioFocus()
        _outputState.value =
          _outputState.value.copy(isPlaying = false, errorMessage = t.message ?: "Unable to initialize AudioTrack.")
        return
      }

    if (track.state != AudioTrack.STATE_INITIALIZED) {
      track.release()
      abandonAudioFocus()
      _outputState.value =
        _outputState.value.copy(isPlaying = false, errorMessage = "Audio output hardware failed to initialize.")
      return
    }

    audioTrack = track
    _outputState.value =
      _outputState.value.copy(
        isPlaying = true,
        sampleRateHz = sampleRate,
        errorMessage = null,
      )

    outputJob =
      scope.launch {
        val pcm = ShortArray(1024)
        var phase = 0.0
        try {
          track.play()
          while (isActive) {
            phase =
              AudioWaveformSynth.fillPcm16(
                buffer = pcm,
                waveform = activeOutputWaveform,
                frequencyHz = activeOutputFreqHz,
                sampleRateHz = sampleRate,
                gain = activeOutputGain,
                dutyCyclePct = activeOutputDutyPct,
                startPhase = phase,
              )
            val written = track.write(pcm, 0, pcm.size)
            if (written < 0) break
          }
        } catch (_: Throwable) {
          // Stop cleanly
        } finally {
          runCatching { track.pause() }
          runCatching { track.flush() }
          runCatching { track.release() }
          if (audioTrack === track) audioTrack = null
          abandonAudioFocus()
          _outputState.value = _outputState.value.copy(isPlaying = false)
        }
      }
  }

  fun stopOutput() {
    outputJob?.cancel()
    outputJob = null
    audioTrack?.let { t ->
      runCatching { t.pause() }
      runCatching { t.flush() }
      runCatching { t.release() }
    }
    audioTrack = null
    abandonAudioFocus()
    if (_outputState.value.isPlaying) {
      _outputState.value = _outputState.value.copy(isPlaying = false)
    }
  }

  fun releaseAll() {
    stopCapture()
    stopOutput()
  }

  private fun requestAudioFocus() {
    val am = audioManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val req =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
              .build(),
          )
          .setOnAudioFocusChangeListener { change ->
            if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
              stopOutput()
            }
          }
          .build()
      focusRequest = req
      runCatching { am.requestAudioFocus(req) }
    }
  }

  private fun abandonAudioFocus() {
    val am = audioManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      focusRequest?.let { req -> runCatching { am.abandonAudioFocusRequest(req) } }
      focusRequest = null
    }
  }
}
