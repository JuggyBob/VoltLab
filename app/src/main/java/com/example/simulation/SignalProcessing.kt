package com.example.simulation

import com.example.model.OscilloscopeSample
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class WaveformMeasurements(
  val min: Double = 0.0,
  val max: Double = 0.0,
  val peakToPeak: Double = 0.0,
  val average: Double = 0.0,
  val rms: Double = 0.0,
  val frequencyHz: Double = 0.0,
  val periodSec: Double = 0.0,
  val dutyCyclePercent: Double = 0.0,
  val riseTimeSec: Double = 0.0,
  val fallTimeSec: Double = 0.0,
  val sampleCount: Int = 0,
)

data class SpectrumBin(
  val frequencyHz: Double,
  val magnitudeVolts: Double,
  val magnitudeDb: Double,
)

data class SpectrumResult(
  val bins: List<SpectrumBin>,
  val sampleRateHz: Double,
  val fundamentalHz: Double,
  val fundamentalDb: Double,
  val thdPercent: Double,
  val peaks: List<SpectrumBin>,
)

object SignalProcessing {
  fun extractSeries(
    samples: List<OscilloscopeSample>,
    channelKey: String,
    useCurrent: Boolean = false,
  ): Pair<DoubleArray, DoubleArray> {
    if (samples.isEmpty()) return DoubleArray(0) to DoubleArray(0)
    val t = DoubleArray(samples.size)
    val v = DoubleArray(samples.size)
    val netId = channelKey.removePrefix("Net ").toIntOrNull()
    for (i in samples.indices) {
      val s = samples[i]
      t[i] = s.timeSec
      v[i] =
        when {
          useCurrent -> s.channelCurrents[channelKey] ?: 0.0
          s.channelVoltages.containsKey(channelKey) -> s.channelVoltages[channelKey] ?: 0.0
          netId != null -> s.netVoltages[netId] ?: 0.0
          else -> 0.0
        }
    }
    return t to v
  }

