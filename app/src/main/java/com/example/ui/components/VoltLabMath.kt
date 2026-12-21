package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.FormulaEntry
import com.example.ui.theme.VoltLabThemeTokens
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val MathAxisAlignmentLine = HorizontalAlignmentLine(merger = { _, new -> new })

enum class MathAccentStyle {
  BAR,
  HAT,
  VEC,
}

sealed interface MathNode {
  data class Row(val items: List<MathNode>) : MathNode

  data class Identifier(val text: String, val italic: Boolean = true) : MathNode

  data class NumberLit(val text: String) : MathNode

  data class Operator(val symbol: String, val spaced: Boolean = true) : MathNode

  data class TextRun(val text: String, val bold: Boolean = false) : MathNode

  data class Fraction(val numerator: MathNode, val denominator: MathNode) : MathNode

  data class Script(
    val base: MathNode,
    val sup: MathNode? = null,
    val sub: MathNode? = null,
  ) : MathNode

  data class Sqrt(val radicand: MathNode, val index: MathNode? = null) : MathNode

  data class Delimited(val left: String, val content: MathNode, val right: String) : MathNode

  data class Overline(val content: MathNode, val style: MathAccentStyle = MathAccentStyle.BAR) : MathNode

  data class BigOperator(val symbol: String, val lower: MathNode? = null, val upper: MathNode? = null) : MathNode

  data class Space(val em: Float) : MathNode

  data class ErrorToken(val text: String = "?") : MathNode
}

object VoltLabLatexParser {
  private val greekMap =
    mapOf(
      "alpha" to "α",
      "beta" to "β",
      "gamma" to "γ",
      "delta" to "δ",
      "epsilon" to "ϵ",
      "varepsilon" to "ε",
      "zeta" to "ζ",
      "eta" to "η",
      "theta" to "θ",
      "vartheta" to "ϑ",
      "iota" to "ι",
      "kappa" to "κ",
      "lambda" to "λ",
      "mu" to "μ",
      "nu" to "ν",
      "xi" to "ξ",
      "pi" to "π",
      "varpi" to "ϖ",
      "rho" to "ρ",
      "varrho" to "ϱ",
      "sigma" to "σ",
      "varsigma" to "ς",
      "tau" to "τ",
      "upsilon" to "υ",
      "phi" to "φ",
      "varphi" to "ϕ",
      "chi" to "χ",
      "psi" to "ψ",
      "omega" to "ω",
      "Gamma" to "Γ",
      "Delta" to "Δ",
      "Theta" to "Θ",
      "Lambda" to "Λ",
      "Xi" to "Ξ",
      "Pi" to "Π",
      "Sigma" to "Σ",
      "Upsilon" to "Υ",
      "Phi" to "Φ",
      "Psi" to "Ψ",
      "Omega" to "Ω",
    )

  private val binaryOrRelationMap =
    mapOf(
      "cdot" to "·",
      "times" to "×",
      "div" to "÷",
      "pm" to "±",
      "mp" to "∓",
      "approx" to "≈",
      "sim" to "∼",
      "simeq" to "≃",
      "cong" to "≅",
      "equiv" to "≡",
      "neq" to "≠",
      "ne" to "≠",
      "le" to "≤",
      "leq" to "≤",
      "ge" to "≥",
      "geq" to "≥",
      "ll" to "≪",
      "gg" to "≫",
      "propto" to "∝",
      "to" to "→",
      "rightarrow" to "→",
      "leftarrow" to "←",
      "leftrightarrow" to "↔",
      "longrightarrow" to "⟶",
      "longleftarrow" to "⟵",
      "longleftrightarrow" to "⟷",
      "Rightarrow" to "⇒",
      "Leftarrow" to "⇐",
      "Leftrightarrow" to "⇔",
      "Longrightarrow" to "⟹",
      "Longleftarrow" to "⟸",
      "Longleftrightarrow" to "⟺",
      "implies" to "⟹",
      "impliedby" to "⟸",
      "iff" to "⟺",
      "gets" to "←",
      "mapsto" to "↦",
      "longmapsto" to "⟼",
      "hookrightarrow" to "↪",
      "hookleftarrow" to "↩",
      "rightharpoonup" to "⇀",
      "rightharpoondown" to "⇁",
      "leftharpoonup" to "↼",
      "leftharpoondown" to "↽",
      "nearrow" to "↗",
      "searrow" to "↘",
      "swarrow" to "↙",
      "nwarrow" to "↖",
      "leadsto" to "⇝",
      "rightleftharpoons" to "⇌",
      "uparrow" to "↑",
      "downarrow" to "↓",
      "updownarrow" to "↕",
      "Uparrow" to "⇑",
      "Downarrow" to "⇓",
      "Updownarrow" to "⇕",
      "land" to "∧",
      "wedge" to "∧",
      "lor" to "∨",
      "vee" to "∨",
      "oplus" to "⊕",
      "in" to "∈",
      "notin" to "∉",
      "mid" to "|",
    )

  private val symbolAtomMap =
    mapOf(
      "infty" to "∞",
      "partial" to "∂",
      "nabla" to "∇",
      "neg" to "¬",
      "lnot" to "¬",
      "forall" to "∀",
      "exists" to "∃",
      "degree" to "°",
      "circ" to "°",
      "ldots" to "…",
      "dots" to "…",
      "cdots" to "⋯",
      "angle" to "∠",
      "prime" to "′",
      "ohm" to "Ω",
      "micro" to "μ",
      "%" to "%",
      "_" to "_",
      "&" to "&",
      "#" to "#",
      "{" to "{",
      "}" to "}",
    )

  private val bigOpMap =
    mapOf(
      "sum" to "∑",
      "prod" to "∏",
      "int" to "∫",
      "oint" to "∮",
    )

  private val uprightFunctions =
    setOf(
      "sin",
      "cos",
      "tan",
      "cot",
      "sec",
      "csc",
      "arcsin",
      "arccos",
      "arctan",
      "sinh",
      "cosh",
      "tanh",
      "ln",
      "log",
      "exp",
      "min",
      "max",
      "lim",
      "round",
      "clamp",
      "det",
      "deg",
      "if",
      "else",
      "iff",
      "and",
      "or",
      "not",
      "when",
      "while",
    )

  private val plainTextUprightFunctions =
    listOf(
      "arcsin",
      "arccos",
      "arctan",
      "sinh",
      "cosh",
      "tanh",
      "clamp",
      "round",
      "sin",
      "cos",
      "tan",
      "cot",
      "sec",
      "csc",
      "log",
      "exp",
      "min",
      "max",
      "lim",
      "det",
      "deg",
      "ln",
    )

  private val unicodeSubMap =
    mapOf(
      '₀' to "0",
      '₁' to "1",
      '₂' to "2",
      '₃' to "3",
      '₄' to "4",
      '₅' to "5",
      '₆' to "6",
      '₇' to "7",
      '₈' to "8",
      '₉' to "9",
      '₊' to "+",
      '₋' to "-",
      '₌' to "=",
      'ₐ' to "a",
      'ₑ' to "e",
      'ₒ' to "o",
      'ₓ' to "x",
      'ₕ' to "h",
      'ₖ' to "k",
      'ₗ' to "l",
      'ₘ' to "m",
      'ₙ' to "n",
      'ₚ' to "p",
      'ₛ' to "s",
      'ₜ' to "t",
    )

  private val unicodeSupMap =
    mapOf(
      '⁰' to "0",
      '¹' to "1",
      '²' to "2",
      '³' to "3",
      '⁴' to "4",
      '⁵' to "5",
      '⁶' to "6",
      '⁷' to "7",
      '⁸' to "8",
      '⁹' to "9",
      '⁺' to "+",
      '⁻' to "-",
      '⁼' to "=",
      'ⁿ' to "n",
      'ⁱ' to "i",
    )

  fun stripDelimiters(raw: String): String {
    var s = raw.trim()
    while (true) {
      s =
        when {
          s.startsWith("$$") && s.endsWith("$$") && s.length >= 4 -> s.substring(2, s.length - 2).trim()
          s.startsWith("\\[") && s.endsWith("\\]") && s.length >= 4 -> s.substring(2, s.length - 2).trim()
          s.startsWith("\\(") && s.endsWith("\\)") && s.length >= 4 -> s.substring(2, s.length - 2).trim()
          s.startsWith("$") && s.endsWith("$") && s.length >= 2 && !s.substring(1, s.length - 1).contains('$') ->
            s.substring(1, s.length - 1).trim()
          else -> return s
        }
    }
  }

  private const val MAX_PARSE_DEPTH = 48

  fun parse(raw: String): MathNode {
    val clean = stripDelimiters(raw)
    if (clean.isEmpty()) return MathNode.TextRun("")
    val parser = Parser(clean)
    return parser.parseExpression()
  }

  fun formatReadableFormula(raw: String): String =
    toPlainText(parse(raw)).replace(Regex("\\s+"), " ").trim()

  fun toPlainText(node: MathNode): String =
    when (node) {
      is MathNode.Row -> node.items.joinToString("") { toPlainText(it) }
      is MathNode.Identifier -> node.text
      is MathNode.NumberLit -> node.text
      is MathNode.Operator -> if (node.spaced) " ${node.symbol} " else node.symbol
      is MathNode.TextRun -> node.text
      is MathNode.Fraction -> {
        val num = toPlainText(node.numerator).trim()
        val den = toPlainText(node.denominator).trim()
        val nStr = if (num.contains(' ') || num.contains('+') || num.contains('−')) "($num)" else num
        val dStr = if (den.contains(' ') || den.contains('+') || den.contains('−')) "($den)" else den
        "$nStr/$dStr"
      }
      is MathNode.Script -> {
        val base = toPlainText(node.base)
        val sub = node.sub?.let { toPlainText(it).trim() }.orEmpty()
        val sup = node.sup?.let { toPlainText(it).trim() }.orEmpty()
        buildString {
          append(base)
          if (sub.isNotEmpty()) append("_$sub")
          if (sup.isNotEmpty()) append("^$sup")
        }
      }
      is MathNode.Sqrt -> {
        val rad = toPlainText(node.radicand).trim()
        val idx = node.index?.let { toPlainText(it).trim() }
        if (idx != null) "${idx}√($rad)" else "√($rad)"
      }
      is MathNode.Delimited -> "${node.left}${toPlainText(node.content)}${node.right}"
      is MathNode.Overline -> toPlainText(node.content)
      is MathNode.BigOperator -> {
        val low = node.lower?.let { "_(${toPlainText(it).trim()})" }.orEmpty()
        val up = node.upper?.let { "^(${toPlainText(it).trim()})" }.orEmpty()
        "${node.symbol}$low$up"
      }
      is MathNode.Space -> " "
      is MathNode.ErrorToken -> node.text
    }

