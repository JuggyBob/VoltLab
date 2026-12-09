package com.example.simulation

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

data class Complex(val re: Double, val im: Double) {
  operator fun plus(o: Complex) = Complex(re + o.re, im + o.im)
  operator fun minus(o: Complex) = Complex(re - o.re, im - o.im)
  operator fun times(o: Complex) = Complex(re * o.re - im * o.im, re * o.im + im * o.re)
  operator fun times(s: Double) = Complex(re * s, im * s)
  operator fun div(o: Complex): Complex {
    val denom = o.re * o.re + o.im * o.im
    if (denom < 1e-30) return ZERO
    return Complex((re * o.re + im * o.im) / denom, (im * o.re - re * o.im) / denom)
  }

  fun mag(): Double = hypot(re, im)
  fun phaseDeg(): Double = Math.toDegrees(atan2(im, re))

  companion object {
    val ZERO = Complex(0.0, 0.0)
    val ONE = Complex(1.0, 0.0)
  }
}

object LinearSystemSolver {
  /**
   * Solves A * x = b using Gaussian elimination with partial pivoting.
   * Returns null if matrix is singular or contains NaN/Infinity.
   */
  fun solveReal(aIn: Array<DoubleArray>, bIn: DoubleArray): DoubleArray? {
    val n = bIn.size
    if (n == 0) return DoubleArray(0)
    val a = Array(n) { i -> aIn[i].clone() }
    val b = bIn.clone()

    for (col in 0 until n) {
      var pivotRow = col
      var maxVal = abs(a[col][col])
      for (row in col + 1 until n) {
        val candidate = abs(a[row][col])
        if (candidate > maxVal) {
          maxVal = candidate
          pivotRow = row
        }
      }

      if (maxVal < 1e-15 || maxVal.isNaN() || maxVal.isInfinite()) {
        return null
      }

      if (pivotRow != col) {
        val tmpRow = a[col]
        a[col] = a[pivotRow]
        a[pivotRow] = tmpRow
        val tmpB = b[col]
        b[col] = b[pivotRow]
        b[pivotRow] = tmpB
      }

      val pivot = a[col][col]
      for (row in col + 1 until n) {
        val factor = a[row][col] / pivot
        if (factor == 0.0) continue
        a[row][col] = 0.0
        for (k in col + 1 until n) {
          a[row][k] -= factor * a[col][k]
        }
        b[row] -= factor * b[col]
      }
    }

    val x = DoubleArray(n)
    for (i in n - 1 downTo 0) {
      var sum = b[i]
      for (k in i + 1 until n) {
        sum -= a[i][k] * x[k]
      }
      val diag = a[i][i]
      if (abs(diag) < 1e-18) return null
      val xi = sum / diag
      if (xi.isNaN() || xi.isInfinite()) return null
      x[i] = xi
    }
    return x
  }

  /**
   * Solves complex linear system A * x = b for Small-Signal AC Frequency Analysis.
   */
  fun solveComplex(aIn: Array<Array<Complex>>, bIn: Array<Complex>): Array<Complex>? {
    val n = bIn.size
    if (n == 0) return emptyArray()
    val a = Array(n) { i -> aIn[i].clone() }
    val b = bIn.clone()

    for (col in 0 until n) {
      var pivotRow = col
      var maxMag = a[col][col].mag()
      for (row in col + 1 until n) {
        val mag = a[row][col].mag()
        if (mag > maxMag) {
          maxMag = mag
          pivotRow = row
        }
      }
      if (maxMag < 1e-18 || maxMag.isNaN()) return null

      if (pivotRow != col) {
        val tmpRow = a[col]
        a[col] = a[pivotRow]
        a[pivotRow] = tmpRow
        val tmpB = b[col]
        b[col] = b[pivotRow]
        b[pivotRow] = tmpB
      }

      val pivot = a[col][col]
      for (row in col + 1 until n) {
        val factor = a[row][col] / pivot
        if (factor.mag() == 0.0) continue
        a[row][col] = Complex.ZERO
        for (k in col + 1 until n) {
          a[row][k] = a[row][k] - factor * a[col][k]
        }
        b[row] = b[row] - factor * b[col]
      }
    }

    val x = Array(n) { Complex.ZERO }
    for (i in n - 1 downTo 0) {
      var sum = b[i]
      for (k in i + 1 until n) {
        sum -= a[i][k] * x[k]
      }
      val diag = a[i][i]
      if (diag.mag() < 1e-20) return null
      x[i] = sum / diag
    }
    return x
  }
}
