package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.AudioCaptureStatus
import com.example.audio.AudioInputDeviceOption
import com.example.audio.VoltLabAudioEngine
import com.example.i18n.LocalStrings
import com.example.model.UnitFormatter
import com.example.simulation.SignalProcessing
import com.example.ui.theme.Channel1Color
import com.example.ui.theme.Channel2Color
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.InstrumentGraticule
import com.example.ui.theme.InstrumentGraticuleMajor
import com.example.ui.theme.InstrumentScreenBg
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import java.util.Locale
import kotlin.math.log10

private enum class LiveAudioViewMode(val uiKey: String) {
  WAVEFORM("scope_audio_mode_wave"),
  SPECTRUM("scope_audio_mode_fft"),
}

@Composable
fun LiveAudioOscilloscopePanel(
  initialSpectrumMode: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val tokens = VoltLabThemeTokens.current
  val haptic = rememberVoltLabHaptic()
  val strings = LocalStrings.current

  val audioEngine = remember(context) { VoltLabAudioEngine(context) }
  val capture by audioEngine.captureState.collectAsStateWithLifecycle()
  val devices = remember(audioEngine) { audioEngine.listInputDevices() }
  var selectedDeviceId by rememberSaveable { mutableStateOf(devices.firstOrNull()?.id) }
  var viewMode by rememberSaveable {
    mutableStateOf(if (initialSpectrumMode) LiveAudioViewMode.SPECTRUM else LiveAudioViewMode.WAVEFORM)
  }
  var fftSize by rememberSaveable { mutableIntStateOf(1024) }
  var windowType by rememberSaveable { mutableStateOf(SignalProcessing.AudioWindowType.HANN) }
  var hasMicPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
    )
  }
  var permissionDenied by rememberSaveable { mutableStateOf(false) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasMicPermission = granted
      permissionDenied = !granted
      if (granted) {
        audioEngine.startCapture(preferredDeviceId = selectedDeviceId)
      }
    }

  DisposableEffect(lifecycleOwner, audioEngine) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
        audioEngine.stopCapture()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      audioEngine.releaseAll()
    }
  }

  val isRunning = capture.status == AudioCaptureStatus.RUNNING
  val isPaused = capture.status == AudioCaptureStatus.PAUSED
  val isActive = isRunning || isPaused

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    // Explicit hardware disclaimer banner
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = WarningAmberColor.copy(alpha = 0.12f),
      border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.4f)),
      modifier = Modifier.fillMaxWidth().testTag("scope_audio_disclaimer"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Rounded.Warning, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(18.dp))
        Text(
          text = strings["scope_audio_disclaimer"],
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textPrimary,
        )
      }
    }

    // View mode & Capture controls
    VoltLabSegmentedControl(
      items = LiveAudioViewMode.entries,
      selected = viewMode,
      labelProvider = { strings[it.uiKey] },
      onSelect = {
        haptic.tick()
        viewMode = it
      },
    )

    Row(
      modifier = Modifier.fillMaxWidth().animateContentSize(VoltLabMotion.spec(tokens.animationsEnabled, 180)),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Button(
        onClick = {
          haptic.tap()
          if (isActive) {
            audioEngine.stopCapture()
          } else if (hasMicPermission) {
            permissionDenied = false
            audioEngine.startCapture(preferredDeviceId = selectedDeviceId)
          } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
          }
        },
        shape = RoundedCornerShape(9.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("scope_audio_toggle_btn"),
      ) {
        if (isActive && !isPaused) {
          VoltLabPulseDot(color = Color.White, active = true, size = 8.dp)
          Spacer(Modifier.width(6.dp))
        } else {
          Icon(if (isActive) Icons.Rounded.MicOff else Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
        }
        Text(if (isActive) strings["scope_audio_stop"] else strings["scope_audio_start"])
      }
      AnimatedVisibility(
        visible = isActive,
        enter = VoltLabMotion.popEnter(tokens.animationsEnabled, 160),
        exit = VoltLabMotion.popExit(tokens.animationsEnabled, 120),
      ) {
        OutlinedButton(
          onClick = {
            haptic.tick()
            audioEngine.setCapturePaused(!isPaused)
          },
          shape = RoundedCornerShape(9.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("scope_audio_pause_btn"),
        ) {
          Icon(if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(if (isPaused) strings["scope_audio_resume"] else strings["scope_audio_pause"])
        }
      }
    }

    AnimatedVisibility(
      visible = permissionDenied && !hasMicPermission,
      enter = VoltLabMotion.expandEnter(tokens.animationsEnabled, 150),
      exit = VoltLabMotion.shrinkExit(tokens.animationsEnabled, 120),
    ) {
      Text(
        text = strings["scope_audio_perm_denied"],
        style = MaterialTheme.typography.bodySmall,
        color = ErrorRedColor,
      )
    }

    AnimatedVisibility(
      visible = capture.errorMessage != null,
      enter = VoltLabMotion.expandEnter(tokens.animationsEnabled, 150),
      exit = VoltLabMotion.shrinkExit(tokens.animationsEnabled, 120),
    ) {
      Text(
        text = capture.errorMessage.orEmpty(),
        style = MaterialTheme.typography.bodySmall,
        color = ErrorRedColor,
      )
    }

    // Input device selector
    if (devices.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        devices.forEach { dev: AudioInputDeviceOption ->
          VoltLabFilterChip(
            selected = dev.id == selectedDeviceId,
            label = if (dev.isExternal) "${dev.label} • Ext" else dev.label,
            leadingColor = if (dev.isExternal) SuccessGreenColor else null,
            onClick = {
              haptic.tick()
              selectedDeviceId = dev.id
              if (isActive && hasMicPermission) {
                audioEngine.startCapture(preferredDeviceId = dev.id)
              }
            },
          )
        }
      }
    }

    val peakDbfs = if (capture.peakAbs > 1e-6f) (20.0 * log10(capture.peakAbs.toDouble())).coerceIn(-96.0, 0.0) else -96.0
    val rmsDbfs = if (capture.rms > 1e-6f) (20.0 * log10(capture.rms.toDouble())).coerceIn(-96.0, 0.0) else -96.0

    // Live animated peak level bar
    val meterFrac by animateFloatAsState(
      targetValue = capture.peakAbs.coerceIn(0f, 1f),
      animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 90),
      label = "audio_peak_meter",
    )
    if (isActive) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(tokens.surfaceMuted),
      ) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth(meterFrac)
              .height(5.dp)
              .clip(RoundedCornerShape(3.dp))
              .background(
                when {
                  capture.isClipping -> ErrorRedColor
                  meterFrac > 0.72f -> WarningAmberColor
                  else -> SuccessGreenColor
                },
              ),
        )
      }
    }

    AnimatedContent(
      targetState = viewMode,
      transitionSpec = VoltLabMotion.tabTransform(tokens.animationsEnabled, forward = viewMode == LiveAudioViewMode.SPECTRUM),
      label = "live_audio_mode_transition",
    ) { mode ->
      Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      if (mode == LiveAudioViewMode.WAVEFORM) {
      val wavePath = remember { Path() }
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(InstrumentScreenBg)
            .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp))
            .testTag("scope_audio_waveform_canvas"),
      ) {
        Canvas(modifier = Modifier.matchParentSize()) {
          val w = size.width
          val h = size.height
          for (i in 1..9) {
            drawLine(if (i == 5) InstrumentGraticuleMajor else InstrumentGraticule, Offset(w * i / 10f, 0f), Offset(w * i / 10f, h), if (i == 5) 1.4f else 0.8f)
          }
          for (j in 1..7) {
            drawLine(if (j == 4) InstrumentGraticuleMajor else InstrumentGraticule, Offset(0f, h * j / 8f), Offset(w, h * j / 8f), if (j == 4) 1.4f else 0.8f)
          }
          val samples = capture.samples
          if (samples.size >= 2) {
            val viewCount = minOf(samples.size, 1024)
            val start = samples.size - viewCount
            wavePath.reset()
            for (i in 0 until viewCount) {
              val x = (i.toFloat() / (viewCount - 1)) * w
              val y = h * 0.5f - samples[start + i].coerceIn(-1f, 1f) * (h * 0.44f)
              if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
            }
            drawPath(wavePath, color = if (capture.isClipping) ErrorRedColor else Channel1Color, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
          }
        }
        androidx.compose.animation.AnimatedVisibility(
          visible = capture.isClipping,
          enter = VoltLabMotion.popEnter(tokens.animationsEnabled, 150),
          exit = VoltLabMotion.popExit(tokens.animationsEnabled, 120),
          modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
        ) {
          Surface(
            color = ErrorRedColor.copy(alpha = 0.9f),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = strings["scope_clipped"],
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
        if (capture.samples.isEmpty()) {
          Text(
            text = strings["scope_audio_idle_hint"],
            style = TabularMonoMedium,
            color = Color(0xFF8B949E),
            modifier = Modifier.align(Alignment.Center),
          )
        }
      }

      val durationMs = if (capture.sampleRateHz > 0) (minOf(capture.samples.size, 1024) * 1000.0 / capture.sampleRateHz) else 0.0
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabMetricTile(
          label = strings["scope_audio_rate"],
          value = "${capture.sampleRateHz / 1000.0} kHz (${String.format(Locale.US, "%.1f ms", durationMs)})",
          valueColor = tokens.textPrimary,
          modifier = Modifier.weight(1f),
        )
        VoltLabMetricTile(
          label = strings["scope_audio_peak"],
          value = String.format(Locale.US, "%.1f dBFS", peakDbfs),
          valueColor = if (capture.isClipping) ErrorRedColor else Channel1Color,
          modifier = Modifier.weight(1f),
        )
        VoltLabMetricTile(
          label = strings["scope_audio_rms"],
          value = String.format(Locale.US, "%.1f dBFS", rmsDbfs),
          valueColor = Channel2Color,
          modifier = Modifier.weight(1f),
        )
      }
    } else {
      // Live FFT Spectrum view
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        listOf(512, 1024, 2048, 4096).forEach { sz ->
          VoltLabFilterChip(
            selected = fftSize == sz,
            label = "FFT $sz",
            onClick = { fftSize = sz },
          )
        }
        SignalProcessing.AudioWindowType.entries.forEach { wt ->
          VoltLabFilterChip(
            selected = windowType == wt,
            label = wt.label,
            onClick = { windowType = wt },
          )
        }
      }

      val fft =
        remember(capture.samples, capture.sampleRateHz, fftSize, windowType) {
          SignalProcessing.computeAudioFft(capture.samples, capture.sampleRateHz, fftSize, windowType)
        }
      val fftPath = remember { Path() }

      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(InstrumentScreenBg)
            .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp))
            .testTag("scope_audio_fft_canvas"),
      ) {
        Canvas(modifier = Modifier.matchParentSize()) {
          val w = size.width
          val h = size.height
          for (i in 1..4) {
            drawLine(InstrumentGraticule, Offset(0f, h * i / 5f), Offset(w, h * i / 5f), 0.8f)
            drawLine(InstrumentGraticule, Offset(w * i / 5f, 0f), Offset(w * i / 5f, h), 0.8f)
          }
          val bins = fft.bins
          if (bins.size >= 4) {
            val minDb = -100.0
            val maxDb = 0.0
            val maxF = (fft.sampleRateHz * 0.5).coerceAtLeast(1000.0)
            fftPath.reset()
            bins.forEachIndexed { idx, bin ->
              val x = ((bin.frequencyHz / maxF).toFloat() * w).coerceIn(0f, w)
              val norm = ((bin.magnitudeDb - minDb) / (maxDb - minDb)).toFloat().coerceIn(0f, 1f)
              val y = h - norm * (h * 0.88f) - h * 0.05f
              if (idx == 0) fftPath.moveTo(x, y) else fftPath.lineTo(x, y)
            }
            drawPath(fftPath, color = Channel2Color, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
          }
        }
        if (fft.bins.isEmpty()) {
          Text(
            text = strings["scope_audio_idle_hint"],
            style = TabularMonoMedium,
            color = Color(0xFF8B949E),
            modifier = Modifier.align(Alignment.Center),
          )
        }
      }

      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabMetricTile(
          label = strings["spectrum_peak"],
          value = if (fft.peakFreqHz > 0.0) UnitFormatter.formatSI(fft.peakFreqHz, "Hz", 2) else "—",
          valueColor = Channel2Color,
          modifier = Modifier.weight(1f),
        )
        VoltLabMetricTile(
          label = strings["scope_audio_floor"],
          value = String.format(Locale.US, "%.1f dBFS", fft.noiseFloorDbfs),
          valueColor = tokens.textPrimary,
          modifier = Modifier.weight(1f),
        )
        VoltLabMetricTile(
          label = strings["scope_audio_df"],
          value = String.format(Locale.US, "Δf %.1f Hz", fft.resolutionHz),
          valueColor = WarningAmberColor,
          modifier = Modifier.weight(1f),
        )
      }
      }
    }
    }
  }
}