  private class Parser(private val src: String) {
    private var pos = 0
    private var recursionDepth = 0

    private fun eof(): Boolean = pos >= src.length

    private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'

    private fun skipSpaces() {
      while (!eof() && src[pos].isWhitespace()) pos++
    }

    private fun skipRemainderAtMaxDepth(stopChar: Char? = null, stopCommand: String? = null) {
      var braceDepth = 0
      while (!eof()) {
        val ch = peek()
        if (braceDepth == 0) {
          if (stopChar != null && ch == stopChar) break
          if (stopCommand != null && ch == '\\' && src.startsWith("\\$stopCommand", pos)) {
            val after = pos + 1 + stopCommand.length
            if (after >= src.length || !src[after].isLetter()) break
          }
        }
        when (ch) {
          '{' -> {
            braceDepth++
            pos++
          }
          '}' -> {
            if (braceDepth == 0) break
            braceDepth--
            pos++
          }
          else -> pos++
        }
      }
    }

    fun parseExpression(stopChar: Char? = null, stopCommand: String? = null): MathNode {
      if (recursionDepth >= MAX_PARSE_DEPTH) {
        val startPos = pos
        skipRemainderAtMaxDepth(stopChar, stopCommand)
        if (pos == startPos && !eof() && peek() != stopChar) {
          pos++
        }
        return MathNode.TextRun("…")
      }
      recursionDepth++
      return try {
        val nodes = mutableListOf<MathNode>()
        while (!eof()) {
          skipSpaces()
          if (eof()) break
          val ch = peek()
          if (stopChar != null && ch == stopChar) break
          if (stopCommand != null && ch == '\\' && src.startsWith("\\$stopCommand", pos)) {
            val after = pos + 1 + stopCommand.length
            if (after >= src.length || !src[after].isLetter()) break
          }
          val base = parseAtom(stopChar) ?: break
          val attached = parseScripts(base)
          nodes += attached
        }
        when (nodes.size) {
          0 -> MathNode.Row(emptyList())
          1 -> nodes.first()
          else -> MathNode.Row(nodes)
        }
      } finally {
        recursionDepth--
      }
    }

    private fun parseScripts(initialBase: MathNode): MathNode {
      var sup: MathNode? = null
      var sub: MathNode? = null
      while (true) {
        skipSpaces()
        if (eof() || recursionDepth >= MAX_PARSE_DEPTH) break
        val ch = peek()
        when {
          ch == '^' -> {
            pos++
            val arg = parseScriptArg()
            sup = if (sup == null) arg else MathNode.Script(base = sup, sup = arg)
          }
          ch == '_' -> {
            pos++
            val arg = parseScriptArg()
            sub = if (sub == null) arg else MathNode.Script(base = sub, sub = arg)
          }
          ch in unicodeSubMap -> {
            val sb = StringBuilder()
            while (!eof()) {
              val mapped = unicodeSubMap[peek()] ?: break
              sb.append(mapped)
              pos++
            }
            val txt = sb.toString()
            val arg = if (txt.all { it.isDigit() }) MathNode.NumberLit(txt) else MathNode.Identifier(txt, italic = false)
            sub = if (sub == null) arg else MathNode.Script(base = sub, sub = arg)
          }
          ch in unicodeSupMap -> {
            val sb = StringBuilder()
            while (!eof()) {
              val mapped = unicodeSupMap[peek()] ?: break
              sb.append(mapped)
              pos++
            }
            val txt = sb.toString()
            val arg = if (txt.all { it.isDigit() }) MathNode.NumberLit(txt) else MathNode.TextRun(txt)
            sup = if (sup == null) arg else MathNode.Script(base = sup, sup = arg)
          }
          else -> break
        }
      }
      return if (sup == null && sub == null) {
        initialBase
      } else if (initialBase is MathNode.BigOperator) {
        val nextLower =
          when {
            sub == null -> initialBase.lower
            initialBase.lower == null -> sub
            else -> MathNode.Script(base = initialBase.lower, sub = sub)
          }
        val nextUpper =
          when {
            sup == null -> initialBase.upper
            initialBase.upper == null -> sup
            else -> MathNode.Script(base = initialBase.upper, sup = sup)
          }
        initialBase.copy(
          lower = nextLower,
          upper = nextUpper,
        )
      } else {
        MathNode.Script(base = initialBase, sup = sup, sub = sub)
      }
    }

    private fun parseScriptArg(): MathNode {
      skipSpaces()
      if (eof()) return MathNode.ErrorToken("?")
      return if (peek() == '{') {
        parseBracedGroup()
      } else {
        parseAtom(null) ?: MathNode.ErrorToken("?")
      }
    }

    private fun parseBracedGroup(): MathNode {
      skipSpaces()
      if (eof() || peek() != '{') return parseAtom(null) ?: MathNode.ErrorToken("?")
      pos++ // consume '{'
      val inner = parseExpression(stopChar = '}')
      if (!eof() && peek() == '}') {
        pos++
        return inner
      }
      // Unclosed brace group: surface a visible placeholder rather than silently truncating
      return when (inner) {
        is MathNode.Row -> MathNode.Row(inner.items + MathNode.ErrorToken("?"))
        else -> MathNode.Row(listOf(inner, MathNode.ErrorToken("?")))
      }
    }

    private fun parseRawBracedText(): String {
      skipSpaces()
      if (eof() || peek() != '{') return ""
      pos++
      var depth = 1
      val sb = StringBuilder()
      while (!eof() && depth > 0) {
        val c = src[pos++]
        when (c) {
          '\\' -> {
            sb.append(c)
            if (!eof()) {
              sb.append(src[pos++])
            }
          }
          '{' -> {
            depth++
            sb.append(c)
          }
          '}' -> {
            depth--
            if (depth > 0) sb.append(c)
          }
          else -> sb.append(c)
        }
      }
      if (depth > 0) sb.append("?")
      return sb.toString()
    }

    private fun parseOptionalBracketArg(): MathNode? {
      skipSpaces()
      if (eof() || peek() != '[') return null
      pos++
      val inner = parseExpression(stopChar = ']')
      if (!eof() && peek() == ']') pos++
      return inner
    }

    private fun parseAtom(stopChar: Char?): MathNode? {
      skipSpaces()
      if (eof()) return null
      val ch = peek()
      if (stopChar != null && ch == stopChar) return null
      if (recursionDepth >= MAX_PARSE_DEPTH) {
        val before = pos
        skipRemainderAtMaxDepth(stopChar, null)
        if (pos == before && !eof() && peek() != stopChar) {
          pos++
        }
        return if (pos > before) MathNode.TextRun("…") else null
      }
      recursionDepth++
      return try {
        if (ch == '{') {
          return parseBracedGroup()
        }

        if (ch == '\\') {
          return parseCommand()
        }

        // Numbers (digits, decimals, and optional scientific notation e[+-]?digits)
        if (ch.isDigit()) {
          val start = pos
          while (!eof() && (src[pos].isDigit() || (src[pos] == '.' && pos + 1 < src.length && src[pos + 1].isDigit()))) {
            pos++
          }
          if (!eof() && (src[pos] == 'e' || src[pos] == 'E')) {
            var eLook = pos + 1
            if (eLook < src.length && (src[eLook] == '+' || src[eLook] == '-')) eLook++
            if (eLook < src.length && src[eLook].isDigit()) {
              while (eLook < src.length && src[eLook].isDigit()) eLook++
              pos = eLook
            }
          }
          return MathNode.NumberLit(src.substring(start, pos).replace('-', '−'))
        }

        // Standalone Unicode superscript/subscript digits when not attached to a preceding base
        if (ch in unicodeSubMap) {
          val sb = StringBuilder()
          while (!eof()) {
            val mapped = unicodeSubMap[peek()] ?: break
            sb.append(mapped)
            pos++
          }
          val txt = sb.toString()
          val arg = if (txt.all { it.isDigit() }) MathNode.NumberLit(txt) else MathNode.Identifier(txt, italic = false)
          return MathNode.Script(base = MathNode.TextRun(""), sub = arg)
        }
        if (ch in unicodeSupMap) {
          val sb = StringBuilder()
          while (!eof()) {
            val mapped = unicodeSupMap[peek()] ?: break
            sb.append(mapped)
            pos++
          }
          val txt = sb.toString()
          val arg = if (txt.all { it.isDigit() }) MathNode.NumberLit(txt) else MathNode.TextRun(txt)
          return MathNode.Script(base = MathNode.TextRun(""), sup = arg)
        }

        // Multi-character ASCII arrows inside math expressions
        when {
          src.startsWith("<-->", pos) -> {
            pos += 4
            return MathNode.Operator("⟷", spaced = true)
          }
          src.startsWith("<==>", pos) -> {
            pos += 4
            return MathNode.Operator("⟺", spaced = true)
          }
          src.startsWith("-->", pos) -> {
            pos += 3
            return MathNode.Operator("⟶", spaced = true)
          }
          src.startsWith("<--", pos) -> {
            pos += 3
            return MathNode.Operator("⟵", spaced = true)
          }
          src.startsWith("==>", pos) -> {
            pos += 3
            return MathNode.Operator("⟹", spaced = true)
          }
          src.startsWith("<==", pos) && (pos + 3 >= src.length || src[pos + 3] != '=') -> {
            pos += 3
            return MathNode.Operator("⟸", spaced = true)
          }
          src.startsWith("<->", pos) -> {
            pos += 3
            return MathNode.Operator("↔", spaced = true)
          }
          src.startsWith("<=>", pos) -> {
            pos += 3
            return MathNode.Operator("⇔", spaced = true)
          }
          src.startsWith("->", pos) -> {
            pos += 2
            return MathNode.Operator("→", spaced = true)
          }
          src.startsWith("<-", pos) && (pos + 2 >= src.length || !src[pos + 2].isDigit()) -> {
            pos += 2
            return MathNode.Operator("←", spaced = true)
          }
          src.startsWith("=>", pos) -> {
            pos += 2
            return MathNode.Operator("⇒", spaced = true)
          }
        }

        // Relational / binary operators
        when (ch) {
          '=', '+', '<', '>', '≈', '≡', '≠', '≤', '≥', '∝', '→', '←', '↔', '⇒', '⇐', '⇔',
          '⟶', '⟵', '⟷', '⟹', '⟸', '⟺', '↦', '⟼', '↪', '↩', '↑', '↓', '↕', '⇑', '⇓', '⇕',
          '↗', '↘', '↙', '↖', '⇌', '∧', '∨', '⊕', '·', '×', '÷', '±', '∓', '∈', -> {
            pos++
            return MathNode.Operator(ch.toString(), spaced = true)
          }
          '-', '−' -> {
            pos++
            return MathNode.Operator("−", spaced = true)
          }
          '/' -> {
            pos++
            return MathNode.Operator("/", spaced = false)
          }
          ',', ';', ':' -> {
            pos++
            return MathNode.Operator(ch.toString(), spaced = false)
          }
          '(', ')', '[', ']', '|' -> {
            pos++
            return MathNode.Operator(ch.toString(), spaced = false)
          }
          '¬', '!', '°', '%', '\'' -> {
            pos++
            return MathNode.Operator(if (ch == '\'') "′" else ch.toString(), spaced = false)
          }
          '½' -> {
            pos++
            return MathNode.Fraction(MathNode.NumberLit("1"), MathNode.NumberLit("2"))
          }
          '√' -> {
            pos++
            val arg = parseAtom(stopChar) ?: MathNode.ErrorToken("?")
            return MathNode.Sqrt(arg)
          }
        }

        // Letters (plain-text function names on word boundary, or single identifier)
        if (ch.isLetter()) {
          val prevIsLetter = pos > 0 && src[pos - 1].isLetter()
          if (!prevIsLetter) {
            for (fn in plainTextUprightFunctions) {
              if (src.startsWith(fn, pos)) {
                val after = pos + fn.length
                if (after >= src.length || !src[after].isLetter()) {
                  pos = after
                  return MathNode.TextRun(fn)
                }
              }
            }
          }
          pos++
          val isGreekUpperOrUnit = ch == 'Ω' || ch == 'Σ' || ch == 'Δ'
          return if (isGreekUpperOrUnit) {
            MathNode.TextRun(ch.toString())
          } else {
            MathNode.Identifier(ch.toString(), italic = true)
          }
        }

        // Fallback single char
        pos++
        MathNode.TextRun(ch.toString())
      } finally {
        recursionDepth--
      }
    }

