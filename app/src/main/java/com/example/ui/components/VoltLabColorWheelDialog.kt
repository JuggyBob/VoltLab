package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.i18n.LocalStrings
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.adaptiveAccentFor
import com.example.ui.theme.contrastingContentColor
import com.example.ui.theme.hsvToColor
import com.example.ui.theme.parseHexRgb
import com.example.ui.theme.toHexArgb
import com.example.ui.theme.toHsv
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val HueSweepColors =
  listOf(
    Color(0xFFFF0000),
    Color(0xFFFFFF00),
    Color(0xFF00FF00),
    Color(0xFF00FFFF),
    Color(0xFF0000FF),
    Color(0xFFFF00FF),
    Color(0xFFFF0000),
  )

@Composable
fun VoltLabColorWheelDialog(
  initialColor: Color,
  onDismissRequest: () -> Unit,
  onConfirmColor: (Long) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current

  val initialHsv = remember(initialColor) { initialColor.toHsv() }
  var hue by remember(initialColor) { mutableFloatStateOf(initialHsv.first) }
  var saturation by remember(initialColor) { mutableFloatStateOf(initialHsv.second.coerceIn(0f, 1f)) }
  var value by remember(initialColor) { mutableFloatStateOf(initialHsv.third.coerceIn(0f, 1f)) }
  var exactHexColor by remember(initialColor) { mutableStateOf<Color?>(initialColor) }

  var showHexEditor by remember(initialColor) { mutableStateOf(false) }
  var hexDraft by remember(initialColor) { mutableStateOf(initialColor.toHexArgb()) }
  var hexInvalid by remember(initialColor) { mutableStateOf(false) }

  val selectedRawColor =
    remember(exactHexColor, hue, saturation, value) {
      exactHexColor ?: hsvToColor(hue, saturation, value)
    }
  val resolvedPreview = remember(selectedRawColor, tokens.isLight) { selectedRawColor.adaptiveAccentFor(tokens.isLight) }
  val selectedArgb = remember(selectedRawColor) { selectedRawColor.toArgb().toLong() and 0xFFFFFFFFL }

  fun syncHexFromHsv() {
    exactHexColor = null
    hexDraft = hsvToColor(hue, saturation, value).toHexArgb()
    hexInvalid = false
  }

  fun dismissKeyboard() {
    focusManager.clearFocus()
    keyboardController?.hide()
  }

  Dialog(
    onDismissRequest = {
      dismissKeyboard()
      onDismissRequest()
    },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = tokens.surfaceCard,
      border = BorderStroke(1.dp, tokens.borderStrong),
      tonalElevation = 0.dp,
      modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 420.dp).testTag("color_wheel_dialog"),
    ) {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              modifier =
                Modifier
                  .size(34.dp)
                  .clip(RoundedCornerShape(9.dp))
                  .background(tokens.accentSoftFill)
                  .border(1.dp, tokens.borderSubtle, RoundedCornerShape(9.dp)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = strings["color_wheel_title"],
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = strings["color_wheel_subtitle"],
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Spacer(Modifier.width(8.dp))
          OutlinedButton(
            onClick = {
              val nextOpen = !showHexEditor
              if (nextOpen && hexInvalid) {
                hexDraft = selectedRawColor.toHexArgb()
                hexInvalid = false
              }
              if (!nextOpen) {
                dismissKeyboard()
              }
              showHexEditor = nextOpen
            },
            border = BorderStroke(1.dp, if (showHexEditor) MaterialTheme.colorScheme.primary else tokens.borderSubtle),
            shape = RoundedCornerShape(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 40.dp).testTag("color_wheel_hex_toggle"),
          ) {
            Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
              text = strings["color_wheel_hex_label"],
              style = MaterialTheme.typography.labelMedium,
              maxLines = 1,
              softWrap = false,
            )
          }
        }

        // Interactive Polar Hue-Saturation Color Wheel
        Box(
          modifier = Modifier.fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          val outerRingColor = tokens.borderStrong
          Canvas(
            modifier =
              Modifier
                .size(216.dp)
                .aspectRatio(1f)
                .clip(CircleShape)
                .pointerInput(Unit) {
                  detectTapGestures { pos ->
                    dismissKeyboard()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val radius = minOf(cx, cy).coerceAtLeast(1f)
                    val dx = pos.x - cx
                    val dy = pos.y - cy
                    val dist = hypot(dx, dy).coerceAtMost(radius)
                    val angle = ((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat() + 360f) % 360f
                    hue = angle
                    saturation = (dist / radius).coerceIn(0f, 1f)
                    syncHexFromHsv()
                  }
                }
                .pointerInput(Unit) {
                  detectDragGestures { change, _ ->
                    change.consume()
                    dismissKeyboard()
                    val pos = change.position
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val radius = minOf(cx, cy).coerceAtLeast(1f)
                    val dx = pos.x - cx
                    val dy = pos.y - cy
                    val dist = hypot(dx, dy).coerceAtMost(radius)
                    val angle = ((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat() + 360f) % 360f
                    hue = angle
                    saturation = (dist / radius).coerceIn(0f, 1f)
                    syncHexFromHsv()
                  }
                }
                .testTag("color_wheel_canvas"),
          ) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            // Sweep hue gradient around wheel
            drawCircle(
              brush = Brush.sweepGradient(colors = HueSweepColors, center = center),
              radius = radius,
              center = center,
            )
            // Radial white-to-transparent saturation blend
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
                  center = center,
                  radius = radius,
                ),
              radius = radius,
              center = center,
            )
            // Brightness / Value overlay
            if (value < 0.999f) {
              drawCircle(
                color = Color.Black.copy(alpha = (1f - value).coerceIn(0f, 0.92f)),
                radius = radius,
                center = center,
              )
            }
            // Crisp outer bezel
            drawCircle(
              color = outerRingColor,
              radius = radius - 1.dp.toPx(),
              center = center,
              style = Stroke(width = 1.5.dp.toPx()),
            )

            // Active Puck Indicator
            val rad = Math.toRadians(hue.toDouble())
            val puckR = saturation * (radius - 10.dp.toPx())
            val puckCenter =
              Offset(
                x = center.x + (cos(rad) * puckR).toFloat(),
                y = center.y + (sin(rad) * puckR).toFloat(),
              )
            drawCircle(
              color = Color.Black.copy(alpha = 0.45f),
              radius = 12.dp.toPx(),
              center = puckCenter,
            )
            drawCircle(
              color = selectedRawColor,
              radius = 9.dp.toPx(),
              center = puckCenter,
            )
            drawCircle(
              color = Color.White,
              radius = 10.dp.toPx(),
              center = puckCenter,
              style = Stroke(width = 2.5.dp.toPx()),
            )
          }
        }

        // Brightness Slider with gradient indicator
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(strings["color_wheel_brightness"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
            Text("${(value * 100).roundToInt()}%", style = TabularMonoMedium, color = tokens.textSecondary)
          }
          Slider(
            value = value,
            onValueChange = {
              value = it
              syncHexFromHsv()
            },
            valueRange = 0f..1f,
            colors =
              SliderDefaults.colors(
                thumbColor = resolvedPreview,
                activeTrackColor = resolvedPreview,
              ),
          )
        }

        // Manual Hex Input (supports #RGB, #RRGGBB, #AARRGGBB with optional # and upper/lower case)
        AnimatedVisibility(visible = showHexEditor) {
          OutlinedTextField(
            value = hexDraft,
            onValueChange = { raw ->
              val sanitized = raw.replace("\n", "").replace("\r", "")
              if (sanitized.length <= 16) {
                hexDraft = sanitized
                val parsed = parseHexRgb(sanitized)
                if (parsed != null) {
                  hexInvalid = false
                  exactHexColor = parsed
                  val hsv = parsed.toHsv()
                  hue = hsv.first
                  saturation = hsv.second.coerceIn(0f, 1f)
                  value = hsv.third.coerceIn(0f, 1f)
                } else {
                  hexInvalid = true
                }
              }
            },
            isError = hexInvalid,
            label = { Text(strings["color_wheel_hex_label"]) },
            placeholder = { Text("#RRGGBB") },
            supportingText = {
              Text(
                text =
                  if (hexInvalid) strings["color_wheel_hex_invalid"]
                  else strings["color_wheel_hex_hint"],
                style = MaterialTheme.typography.labelSmall,
                color = if (hexInvalid) MaterialTheme.colorScheme.error else tokens.textSecondary,
                modifier = Modifier.testTag("color_wheel_hex_supporting"),
              )
            },
            keyboardOptions =
              KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done,
              ),
            keyboardActions =
              KeyboardActions(
                onDone = {
                  val parsed = parseHexRgb(hexDraft)
                  if (parsed != null) {
                    hexDraft = parsed.toHexArgb()
                    hexInvalid = false
                    exactHexColor = parsed
                  }
                  dismissKeyboard()
                },
              ),
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().testTag("color_wheel_hex_input"),
          )
        }

        // Live Contrast Preview Card
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(tokens.surfaceMuted)
              .border(1.dp, tokens.borderSubtle, RoundedCornerShape(12.dp))
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(selectedRawColor)
                .border(1.5.dp, tokens.borderStrong, CircleShape),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(strings["color_wheel_preview"], style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
            Text(
              text = selectedRawColor.toHexArgb(),
              style = TabularMonoMedium,
              color = tokens.textSecondary,
              modifier = Modifier.testTag("color_wheel_preview_hex"),
            )
          }
          Surface(
            color = resolvedPreview,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "Aa",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = resolvedPreview.contrastingContentColor(),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(
            onClick = {
              dismissKeyboard()
              onDismissRequest()
            },
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text(strings["common_cancel"])
          }
          Spacer(Modifier.width(8.dp))
          Button(
            enabled = !(showHexEditor && hexInvalid),
            onClick = {
              dismissKeyboard()
              onConfirmColor(selectedArgb)
            },
            colors =
              ButtonDefaults.buttonColors(
                containerColor = resolvedPreview,
                contentColor = resolvedPreview.contrastingContentColor(),
              ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("color_wheel_confirm_btn"),
          ) {
            Text(strings["settings_apply_accent"])
          }
        }
      }
    }
  }
}