  fun measureWaveform(times: DoubleArray, values: DoubleArray): WaveformMeasurements {
    val rawN = min(times.size, values.size)
    if (rawN == 0) return WaveformMeasurements()
    // Filter out any non-finite samples so NaN/Infinity never poison stats or edge scans
    var finiteCount = 0
    for (i in 0 until rawN) {
      if (times[i].isFinite() && values[i].isFinite()) finiteCount++
    }
    if (finiteCount == 0) return WaveformMeasurements(sampleCount = rawN)
    val fTimes: DoubleArray
    val fValues: DoubleArray
    val n: Int
    if (finiteCount == rawN) {
      fTimes = times
      fValues = values
      n = rawN
    } else {
      fTimes = DoubleArray(finiteCount)
      fValues = DoubleArray(finiteCount)
      var k = 0
      for (i in 0 until rawN) {
        if (times[i].isFinite() && values[i].isFinite()) {
          fTimes[k] = times[i]
          fValues[k] = values[i]
          k++
        }
      }
      n = finiteCount
    }

    var minV = Double.POSITIVE_INFINITY
    var maxV = Double.NEGATIVE_INFINITY
    var sum = 0.0
    var sumSq = 0.0
    var integral = 0.0
    var integralSq = 0.0
    var totalDt = 0.0
    for (i in 0 until n) {
      val x = fValues[i]
      if (x < minV) minV = x
      if (x > maxV) maxV = x
      sum += x
      sumSq += x * x
      if (i > 0) {
        val dt = fTimes[i] - fTimes[i - 1]
        if (dt > 0.0) {
          val x0 = fValues[i - 1]
          integral += 0.5 * (x0 + x) * dt
          integralSq += 0.5 * (x0 * x0 + x * x) * dt
          totalDt += dt
        }
      }
    }
    val vpp = maxV - minV
    val avg = if (totalDt > 1e-18) integral / totalDt else sum / n
    val rms = if (totalDt > 1e-18) sqrt(integralSq / totalDt) else sqrt(sumSq / n)

    if (n < 4 || vpp < 1e-6) {
      return WaveformMeasurements(
        min = minV,
        max = maxV,
        peakToPeak = vpp,
        average = avg,
        rms = rms,
        sampleCount = n,
      )
    }

    val (lowRef, highRef) =
      if (n >= 20) {
        val sorted = fValues.copyOf(n).also { it.sort() }
        val loP = sorted[((n - 1) * 0.02).toInt()]
        val hiP = sorted[((n - 1) * 0.98).toInt()]
        if (hiP - loP > vpp * 0.25) loP to hiP else minV to maxV
      } else {
        minV to maxV
      }
    val spanRef = (highRef - lowRef).coerceAtLeast(1e-9)
    val mid = lowRef + 0.5 * spanRef
    val hyst = 0.04 * spanRef
    val midHi = mid + hyst
    val midLo = mid - hyst
    val low10 = lowRef + 0.1 * spanRef
    val high90 = lowRef + 0.9 * spanRef

    val risingTimes = mutableListOf<Double>()
    val fallingTimes = mutableListOf<Double>()
    var aboveMid = fValues[0] >= mid
    for (i in 1 until n) {
      val v0 = fValues[i - 1]
      val v1 = fValues[i]
      val dt = fTimes[i] - fTimes[i - 1]
      if (dt <= 0.0) continue
      if (!aboveMid && v1 >= midHi) {
        val denom = (v1 - v0)
        val frac = if (abs(denom) > 1e-15) ((midHi - v0) / denom).coerceIn(0.0, 1.0) else 0.5
        risingTimes.add(fTimes[i - 1] + frac * dt)
        aboveMid = true
      } else if (aboveMid && v1 < midLo) {
        val denom = (v0 - v1)
        val frac = if (abs(denom) > 1e-15) ((v0 - midLo) / denom).coerceIn(0.0, 1.0) else 0.5
        fallingTimes.add(fTimes[i - 1] + frac * dt)
        aboveMid = false
      }
    }

    var freqHz = 0.0
    var periodSec = 0.0
    var dutyPct = 0.0
    if (risingTimes.size >= 2) {
      periodSec = (risingTimes.last() - risingTimes.first()) / (risingTimes.size - 1)
      if (periodSec > 1e-12) {
        freqHz = 1.0 / periodSec
      }
      // Compute duty cycle across completed rising->rising cycles in O(N)
      var highTimeSum = 0.0
      var cycleSum = 0.0
      var fIdx = 0
      for (c in 0 until risingTimes.size - 1) {
        val tRise = risingTimes[c]
        val tNext = risingTimes[c + 1]
        while (fIdx < fallingTimes.size && fallingTimes[fIdx] <= tRise) {
          fIdx++
        }
        if (fIdx < fallingTimes.size && fallingTimes[fIdx] < tNext) {
          highTimeSum += (fallingTimes[fIdx] - tRise)
          cycleSum += (tNext - tRise)
        }
      }
      if (cycleSum > 1e-12) {
        dutyPct = ((highTimeSum / cycleSum) * 100.0).coerceIn(0.0, 100.0)
      }
    }

    // 10% -> 90% rise time & 90% -> 10% fall time with mid-scale hysteresis re-arming
    var riseSum = 0.0
    var riseCount = 0
    var fallSum = 0.0
    var fallCount = 0
    var t10: Double? = null
    var t90Down: Double? = null
    var riseArmed = fValues[0] <= midLo
    var fallArmed = fValues[0] >= midHi
    for (i in 1 until n) {
      val v0 = fValues[i - 1]
      val v1 = fValues[i]
      val dt = fTimes[i] - fTimes[i - 1]
      if (dt <= 0.0) continue
      if (riseArmed && t10 == null && v0 < low10 && v1 >= low10) {
        t10 = fTimes[i - 1] + ((low10 - v0) / (v1 - v0)) * dt
      }
      if (t10 != null && v0 < high90 && v1 >= high90) {
        val t90 = fTimes[i - 1] + ((high90 - v0) / (v1 - v0)) * dt
        if (t90 > t10) {
          riseSum += (t90 - t10)
          riseCount++
        }
        t10 = null
        riseArmed = false
      }
      if (v1 <= midLo) {
        riseArmed = true
      }
      if (fallArmed && t90Down == null && v0 > high90 && v1 <= high90) {
        t90Down = fTimes[i - 1] + ((v0 - high90) / (v0 - v1)) * dt
      }
      if (t90Down != null && v0 > low10 && v1 <= low10) {
        val t10Down = fTimes[i - 1] + ((v0 - low10) / (v0 - v1)) * dt
        if (t10Down > t90Down) {
          fallSum += (t10Down - t90Down)
          fallCount++
        }
        t90Down = null
        fallArmed = false
      }
      if (v1 >= midHi) {
        fallArmed = true
      }
    }

    return WaveformMeasurements(
      min = minV,
      max = maxV,
      peakToPeak = vpp,
      average = avg,
      rms = rms,
      frequencyHz = freqHz,
      periodSec = periodSec,
      dutyCyclePercent = dutyPct,
      riseTimeSec = if (riseCount > 0) riseSum / riseCount else 0.0,
      fallTimeSec = if (fallCount > 0) fallSum / fallCount else 0.0,
      sampleCount = n,
    )
  }