    private fun parseCommand(): MathNode {
      pos++ // consume '\'
      if (eof()) return MathNode.TextRun("\\")

      val next = peek()
      // Single non-letter command (\, \: \; \ \{ \} \% \_ \ )
      if (!next.isLetter()) {
        pos++
        return when (next) {
          ',' -> MathNode.Space(0.18f)
          ':' -> MathNode.Space(0.24f)
          ';' -> MathNode.Space(0.30f)
          ' ' -> MathNode.Space(0.28f)
          '\\' -> MathNode.Space(0.35f)
          '!' -> MathNode.Space(-0.08f)
          else -> MathNode.Operator(symbolAtomMap[next.toString()] ?: next.toString(), spaced = false)
        }
      }

      val start = pos
      while (!eof() && src[pos].isLetter()) pos++
      val cmd = src.substring(start, pos)

      return when (cmd) {
        "frac", "dfrac", "tfrac" -> {
          val num = parseBracedGroup()
          val den = parseBracedGroup()
          MathNode.Fraction(num, den)
        }
        "sqrt" -> {
          val index = parseOptionalBracketArg()
          val rad = parseBracedGroup()
          MathNode.Sqrt(rad, index)
        }
        "left" -> {
          val leftDelim = parseDelimiterToken()
          val inner = parseExpression(stopCommand = "right")
          if (src.startsWith("\\right", pos)) {
            pos += "\\right".length
          }
          val rightDelim = parseDelimiterToken()
          MathNode.Delimited(leftDelim, inner, rightDelim)
        }
        "right" -> MathNode.TextRun("")
        "overline", "bar" -> MathNode.Overline(parseBracedGroup(), MathAccentStyle.BAR)
        "hat" -> MathNode.Overline(parseBracedGroup(), MathAccentStyle.HAT)
        "vec" -> MathNode.Overline(parseBracedGroup(), MathAccentStyle.VEC)
        "text", "mathrm", "operatorname", "mathsf" -> {
          val txt = parseRawBracedText()
          MathNode.TextRun(txt, bold = false)
        }
        "mathbf", "boldsymbol" -> {
          val txt = parseRawBracedText()
          MathNode.TextRun(txt, bold = true)
        }
        "mathit" -> {
          val txt = parseRawBracedText()
          MathNode.Identifier(txt, italic = true)
        }
        "SI", "si" -> {
          if (cmd == "SI") {
            val value = parseBracedGroup()
            val unit = parseSiUnitBracedGroup()
            MathNode.Row(
              listOf(
                value,
                MathNode.Space(0.18f),
                unit,
              ),
            )
          } else {
            parseSiUnitBracedGroup()
          }
        }
        "xrightarrow", "xleftarrow" -> {
          parseOptionalBracketArg()
          val above = parseBracedGroup()
          val arrowChar = if (cmd == "xrightarrow") "⟶" else "⟵"
          val arrowNode = MathNode.Operator(arrowChar, spaced = true)
          val hasLabel =
            when (above) {
              is MathNode.Row -> above.items.isNotEmpty()
              is MathNode.TextRun -> above.text.isNotEmpty()
              is MathNode.ErrorToken -> false
              else -> true
            }
          if (hasLabel) {
            MathNode.Row(listOf(arrowNode, MathNode.Script(base = MathNode.TextRun(""), sup = above)))
          } else {
            arrowNode
          }
        }
        "quad" -> MathNode.Space(0.75f)
        "qquad" -> MathNode.Space(1.4f)
        "not" -> {
          val nextNode = parseAtom(null)
          when (nextNode) {
            is MathNode.Operator ->
              when (nextNode.symbol) {
                "=" -> MathNode.Operator("≠", spaced = true)
                "<" -> MathNode.Operator("≮", spaced = true)
                ">" -> MathNode.Operator("≯", spaced = true)
                else -> MathNode.Row(listOf(MathNode.Operator("¬", spaced = false), nextNode))
              }
            null -> MathNode.Operator("¬", spaced = false)
            else -> MathNode.Row(listOf(MathNode.Operator("¬", spaced = false), nextNode))
          }
        }
        else -> {
          bigOpMap[cmd]?.let { return MathNode.BigOperator(it) }
          greekMap[cmd]?.let {
            val isUpper = cmd.first().isUpperCase()
            return if (isUpper) MathNode.TextRun(it) else MathNode.Identifier(it, italic = true)
          }
          binaryOrRelationMap[cmd]?.let { return MathNode.Operator(it, spaced = true) }
          symbolAtomMap[cmd]?.let { return MathNode.Operator(it, spaced = false) }
          if (cmd in uprightFunctions) {
            return MathNode.TextRun(cmd)
          }
          MathNode.TextRun(cmd)
        }
      }
    }

    private fun parseDelimiterToken(): String {
      while (true) {
        skipSpaces()
        if (eof()) return ""
        val ch = peek()
        if (ch == '\\') {
          val savePos = pos
          pos++
          if (eof()) return ""
          val next = peek()
          if (!next.isLetter()) {
            pos++
            return when (next) {
              '|' -> "‖"
              '{', '}' -> next.toString()
              '\\' -> "\\"
              else -> next.toString()
            }
          }
          val start = pos
          while (!eof() && src[pos].isLetter()) pos++
          val cmd = src.substring(start, pos)
          if (cmd in sizeCommandSet) {
            continue
          }
          return when (cmd) {
            "lvert", "rvert", "vert" -> "|"
            "lVert", "rVert", "Vert" -> "‖"
            "lbrace" -> "{"
            "rbrace" -> "}"
            "langle" -> "⟨"
            "rangle" -> "⟩"
            "lfloor" -> "⌊"
            "rfloor" -> "⌋"
            "lceil" -> "⌈"
            "rceil" -> "⌉"
            "slash" -> "/"
            "backslash" -> "\\"
            else -> ""
          }
        }
        pos++
        return when (ch) {
          '.' -> ""
          '(', ')', '[', ']', '{', '}', '|', '│', '‖', '⟨', '⟩', '⌊', '⌋', '⌈', '⌉', '/', '\\' -> ch.toString()
          else -> ""
        }
      }
    }

    private fun parseSiUnitBracedGroup(): MathNode {
      val raw = parseRawBracedText()
      if (raw.isEmpty()) return MathNode.ErrorToken("?")
      val normalized =
        raw
          .replace("\\ohm", "Ω")
          .replace("\\Omega", "Ω")
          .replace("\\micro", "μ")
          .replace("\\mu", "μ")
          .replace("\\degree", "°")
          .replace(Regex("(?<=[A-Za-zΩμ])\\.(?=[A-Za-zΩμ\\\\])"), "\\\\cdot ")
          .trim()
      return toUprightMath(VoltLabLatexParser.parse(normalized))
    }

