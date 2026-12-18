package com.example.multisim

import java.io.ByteArrayOutputStream

/**
 * Pure-Kotlin PKWare Data Compression Library (DCL) `explode` decompressor.
 *
 * Used by National Instruments Multisim `.ms14` / `.ms13` / `.ms12` compressed XML envelopes
 * (`MSMCompressedElectronicsWorkbenchXML` / `CompressedElectronicsWorkbenchXML`).
 *
 * Implements the public PKWare DCL stream specification with strict output size guards to prevent
 * zip/DCL decompression bombs.
 */
object PkwareDclExploder {
  const val DEFAULT_MAX_OUTPUT_BYTES: Int = 20 * 1024 * 1024 // 20 MiB

  private val LIT_LENGTH_RUNS =
    intArrayOf(
      11, 124, 8, 7, 28, 7, 188, 13, 76, 4, 10, 8, 12, 10, 12, 10, 8, 23, 8,
      9, 7, 6, 7, 8, 7, 6, 55, 8, 23, 24, 12, 11, 7, 9, 11, 12, 6, 7, 22, 5,
      7, 24, 6, 11, 9, 6, 7, 22, 7, 11, 38, 7, 9, 8, 25, 11, 8, 11, 9, 12,
      8, 12, 5, 38, 5, 38, 5, 11, 7, 5, 6, 21, 6, 10, 53, 8, 7, 24, 10, 27,
      44, 253, 253, 253, 252, 252, 252, 13, 12, 45, 12, 45, 12, 61, 12, 45,
      44, 173,
    )

  private val LEN_LENGTH_RUNS =
    intArrayOf(2, 35, 36, 53, 38, 23)

  private val DIST_LENGTH_RUNS =
    intArrayOf(2, 20, 53, 230, 247, 151, 248)

  private val LEN_BASE =
    intArrayOf(3, 2, 4, 5, 6, 7, 8, 9, 10, 12, 16, 24, 40, 72, 136, 264)