  /**
   * Computes single-sided FFT magnitude spectrum (Hann windowed, coherent-gain normalized).
   */
  fun computeFftSpectrum(times: DoubleArray, values: DoubleArray): SpectrumResult {
    val count = min(times.size, values.size)
    if (count < 8 || (0 until count).any { !times[it].isFinite() || !values[it].isFinite() }) {
      return SpectrumResult(emptyList(), 0.0, 0.0, 0.0, 0.0, emptyList())
    }
    val duration = (times[count - 1] - times[0]).coerceAtLeast(1e-9)
    val n = highestPowerOfTwo(count.coerceAtMost(8192)).coerceAtLeast(16)
    val dt = duration / (n - 1)
    val sampleRate = 1.0 / dt

    // Anti-aliased uniform resampling (box average when downsampling, linear interpolation otherwise)
    val uniform = DoubleArray(n)
    var srcIdx = 0
    var mean = 0.0
    for (k in 0 until n) {
      val targetT = times[0] + k * dt
      if (count > n) {
        val tStart = targetT - 0.5 * dt
        val tEnd = targetT + 0.5 * dt
        while (srcIdx > 0 && times[srcIdx] > tStart) srcIdx--
        while (srcIdx < count - 1 && times[srcIdx] < tStart) srcIdx++
        var j = srcIdx
        var sumW = 0.0
        var cW = 0
        while (j < count && times[j] <= tEnd) {
          sumW += values[j]
          cW++
          j++
        }
        val vAvg =
          if (cW > 0) {
            srcIdx = (j - 1).coerceAtLeast(0)
            sumW / cW
          } else {
            while (srcIdx < count - 2 && times[srcIdx + 1] < targetT) srcIdx++
            val t0 = times[srcIdx]
            val t1 = times[(srcIdx + 1).coerceAtMost(count - 1)]
            val alpha = if (t1 > t0) ((targetT - t0) / (t1 - t0)).coerceIn(0.0, 1.0) else 0.0
            values[srcIdx] + alpha * (values[(srcIdx + 1).coerceAtMost(count - 1)] - values[srcIdx])
          }
        uniform[k] = vAvg
        mean += vAvg
      } else {
        while (srcIdx < count - 2 && times[srcIdx + 1] < targetT) srcIdx++
        val t0 = times[srcIdx]
        val t1 = times[(srcIdx + 1).coerceAtMost(count - 1)]
        val alpha = if (t1 > t0) ((targetT - t0) / (t1 - t0)).coerceIn(0.0, 1.0) else 0.0
        val vInterp = values[srcIdx] + alpha * (values[(srcIdx + 1).coerceAtMost(count - 1)] - values[srcIdx])
        uniform[k] = vInterp
        mean += vInterp
      }
    }
    mean /= n

    // Remove DC offset and apply Hann window (coherent gain = 0.5 -> multiply by 2.0)
    val real = DoubleArray(n)
    val imag = DoubleArray(n)
    for (k in 0 until n) {
      val hann = 0.5 * (1.0 - cos(2.0 * PI * k / (n - 1)))
      real[k] = (uniform[k] - mean) * hann
    }

    fftInPlace(real, imag)

    val half = n / 2
    val bins = ArrayList<SpectrumBin>(half)
    val df = sampleRate / n
    for (k in 0 until half) {
      val magPeak = (2.0 / n) * 2.0 * sqrt(real[k] * real[k] + imag[k] * imag[k])
      val magRms = if (k == 0) abs(mean) else magPeak / sqrt(2.0)
      val db = 20.0 * log10(magRms.coerceAtLeast(1e-6))
      bins.add(SpectrumBin(frequencyHz = k * df, magnitudeVolts = magRms, magnitudeDb = db))
    }

    val acBins = bins.drop(1)
    val fundBin = acBins.maxByOrNull { it.magnitudeVolts }
    val fundHz = fundBin?.frequencyHz ?: 0.0
    val fundDb = fundBin?.magnitudeDb ?: -120.0
    val fundV = fundBin?.magnitudeVolts ?: 0.0

    // Local peak detection
    val peaks = mutableListOf<SpectrumBin>()
    for (i in 1 until bins.size - 1) {
      val cur = bins[i]
      if (cur.magnitudeVolts > bins[i - 1].magnitudeVolts &&
        cur.magnitudeVolts >= bins[i + 1].magnitudeVolts &&
        cur.magnitudeVolts > fundV * 0.04
      ) {
        peaks.add(cur)
      }
    }
    val topPeaks = peaks.sortedByDescending { it.magnitudeVolts }.take(5)

    // Estimate THD by integrating Hann main-lobe power over harmonics 2..12 below Nyquist
    val nyquist = sampleRate * 0.5
    val fundPower =
      if (fundV > 1e-5 && fundHz > 0.0) {
        bins.drop(1).filter { kotlin.math.abs(it.frequencyHz - fundHz) <= df * 1.5 }.sumOf { it.magnitudeVolts * it.magnitudeVolts }
      } else {
        0.0
      }
    var harmonicPower = 0.0
    if (fundPower > 1e-10 && fundHz > 0.0) {
      val usedBinIndices = HashSet<Int>()
      bins.forEachIndexed { idx, b ->
        if (idx > 0 && kotlin.math.abs(b.frequencyHz - fundHz) <= df * 1.5) usedBinIndices.add(idx)
      }
      for (h in 2..12) {
        val targetF = fundHz * h
        if (targetF >= nyquist - df * 1.5) break
        for ((idx, b) in bins.withIndex()) {
          if (idx > 0 && idx !in usedBinIndices && kotlin.math.abs(b.frequencyHz - targetF) <= df * 1.5) {
            usedBinIndices.add(idx)
            harmonicPower += b.magnitudeVolts * b.magnitudeVolts
          }
        }
      }
    }
    val thdPct = if (fundPower > 1e-10) (sqrt(harmonicPower / fundPower) * 100.0).coerceIn(0.0, 200.0) else 0.0

    return SpectrumResult(
      bins = bins,
      sampleRateHz = sampleRate,
      fundamentalHz = fundHz,
      fundamentalDb = fundDb,
      thdPercent = thdPct,
      peaks = topPeaks,
    )
  }