    private fun toUprightMath(node: MathNode): MathNode =
      when (node) {
        is MathNode.Identifier -> MathNode.TextRun(node.text)
        is MathNode.Row -> MathNode.Row(node.items.map { toUprightMath(it) })
        is MathNode.Script ->
          MathNode.Script(
            base = toUprightMath(node.base),
            sup = node.sup?.let { toUprightMath(it) },
            sub = node.sub?.let { toUprightMath(it) },
          )
        is MathNode.Fraction -> MathNode.Fraction(toUprightMath(node.numerator), toUprightMath(node.denominator))
        is MathNode.Delimited -> node.copy(content = toUprightMath(node.content))
        else -> node
      }

    companion object {
      private val sizeCommandSet =
        setOf("big", "Big", "bigg", "Bigg", "bigl", "Bigl", "biggl", "Biggl", "bigr", "Bigr", "biggr", "Biggr", "bigm", "Bigm", "biggm", "Biggm")
    }
  }
}

private fun extractEnvironmentRows(latex: String): Pair<String?, List<String>>? {
  val trimmed = latex.trim()
  val envRegex = Regex("""^\\begin\{(aligned|align\*?|gather\*?|pmatrix|bmatrix|cases)\}([\s\S]*?)\\end\{\1\}$""")
  val match = envRegex.matchEntire(trimmed)
  if (match != null) {
    val env = match.groupValues[1]
    val body = match.groupValues[2].trim()
    val rows = body.split("""\\""").map { it.trim() }.filter { it.isNotEmpty() }
    if (rows.isNotEmpty()) return env to rows
  }
  if (trimmed.contains("""\\""") && !trimmed.contains("\\begin{")) {
    val rows = trimmed.split("""\\""").map { it.trim() }.filter { it.isNotEmpty() }
    if (rows.size > 1) return "aligned" to rows
  }
  return null
}

private fun cleanAlignmentRow(row: String, env: String?): String =
  when (env) {
    "pmatrix", "bmatrix" -> row.split("&").joinToString(" \\quad ") { it.trim() }
    "cases" -> row.split("&").joinToString(",\\quad ") { it.trim() }
    else -> row.replace("&", "").trim()
  }

@Composable
fun VoltLabDisplayFormula(
  latex: String,
  modifier: Modifier = Modifier,
  color: Color = VoltLabThemeTokens.current.textPrimary,
  fontSize: TextUnit = 16.sp,
) {
  val clean = remember(latex) { VoltLabLatexParser.stripDelimiters(latex) }
  val envRows = remember(clean) { extractEnvironmentRows(clean) }
  val scrollState = key(latex) { rememberScrollState() }
  LaunchedEffect(latex) { scrollState.scrollTo(0) }
  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .horizontalScroll(scrollState),
    contentAlignment = Alignment.CenterStart,
  ) {
    if (envRows != null) {
      val (env, rows) = envRows
      val leftDelim =
        when (env) {
          "pmatrix" -> "("
          "bmatrix" -> "["
          "cases" -> "{"
          else -> ""
        }
      val rightDelim =
        when (env) {
          "pmatrix" -> ")"
          "bmatrix" -> "]"
          else -> ""
        }
      androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
        if (leftDelim.isNotEmpty()) {
          Text(
            text = leftDelim,
            color = color,
            fontSize = (fontSize.value * (1.2f + (rows.size - 1) * 0.45f)).coerceAtMost(38f).sp,
            fontFamily = FontFamily.Serif,
            modifier = Modifier.padding(end = 4.dp),
          )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          rows.forEach { rawRow ->
            val rowNode = remember(rawRow, env) { VoltLabLatexParser.parse(cleanAlignmentRow(rawRow, env)) }
            MathNodeView(
              node = rowNode,
              color = color,
              fontSize = fontSize,
              scale = 1f,
            )
          }
        }
        if (rightDelim.isNotEmpty()) {
          Text(
            text = rightDelim,
            color = color,
            fontSize = (fontSize.value * (1.2f + (rows.size - 1) * 0.45f)).coerceAtMost(38f).sp,
            fontFamily = FontFamily.Serif,
            modifier = Modifier.padding(start = 4.dp),
          )
        }
      }
    } else {
      val ast = remember(clean) { VoltLabLatexParser.parse(clean) }
      MathNodeView(
        node = ast,
        color = color,
        fontSize = fontSize,
        scale = 1f,
      )
    }
  }
}

private const val MAX_MATH_RENDER_DEPTH = 48