  private val LEN_EXTRA =
    intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 2, 3, 4, 5, 6, 7, 8)

  private class HuffmanTable(runs: IntArray, maxSymbols: Int) {
    val counts = IntArray(14)
    val symbols = IntArray(maxSymbols)

    init {
      val lengths = IntArray(maxSymbols)
      var sym = 0
      for (entry in runs) {
        val len = (entry and 0x0F) + 1
        val rep = (entry ushr 4) + 1
        for (k in 0 until rep) {
          if (sym < maxSymbols) {
            lengths[sym++] = len
          }
        }
      }
      for (i in 0 until sym) {
        counts[lengths[i]]++
      }
      val offsets = IntArray(14)
      var acc = 0
      for (bits in 1..13) {
        offsets[bits] = acc
        acc += counts[bits]
      }
      for (i in 0 until sym) {
        val len = lengths[i]
        if (len != 0) {
          symbols[offsets[len]++] = i
        }
      }
    }
  }

  private val litTable by lazy { HuffmanTable(LIT_LENGTH_RUNS, 256) }
  private val lenTable by lazy { HuffmanTable(LEN_LENGTH_RUNS, 16) }
  private val distTable by lazy { HuffmanTable(DIST_LENGTH_RUNS, 64) }

  fun isValidHeader(data: ByteArray, offset: Int = 0): Boolean {
    if (offset < 0 || offset + 2 >= data.size) return false
    val litType = data[offset].toInt() and 0xFF
    val dictBits = data[offset + 1].toInt() and 0xFF
    return (litType == 0 || litType == 1) && (dictBits == 4 || dictBits == 5 || dictBits == 6)
  }

  /**
   * Decompresses a PKWare DCL stream starting at [offset] in [input].
   * Returns both the decompressed payload and the byte index immediately following the consumed
   * stream so callers with multi-chunk archives can resume cleanly.
   */
  fun explodeWithConsumedEnd(
    input: ByteArray,
    offset: Int = 0,
    maxOutputBytes: Int = DEFAULT_MAX_OUTPUT_BYTES,
  ): Pair<ByteArray, Int> {
    require(offset >= 0 && offset + 2 < input.size) { "PKWare DCL stream truncated at header." }
    val litFlag = input[offset].toInt() and 0xFF
    val dictBits = input[offset + 1].toInt() and 0xFF
    require(litFlag == 0 || litFlag == 1) { "Unsupported PKWare DCL literal mode: $litFlag" }
    require(dictBits in 4..6) { "Unsupported PKWare DCL dictionary size selector: $dictBits" }

    var bytePos = offset + 2
    var bitBuf = 0
    var bitCount = 0

    fun readBits(need: Int): Int {
      var res = bitBuf
      while (bitCount < need) {
        if (bytePos >= input.size) {
          throw IllegalArgumentException("Unexpected end of PKWare DCL bitstream.")
        }
        res = res or ((input[bytePos++].toInt() and 0xFF) shl bitCount)
        bitCount += 8
      }
      bitBuf = res ushr need
      bitCount -= need
      return res and ((1 shl need) - 1)
    }

    fun decodeSymbol(table: HuffmanTable): Int {
      var code = 0
      var first = 0
      var index = 0
      var len = 1
      var bitb = bitBuf
      var left = bitCount
      while (len <= 13) {
        if (left == 0) {
          if (bytePos >= input.size) {
            throw IllegalArgumentException("Unexpected EOF while decoding PKWare DCL Huffman symbol.")
          }
          bitb = input[bytePos++].toInt() and 0xFF
          left = 8
        }
        // Inverted bit encoding in PKWare DCL: 1 flips to 0 for canonical walk
        code = code or ((bitb and 1) xor 1)
        bitb = bitb ushr 1
        left--
        val count = table.counts[len]
        if (code - count < first) {
          bitBuf = bitb
          bitCount = left
          return table.symbols[index + (code - first)]
        }
        index += count
        first += count
        first = first shl 1
        code = code shl 1
        len++
      }
      throw IllegalArgumentException("Invalid PKWare DCL Huffman code.")
    }

    val out = ByteArrayOutputStream(minOf(input.size * 4, 65536))
    val window = ByteArray(4096)
    var nextWin = 0
    var totalOut = 0

    fun emitByte(b: Int) {
      if (totalOut >= maxOutputBytes) {
        throw IllegalArgumentException("PKWare DCL output exceeded $maxOutputBytes byte safety limit.")
      }
      val byteVal = b and 0xFF
      out.write(byteVal)
      window[nextWin] = byteVal.toByte()
      nextWin = (nextWin + 1) and 0x0FFF
      totalOut++
    }

    while (true) {
      val token = readBits(1)
      if (token == 0) {
        val lit =
          if (litFlag == 1) {
            decodeSymbol(litTable)
          } else {
            readBits(8)
          }
        emitByte(lit)
      } else {
        val lenSym = decodeSymbol(lenTable)
        val length = LEN_BASE[lenSym] + readBits(LEN_EXTRA[lenSym])
        if (length == 519) {
          // End-of-stream marker
          break
        }
        val extraDistBits = if (length == 2) 2 else dictBits
        val distHi = decodeSymbol(distTable)
        val distance = (distHi shl extraDistBits) + readBits(extraDistBits) + 1
        if (distance > totalOut || distance <= 0) {
          throw IllegalArgumentException("Invalid PKWare DCL back-reference distance $distance at offset $totalOut.")
        }
        var copyIdx = (nextWin - distance) and 0x0FFF
        for (i in 0 until length) {
          emitByte(window[copyIdx].toInt() and 0xFF)
          copyIdx = (copyIdx + 1) and 0x0FFF
        }
      }
    }

    return out.toByteArray() to bytePos
  }

  fun explode(
    input: ByteArray,
    offset: Int = 0,
    maxOutputBytes: Int = DEFAULT_MAX_OUTPUT_BYTES,
  ): ByteArray = explodeWithConsumedEnd(input, offset, maxOutputBytes).first
}
