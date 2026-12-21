package com.example.sharing

import kotlin.math.abs

data class QrMatrix(
  val version: Int,
  val size: Int,
  val modules: Array<BooleanArray>,
) {
  fun get(row: Int, col: Int): Boolean = modules[row][col]
}

/**
 * Pure-Kotlin ISO-18004 Byte-mode QR Code matrix generator (Versions 1..40, ECC Level L)
 * with complete GF(256) Reed-Solomon error correction, structure placement, and 8-mask penalty
 * evaluation for genuine smartphone camera scannability without any external dependencies.
 */
object QrCodeGenerator {
  // Single-block / multi-block Version capacity table for ECC Level L (Byte mode, versions 1..40)
  private data class VersionEccSpec(
    val version: Int,
    val totalCodewords: Int,
    val eccPerBlock: Int,
    val group1Blocks: Int,
    val group1Data: Int,
    val group2Blocks: Int = 0,
    val group2Data: Int = 0,
  ) {
    val totalDataCodewords: Int get() = group1Blocks * group1Data + group2Blocks * group2Data
  }

  // Standard ISO-18004 Table 9 specs for Error Correction Level L (compact, handles up to 2953 bytes)
  private val LEVEL_L_SPECS =
    listOf(
      VersionEccSpec(1, 26, 7, 1, 19),
      VersionEccSpec(2, 44, 10, 1, 34),
      VersionEccSpec(3, 70, 15, 1, 55),
      VersionEccSpec(4, 100, 20, 1, 80),
      VersionEccSpec(5, 134, 26, 1, 108),
      VersionEccSpec(6, 172, 18, 2, 68),
      VersionEccSpec(7, 196, 20, 2, 78),
      VersionEccSpec(8, 242, 24, 2, 97),
      VersionEccSpec(9, 292, 30, 2, 116),
      VersionEccSpec(10, 346, 18, 2, 68, 2, 69),
      VersionEccSpec(11, 404, 20, 4, 81),
      VersionEccSpec(12, 466, 24, 2, 92, 2, 93),
      VersionEccSpec(13, 532, 26, 4, 107),
      VersionEccSpec(14, 581, 30, 3, 115, 1, 116),
      VersionEccSpec(15, 655, 22, 5, 87, 1, 88),
      VersionEccSpec(16, 733, 24, 5, 98, 1, 99),
      VersionEccSpec(17, 815, 28, 1, 107, 5, 108),
      VersionEccSpec(18, 901, 30, 5, 120, 1, 121),
      VersionEccSpec(19, 991, 28, 3, 113, 4, 114),
      VersionEccSpec(20, 1085, 28, 3, 107, 5, 108),
      VersionEccSpec(21, 1156, 28, 4, 116, 4, 117),
      VersionEccSpec(22, 1258, 28, 2, 111, 7, 112),
      VersionEccSpec(23, 1364, 30, 4, 121, 5, 122),
      VersionEccSpec(24, 1474, 30, 6, 117, 4, 118),
      VersionEccSpec(25, 1588, 26, 8, 106, 4, 107),
      VersionEccSpec(26, 1706, 28, 10, 114, 2, 115),
      VersionEccSpec(27, 1828, 30, 8, 122, 4, 123),
      VersionEccSpec(28, 1921, 30, 3, 117, 10, 118),
      VersionEccSpec(29, 2051, 30, 7, 116, 7, 117),
      VersionEccSpec(30, 2185, 30, 5, 115, 10, 116),
      VersionEccSpec(31, 2323, 30, 13, 115, 3, 116),
      VersionEccSpec(32, 2465, 30, 17, 115),
      VersionEccSpec(33, 2611, 30, 17, 115, 1, 116),
      VersionEccSpec(34, 2761, 30, 13, 115, 6, 116),
      VersionEccSpec(35, 2876, 30, 12, 121, 7, 122),
      VersionEccSpec(36, 3034, 30, 6, 121, 14, 122),
      VersionEccSpec(37, 3196, 30, 17, 122, 4, 123),
      VersionEccSpec(38, 3362, 30, 4, 122, 18, 123),
      VersionEccSpec(39, 3532, 30, 20, 117, 4, 118),
      VersionEccSpec(40, 3706, 30, 19, 118, 6, 119),
    )

