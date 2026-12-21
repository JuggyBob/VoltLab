package com.example.ai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.model.AiComponentRef
import com.example.ui.components.VoltLabDisplayFormula
import com.example.ui.components.formatInlineMathAnnotated
import com.example.ui.components.normalizeProseLatexArtifacts
import com.example.ui.theme.VoltLabThemeTokens
import java.util.Locale

private data class MdListItem(val text: String, val indentLevel: Int = 0, val number: Int? = null)

private sealed interface MdBlock {
  data class Heading(val level: Int, val text: String) : MdBlock
  data class Paragraph(val text: String) : MdBlock
  data class BulletList(val items: List<MdListItem>) : MdBlock
  data class OrderedList(val items: List<MdListItem>) : MdBlock
  data class CodeBlock(val language: String, val code: String) : MdBlock
  data class DisplayMath(val latex: String) : MdBlock
  data class BlockQuote(val text: String) : MdBlock
  data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock
  data object Rule : MdBlock
}

@Composable
fun VoltLabMarkdown(
  markdown: String,
  modifier: Modifier = Modifier,
  textColor: Color = VoltLabThemeTokens.current.textPrimary,
  secondaryColor: Color = VoltLabThemeTokens.current.textSecondary,
) {
  val tokens = VoltLabThemeTokens.current
  val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    blocks.forEach { block ->
      when (block) {
        is MdBlock.Heading -> {
          val style =
            when (block.level) {
              1 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
              2 -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
              else -> MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            }
          InlineMarkdownText(
            text = block.text,
            style = style,
            baseColor = textColor,
            accentColor = MaterialTheme.colorScheme.primary,
          )
        }
        is MdBlock.Paragraph -> {
          InlineMarkdownText(
            text = block.text,
            style = MaterialTheme.typography.bodyMedium,
            baseColor = textColor,
            accentColor = MaterialTheme.colorScheme.primary,
          )
        }
        is MdBlock.BulletList -> {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            block.items.forEach { item ->
              val indentDp = (item.indentLevel.coerceIn(0, 3) * 14).dp
              Row(
                modifier = Modifier.padding(start = indentDp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
              ) {
                Text(
                  text = if (item.indentLevel > 0) "◦" else "•",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(top = 1.dp),
                )
                InlineMarkdownText(
                  text = item.text,
                  style = MaterialTheme.typography.bodyMedium,
                  baseColor = textColor,
                  accentColor = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }
        is MdBlock.OrderedList -> {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            block.items.forEach { item ->
              val indentDp = (item.indentLevel.coerceIn(0, 3) * 14).dp
              Row(
                modifier = Modifier.padding(start = indentDp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
              ) {
                Text(
                  text = "${item.number ?: 1}.",
                  style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.primary,
                )
                InlineMarkdownText(
                  text = item.text,
                  style = MaterialTheme.typography.bodyMedium,
                  baseColor = textColor,
                  accentColor = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }
        is MdBlock.BlockQuote -> {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(8.dp))
                .background(tokens.surfaceMuted.copy(alpha = 0.7f)),
          ) {
            Box(
              modifier =
                Modifier
                  .width(3.dp)
                  .fillMaxHeight()
                  .background(MaterialTheme.colorScheme.primary)
            )
            InlineMarkdownText(
              text = block.text,
              style = MaterialTheme.typography.bodyMedium,
              baseColor = secondaryColor,
              accentColor = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
          }
        }
        is MdBlock.CodeBlock -> {
          Surface(
            color = tokens.canvasBg,
            border = BorderStroke(1.dp, tokens.borderSubtle),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              if (block.language.isNotBlank()) {
                Text(
                  text = block.language.uppercase(Locale.ROOT),
                  style = MaterialTheme.typography.labelSmall,
                  color = tokens.textSecondary,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
                HorizontalDivider(color = tokens.borderSubtle)
              }
              Text(
                text = block.code,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                color = textColor,
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(10.dp),
              )
            }
          }
        }
        is MdBlock.DisplayMath -> {
          Surface(
            color = tokens.canvasBg,
            border = BorderStroke(1.dp, tokens.borderSubtle),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            VoltLabDisplayFormula(
              latex = block.latex,
              color = textColor,
              fontSize = 16.sp,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )
          }
        }
        is MdBlock.Table -> {
          Surface(
            color = tokens.surfaceMuted.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, tokens.borderSubtle),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
              Row(
                modifier = Modifier.background(tokens.surfaceElevated).padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                block.headers.forEach { header ->
                  Text(
                    text = header,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(108.dp),
                  )
                }
              }
              HorizontalDivider(color = tokens.borderSubtle)
              block.rows.forEachIndexed { idx, row ->
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                  block.headers.indices.forEach { cIdx ->
                    val cell = row.getOrNull(cIdx).orEmpty()
                    InlineMarkdownText(
                      text = cell,
                      style = MaterialTheme.typography.bodySmall,
                      baseColor = textColor,
                      accentColor = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.width(108.dp),
                    )
                  }
                }
                if (idx < block.rows.lastIndex) {
                  HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.6f))
                }
              }
            }
          }
        }
        MdBlock.Rule -> HorizontalDivider(color = tokens.borderSubtle)
      }
    }
  }
}

@Composable
private fun InlineMarkdownText(
  text: String,
  style: TextStyle,
  baseColor: Color,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val annotated =
    remember(text, baseColor, accentColor, tokens.surfaceElevated) {
      buildInlineMarkdownAnnotated(text, baseColor, accentColor, tokens.surfaceElevated)
    }
  Text(text = annotated, style = style, modifier = modifier)
}

@Composable
fun VoltLabComponentRefChips(
  refs: List<AiComponentRef>,
  onClickComponent: (AiComponentRef) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  if (refs.isEmpty()) return
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .testTag("ai_comp_refs_row"),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    refs.forEach { ref ->
      Surface(
        onClick = { onClickComponent(ref) },
        shape = RoundedCornerShape(8.dp),
        color = tokens.accentSoftFill,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.testTag("ai_comp_ref_${ref.componentId}"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            Icons.Rounded.Memory,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(13.dp),
          )
          Text(
            text = ref.label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    }
  }
}

private fun findUnescapedChar(input: String, target: Char, fromIndex: Int): Int {
  var i = fromIndex
  while (i < input.length) {
    if (input[i] == '\\' && i + 1 < input.length) {
      i += 2
      continue
    }
    if (input[i] == target) return i
    i++
  }
  return -1
}

private val PROSE_LATEX_ARROW_MAP =
  mapOf(
    "longrightarrow" to "⟶",
    "longleftarrow" to "⟵",
    "longleftrightarrow" to "⟷",
    "Longrightarrow" to "⟹",
    "Longleftarrow" to "⟸",
    "Longleftrightarrow" to "⟺",
    "rightarrow" to "→",
    "leftarrow" to "←",
    "leftrightarrow" to "↔",
    "Rightarrow" to "⇒",
    "Leftarrow" to "⇐",
    "Leftrightarrow" to "⇔",
    "to" to "→",
    "gets" to "←",
    "implies" to "⟹",
    "impliedby" to "⟸",
    "iff" to "⟺",
    "mapsto" to "↦",
    "longmapsto" to "⟼",
    "hookrightarrow" to "↪",
    "hookleftarrow" to "↩",
    "rightharpoonup" to "⇀",
    "rightharpoondown" to "⇁",
    "leftharpoonup" to "↼",
    "leftharpoondown" to "↽",
    "uparrow" to "↑",
    "downarrow" to "↓",
    "updownarrow" to "↕",
    "Uparrow" to "⇑",
    "Downarrow" to "⇓",
    "Updownarrow" to "⇕",
    "nearrow" to "↗",
    "searrow" to "↘",
    "swarrow" to "↙",
    "nwarrow" to "↖",
    "leadsto" to "⇝",
    "rightleftharpoons" to "⇌",
  )

private fun isLikelyCurrencySpan(input: String, startDollar: Int, endDollar: Int): Boolean {
  val inner = input.substring(startDollar + 1, endDollar)
  if (inner.isEmpty()) return true
  if ((inner.first().isWhitespace() || inner.last().isWhitespace()) && !inner.contains('\\')) return true
  // Currency phrases like "$5 resistor and the $10 capacitor" start with a digit and contain plain spaces without TeX markers
  if (inner.first().isDigit() && inner.any { it.isWhitespace() } &&
    !inner.contains('\\') && !inner.contains('^') && !inner.contains('_') && !inner.contains('=')
  ) {
    return true
  }
  return false
}

internal fun buildInlineMarkdownAnnotated(
  input: String,
  baseColor: Color,
  accentColor: Color,
  codeBg: Color,
): AnnotatedString {
  val text = normalizeProseLatexArtifacts(input)
  return buildAnnotatedString {
    var i = 0
    while (i < text.length) {
      // Escaped punctuation (\$ \* \` \\)
      if (text[i] == '\\' && i + 1 < text.length && text[i + 1] in charArrayOf('$', '*', '`', '\\')) {
        withStyle(SpanStyle(color = baseColor)) {
          append(text[i + 1])
        }
        i += 2
        continue
      }
      // Inline math $...$ or \(...\)
      if (text[i] == '$' && (i + 1 < text.length && text[i + 1] != '$')) {
        val end = findUnescapedChar(text, '$', i + 1)
        if (end > i + 1 && !isLikelyCurrencySpan(text, i, end)) {
          append(formatInlineMathAnnotated(text.substring(i, end + 1), baseColor, accentColor))
          i = end + 1
          continue
        }
      }
      if (text.startsWith("\\(", i)) {
        val end = text.indexOf("\\)", i + 2)
        if (end > i + 2) {
          append(formatInlineMathAnnotated(text.substring(i, end + 2), baseColor, accentColor))
          i = end + 2
          continue
        }
      }
      // Inline code `...` (kept verbatim, never parsed for math/arrows)
      if (text[i] == '`') {
        val end = text.indexOf('`', i + 1)
        if (end > i + 1) {
          withStyle(
            SpanStyle(
              fontFamily = FontFamily.Monospace,
              background = codeBg,
              color = accentColor,
              fontSize = 12.5.sp,
            )
          ) {
            append(" ${text.substring(i + 1, end)} ")
          }
          i = end + 1
          continue
        }
      }
      // Unwrapped LaTeX arrow commands in prose (e.g., V1 \longrightarrow R1 or \rightarrow)
      if (text[i] == '\\' && i + 1 < text.length && text[i + 1].isLetter()) {
        var cmdEnd = i + 1
        while (cmdEnd < text.length && text[cmdEnd].isLetter()) cmdEnd++
        val cmd = text.substring(i + 1, cmdEnd)
        val arrowGlyph = PROSE_LATEX_ARROW_MAP[cmd]
        if (arrowGlyph != null) {
          withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Medium)) {
            append(arrowGlyph)
          }
          i = cmdEnd
          continue
        }
      }
      // Plain-text multi-character arrows in prose (<-->, -->, <--, ==>, <=>, <->, ->, =>, <-)
      val prevChar = if (i > 0) text[i - 1] else '\u0000'
      when {
        text.startsWith("<-->", i) && prevChar != '-' -> {
          withStyle(SpanStyle(color = baseColor)) { append("⟷") }
          i += 4
          continue
        }
        text.startsWith("<==>", i) && prevChar != '=' -> {
          withStyle(SpanStyle(color = baseColor)) { append("⟺") }
          i += 4
          continue
        }
        text.startsWith("-->", i) && prevChar != '-' -> {
          withStyle(SpanStyle(color = baseColor)) { append("⟶") }
          i += 3
          continue
        }
        text.startsWith("<--", i) && (i + 3 >= text.length || text[i + 3] != '-') && prevChar != '!' -> {
          withStyle(SpanStyle(color = baseColor)) { append("⟵") }
          i += 3
          continue
        }
        text.startsWith("==>", i) && prevChar != '=' -> {
          withStyle(SpanStyle(color = baseColor)) { append("⟹") }
          i += 3
          continue
        }
        text.startsWith("<==", i) && prevChar != '=' && (i + 3 >= text.length || text[i + 3] != '=') -> {
          withStyle(SpanStyle(color = baseColor)) { append("⟸") }
          i += 3
          continue
        }
        text.startsWith("<->", i) && prevChar != '<' -> {
          withStyle(SpanStyle(color = baseColor)) { append("↔") }
          i += 3
          continue
        }
        text.startsWith("<=>", i) && prevChar != '<' -> {
          withStyle(SpanStyle(color = baseColor)) { append("⇔") }
          i += 3
          continue
        }
        text.startsWith("->", i) && prevChar != '-' && prevChar != '<' -> {
          withStyle(SpanStyle(color = baseColor)) { append("→") }
          i += 2
          continue
        }
        text.startsWith("=>", i) && prevChar != '=' && prevChar != '<' -> {
          withStyle(SpanStyle(color = baseColor)) { append("⇒") }
          i += 2
          continue
        }
        text.startsWith("<-", i) && prevChar != '<' && (i + 2 < text.length && !text[i + 2].isDigit() && text[i + 2] != '-') -> {
          withStyle(SpanStyle(color = baseColor)) { append("←") }
          i += 2
          continue
        }
      }
      // Bold **...**
      if (text.startsWith("**", i)) {
        val end = text.indexOf("**", i + 2)
        if (end > i + 2) {
          withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = baseColor)) {
            append(buildInlineMarkdownAnnotated(text.substring(i + 2, end), baseColor, accentColor, codeBg))
          }
          i = end + 2
          continue
        }
      }
      // Italic *...* (single *, non-alphanumeric word boundary so 2*3*4 stays literal)
      val prevIsWord = i > 0 && text[i - 1].isLetterOrDigit()
      if (text[i] == '*' && !text.startsWith("**", i) && !prevIsWord) {
        val end = findUnescapedChar(text, '*', i + 1)
        if (end > i + 1 && !text[i + 1].isWhitespace() && !text[end - 1].isWhitespace()) {
          val nextIsWord = end + 1 < text.length && text[end + 1].isLetterOrDigit()
          if (!nextIsWord) {
            withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = baseColor)) {
              append(buildInlineMarkdownAnnotated(text.substring(i + 1, end), baseColor, accentColor, codeBg))
            }
            i = end + 1
            continue
          }
        }
      }
      withStyle(SpanStyle(color = baseColor)) {
        append(text[i])
      }
      i++
    }
  }
}

