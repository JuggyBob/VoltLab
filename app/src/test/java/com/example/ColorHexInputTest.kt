package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.model.ThemeMode
import com.example.ui.components.VoltLabColorWheelDialog
import com.example.ui.theme.VoltLabTheme
import com.example.ui.theme.parseHexRgb
import com.example.ui.theme.toHexArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp-xxhdpi")
class ColorHexInputTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `parseHexRgb supports 3 6 8 digits optional hash case and whitespace`() {
    assertEquals(Color(0xFF00FFAA), parseHexRgb("#0fa"))
    assertEquals(Color(0xFF00FFAA), parseHexRgb("  0FA  "))
    assertEquals(Color(0xFF1A2B3C), parseHexRgb("#1a2b3c"))
    assertEquals(Color(0xFF1A2B3C), parseHexRgb("1A2B3C"))
    assertEquals(Color(0x801A2B3C), parseHexRgb("#801a2b3c"))
    assertEquals(Color(0xCCFF0055), parseHexRgb("ccff0055"))
  }

  @Test
  fun `parseHexRgb rejects signed short long empty and non-hex inputs`() {
    assertNull(parseHexRgb(""))
    assertNull(parseHexRgb("#"))
    assertNull(parseHexRgb("-12345"))
    assertNull(parseHexRgb("+12345"))
    assertNull(parseHexRgb("#12"))
    assertNull(parseHexRgb("#1234"))
    assertNull(parseHexRgb("#12345"))
    assertNull(parseHexRgb("#1234567"))
    assertNull(parseHexRgb("#123456789"))
    assertNull(parseHexRgb("#GGGGGG"))
    assertNull(parseHexRgb("not-a-color"))
  }

  @Test
  fun `toHexArgb preserves alpha only when translucent and round-trips exact RGB`() {
    assertEquals("#22C55E", Color(0xFF22C55E).toHexArgb())
    assertEquals("#8022C55E", Color(0x8022C55E).toHexArgb())
    val parsed = parseHexRgb("#8012AB34")
    assertNotNull(parsed)
    assertEquals("#8012AB34", parsed!!.toHexArgb())
  }

  @Test
  fun `color wheel dialog handles narrow width HEX entry validation alpha and confirm`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val enBundle = LocalizationManager.loadEnglishBundle(context)
    var confirmed: Long? = null

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides enBundle.ui) {
        VoltLabTheme(themeMode = ThemeMode.DARK) {
          VoltLabColorWheelDialog(
            initialColor = Color(0xFF39D3F2),
            onDismissRequest = {},
            onConfirmColor = { confirmed = it },
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    // HEX toggle must remain visible on narrow 360dp width
    composeTestRule.onNodeWithTag("color_wheel_hex_toggle").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    // Enter invalid signed input -> preview keeps last valid color & confirm disables
    composeTestRule.onNodeWithTag("color_wheel_hex_input").performTextReplacement("-12345")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("color_wheel_confirm_btn").assertIsNotEnabled()
    composeTestRule.onNodeWithTag("color_wheel_hex_supporting", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

    // Enter lowercase 3-digit shorthand without '#'
    composeTestRule.onNodeWithTag("color_wheel_hex_input").performTextReplacement("f0a")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("color_wheel_preview_hex").assertTextEquals("#FF00AA")
    composeTestRule.onNodeWithTag("color_wheel_confirm_btn").assertIsEnabled()

    // Enter 8-digit ARGB with spaces + IME Done normalizes preview & text
    composeTestRule.onNodeWithTag("color_wheel_hex_input").performTextReplacement(" #8022c55e ")
    composeTestRule.onNodeWithTag("color_wheel_hex_input").performImeAction()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("color_wheel_preview_hex").assertTextEquals("#8022C55E")
    composeTestRule.onNodeWithTag("color_wheel_confirm_btn").assertIsEnabled().performClick()

    assertEquals(Color(0x8022C55E).toArgb().toLong() and 0xFFFFFFFFL, confirmed)
  }
}