  private val ALIGNMENT_COORDS =
    mapOf(
      1 to intArrayOf(),
      2 to intArrayOf(6, 18),
      3 to intArrayOf(6, 22),
      4 to intArrayOf(6, 26),
      5 to intArrayOf(6, 30),
      6 to intArrayOf(6, 34),
      7 to intArrayOf(6, 22, 38),
      8 to intArrayOf(6, 24, 42),
      9 to intArrayOf(6, 26, 46),
      10 to intArrayOf(6, 28, 50),
      11 to intArrayOf(6, 30, 54),
      12 to intArrayOf(6, 32, 58),
      13 to intArrayOf(6, 34, 62),
      14 to intArrayOf(6, 26, 46, 66),
      15 to intArrayOf(6, 26, 48, 70),
      16 to intArrayOf(6, 26, 50, 74),
      17 to intArrayOf(6, 30, 54, 78),
      18 to intArrayOf(6, 30, 56, 82),
      19 to intArrayOf(6, 30, 58, 86),
      20 to intArrayOf(6, 34, 62, 90),
      21 to intArrayOf(6, 28, 50, 72, 94),
      22 to intArrayOf(6, 26, 50, 74, 98),
      23 to intArrayOf(6, 30, 54, 78, 102),
      24 to intArrayOf(6, 28, 54, 80, 106),
      25 to intArrayOf(6, 32, 58, 84, 110),
      26 to intArrayOf(6, 30, 58, 86, 114),
      27 to intArrayOf(6, 34, 62, 90, 118),
      28 to intArrayOf(6, 26, 50, 74, 98, 122),
      29 to intArrayOf(6, 30, 54, 78, 102, 126),
      30 to intArrayOf(6, 26, 52, 78, 104, 130),
      31 to intArrayOf(6, 30, 56, 82, 108, 134),
      32 to intArrayOf(6, 34, 60, 86, 112, 138),
      33 to intArrayOf(6, 30, 58, 86, 114, 142),
      34 to intArrayOf(6, 34, 62, 90, 118, 146),
      35 to intArrayOf(6, 30, 54, 78, 102, 126, 150),
      36 to intArrayOf(6, 24, 50, 76, 102, 128, 154),
      37 to intArrayOf(6, 28, 54, 80, 106, 132, 158),
      38 to intArrayOf(6, 32, 58, 84, 110, 136, 162),
      39 to intArrayOf(6, 26, 54, 82, 110, 138, 166),
      40 to intArrayOf(6, 30, 58, 86, 114, 142, 170),
    )

