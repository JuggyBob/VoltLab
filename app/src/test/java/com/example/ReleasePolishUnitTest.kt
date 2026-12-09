package com.example

import androidx.compose.ui.graphics.Color
import com.example.model.AccentPresets
import com.example.ui.components.MathNode
import com.example.ui.components.VoltLabLatexParser
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.AmoledBorderSubtle
import com.example.ui.theme.AmoledSurface
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.LightBackground
import com.example.ui.theme.LightBorderSubtle
import com.example.ui.theme.LightSurface
import com.example.ui.theme.adaptiveAccentFor
import com.example.ui.theme.contrastingContentColor
import com.example.ui.theme.hsvToColor
import com.example.ui.theme.parseHexRgb
import com.example.ui.theme.toHexRgb
import com.example.ui.theme.toHsv
import com.example.update.GitHubUpdateChecker
import com.example.update.HttpTextResponse
import com.example.update.SemVer
import com.example.update.UpdateCheckResult
import com.example.update.UpdateHttpTransport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.math.abs

class ReleasePolishUnitTest {

  private fun containsNode(node: MathNode, predicate: (MathNode) -> Boolean): Boolean {
    if (predicate(node)) return true
    return when (node) {
      is MathNode.Row -> node.items.any { containsNode(it, predicate) }
      is MathNode.Fraction -> containsNode(node.numerator, predicate) || containsNode(node.denominator, predicate)
      is MathNode.Script ->
        containsNode(node.base, predicate) ||
          (node.sup != null && containsNode(node.sup, predicate)) ||
          (node.sub != null && containsNode(node.sub, predicate))
      is MathNode.Sqrt ->
        containsNode(node.radicand, predicate) ||
          (node.index != null && containsNode(node.index, predicate))
      is MathNode.Delimited -> containsNode(node.content, predicate)
      is MathNode.Overline -> containsNode(node.content, predicate)
      is MathNode.BigOperator ->
        (node.lower != null && containsNode(node.lower, predicate)) ||
          (node.upper != null && containsNode(node.upper, predicate))
      else -> false
    }
  }

  @Test
  fun `latex parser handles fractions roots scripts delimiters overbars and greek symbols`() {
    val ast1 = VoltLabLatexParser.parse("f_c = \\frac{1}{2 \\pi R C}")
    assertTrue(containsNode(ast1) { it is MathNode.Fraction })
    assertTrue(containsNode(ast1) { it is MathNode.Script && it.sub != null })
    assertTrue(containsNode(ast1) { it is MathNode.Identifier && it.text == "π" })

    val ast2 = VoltLabLatexParser.parse("Z = \\sqrt{R^2 + \\left(X_L - X_C\\right)^2}")
    assertTrue(containsNode(ast2) { it is MathNode.Sqrt })
    assertTrue(containsNode(ast2) { it is MathNode.Delimited && it.left == "(" && it.right == ")" })

    val ast3 = VoltLabLatexParser.parse("Q = \\overline{A \\cdot B}")
    assertTrue(containsNode(ast3) { it is MathNode.Overline })

    val ast4 = VoltLabLatexParser.parse("\\sum_{k=1}^{n} I_k = 0")
    assertTrue(containsNode(ast4) { it is MathNode.BigOperator && it.lower != null && it.upper != null })
  }

  @Test
  fun `latex inline rich formatter renders dollar and paren math cleanly`() {
    val annotated =
      com.example.ui.components.formatInlineMathAnnotated(
        text = "Compute \$V_{out} = I \\cdot R\$ for \\(f_c = 1\\text{ kHz}\\).",
        baseColor = Color.Gray,
        mathAccentColor = Color.White,
      )
    val rendered = annotated.text
    assertFalse(rendered.contains("$"))
    assertFalse(rendered.contains("\\("))
    assertFalse(rendered.contains("\\text"))
    assertTrue(rendered.contains("Vout"))
    assertTrue(rendered.contains("·"))
    assertTrue(rendered.contains("kHz"))
    assertTrue(annotated.spanStyles.any { it.item.color == Color.White })
  }

  @Test
  fun `semver parser and comparator handle tags pre-releases and multi-digit segments`() {
    val v100 = SemVer.parseOrNull("1.0")!!
    val v101 = SemVer.parseOrNull("v1.0.1")!!
    val v120Beta = SemVer.parseOrNull("1.2.0-beta.1")!!
    val v120 = SemVer.parseOrNull("v1.2.0")!!
    val v1100 = SemVer.parseOrNull("v1.10.0")!!

    assertEquals("1.0.0", v100.normalized)
    assertTrue(v101 > v100)
    assertTrue(v120 > v120Beta)
    assertTrue(v1100 > v120)
    assertNull(SemVer.parseOrNull("not-a-version"))
  }