@Composable
private fun MathNodeView(
  node: MathNode,
  color: Color,
  fontSize: TextUnit,
  scale: Float,
  depth: Int = 0,
) {
  val density = LocalDensity.current
  val scaledSize = (fontSize.value * scale).coerceAtLeast(10f).sp
  val baseStyle =
    MaterialTheme.typography.bodyMedium.copy(
      fontFamily = FontFamily.Serif,
      fontSize = scaledSize,
      lineHeight = (scaledSize.value * 1.25f).sp,
      color = color,
    )

  if (depth >= MAX_MATH_RENDER_DEPTH) {
    MathTextLeaf(
      text = "…",
      style = baseStyle.copy(fontStyle = FontStyle.Normal),
    )
    return
  }

  when (node) {
    is MathNode.Row -> {
      Layout(
        content = {
          node.items.forEach { child ->
            MathNodeView(node = child, color = color, fontSize = fontSize, scale = scale, depth = depth + 1)
          }
        },
      ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        if (placeables.isEmpty()) {
          return@Layout layout(0, 0, mapOf(MathAxisAlignmentLine to 0)) {}
        }
        val axes =
          placeables.map { p ->
            val a = p[MathAxisAlignmentLine]
            if (a != AlignmentLine.Unspecified) a else p.height / 2
          }
        val maxAxis = axes.maxOrNull() ?: 0
        val maxBelow = placeables.indices.maxOfOrNull { idx -> placeables[idx].height - axes[idx] } ?: 0
        val totalHeight = max(1, maxAxis + maxBelow)
        val totalWidth = placeables.sumOf { it.width }
        layout(totalWidth, totalHeight, mapOf(MathAxisAlignmentLine to maxAxis)) {
          var x = 0
          placeables.forEachIndexed { idx, p ->
            val y = maxAxis - axes[idx]
            p.placeRelative(x, y)
            x += p.width
          }
        }
      }
    }

    is MathNode.Identifier -> {
      MathTextLeaf(
        text = node.text,
        style = baseStyle.copy(fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal),
      )
    }

    is MathNode.NumberLit -> {
      MathTextLeaf(
        text = node.text,
        style = baseStyle.copy(fontStyle = FontStyle.Normal),
      )
    }

    is MathNode.TextRun -> {
      MathTextLeaf(
        text = node.text,
        style =
          baseStyle.copy(
            fontFamily = FontFamily.SansSerif,
            fontStyle = FontStyle.Normal,
            fontWeight = if (node.bold) FontWeight.SemiBold else FontWeight.Medium,
          ),
      )
    }

    is MathNode.Operator -> {
      val pad = if (node.spaced) with(density) { (scaledSize.value * 0.24f).dp.roundToPx() } else 0
      Layout(
        content = {
          MathTextLeaf(
            text = node.symbol,
            style = baseStyle.copy(fontStyle = FontStyle.Normal),
          )
        },
      ) { measurables, constraints ->
        val child = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val axis = child[MathAxisAlignmentLine].let { if (it != AlignmentLine.Unspecified) it else child.height / 2 }
        layout(child.width + pad * 2, child.height, mapOf(MathAxisAlignmentLine to axis)) {
          child.placeRelative(pad, 0)
        }
      }
    }

    is MathNode.ErrorToken -> {
      MathTextLeaf(
        text = node.text,
        style =
          baseStyle.copy(
            fontFamily = FontFamily.SansSerif,
            fontStyle = FontStyle.Normal,
            fontWeight = FontWeight.Bold,
            color = com.example.ui.theme.ErrorRedColor,
          ),
      )
    }

    is MathNode.Space -> {
      val widthDp = with(density) { (scaledSize.value * node.em).dp }
      Spacer(Modifier.width(widthDp.coerceAtLeast(0.dp)))
    }

    is MathNode.Fraction -> {
      val childScale = (scale * 0.86f).coerceAtLeast(0.62f)
      val barPx = with(density) { 1.3.dp.toPx() }
      val barHeightPx = barPx.roundToInt().coerceAtLeast(1)
      val gapPx = with(density) { 3.dp.roundToPx() }
      val sidePadPx = with(density) { 4.dp.roundToPx() }
      Box {
        Layout(
          content = {
            MathNodeView(node.numerator, color, fontSize, childScale, depth + 1)
            MathNodeView(node.denominator, color, fontSize, childScale, depth + 1)
            Box(Modifier.fillMaxWidth().height(with(density) { barHeightPx.toDp() }).background(color))
          },
        ) { measurables, constraints ->
          val loose = constraints.copy(minWidth = 0, minHeight = 0)
          val num = measurables[0].measure(loose)
          val den = measurables[1].measure(loose)
          val contentW = max(num.width, den.width) + sidePadPx * 2
          val bar = measurables[2].measure(constraints.copy(minWidth = contentW, maxWidth = contentW, minHeight = barHeightPx, maxHeight = barHeightPx))
          val totalH = num.height + gapPx + barHeightPx + gapPx + den.height
          val axisY = num.height + gapPx + barHeightPx / 2
          layout(contentW, totalH, mapOf(MathAxisAlignmentLine to axisY)) {
            num.placeRelative((contentW - num.width) / 2, 0)
            bar.placeRelative(0, num.height + gapPx)
            den.placeRelative((contentW - den.width) / 2, num.height + gapPx + barHeightPx + gapPx)
          }
        }
      }
    }

    is MathNode.Script -> {
      val scriptScale = (scale * 0.70f).coerceAtLeast(0.56f)
      val smallGapPx = with(density) { 1.dp.roundToPx() }
      Layout(
        content = {
          MathNodeView(node.base, color, fontSize, scale, depth + 1)
          if (node.sup != null) {
            MathNodeView(node.sup, color, fontSize, scriptScale, depth + 1)
          } else {
            Spacer(Modifier.width(0.dp))
          }
          if (node.sub != null) {
            MathNodeView(node.sub, color, fontSize, scriptScale, depth + 1)
          } else {
            Spacer(Modifier.width(0.dp))
          }
        },
      ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val base = measurables[0].measure(loose)
        val sup = if (node.sup != null) measurables[1].measure(loose) else null
        val sub = if (node.sub != null) measurables[2].measure(loose) else null

        val baseAxis = base[MathAxisAlignmentLine].let { if (it != AlignmentLine.Unspecified) it else base.height / 2 }
        val supYOffset = if (sup != null) -(sup.height * 0.42f).roundToInt() else 0
        val subYOffset = if (sub != null) (base.height - (sub.height * 0.62f).roundToInt()) else base.height

        val topExtra = if (sup != null) max(0, -supYOffset) else 0
        val bottomY =
          max(
            topExtra + base.height,
            if (sub != null) topExtra + subYOffset + sub.height else 0,
          )
        val scriptW = max(sup?.width ?: 0, sub?.width ?: 0)
        val totalW = base.width + if (scriptW > 0) smallGapPx + scriptW else 0
        val totalH = max(1, bottomY)
        layout(totalW, totalH, mapOf(MathAxisAlignmentLine to (topExtra + baseAxis))) {
          base.placeRelative(0, topExtra)
          val scriptX = base.width + smallGapPx
          sup?.placeRelative(scriptX, topExtra + supYOffset)
          sub?.placeRelative(scriptX, topExtra + subYOffset)
        }
      }
    }

    is MathNode.Sqrt -> {
      val radScale = scale
      val indexScale = (scale * 0.58f).coerceAtLeast(0.50f)
      val topPadPx = with(density) { 3.dp.roundToPx() }
      val rightPadPx = with(density) { 3.dp.roundToPx() }
      val strokePx = with(density) { 1.35.dp.toPx() }
      Layout(
        content = {
          MathNodeView(node.radicand, color, fontSize, radScale, depth + 1)
          if (node.index != null) {
            MathNodeView(node.index, color, fontSize, indexScale, depth + 1)
          } else {
            Spacer(Modifier.width(0.dp))
          }
          Canvas(Modifier) {
            val h = size.height
            val w = size.width
            val hookEndX = min(w * 0.45f, with(density) { 14.dp.toPx() })
            val path =
              Path().apply {
                moveTo(1.5f, h * 0.58f)
                lineTo(hookEndX * 0.45f, h * 0.90f)
                lineTo(hookEndX, strokePx * 0.7f)
                lineTo(w - 1f, strokePx * 0.7f)
              }
            drawPath(
              path = path,
              color = color,
              style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
          }
        },
      ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val rad = measurables[0].measure(loose)
        val idxPlaceable = if (node.index != null) measurables[1].measure(loose) else null
        val hookW = max(with(density) { 12.dp.roundToPx() }, (rad.height * 0.24f).roundToInt())
        val leftW = max(hookW, (idxPlaceable?.width ?: 0) + with(density) { 4.dp.roundToPx() })
        val totalW = leftW + rad.width + rightPadPx
        val totalH = rad.height + topPadPx
        val canvas = measurables[2].measure(constraints.copy(minWidth = totalW, maxWidth = totalW, minHeight = totalH, maxHeight = totalH))
        val radAxis = rad[MathAxisAlignmentLine].let { if (it != AlignmentLine.Unspecified) it else rad.height / 2 }
        layout(totalW, totalH, mapOf(MathAxisAlignmentLine to (topPadPx + radAxis))) {
          canvas.placeRelative(0, 0)
          idxPlaceable?.placeRelative(0, 0)
          rad.placeRelative(leftW, topPadPx)
        }
      }
    }

    is MathNode.Delimited -> {
      val vPadPx = with(density) { 1.dp.roundToPx() }
      val strokePx = with(density) { 1.35.dp.toPx() }
      Layout(
        content = {
          MathNodeView(node.content, color, fontSize, scale, depth + 1)
          DelimiterCanvas(symbol = node.left, color = color, strokeWidthPx = strokePx)
          DelimiterCanvas(symbol = node.right, color = color, strokeWidthPx = strokePx)
        },
      ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val content = measurables[0].measure(loose)
        val h = content.height + vPadPx * 2
        val delimW =
          if (content.height > 0) {
            min(with(density) { 14.dp.roundToPx() }, max(with(density) { 6.dp.roundToPx() }, (h * 0.16f).roundToInt()))
          } else {
            with(density) { 6.dp.roundToPx() }
          }
        val leftW = if (node.left.isEmpty()) 0 else delimW
        val rightW = if (node.right.isEmpty()) 0 else delimW
        val leftP = measurables[1].measure(constraints.copy(minWidth = leftW, maxWidth = leftW, minHeight = h, maxHeight = h))
        val rightP = measurables[2].measure(constraints.copy(minWidth = rightW, maxWidth = rightW, minHeight = h, maxHeight = h))
        val axis = content[MathAxisAlignmentLine].let { if (it != AlignmentLine.Unspecified) it else content.height / 2 }
        val totalW = leftW + content.width + rightW
        layout(totalW, h, mapOf(MathAxisAlignmentLine to (vPadPx + axis))) {
          if (leftW > 0) leftP.placeRelative(0, 0)
          content.placeRelative(leftW, vPadPx)
          if (rightW > 0) rightP.placeRelative(leftW + content.width, 0)
        }
      }
    }

    is MathNode.Overline -> {
      val topClearancePx = with(density) { 4.dp.roundToPx() }
      val strokePx = with(density) { 1.25.dp.toPx() }
      Layout(
        content = {
          MathNodeView(node.content, color, fontSize, scale, depth + 1)
          Canvas(Modifier) {
            val w = size.width
            val y = strokePx
            when (node.style) {
              MathAccentStyle.BAR -> {
                drawLine(color, Offset(0f, y), Offset(w, y), strokeWidth = strokePx, cap = StrokeCap.Round)
              }
              MathAccentStyle.HAT -> {
                val p =
                  Path().apply {
                    moveTo(w * 0.15f, y + topClearancePx * 0.55f)
                    lineTo(w * 0.5f, y)
                    lineTo(w * 0.85f, y + topClearancePx * 0.55f)
                  }
                drawPath(p, color, style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round))
              }
              MathAccentStyle.VEC -> {
                val midY = y + strokePx
                drawLine(color, Offset(0f, midY), Offset(w - strokePx, midY), strokeWidth = strokePx, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.72f, midY - strokePx * 1.4f), Offset(w, midY), strokeWidth = strokePx, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.72f, midY + strokePx * 1.4f), Offset(w, midY), strokeWidth = strokePx, cap = StrokeCap.Round)
              }
            }
          }
        },
      ) { measurables, constraints ->
        val content = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
        val accent = measurables[1].measure(constraints.copy(minWidth = content.width, maxWidth = content.width, minHeight = topClearancePx, maxHeight = topClearancePx))
        val axis = content[MathAxisAlignmentLine].let { if (it != AlignmentLine.Unspecified) it else content.height / 2 }
        layout(content.width, content.height + topClearancePx, mapOf(MathAxisAlignmentLine to (topClearancePx + axis))) {
          accent.placeRelative(0, 0)
          content.placeRelative(0, topClearancePx)
        }
      }
    }

    is MathNode.BigOperator -> {
      val isIntegral = node.symbol == "∫" || node.symbol == "∮"
      val opScale = (scale * 1.38f).coerceAtLeast(1.1f)
      val limitScale = (scale * 0.65f).coerceAtLeast(0.55f)
      val opStyle =
        baseStyle.copy(
          fontSize = (fontSize.value * opScale).sp,
          lineHeight = (fontSize.value * opScale * 1.15f).sp,
          fontStyle = FontStyle.Normal,
        )
      val gapPx = with(density) { 1.dp.roundToPx() }
      val sideGapPx = with(density) { 2.dp.roundToPx() }
      Layout(
        content = {
          MathTextLeaf(text = node.symbol, style = opStyle)
          if (node.upper != null) {
            MathNodeView(node.upper, color, fontSize, limitScale, depth + 1)
          } else {
            Spacer(Modifier.width(0.dp))
          }
          if (node.lower != null) {
            MathNodeView(node.lower, color, fontSize, limitScale, depth + 1)
          } else {
            Spacer(Modifier.width(0.dp))
          }
        },
      ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val op = measurables[0].measure(loose)
        val upper = if (node.upper != null) measurables[1].measure(loose) else null
        val lower = if (node.lower != null) measurables[2].measure(loose) else null
        val opAxis = op[MathAxisAlignmentLine].let { if (it != AlignmentLine.Unspecified) it else op.height / 2 }
        if (isIntegral) {
          val limitsW = max(upper?.width ?: 0, lower?.width ?: 0)
          val totalW = op.width + if (limitsW > 0) sideGapPx + limitsW else 0
          val upperExtra = if (upper != null) max(0, (upper.height * 0.35f).roundToInt()) else 0
          val lowerExtra = if (lower != null) max(0, (lower.height * 0.35f).roundToInt()) else 0
          val totalH = upperExtra + op.height + lowerExtra
          layout(totalW, totalH, mapOf(MathAxisAlignmentLine to (upperExtra + opAxis))) {
            op.placeRelative(0, upperExtra)
            val lx = op.width + sideGapPx
            upper?.placeRelative(lx, 0)
            lower?.placeRelative(lx, max(0, totalH - lower.height))
          }
        } else {
          val totalW = max(op.width, max(upper?.width ?: 0, lower?.width ?: 0))
          val upperH = upper?.let { it.height + gapPx } ?: 0
          val lowerH = lower?.let { it.height + gapPx } ?: 0
          val totalH = upperH + op.height + lowerH
          layout(totalW, totalH, mapOf(MathAxisAlignmentLine to (upperH + opAxis))) {
            upper?.placeRelative((totalW - upper.width) / 2, 0)
            op.placeRelative((totalW - op.width) / 2, upperH)
            lower?.placeRelative((totalW - lower.width) / 2, upperH + op.height + gapPx)
          }
        }
      }
    }
  }
}