  fun encode(text: String): QrMatrix? {
    val bytes = text.toByteArray(Charsets.UTF_8)
    val needsUtf8Eci = bytes.any { (it.toInt() and 0xFF) >= 0x80 }
    val eciHeaderBits = if (needsUtf8Eci) 12 else 0 // 4-bit ECI mode (0111) + 8-bit UTF-8 designator (26)
    val spec =
      LEVEL_L_SPECS.firstOrNull { spec ->
        val headerBits = eciHeaderBits + 4 + if (spec.version <= 9) 8 else 16
        val capacityBytes = (spec.totalDataCodewords * 8 - headerBits) / 8
        bytes.size <= capacityBytes
      } ?: return null

    val bits = ArrayList<Int>(spec.totalDataCodewords * 8)
    fun appendBits(value: Int, width: Int) {
      for (i in width - 1 downTo 0) {
        bits.add((value ushr i) and 1)
      }
    }

    if (needsUtf8Eci) {
      // ECI mode indicator (0111) + ISO/IEC 18004 UTF-8 assignment number 26 (00011010)
      appendBits(0b0111, 4)
      appendBits(26, 8)
    }
    // Mode indicator: Byte mode = 0100
    appendBits(0b0100, 4)
    appendBits(bytes.size, if (spec.version <= 9) 8 else 16)
    for (b in bytes) {
      appendBits(b.toInt() and 0xFF, 8)
    }

    val totalDataBits = spec.totalDataCodewords * 8
    val terminator = minOf(4, totalDataBits - bits.size)
    repeat(terminator) { bits.add(0) }
    while (bits.size % 8 != 0) bits.add(0)

    var padToggle = true
    while (bits.size < totalDataBits) {
      appendBits(if (padToggle) 0xEC else 0x11, 8)
      padToggle = !padToggle
    }

    val dataCodewords =
      IntArray(spec.totalDataCodewords) { i ->
        var v = 0
        for (bitIdx in 0 until 8) {
          v = (v shl 1) or bits[i * 8 + bitIdx]
        }
        v
      }

    // Split into RS blocks & compute ECC
    val dataBlocks = mutableListOf<IntArray>()
    val eccBlocks = mutableListOf<IntArray>()
    var offset = 0
    repeat(spec.group1Blocks) {
      val block = dataCodewords.copyOfRange(offset, offset + spec.group1Data)
      offset += spec.group1Data
      dataBlocks.add(block)
      eccBlocks.add(computeReedSolomon(block, spec.eccPerBlock))
    }
    repeat(spec.group2Blocks) {
      val block = dataCodewords.copyOfRange(offset, offset + spec.group2Data)
      offset += spec.group2Data
      dataBlocks.add(block)
      eccBlocks.add(computeReedSolomon(block, spec.eccPerBlock))
    }

    // Interleave data then ECC codewords
    val interleaved = ArrayList<Int>(spec.totalCodewords)
    val maxDataLen = maxOf(spec.group1Data, spec.group2Data)
    for (col in 0 until maxDataLen) {
      for (b in dataBlocks) {
        if (col < b.size) interleaved.add(b[col])
      }
    }
    for (col in 0 until spec.eccPerBlock) {
      for (eb in eccBlocks) {
        if (col < eb.size) interleaved.add(eb[col])
      }
    }

    val size = 17 + spec.version * 4
    val isFunction = Array(size) { BooleanArray(size) }
    val baseGrid = Array(size) { BooleanArray(size) }

    drawFinderPatterns(baseGrid, isFunction, size)
    drawAlignmentPatterns(baseGrid, isFunction, spec.version)
    drawTimingPatterns(baseGrid, isFunction, size)
    drawDarkModuleAndReserveFormat(baseGrid, isFunction, size, spec.version)

    // Place data bits in zig-zag columns right-to-left
    val streamBits = ArrayList<Int>(interleaved.size * 8 + 7)
    for (cw in interleaved) {
      for (b in 7 downTo 0) streamBits.add((cw ushr b) and 1)
    }

    var bitCursor = 0
    var upward = true
    var rightCol = size - 1
    while (rightCol >= 1) {
      if (rightCol == 6) rightCol-- // Skip vertical timing strip
      for (step in 0 until size) {
        val row = if (upward) size - 1 - step else step
        for (dc in 0..1) {
          val col = rightCol - dc
          if (!isFunction[row][col]) {
            val dark = if (bitCursor < streamBits.size) streamBits[bitCursor++] == 1 else false
            baseGrid[row][col] = dark
          }
        }
      }
      upward = !upward
      rightCol -= 2
    }

    // Evaluate all 8 mask patterns and select lowest penalty
    var bestMask = 0
    var bestPenalty = Int.MAX_VALUE
    var bestGrid = baseGrid
    for (mask in 0..7) {
      val candidate = Array(size) { r ->
        BooleanArray(size) { c ->
          if (isFunction[r][c]) baseGrid[r][c]
          else baseGrid[r][c] xor maskCondition(mask, r, c)
        }
      }
      writeFormatBitsL(candidate, size, mask)
      val pen = penaltyScore(candidate, size)
      if (pen < bestPenalty) {
        bestPenalty = pen
        bestMask = mask
        bestGrid = candidate
      }
    }
    writeFormatBitsL(bestGrid, size, bestMask)
    return QrMatrix(spec.version, size, bestGrid)
  }

  private fun drawFinderPatterns(grid: Array<BooleanArray>, fn: Array<BooleanArray>, size: Int) {
    fun placeFinder(r0: Int, c0: Int) {
      for (dr in -1..7) {
        for (dc in -1..7) {
          val r = r0 + dr
          val c = c0 + dc
          if (r !in 0 until size || c !in 0 until size) continue
          val dist = maxOf(abs(dr - 3), abs(dc - 3))
          val isDark = dr in 0..6 && dc in 0..6 && (dist == 3 || dist <= 1)
          grid[r][c] = isDark
          fn[r][c] = true
        }
      }
    }
    placeFinder(0, 0)
    placeFinder(0, size - 7)
    placeFinder(size - 7, 0)
  }