  private fun highestPowerOfTwo(v: Int): Int {
    var p = 1
    while (p * 2 <= v) p *= 2
    return p
  }

  private fun fftInPlace(real: DoubleArray, imag: DoubleArray) {
    val n = real.size
    var j = 0
    for (i in 1 until n) {
      var bit = n shr 1
      while ((j and bit) != 0) {
        j = j xor bit
        bit = bit shr 1
      }
      j = j xor bit
      if (i < j) {
        val tr = real[i]; real[i] = real[j]; real[j] = tr
        val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
      }
    }
    var len = 2
    while (len <= n) {
      val ang = -2.0 * PI / len
      val wLenR = cos(ang)
      val wLenI = sin(ang)
      var i = 0
      while (i < n) {
        var wr = 1.0
        var wi = 0.0
        for (k in 0 until len / 2) {
          val uR = real[i + k]
          val uI = imag[i + k]
          val vR = real[i + k + len / 2] * wr - imag[i + k + len / 2] * wi
          val vI = real[i + k + len / 2] * wi + imag[i + k + len / 2] * wr
          real[i + k] = uR + vR
          imag[i + k] = uI + vI
          real[i + k + len / 2] = uR - vR
          imag[i + k + len / 2] = uI - vI
          val nextWr = wr * wLenR - wi * wLenI
          wi = wr * wLenI + wi * wLenR
          wr = nextWr
        }
        i += len
      }
      len = len shl 1
    }
  }