@Composable
private fun MathTextLeaf(
  text: String,
  style: TextStyle,
) {
  val density = LocalDensity.current
  val fontPx = with(density) { style.fontSize.toPx() }
  Layout(
    content = {
      Text(
        text = text,
        style = style,
        maxLines = 1,
        softWrap = false,
      )
    },
  ) { measurables, constraints ->
    val p = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
    val baseline = p[FirstBaseline]
    val axis =
      if (baseline != AlignmentLine.Unspecified) {
        (baseline - fontPx * 0.28f).roundToInt().coerceIn(0, p.height)
      } else {
        p.height / 2
      }
    layout(p.width, p.height, mapOf(MathAxisAlignmentLine to axis)) {
      p.placeRelative(0, 0)
    }
  }
}

@Composable
private fun DelimiterCanvas(
  symbol: String,
  color: Color,
  strokeWidthPx: Float,
) {
  Canvas(Modifier) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f || symbol.isEmpty()) return@Canvas
    val padY = strokeWidthPx
    val top = padY
    val bottom = h - padY
    val mid = h * 0.5f
    val stroke = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (symbol) {
      "(" -> {
        val p =
          Path().apply {
            moveTo(w * 0.78f, top)
            cubicTo(w * 0.16f, h * 0.24f, w * 0.16f, h * 0.76f, w * 0.78f, bottom)
          }
        drawPath(p, color, style = stroke)
      }
      ")" -> {
        val p =
          Path().apply {
            moveTo(w * 0.22f, top)
            cubicTo(w * 0.84f, h * 0.24f, w * 0.84f, h * 0.76f, w * 0.22f, bottom)
          }
        drawPath(p, color, style = stroke)
      }
      "[" -> {
        val p =
          Path().apply {
            moveTo(w * 0.78f, top)
            lineTo(w * 0.30f, top)
            lineTo(w * 0.30f, bottom)
            lineTo(w * 0.78f, bottom)
          }
        drawPath(p, color, style = stroke)
      }
      "]" -> {
        val p =
          Path().apply {
            moveTo(w * 0.22f, top)
            lineTo(w * 0.70f, top)
            lineTo(w * 0.70f, bottom)
            lineTo(w * 0.22f, bottom)
          }
        drawPath(p, color, style = stroke)
      }
      "{" -> {
        val p =
          Path().apply {
            moveTo(w * 0.78f, top)
            cubicTo(w * 0.36f, top, w * 0.56f, mid - 2f, w * 0.18f, mid)
            cubicTo(w * 0.56f, mid + 2f, w * 0.36f, bottom, w * 0.78f, bottom)
          }
        drawPath(p, color, style = stroke)
      }
      "}" -> {
        val p =
          Path().apply {
            moveTo(w * 0.22f, top)
            cubicTo(w * 0.64f, top, w * 0.44f, mid - 2f, w * 0.82f, mid)
            cubicTo(w * 0.44f, mid + 2f, w * 0.64f, bottom, w * 0.22f, bottom)
          }
        drawPath(p, color, style = stroke)
      }
      "|", "│" -> {
        drawLine(color, Offset(w * 0.5f, top), Offset(w * 0.5f, bottom), strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
      }
      "‖" -> {
        drawLine(color, Offset(w * 0.34f, top), Offset(w * 0.34f, bottom), strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.66f, top), Offset(w * 0.66f, bottom), strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
      }
      "⟨", "<" -> {
        val p =
          Path().apply {
            moveTo(w * 0.78f, top)
            lineTo(w * 0.22f, mid)
            lineTo(w * 0.78f, bottom)
          }
        drawPath(p, color, style = stroke)
      }
      "⟩", ">" -> {
        val p =
          Path().apply {
            moveTo(w * 0.22f, top)
            lineTo(w * 0.78f, mid)
            lineTo(w * 0.22f, bottom)
          }
        drawPath(p, color, style = stroke)
      }
      "⌊" -> {
        val p =
          Path().apply {
            moveTo(w * 0.30f, top)
            lineTo(w * 0.30f, bottom)
            lineTo(w * 0.78f, bottom)
          }
        drawPath(p, color, style = stroke)
      }
      "⌋" -> {
        val p =
          Path().apply {
            moveTo(w * 0.70f, top)
            lineTo(w * 0.70f, bottom)
            lineTo(w * 0.22f, bottom)
          }
        drawPath(p, color, style = stroke)
      }
      "⌈" -> {
        val p =
          Path().apply {
            moveTo(w * 0.78f, top)
            lineTo(w * 0.30f, top)
            lineTo(w * 0.30f, bottom)
          }
        drawPath(p, color, style = stroke)
      }
      "⌉" -> {
        val p =
          Path().apply {
            moveTo(w * 0.22f, top)
            lineTo(w * 0.70f, top)
            lineTo(w * 0.70f, bottom)
          }
        drawPath(p, color, style = stroke)
      }
      "/" -> {
        drawLine(color, Offset(w * 0.78f, top), Offset(w * 0.22f, bottom), strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
      }
      "\\" -> {
        drawLine(color, Offset(w * 0.22f, top), Offset(w * 0.78f, bottom), strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
      }
    }
  }
}

private sealed interface RichSegment {
  data class Prose(val text: String) : RichSegment

  data class DisplayMath(val latex: String) : RichSegment
}

private fun isEscapedAt(text: String, index: Int): Boolean {
  var backslashes = 0
  var k = index - 1
  while (k >= 0 && text[k] == '\\') {
    backslashes++
    k--
  }
  return (backslashes % 2) == 1
}

private fun findUnescaped(text: String, needle: String, startIndex: Int): Int {
  var idx = text.indexOf(needle, startIndex)
  while (idx >= 0) {
    if (!isEscapedAt(text, idx)) return idx
    idx = text.indexOf(needle, idx + needle.length)
  }
  return -1
}

private fun looksLikeInlineMath(content: String, afterChar: Char?): Boolean {
  if (content.isEmpty()) return false
  if ((content.first() == ' ' || content.last() == ' ') && !content.contains('\\')) return false
  // Currency guard: "$5 ... $10" where content begins with digit followed by space/prose before "$digit"
  if (content.first().isDigit() && afterChar?.isDigit() == true &&
    !content.contains('\\') && !content.contains('^') && !content.contains('_') && !content.contains('=')
  ) {
    return false
  }
  return true
}

private fun splitDisplaySegments(input: String): List<RichSegment> {
  if (!input.contains("$$") && !input.contains("\\[")) {
    return listOf(RichSegment.Prose(input))
  }
  val segments = mutableListOf<RichSegment>()
  var i = 0
  val buf = StringBuilder()
  while (i < input.length) {
    when {
      input.startsWith("$$", i) && !isEscapedAt(input, i) -> {
        val end = findUnescaped(input, "$$", i + 2)
        if (end > i + 2) {
          if (buf.isNotEmpty()) {
            segments += RichSegment.Prose(buf.toString())
            buf.clear()
          }
          segments += RichSegment.DisplayMath(input.substring(i + 2, end).trim())
          i = end + 2
        } else {
          buf.append(input[i++])
        }
      }
      input.startsWith("\\[", i) && !isEscapedAt(input, i) -> {
        val end = findUnescaped(input, "\\]", i + 2)
        if (end > i + 2) {
          if (buf.isNotEmpty()) {
            segments += RichSegment.Prose(buf.toString())
            buf.clear()
          }
          segments += RichSegment.DisplayMath(input.substring(i + 2, end).trim())
          i = end + 2
        } else {
          buf.append(input[i++])
        }
      }
      else -> buf.append(input[i++])
    }
  }
  if (buf.isNotEmpty()) segments += RichSegment.Prose(buf.toString())
  return segments
}

private val PROSE_MATH_COMMANDS =
  mapOf(
    "Omega" to "Ω",
    "omega" to "ω",
    "ohm" to "Ω",
    "mu" to "μ",
    "micro" to "μ",
    "Delta" to "Δ",
    "delta" to "δ",
    "tau" to "τ",
    "phi" to "φ",
    "varphi" to "ϕ",
    "Phi" to "Φ",
    "pi" to "π",
    "Pi" to "Π",
    "theta" to "θ",
    "Theta" to "Θ",
    "alpha" to "α",
    "beta" to "β",
    "gamma" to "γ",
    "Gamma" to "Γ",
    "sigma" to "σ",
    "Sigma" to "Σ",
    "lambda" to "λ",
    "Lambda" to "Λ",
    "epsilon" to "ϵ",
    "varepsilon" to "ε",
    "rho" to "ρ",
    "eta" to "η",
    "zeta" to "ζ",
    "kappa" to "κ",
    "psi" to "ψ",
    "Psi" to "Ψ",
    "infty" to "∞",
    "approx" to "≈",
    "cdot" to "·",
    "times" to "×",
    "div" to "÷",
    "pm" to "±",
    "mp" to "∓",
    "neq" to "≠",
    "ne" to "≠",
    "leq" to "≤",
    "le" to "≤",
    "geq" to "≥",
    "ge" to "≥",
    "degree" to "°",
    "circ" to "°",
    "angle" to "∠",
    "propto" to "∝",
    "equiv" to "≡",
    "rightarrow" to "→",
    "leftarrow" to "←",
    "leftrightarrow" to "↔",
    "Rightarrow" to "⇒",
    "Leftrightarrow" to "⇔",
    "to" to "→",
  )

private val BROKEN_TEXT_GREEK_REGEX =
  Regex("""\\(?:text|mathrm|mathbf)\s*\{\s*\}\s*(k|M|m|u|n|p|G)?(Omega|omega|ohm|mu|Delta|tau|phi|theta|pi|alpha|beta|gamma|sigma|lambda)(\$)?(?=$|[\s.,;:!?)\]/\-]|(?:F|H|V|A|W|Hz|s|m)(?=$|[\s.,;:!?)\]/\-]))""")

private val EMPTY_TEXT_CMD_REGEX =
  Regex("""\\(?:text|mathrm|mathbf)\s*\{\s*\}""")

private val UNWRAPPED_TEXT_CMD_REGEX =
  Regex("""\\(?:text|mathrm|mathbf)\s*\{([^{}]{1,40})\}""")

private val BARE_GREEK_CMD_REGEX =
  Regex("""\\(Omega|omega|ohm|mu|micro|Delta|delta|tau|phi|varphi|Phi|pi|Pi|theta|Theta|alpha|beta|gamma|Gamma|sigma|Sigma|lambda|Lambda|epsilon|varepsilon|rho|eta|zeta|kappa|psi|Psi|infty|approx|cdot|times|div|pm|mp|neq|ne|leq|le|geq|ge|degree|circ|angle|propto|equiv)(?![A-Za-z])(\$(?=$|[\s.,;:!?)\]/\-]|(?:F|H|V|A|W|Hz|s|m)(?=$|[\s.,;:!?)\]/\-])))?""")

private val STRAY_DOLLAR_AFTER_UNIT_REGEX =
  Regex("""([ΩωμΔτφθπαβγσλ°])\$(?=$|[\s.,;:!?)\]/\-]|(?:F|H|V|A|W|Hz|s|m)(?=$|[\s.,;:!?)\]/\-]))""")

internal fun normalizeProseLatexArtifacts(input: String): String {
  if (!input.contains('\\') && !input.contains('$')) return input
  val out = StringBuilder(input.length)
  var i = 0
  while (i < input.length) {
    // 1. Keep inline code spans verbatim
    if (input[i] == '`') {
      val end = input.indexOf('`', i + 1)
      if (end > i) {
        out.append(input, i, end + 1)
        i = end + 1
        continue
      }
    }
    // 2. Keep display math $$...$$ and \[...\] verbatim (except fixing \text{}Omega inside)
    if (input.startsWith("$$", i) && !isEscapedAt(input, i)) {
      val end = findUnescaped(input, "$$", i + 2)
      if (end > i + 2) {
        out.append("$$").append(repairInsideMath(input.substring(i + 2, end))).append("$$")
        i = end + 2
        continue
      }
    }
    if (input.startsWith("\\[", i) && !isEscapedAt(input, i)) {
      val end = findUnescaped(input, "\\]", i + 2)
      if (end > i + 2) {
        out.append("\\[").append(repairInsideMath(input.substring(i + 2, end))).append("\\]")
        i = end + 2
        continue
      }
    }
    // 3. Keep valid inline math $...$ and \(...\) intact (while repairing \text{}Omega inside)
    if (input[i] == '$' && !isEscapedAt(input, i)) {
      val end = findUnescaped(input, "$", i + 1)
      val candidate = if (end > i + 1) input.substring(i + 1, end) else null
      val after = if (end >= 0 && end + 1 < input.length) input[end + 1] else null
      if (candidate != null && looksLikeInlineMath(candidate, after)) {
        out.append('$').append(repairInsideMath(candidate)).append('$')
        i = end + 1
        continue
      }
    }
    if (input.startsWith("\\(", i) && !isEscapedAt(input, i)) {
      val end = findUnescaped(input, "\\)", i + 2)
      if (end > i + 2) {
        out.append("\\(").append(repairInsideMath(input.substring(i + 2, end))).append("\\)")
        i = end + 2
        continue
      }
    }
    // 3b. Consume broken \text{}<greek>[$] or bare \<greek>$ artifacts directly so stray "$"
    // cannot pair with a second stray "$" later in the same sentence as fake inline math.
    if (input[i] == '\\') {
      val brokenMatch = BROKEN_TEXT_GREEK_REGEX.matchAt(input, i)
      if (brokenMatch != null) {
        val prefix = brokenMatch.groupValues[1]
        val sym = PROSE_MATH_COMMANDS[brokenMatch.groupValues[2]] ?: brokenMatch.groupValues[2]
        out.append(prefix).append(sym)
        i = brokenMatch.range.last + 1
        continue
      }
      val bareStrayMatch = BARE_GREEK_CMD_REGEX.matchAt(input, i)
      if (bareStrayMatch != null && bareStrayMatch.groupValues[2].isNotEmpty()) {
        val sym = PROSE_MATH_COMMANDS[bareStrayMatch.groupValues[1]] ?: bareStrayMatch.value
        out.append(sym)
        i = bareStrayMatch.range.last + 1
        continue
      }
    }
    // 4. Collect prose chunk until next potential delimiter (code span, math opener, or broken stray-$ command)
    val start = i
    i++
    while (i < input.length) {
      val ch = input[i]
      val opensCode = ch == '`' && input.indexOf('`', i + 1) > i
      val opensDisplayDollar = ch == '$' && !isEscapedAt(input, i) && input.startsWith("$$", i) && findUnescaped(input, "$$", i + 2) > i + 2
      val opensInlineDollar =
        ch == '$' && !isEscapedAt(input, i) && !input.startsWith("$$", i) && run {
          val end = findUnescaped(input, "$", i + 1)
          val cand = if (end > i + 1) input.substring(i + 1, end) else null
          val after = if (end >= 0 && end + 1 < input.length) input[end + 1] else null
          cand != null && looksLikeInlineMath(cand, after)
        }
      val opensParenMath =
        ch == '\\' && !isEscapedAt(input, i) &&
          ((input.startsWith("\\(", i) && findUnescaped(input, "\\)", i + 2) > i + 2) ||
            (input.startsWith("\\[", i) && findUnescaped(input, "\\]", i + 2) > i + 2))
      val startsBrokenUnit =
        ch == '\\' && (BROKEN_TEXT_GREEK_REGEX.matchAt(input, i) != null ||
          BARE_GREEK_CMD_REGEX.matchAt(input, i)?.groupValues?.get(2)?.isNotEmpty() == true)
      if (opensCode || opensDisplayDollar || opensInlineDollar || opensParenMath || startsBrokenUnit) {
        break
      }
      i++
    }
    out.append(normalizePlainProseChunk(input.substring(start, i)))
  }
  return out.toString()
}

private fun repairInsideMath(math: String): String {
  if (!math.contains("\\text") && !math.contains("\\mathrm") && !math.contains("\\mathbf")) return math
  return BROKEN_TEXT_GREEK_REGEX.replace(math) { m ->
    val prefix = m.groupValues[1]
    val cmd = m.groupValues[2]
    val mapped = PROSE_MATH_COMMANDS[cmd]
    if (mapped != null) "$prefix\\$cmd" else m.value
  }.replace(EMPTY_TEXT_CMD_REGEX, "")
}

private fun normalizePlainProseChunk(chunk: String): String {
  if (!chunk.contains('\\') && !chunk.contains('$')) return chunk
  var s = chunk
  // Handle malformed "\text{}Omega$" or "\text{ }mu$"
  s = BROKEN_TEXT_GREEK_REGEX.replace(s) { m ->
    val prefix = m.groupValues[1]
    val sym = PROSE_MATH_COMMANDS[m.groupValues[2]] ?: m.groupValues[2]
    prefix + sym
  }
  // Handle empty "\text{}" / "\mathrm{}" / "\mathbf{}"
  s = EMPTY_TEXT_CMD_REGEX.replace(s, "")
  // Unwrap simple orphaned "\text{...}" outside math delimiters
  s = UNWRAPPED_TEXT_CMD_REGEX.replace(s) { m -> m.groupValues[1] }
  // Replace bare Greek / math commands in prose (e.g., 10k\Omega or \Delta V)
  s = BARE_GREEK_CMD_REGEX.replace(s) { m ->
    PROSE_MATH_COMMANDS[m.groupValues[1]] ?: m.value
  }
  // Strip stray unmatched trailing "$" directly after a math/unit glyph
  s = STRAY_DOLLAR_AFTER_UNIT_REGEX.replace(s) { m -> m.groupValues[1] }
  return s
}

fun formatInlineMathAnnotated(
  text: String,
  baseColor: Color,
  mathAccentColor: Color,
): AnnotatedString {
  val normalized = normalizeProseLatexArtifacts(text)
  return buildAnnotatedString {
    var i = 0
    while (i < normalized.length) {
      if (normalized[i] == '\\' && i + 1 < normalized.length && normalized[i + 1] == '$') {
        withStyle(SpanStyle(color = baseColor)) {
          append('$')
        }
        i += 2
        continue
      }
      val inlineEnd: Int
      val mathContent: String?
      if (normalized[i] == '$') {
        val next = findUnescaped(normalized, "$", i + 1)
        val candidate = if (next > i + 1) normalized.substring(i + 1, next) else null
        val after = if (next >= 0 && next + 1 < normalized.length) normalized[next + 1] else null
        if (candidate != null && looksLikeInlineMath(candidate, after)) {
          mathContent = candidate
          inlineEnd = next + 1
        } else {
          mathContent = null
          inlineEnd = i + 1
        }
      } else if (normalized.startsWith("\\(", i) && !isEscapedAt(normalized, i)) {
        val next = findUnescaped(normalized, "\\)", i + 2)
        if (next > i + 2) {
          mathContent = normalized.substring(i + 2, next)
          inlineEnd = next + 2
        } else {
          mathContent = null
          inlineEnd = i + 2
        }
      } else {
        mathContent = null
        inlineEnd = i + 1
      }

      if (mathContent != null) {
        appendInlineMathNode(
          node = VoltLabLatexParser.parse(mathContent),
          color = mathAccentColor,
        )
        i = inlineEnd
      } else {
        withStyle(SpanStyle(color = baseColor)) {
          append(normalized[i])
        }
        i++
      }
    }
  }
}

private fun AnnotatedString.Builder.appendInlineMathNode(
  node: MathNode,
  color: Color,
  scaleFactor: Float = 1f,
) {
  val sizeScale = if (scaleFactor < 0.9f) 0.74f else 1f
  when (node) {
    is MathNode.Row -> node.items.forEach { appendInlineMathNode(it, color, scaleFactor) }
    is MathNode.Identifier ->
      withStyle(
        SpanStyle(
          color = color,
          fontFamily = FontFamily.Serif,
          fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal,
          fontWeight = FontWeight.Medium,
        ),
      ) {
        append(node.text)
      }
    is MathNode.NumberLit ->
      withStyle(
        SpanStyle(
          color = color,
          fontFamily = FontFamily.Serif,
          fontStyle = FontStyle.Normal,
        ),
      ) {
        append(node.text)
      }
    is MathNode.TextRun ->
      withStyle(
        SpanStyle(
          color = color,
          fontFamily = FontFamily.SansSerif,
          fontStyle = FontStyle.Normal,
          fontWeight = if (node.bold) FontWeight.SemiBold else FontWeight.Medium,
        ),
      ) {
        append(node.text)
      }
    is MathNode.Operator ->
      withStyle(SpanStyle(color = color, fontFamily = FontFamily.Serif)) {
        if (node.spaced) append(" ${node.symbol} ") else append(node.symbol)
      }
    is MathNode.Space -> append(" ")
    is MathNode.ErrorToken ->
      withStyle(
        SpanStyle(
          color = com.example.ui.theme.ErrorRedColor,
          fontFamily = FontFamily.SansSerif,
          fontWeight = FontWeight.Bold,
        ),
      ) {
        append(node.text)
      }
    is MathNode.Fraction -> {
      val wrapNum = needsInlineParens(node.numerator)
      val wrapDen = needsInlineParens(node.denominator)
      if (wrapNum) withStyle(SpanStyle(color = color)) { append("(") }
      appendInlineMathNode(node.numerator, color, scaleFactor)
      if (wrapNum) withStyle(SpanStyle(color = color)) { append(")") }
      withStyle(SpanStyle(color = color)) { append("/") }
      if (wrapDen) withStyle(SpanStyle(color = color)) { append("(") }
      appendInlineMathNode(node.denominator, color, scaleFactor)
      if (wrapDen) withStyle(SpanStyle(color = color)) { append(")") }
    }
    is MathNode.Script -> {
      appendInlineMathNode(node.base, color, scaleFactor)
      if (node.sub != null) {
        withStyle(
          SpanStyle(
            color = color,
            baselineShift = BaselineShift.Subscript,
            fontSize = (11.5f * sizeScale).sp,
          ),
        ) {
          appendInlineMathNode(node.sub, color, scaleFactor * 0.75f)
        }
      }
      if (node.sup != null) {
        withStyle(
          SpanStyle(
            color = color,
            baselineShift = BaselineShift.Superscript,
            fontSize = (11.5f * sizeScale).sp,
          ),
        ) {
          appendInlineMathNode(node.sup, color, scaleFactor * 0.75f)
        }
      }
    }
    is MathNode.Sqrt -> {
      if (node.index != null) {
        withStyle(
          SpanStyle(
            color = color,
            baselineShift = BaselineShift.Superscript,
            fontSize = (11.5f * sizeScale).sp,
          ),
        ) {
          appendInlineMathNode(node.index, color, scaleFactor * 0.75f)
        }
      }
      withStyle(SpanStyle(color = color)) { append("√(") }
      appendInlineMathNode(node.radicand, color, scaleFactor)
      withStyle(SpanStyle(color = color)) { append(")") }
    }
    is MathNode.Delimited -> {
      withStyle(SpanStyle(color = color)) { append(node.left) }
      appendInlineMathNode(node.content, color, scaleFactor)
      withStyle(SpanStyle(color = color)) { append(node.right) }
    }
    is MathNode.Overline -> {
      appendAccentedInline(node.content, node.style, color, scaleFactor, sizeScale)
    }
    is MathNode.BigOperator -> {
      withStyle(SpanStyle(color = color)) { append(node.symbol) }
      if (node.lower != null) {
        withStyle(
          SpanStyle(
            color = color,
            baselineShift = BaselineShift.Subscript,
            fontSize = (11.5f * sizeScale).sp,
          ),
        ) {
          appendInlineMathNode(node.lower, color, scaleFactor * 0.75f)
        }
      }
      if (node.upper != null) {
        withStyle(
          SpanStyle(
            color = color,
            baselineShift = BaselineShift.Superscript,
            fontSize = (11.5f * sizeScale).sp,
          ),
        ) {
          appendInlineMathNode(node.upper, color, scaleFactor * 0.75f)
        }
      }
    }
  }
}

private fun needsInlineParens(node: MathNode): Boolean =
  when (node) {
    is MathNode.Row -> node.items.size > 1
    is MathNode.Fraction -> true
    is MathNode.BigOperator -> node.lower != null || node.upper != null
    else -> false
  }

private fun String.withCombiningAccent(mark: Char): String =
  buildString(length * 2) {
    for (ch in this@withCombiningAccent) {
      append(ch)
      if (!ch.isWhitespace()) {
        append(mark)
      }
    }
  }

private fun AnnotatedString.Builder.appendAccentedInline(
  node: MathNode,
  accentStyle: MathAccentStyle,
  color: Color,
  scaleFactor: Float,
  sizeScale: Float,
) {
  val mark =
    when (accentStyle) {
      MathAccentStyle.BAR -> '\u0304'
      MathAccentStyle.HAT -> '\u0302'
      MathAccentStyle.VEC -> '\u20D7'
    }
  when (node) {
    is MathNode.Identifier ->
      withStyle(
        SpanStyle(
          color = color,
          fontFamily = FontFamily.Serif,
          fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal,
          fontWeight = FontWeight.Medium,
        ),
      ) {
        append(node.text.withCombiningAccent(mark))
      }
    is MathNode.NumberLit ->
      withStyle(SpanStyle(color = color, fontFamily = FontFamily.Serif)) {
        append(node.text.withCombiningAccent(mark))
      }
    is MathNode.TextRun ->
      withStyle(
        SpanStyle(
          color = color,
          fontFamily = FontFamily.SansSerif,
          fontWeight = if (node.bold) FontWeight.SemiBold else FontWeight.Medium,
        ),
      ) {
        append(node.text.withCombiningAccent(mark))
      }
    is MathNode.Script -> {
      appendAccentedInline(node.base, accentStyle, color, scaleFactor, sizeScale)
      if (node.sub != null) {
        withStyle(SpanStyle(color = color, baselineShift = BaselineShift.Subscript, fontSize = (11.5f * sizeScale).sp)) {
          appendInlineMathNode(node.sub, color, scaleFactor * 0.75f)
        }
      }
      if (node.sup != null) {
        withStyle(SpanStyle(color = color, baselineShift = BaselineShift.Superscript, fontSize = (11.5f * sizeScale).sp)) {
          appendInlineMathNode(node.sup, color, scaleFactor * 0.75f)
        }
      }
    }
    is MathNode.Row -> {
      val rowMark = if (accentStyle == MathAccentStyle.BAR) '\u0305' else mark
      node.items.forEach { child ->
        when (child) {
          is MathNode.Operator ->
            withStyle(SpanStyle(color = color, fontFamily = FontFamily.Serif)) {
              if (accentStyle == MathAccentStyle.BAR) {
                if (child.spaced) append(" ${child.symbol}$rowMark ") else append("${child.symbol}$rowMark")
              } else {
                if (child.spaced) append(" ${child.symbol} ") else append(child.symbol)
              }
            }
          else -> appendAccentedInline(child, accentStyle, color, scaleFactor, sizeScale)
        }
      }
    }
    else -> {
      appendInlineMathNode(node, color, scaleFactor)
      withStyle(SpanStyle(color = color)) { append(mark) }
    }
  }
}

@Composable
private fun RichMathProseSegment(
  text: String,
  style: TextStyle,
  color: Color,
  mathAccentColor: Color,
  maxLines: Int,
  overflow: TextOverflow,
) {
  val annotated =
    remember(text, color, mathAccentColor) {
      formatInlineMathAnnotated(text, color, mathAccentColor)
    }
  Text(
    text = annotated,
    style = style,
    maxLines = maxLines,
    overflow = overflow,
  )
}

@Composable
fun VoltLabRichMathText(
  text: String,
  modifier: Modifier = Modifier,
  style: TextStyle = MaterialTheme.typography.bodySmall,
  color: Color = VoltLabThemeTokens.current.textSecondary,
  mathAccentColor: Color = VoltLabThemeTokens.current.textPrimary,
  maxLines: Int = Int.MAX_VALUE,
  overflow: TextOverflow = TextOverflow.Clip,
) {
  val segments = remember(text) { splitDisplaySegments(text) }
  if (segments.size == 1 && segments.first() is RichSegment.Prose) {
    val annotated =
      remember(text, color, mathAccentColor) {
        formatInlineMathAnnotated(text, color, mathAccentColor)
      }
    Text(
      text = annotated,
      style = style,
      maxLines = maxLines,
      overflow = overflow,
      modifier = modifier,
    )
  } else {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
      segments.forEachIndexed { idx, seg ->
        key(idx, seg) {
          when (seg) {
            is RichSegment.Prose -> {
              val trimmed = seg.text.trim()
              if (trimmed.isNotEmpty()) {
                RichMathProseSegment(
                  text = trimmed,
                  style = style,
                  color = color,
                  mathAccentColor = mathAccentColor,
                  maxLines = maxLines,
                  overflow = overflow,
                )
              }
            }
            is RichSegment.DisplayMath -> {
              Surface(
                color = VoltLabThemeTokens.current.canvasBg,
                border = BorderStroke(1.dp, VoltLabThemeTokens.current.borderSubtle),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                VoltLabDisplayFormula(
                  latex = seg.latex,
                  color = mathAccentColor,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun VoltLabFormulaCard(
  entry: FormulaEntry,
  modifier: Modifier = Modifier,
  titleColor: Color = MaterialTheme.colorScheme.primary,
  formulaColor: Color = VoltLabThemeTokens.current.textPrimary,
) {
  val tokens = VoltLabThemeTokens.current
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(tokens.surfaceCard)
        .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp))
        .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = entry.title,
      style = MaterialTheme.typography.labelLarge,
      color = titleColor,
    )
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .background(tokens.canvasBg)
          .border(1.dp, tokens.borderSubtle, RoundedCornerShape(8.dp))
          .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
      VoltLabDisplayFormula(
        latex = entry.formula,
        color = formulaColor,
        fontSize = 16.5.sp,
      )
    }
    if (entry.explanation.isNotBlank()) {
      VoltLabRichMathText(
        text = entry.explanation,
        style = MaterialTheme.typography.bodySmall,
        color = tokens.textSecondary,
        mathAccentColor = tokens.textPrimary,
      )
    }
  }
}