  private fun drawAlignmentPatterns(grid: Array<BooleanArray>, fn: Array<BooleanArray>, version: Int) {
    val coords = ALIGNMENT_COORDS[version] ?: return
    val lastIdx = coords.lastIndex
    for (i in coords.indices) {
      for (j in coords.indices) {
        // Skip the 3 corners occupied by finder patterns
        if ((i == 0 && j == 0) || (i == 0 && j == lastIdx) || (i == lastIdx && j == 0)) continue
        val cy = coords[i]
        val cx = coords[j]
        for (dr in -2..2) {
          for (dc in -2..2) {
            val d = maxOf(abs(dr), abs(dc))
            grid[cy + dr][cx + dc] = (d == 2 || d == 0)
            fn[cy + dr][cx + dc] = true
          }
        }
      }
    }
  }

  private fun drawTimingPatterns(grid: Array<BooleanArray>, fn: Array<BooleanArray>, size: Int) {
    for (i in 8 until size - 8) {
      val dark = (i % 2 == 0)
      if (!fn[6][i]) {
        grid[6][i] = dark
        fn[6][i] = true
      }
      if (!fn[i][6]) {
        grid[i][6] = dark
        fn[i][6] = true
      }
    }
  }

  private fun drawDarkModuleAndReserveFormat(
    grid: Array<BooleanArray>,
    fn: Array<BooleanArray>,
    size: Int,
    version: Int,
  ) {
    grid[size - 8][8] = true
    fn[size - 8][8] = true

    // Reserve format information zones around finders
    for (i in 0..8) {
      if (i != 6) {
        fn[8][i] = true
        fn[i][8] = true
      }
    }
    for (i in size - 8 until size) {
      fn[8][i] = true
      fn[i][8] = true
    }

    // Write 18-bit BCH version info if version >= 7
    if (version >= 7) {
      var rem = version shl 12
      val gen = 0x1F25
      for (bit in 17 downTo 12) {
        if (((rem ushr bit) and 1) != 0) {
          rem = rem xor (gen shl (bit - 12))
        }
      }
      val verBits = (version shl 12) or rem
      for (i in 0 until 18) {
        val bit = ((verBits ushr i) and 1) == 1
        val a = size - 11 + (i % 3)
        val b = i / 3
        grid[b][a] = bit
        fn[b][a] = true
        grid[a][b] = bit
        fn[a][b] = true
      }
    }
  }

  private fun writeFormatBitsL(grid: Array<BooleanArray>, size: Int, mask: Int) {
    // Error correction level L = 01
    val data = (0b01 shl 3) or (mask and 0x7)
    var rem = data shl 10
    val gen = 0x537
    for (bit in 14 downTo 10) {
      if (((rem ushr bit) and 1) != 0) {
        rem = rem xor (gen shl (bit - 10))
      }
    }
    val format = ((data shl 10) or rem) xor 0x5412

    // ISO/IEC 18004 Figure 25 (grid[row][col], x=col, y=row):
    // First copy around top-left finder: bits 0..5 down col 8, bit 6 at (7,8), bit 7 at (8,8),
    // bit 8 at (8,7), bits 9..14 left across row 8.
    for (i in 0..5) grid[i][8] = ((format ushr i) and 1) == 1
    grid[7][8] = ((format ushr 6) and 1) == 1
    grid[8][8] = ((format ushr 7) and 1) == 1
    grid[8][7] = ((format ushr 8) and 1) == 1
    for (i in 9..14) grid[8][14 - i] = ((format ushr i) and 1) == 1

    // Second copy: bits 0..7 left across row 8 (top-right), bits 8..14 down col 8 (bottom-left).
    // Mandatory always-dark module at grid[size - 8][8] is preserved untouched.
    for (i in 0..7) grid[8][size - 1 - i] = ((format ushr i) and 1) == 1
    for (i in 8..14) grid[size - 15 + i][8] = ((format ushr i) and 1) == 1
  }

  private fun maskCondition(mask: Int, r: Int, c: Int): Boolean =
    when (mask) {
      0 -> (r + c) % 2 == 0
      1 -> r % 2 == 0
      2 -> c % 3 == 0
      3 -> (r + c) % 3 == 0
      4 -> (r / 2 + c / 3) % 2 == 0
      5 -> (r * c) % 2 + (r * c) % 3 == 0
      6 -> ((r * c) % 2 + (r * c) % 3) % 2 == 0
      else -> ((r + c) % 2 + (r * c) % 3) % 2 == 0
    }