  enum class AudioWindowType(val label: String) {
    HANN("Hann"),
    HAMMING("Hamming"),
    RECTANGULAR("Rect"),
  }

  data class AudioFftResult(
    val bins: List<SpectrumBin>,
    val sampleRateHz: Int,
    val fftSize: Int,
    val resolutionHz: Double,
    val peakFreqHz: Double,
    val peakDbfs: Double,
    val noiseFloorDbfs: Double,
    val windowType: AudioWindowType,
  )

  /**
   * Computes a real windowed radix-2 FFT over normalized PCM audio samples in [-1, 1].
   * Magnitudes are expressed in dBFS (0 dBFS = full-scale sine wave).
   */
  fun computeAudioFft(
    samples: FloatArray,
    sampleRateHz: Int,
    requestedFftSize: Int = 1024,
    windowType: AudioWindowType = AudioWindowType.HANN,
  ): AudioFftResult {
    val safeRate = sampleRateHz.coerceAtLeast(8000)
    val n = highestPowerOfTwo(requestedFftSize.coerceIn(256, 4096)).let { target ->
      if (samples.size < 64) return AudioFftResult(emptyList(), safeRate, target, safeRate.toDouble() / target, 0.0, -120.0, -120.0, windowType)
      target
    }
    val real = DoubleArray(n)
    val imag = DoubleArray(n)
    val copyLen = min(samples.size, n)
    val offset = samples.size - copyLen
    var windowSum = 0.0
    for (i in 0 until copyLen) {
      val w =
        when (windowType) {
          AudioWindowType.HANN -> 0.5 * (1.0 - cos(2.0 * PI * i / max(1, copyLen - 1)))
          AudioWindowType.HAMMING -> 0.54 - 0.46 * cos(2.0 * PI * i / max(1, copyLen - 1))
          AudioWindowType.RECTANGULAR -> 1.0
        }
      windowSum += w
      val s = samples[offset + i].toDouble()
      real[i] = if (s.isFinite()) s * w else 0.0
    }
    fftInPlace(real, imag)
    val scale = 2.0 / max(1.0, windowSum)
    val half = n / 2
    val df = safeRate.toDouble() / n
    val bins = ArrayList<SpectrumBin>(half)
    var peakFreq = 0.0
    var peakMag = 0.0
    var peakDb = -120.0
    val dbSamples = ArrayList<Double>(half)
    for (k in 0 until half) {
      val mag = sqrt(real[k] * real[k] + imag[k] * imag[k]) * scale * (if (k == 0) 0.5 else 1.0)
      val db = if (mag > 1e-6) (20.0 * log10(mag)).coerceIn(-120.0, 0.0) else -120.0
      val f = k * df
      bins.add(SpectrumBin(frequencyHz = f, magnitudeVolts = mag, magnitudeDb = db))
      if (k >= 1) {
        dbSamples.add(db)
        if (mag > peakMag) {
          peakMag = mag
          peakDb = db
          peakFreq = f
        }
      }
    }
    dbSamples.sort()
    val floorDb = if (dbSamples.isNotEmpty()) dbSamples[dbSamples.size / 2] else -120.0
    return AudioFftResult(
      bins = bins,
      sampleRateHz = safeRate,
      fftSize = n,
      resolutionHz = df,
      peakFreqHz = if (peakDb > -90.0) peakFreq else 0.0,
      peakDbfs = peakDb,
      noiseFloorDbfs = floorDb,
      windowType = windowType,
    )
  }
}
