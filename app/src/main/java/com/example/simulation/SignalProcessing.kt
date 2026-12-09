package com.example.simulation

import com.example.model.OscilloscopeSample
import kotlin.math.PI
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
    val n = min(times.size, values.size)
    if (n == 0) return WaveformMeasurements()
    var minV = Double.POSITIVE_INFINITY
    var maxV = Double.NEGATIVE_INFINITY
    var sum = 0.0
    var sumSq = 0.0
    for (i in 0 until n) {
      val x = values[i]
      if (x < minV) minV = x
      if (x > maxV) maxV = x
      sum += x
      sumSq += x * x
    }
    val vpp = maxV - minV
    val avg = sum / n
    val rms = sqrt(sumSq / n)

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

    val mid = minV + 0.5 * vpp
    val low10 = minV + 0.1 * vpp
    val high90 = minV + 0.9 * vpp

    val risingTimes = mutableListOf<Double>()
    val fallingTimes = mutableListOf<Double>()
    for (i in 1 until n) {
      val v0 = values[i - 1]
      val v1 = values[i]
      val dt = times[i] - times[i - 1]
      if (dt <= 0.0) continue
      if (v0 < mid && v1 >= mid) {
        val frac = (mid - v0) / (v1 - v0)
        risingTimes.add(times[i - 1] + frac * dt)
      } else if (v0 >= mid && v1 < mid) {
        val frac = (v0 - mid) / (v0 - v1)
        fallingTimes.add(times[i - 1] + frac * dt)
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
      // Compute duty cycle across completed rising->rising cycles
      var highTimeSum = 0.0
      var cycleSum = 0.0
      for (c in 0 until risingTimes.size - 1) {
        val tRise = risingTimes[c]
        val tNext = risingTimes[c + 1]
        val tFall = fallingTimes.firstOrNull { it > tRise && it < tNext }
        if (tFall != null) {
          highTimeSum += (tFall - tRise)
          cycleSum += (tNext - tRise)
        }
      }
      if (cycleSum > 1e-12) {
        dutyPct = ((highTimeSum / cycleSum) * 100.0).coerceIn(0.0, 100.0)
      }
    }

    // 10% -> 90% rise time & 90% -> 10% fall time
    var riseSum = 0.0
    var riseCount = 0
    var fallSum = 0.0
    var fallCount = 0
    var t10: Double? = null
    var t90Down: Double? = null
    for (i in 1 until n) {
      val v0 = values[i - 1]
      val v1 = values[i]
      val dt = times[i] - times[i - 1]
      if (dt <= 0.0) continue
      if (v0 < low10 && v1 >= low10) {
        t10 = times[i - 1] + ((low10 - v0) / (v1 - v0)) * dt
      }
      if (t10 != null && v0 < high90 && v1 >= high90) {
        val t90 = times[i - 1] + ((high90 - v0) / (v1 - v0)) * dt
        if (t90 > t10) {
          riseSum += (t90 - t10)
          riseCount++
        }
        t10 = null
      }
      if (v0 > high90 && v1 <= high90) {
        t90Down = times[i - 1] + ((v0 - high90) / (v0 - v1)) * dt
      }
      if (t90Down != null && v0 > low10 && v1 <= low10) {
        val t10Down = times[i - 1] + ((v0 - low10) / (v0 - v1)) * dt
        if (t10Down > t90Down) {
          fallSum += (t10Down - t90Down)
          fallCount++
        }
        t90Down = null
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
    if (count < 8) {
      return SpectrumResult(emptyList(), 0.0, 0.0, -120.0, 0.0, emptyList())
    }
    val duration = (times[count - 1] - times[0]).coerceAtLeast(1e-9)
    val n = highestPowerOfTwo(count.coerceAtMost(1024)).coerceAtLeast(16)
    val dt = duration / (n - 1)
    val sampleRate = 1.0 / dt

    // Linearly resample to uniform spacing for exact FFT bin frequencies
    val uniform = DoubleArray(n)
    var srcIdx = 0
    var mean = 0.0
    for (k in 0 until n) {
      val targetT = times[0] + k * dt
      while (srcIdx < count - 2 && times[srcIdx + 1] < targetT) srcIdx++
      val t0 = times[srcIdx]
      val t1 = times[(srcIdx + 1).coerceAtMost(count - 1)]
      val alpha = if (t1 > t0) ((targetT - t0) / (t1 - t0)).coerceIn(0.0, 1.0) else 0.0
      val vInterp = values[srcIdx] + alpha * (values[(srcIdx + 1).coerceAtMost(count - 1)] - values[srcIdx])
      uniform[k] = vInterp
      mean += vInterp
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
      val magRms = if (k == 0) absMean(mean) else magPeak / sqrt(2.0)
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

    // Estimate THD from harmonics relative to fundamental
    var harmonicSq = 0.0
    if (fundV > 1e-5 && fundHz > 0.0) {
      for (h in 2..6) {
        val targetF = fundHz * h
        val nearby = bins.filter { kotlin.math.abs(it.frequencyHz - targetF) <= df * 1.5 }
        val peakH = nearby.maxOfOrNull { it.magnitudeVolts } ?: 0.0
        harmonicSq += peakH * peakH
      }
    }
    val thdPct = if (fundV > 1e-5) (sqrt(harmonicSq) / fundV * 100.0).coerceIn(0.0, 200.0) else 0.0

    return SpectrumResult(
      bins = bins,
      sampleRateHz = sampleRate,
      fundamentalHz = fundHz,
      fundamentalDb = fundDb,
      thdPercent = thdPct,
      peaks = topPeaks,
    )
  }

  private fun absMean(v: Double) = if (v < 0) -v else v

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
}