  private fun computeReedSolomon(data: IntArray, eccCount: Int): IntArray {
    val gen = rsGeneratorPoly(eccCount)
    val rem = IntArray(eccCount)
    for (b in data) {
      val factor = b xor rem[0]
      System.arraycopy(rem, 1, rem, 0, eccCount - 1)
      rem[eccCount - 1] = 0
      for (i in 0 until eccCount) {
        rem[i] = rem[i] xor gfMultiply(gen[i], factor)
      }
    }
    return rem
  }

  private fun rsGeneratorPoly(degree: Int): IntArray {
    var result = IntArray(degree)
    result[degree - 1] = 1
    var root = 1
    for (i in 0 until degree) {
      for (j in 0 until degree) {
        result[j] = gfMultiply(result[j], root)
        if (j + 1 < degree) {
          result[j] = result[j] xor result[j + 1]
        }
      }
      root = gfMultiply(root, 0x02)
    }
    return result
  }

  private fun gfMultiply(x: Int, y: Int): Int {
    var a = x
    var b = y
    var r = 0
    repeat(8) {
      if ((b and 1) != 0) r = r xor a
      val hi = (a and 0x80) != 0
      a = (a shl 1) and 0xFF
      if (hi) a = a xor 0x1D
      b = b ushr 1
    }
    return r
  }

  internal fun penaltyScore(grid: Array<BooleanArray>, size: Int): Int {
    var pen = 0
    // Rule 1: runs of 5+ same color
    for (r in 0 until size) {
      var runColor = grid[r][0]
      var runLen = 1
      for (c in 1 until size) {
        if (grid[r][c] == runColor) runLen++
        else {
          if (runLen >= 5) pen += 3 + (runLen - 5)
          runColor = grid[r][c]
          runLen = 1
        }
      }
      if (runLen >= 5) pen += 3 + (runLen - 5)
    }
    for (c in 0 until size) {
      var runColor = grid[0][c]
      var runLen = 1
      for (r in 1 until size) {
        if (grid[r][c] == runColor) runLen++
        else {
          if (runLen >= 5) pen += 3 + (runLen - 5)
          runColor = grid[r][c]
          runLen = 1
        }
      }
      if (runLen >= 5) pen += 3 + (runLen - 5)
    }
    // Rule 2: 2x2 blocks
    for (r in 0 until size - 1) {
      for (c in 0 until size - 1) {
        val v = grid[r][c]
        if (v == grid[r][c + 1] && v == grid[r + 1][c] && v == grid[r + 1][c + 1]) pen += 3
      }
    }
    // Rule 3: 1:1:3:1:1 finder-like patterns preceded or followed by 4 light modules (+40 each)
    for (r in 0 until size) {
      pen += countFinderLikePenalty(size) { idx -> idx in 0 until size && grid[r][idx] } * 40
    }
    for (c in 0 until size) {
      pen += countFinderLikePenalty(size) { idx -> idx in 0 until size && grid[idx][c] } * 40
    }
    // Rule 4: dark ratio balance
    var dark = 0
    for (r in 0 until size) for (c in 0 until size) if (grid[r][c]) dark++
    val total = size * size
    val k = abs((dark * 20 - total * 10) / total)
    pen += k * 10
    return pen
  }

  private inline fun countFinderLikePenalty(size: Int, isDark: (Int) -> Boolean): Int {
    var hits = 0
    for (start in -4..(size - 7)) {
      val a =
        isDark(start) && !isDark(start + 1) && isDark(start + 2) &&
          isDark(start + 3) && isDark(start + 4) && !isDark(start + 5) &&
          isDark(start + 6) && !isDark(start + 7) && !isDark(start + 8) &&
          !isDark(start + 9) && !isDark(start + 10)
      if (a) hits++
      val b =
        !isDark(start) && !isDark(start + 1) && !isDark(start + 2) &&
          !isDark(start + 3) && isDark(start + 4) && !isDark(start + 5) &&
          isDark(start + 6) && isDark(start + 7) && isDark(start + 8) &&
          !isDark(start + 9) && isDark(start + 10)
      if (b) hits++
    }
    return hits
  }
}