  @Test
  fun `github update checker handles empty repo rate limit errors malformed json and newer release`() = runBlocking {
    val checker404 = GitHubUpdateChecker(transport = object : UpdateHttpTransport {
      override fun getText(url: String) = HttpTextResponse(404, """{"message":"Not Found"}""")
    })
    assertEquals(UpdateCheckResult.NoPublishedReleases, checker404.checkForUpdates("1.0"))

    val checker429 = GitHubUpdateChecker(transport = object : UpdateHttpTransport {
      override fun getText(url: String) = HttpTextResponse(429, """{"message":"rate limit"}""")
    })
    assertEquals(UpdateCheckResult.RateLimited, checker429.checkForUpdates("1.0"))

    val checkerOffline = GitHubUpdateChecker(transport = object : UpdateHttpTransport {
      override fun getText(url: String): HttpTextResponse = throw IOException("No network")
    })
    assertTrue(checkerOffline.checkForUpdates("1.0") is UpdateCheckResult.NetworkError)

    val checkerBadJson = GitHubUpdateChecker(transport = object : UpdateHttpTransport {
      override fun getText(url: String) = HttpTextResponse(200, "{broken-json")
    })
    assertTrue(checkerBadJson.checkForUpdates("1.0") is UpdateCheckResult.InvalidResponse)

    val checkerUpToDate = GitHubUpdateChecker(transport = object : UpdateHttpTransport {
      override fun getText(url: String) =
        HttpTextResponse(200, """{"tag_name":"v1.0.0","name":"VoltLab 1.0","body":"Initial","html_url":"https://github.com/JuggyBob/VoltLab/releases/tag/v1.0.0","draft":false,"assets":[]}""")
    })
    assertEquals(UpdateCheckResult.UpToDate("1.0"), checkerUpToDate.checkForUpdates("1.0"))

    val checkerAvailable = GitHubUpdateChecker(transport = object : UpdateHttpTransport {
      override fun getText(url: String) =
        HttpTextResponse(
          200,
          """
          {
            "tag_name": "v1.2.0",
            "name": "VoltLab 1.2.0",
            "body": "Added new instruments and bug fixes.",
            "html_url": "https://github.com/JuggyBob/VoltLab/releases/tag/v1.2.0",
            "draft": false,
            "assets": [
              {"name": "voltlab-unsigned.apk", "size": 12000000, "browser_download_url": "https://github.com/JuggyBob/VoltLab/releases/download/v1.2.0/voltlab-unsigned.apk"},
              {"name": "VoltLab-v1.2.0-release.apk", "size": 14500000, "browser_download_url": "https://github.com/JuggyBob/VoltLab/releases/download/v1.2.0/VoltLab-v1.2.0-release.apk"}
            ]
          }
          """.trimIndent(),
        )
    })
    val res = checkerAvailable.checkForUpdates("1.0")
    assertTrue(res is UpdateCheckResult.UpdateAvailable)
    val available = (res as UpdateCheckResult.UpdateAvailable).update
    assertEquals("1.2.0", available.normalizedVersion)
    assertEquals("VoltLab-v1.2.0-release.apk", available.apkAssetName)
    assertNotNull(available.apkDownloadUrl)
  }

  @Test
  fun `theme dark and amoled surfaces remain neutral without blue navy tint and swatches select contrasting ink`() {
    listOf(DarkBackground, DarkSurface, AmoledBackground, AmoledSurface).forEach { col ->
      val blueDelta = abs(col.blue - col.red)
      assertTrue("Surface $col has unexpected chromatic tint ($blueDelta)", blueDelta < 0.03f)
    }

    val brightCyan = Color(0xFF38BDF8)
    val deepIndigo = Color(0xFF1E3A8A)
    assertTrue(brightCyan.contrastingContentColor() != Color.White)
    assertEquals(Color.White, deepIndigo.contrastingContentColor())
  }

  @Test
  fun `monochrome accent adapts crisply to light dark and amoled themes and color wheel math roundtrips`() {
    assertEquals(AccentPresets.Monochrome.id, AccentPresets.all.first().id)

    val pureWhite = Color(AccentPresets.Monochrome.primaryHex)
    val lightPrimary = pureWhite.adaptiveAccentFor(isLight = true)
    val darkPrimary = pureWhite.adaptiveAccentFor(isLight = false)

    // Light theme converts white/low-sat accent into dark obsidian ink; Dark/AMOLED keeps crisp off-white
    assertTrue("Light monochrome primary should be dark", lightPrimary.red < 0.25f)
    assertTrue("Dark monochrome primary should be bright", darkPrimary.red > 0.90f)
    assertEquals(Color.White, lightPrimary.contrastingContentColor())
    assertTrue(darkPrimary.contrastingContentColor() != Color.White)

    // AMOLED black background and subtle card outline/tint separation
    assertEquals(Color.Black, AmoledBackground)
    assertTrue(AmoledBorderSubtle.red > AmoledSurface.red)
    assertTrue(LightBackground.red < LightSurface.red)
    assertTrue(LightBorderSubtle.red < LightBackground.red)

    // HSV & Hex color wheel roundtrip
    val sample = hsvToColor(210f, 0.72f, 0.88f)
    val (h, s, v) = sample.toHsv()
    assertEquals(210f, h, 3f)
    assertEquals(0.72f, s, 0.03f)
    assertEquals(0.88f, v, 0.03f)

    val hex = sample.toHexRgb()
    assertTrue(hex.startsWith("#"))
    assertEquals(7, hex.length)
    assertNotNull(parseHexRgb(hex))
    assertNull(parseHexRgb("#12"))
  }
}