private val MD_HEADING_REGEX = Regex("^(#{1,6})\\s+(.+)$")
private val MD_ORDERED_REGEX = Regex("^(\\d+)\\.\\s+(.+)$")
private val MD_TABLE_SEP_CELL_REGEX = Regex("^:?-{3,}:?$")

private fun isRuleLine(trimmed: String): Boolean =
  trimmed == "---" || trimmed == "***" || trimmed == "___"

private fun splitTableRowCells(trimmedLine: String): List<String> {
  val stripped =
    trimmedLine
      .let { if (it.startsWith("|")) it.drop(1) else it }
      .let { if (it.endsWith("|") && !it.endsWith("\\|")) it.dropLast(1) else it }
  return stripped.split('|').map { it.trim() }
}

private fun isTableSeparatorLine(line: String): Boolean {
  val t = line.trim()
  if (!t.startsWith("|") && !t.contains("|")) return false
  val cells = splitTableRowCells(t)
  return cells.isNotEmpty() && cells.all { MD_TABLE_SEP_CELL_REGEX.matches(it) }
}

private fun isTableStart(lines: List<String>, idx: Int): Boolean =
  idx + 1 < lines.size && lines[idx].trim().startsWith("|") && isTableSeparatorLine(lines[idx + 1])

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
  val lines = raw.replace("\r\n", "\n").split('\n')
  val blocks = mutableListOf<MdBlock>()
  var idx = 0

  while (idx < lines.size) {
    val line = lines[idx]
    val trimmed = line.trim()

    if (trimmed.isEmpty()) {
      idx++
      continue
    }

    // Fenced code block
    if (trimmed.startsWith("```")) {
      val lang = trimmed.removePrefix("```").trim()
      idx++
      val codeLines = mutableListOf<String>()
      while (idx < lines.size && !lines[idx].trim().startsWith("```")) {
        codeLines += lines[idx]
        idx++
      }
      if (idx < lines.size) idx++
      blocks += MdBlock.CodeBlock(lang, codeLines.joinToString("\n"))
      continue
    }

    // Multi-line or single-line display math $$...$$ or \[...\]
    if (trimmed.startsWith("$$") || trimmed.startsWith("\\[")) {
      val isDollar = trimmed.startsWith("$$")
      val closeToken = if (isDollar) "$$" else "\\]"
      val startContent = trimmed.drop(2).trim()
      val closeIdx = startContent.indexOf(closeToken)
      if (closeIdx >= 0) {
        val mathBody = startContent.substring(0, closeIdx).trim()
        val trailing = startContent.substring(closeIdx + closeToken.length).trim()
        if (mathBody.isNotEmpty()) blocks += MdBlock.DisplayMath(mathBody)
        if (trailing.isNotEmpty()) blocks += MdBlock.Paragraph(trailing)
        idx++
        continue
      } else {
        idx++
        val mathBuf = StringBuilder(startContent)
        var trailingAfterClose = ""
        while (idx < lines.size) {
          val cur = lines[idx].trim()
          val closeInCur = cur.indexOf(closeToken)
          if (closeInCur >= 0) {
            val part = cur.substring(0, closeInCur).trim()
            if (part.isNotEmpty()) {
              if (mathBuf.isNotEmpty()) mathBuf.append("\n")
              mathBuf.append(part)
            }
            trailingAfterClose = cur.substring(closeInCur + closeToken.length).trim()
            idx++
            break
          }
          if (cur.isNotEmpty()) {
            if (mathBuf.isNotEmpty()) mathBuf.append("\n")
            mathBuf.append(cur)
          }
          idx++
        }
        if (mathBuf.isNotBlank()) blocks += MdBlock.DisplayMath(mathBuf.toString())
        if (trailingAfterClose.isNotEmpty()) blocks += MdBlock.Paragraph(trailingAfterClose)
        continue
      }
    }

    // Horizontal rule
    if (isRuleLine(trimmed)) {
      blocks += MdBlock.Rule
      idx++
      continue
    }

    // Heading
    val headingMatch = MD_HEADING_REGEX.matchEntire(trimmed)
    if (headingMatch != null) {
      blocks += MdBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2].trim())
      idx++
      continue
    }

    // Table
    if (isTableStart(lines, idx)) {
      val headers = splitTableRowCells(trimmed)
      idx += 2
      val rows = mutableListOf<List<String>>()
      while (idx < lines.size && lines[idx].trim().startsWith("|")) {
        rows += splitTableRowCells(lines[idx].trim())
        idx++
      }
      blocks += MdBlock.Table(headers, rows)
      continue
    }

    // Blockquote
    if (trimmed.startsWith(">")) {
      val quoteLines = mutableListOf<String>()
      while (idx < lines.size && lines[idx].trim().startsWith(">")) {
        quoteLines += lines[idx].trim().removePrefix(">").trim()
        idx++
      }
      blocks += MdBlock.BlockQuote(quoteLines.joinToString("\n"))
      continue
    }

    // Bullet list (preserving nested indentation)
    if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) {
      val items = mutableListOf<MdListItem>()
      while (idx < lines.size) {
        val rawLine = lines[idx]
        val t = rawLine.trim()
        if (t.startsWith("- ") || t.startsWith("* ") || t.startsWith("• ")) {
          val leadingSpaces = rawLine.takeWhile { it == ' ' || it == '\t' }.sumOf { if (it == '\t') 4 else 1 }
          items += MdListItem(text = t.drop(2).trim(), indentLevel = (leadingSpaces / 2).coerceIn(0, 3))
          idx++
        } else break
      }
      blocks += MdBlock.BulletList(items)
      continue
    }

    // Ordered list (preserving nested indentation)
    if (MD_ORDERED_REGEX.matches(trimmed)) {
      val items = mutableListOf<MdListItem>()
      while (idx < lines.size) {
        val rawLine = lines[idx]
        val m = MD_ORDERED_REGEX.matchEntire(rawLine.trim()) ?: break
        val leadingSpaces = rawLine.takeWhile { it == ' ' || it == '\t' }.sumOf { if (it == '\t') 4 else 1 }
        items +=
          MdListItem(
            text = m.groupValues[2].trim(),
            indentLevel = (leadingSpaces / 2).coerceIn(0, 3),
            number = m.groupValues[1].toIntOrNull() ?: (items.size + 1),
          )
        idx++
      }
      blocks += MdBlock.OrderedList(items)
      continue
    }

    // Paragraph (gather until blank line or structural block)
    val paraLines = mutableListOf<String>()
    while (idx < lines.size) {
      val t = lines[idx].trim()
      if (
        paraLines.isNotEmpty() && (
          t.isEmpty() ||
          t.startsWith("```") ||
          t.startsWith("$$") ||
          t.startsWith("\\[") ||
          MD_HEADING_REGEX.matches(t) ||
          isRuleLine(t) ||
          isTableStart(lines, idx) ||
          t.startsWith(">") ||
          t.startsWith("- ") ||
          t.startsWith("* ") ||
          t.startsWith("• ") ||
          MD_ORDERED_REGEX.matches(t)
        )
      ) {
        break
      }
      paraLines += t
      idx++
    }
    if (paraLines.isNotEmpty()) {
      blocks += MdBlock.Paragraph(paraLines.joinToString("\n"))
    } else {
      idx++
    }
  }
  return blocks
}
