package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AccentPresets
import com.example.model.EditorPreferences
import com.example.model.ThemeMode
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSegmentedControl
import com.example.i18n.LocalStrings
import com.example.ui.theme.ActiveCurrentColor
import com.example.ui.theme.FontCatalog
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import com.example.ui.theme.adaptiveAccentFor
import com.example.ui.theme.contrastingContentColor
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private data class OnboardingHeroPage(
  val tag: String,
  val eyebrow: String,
  val title: String,
  val description: String,
  val highlights: List<String>,
  val icon: ImageVector,
  val artworkKind: Int,
)

private fun buildOnboardingPages(strings: com.example.model.UiStrings): List<OnboardingHeroPage> {
  val loc = strings.language.locale
  return listOf(
    OnboardingHeroPage(
      tag = "PAGE_WORKBENCH",
      eyebrow = strings["nav_projects"].uppercase(loc),
      title = strings["onboarding_page1_title"],
      description = strings["onboarding_page1_sub"],
      highlights = listOf(
        strings["onboarding_page1_b1"],
        strings["onboarding_page1_b2"],
        strings["onboarding_page1_b3"],
      ),
      icon = Icons.Rounded.Memory,
      artworkKind = 0,
    ),
    OnboardingHeroPage(
      tag = "PAGE_CANVAS",
      eyebrow = strings["editor_pill_templates"].uppercase(loc),
      title = strings["onboarding_page2_title"],
      description = strings["onboarding_page2_sub"],
      highlights = listOf(
        strings["onboarding_page2_b1"],
        strings["onboarding_page2_b2"],
        strings["onboarding_page2_b3"],
      ),
      icon = Icons.Rounded.Memory,
      artworkKind = 2,
    ),
    OnboardingHeroPage(
      tag = "PAGE_MNA",
      eyebrow = strings["settings_about_engine_label"].uppercase(loc),
      title = strings["onboarding_page3_title"],
      description = strings["onboarding_page3_sub"],
      highlights = listOf(
        strings["onboarding_page3_b1"],
        strings["onboarding_page3_b2"],
        strings["onboarding_page3_b3"],
      ),
      icon = Icons.Rounded.Bolt,
      artworkKind = 1,
    ),
    OnboardingHeroPage(
      tag = "PAGE_LEARNING",
      eyebrow = strings["learn_title"].uppercase(loc),
      title = strings["onboarding_page4_title"],
      description = strings["onboarding_page4_sub"],
      highlights = listOf(
        strings["onboarding_page4_b1"],
        strings["onboarding_page4_b2"],
        strings["onboarding_page4_b3"],
      ),
      icon = Icons.Rounded.School,
      artworkKind = 3,
    ),
    OnboardingHeroPage(
      tag = "PAGE_CONTROLS",
      eyebrow = strings["nav_settings"].uppercase(loc),
      title = strings["onboarding_page5_title"],
      description = strings["onboarding_page5_sub"],
      highlights = listOf(
        strings["onboarding_page5_b1"],
        strings["onboarding_page5_b2"],
        strings["onboarding_page5_b3"],
      ),
      icon = Icons.Rounded.Build,
      artworkKind = 4,
    ),
  )
}

@Composable
fun OnboardingScreen(
  preferences: EditorPreferences,
  onSelectTheme: (ThemeMode) -> Unit,
  onSelectAccentPreset: (String) -> Unit,
  onSelectFontFamily: (String) -> Unit,
  onCompleteOnboarding: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val pages = remember(strings) { buildOnboardingPages(strings) }
  val totalPages = pages.size + 1
  var currentPage by rememberSaveable { mutableIntStateOf(0) }
  var dragAccumulator by remember { mutableFloatStateOf(0f) }

  BackHandler {
    if (currentPage > 0) currentPage -= 1 else onCompleteOnboarding()
  }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .statusBarsPadding()
        .navigationBarsPadding(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().widthIn(max = 600.dp),
    ) {
      // Top Bar: Brand + Step Count + Persistent Skip Button (available from Page 1)
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Box(
            modifier =
              Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(tokens.accentSoftFill)
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Rounded.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
          }
          Column {
            Text("VoltLab", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
            Text(
              text = strings.format("onboarding_step_of", currentPage + 1, totalPages),
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
            )
          }
        }

        TextButton(
          onClick = onCompleteOnboarding,
          modifier = Modifier.heightIn(min = 48.dp).testTag("onboarding_skip_btn"),
        ) {
          Text(strings["onboarding_skip"], style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
        }
      }

      // Main Animated Content with Horizontal Swipe Support
      Box(
        modifier =
          Modifier
            .weight(1f)
            .fillMaxWidth()
            .pointerInput(currentPage) {
              detectHorizontalDragGestures(
                onDragStart = { dragAccumulator = 0f },
                onHorizontalDrag = { _, dragAmount -> dragAccumulator += dragAmount },
                onDragEnd = {
                  if (dragAccumulator < -72f && currentPage < totalPages - 1) {
                    currentPage += 1
                  } else if (dragAccumulator > 72f && currentPage > 0) {
                    currentPage -= 1
                  }
                  dragAccumulator = 0f
                },
              )
            },
      ) {
        val animMs = if (tokens.animationsEnabled) 200 else 0
        AnimatedContent(
          targetState = currentPage,
          transitionSpec = {
            val dir = if (targetState >= initialState) 1 else -1
            (slideInHorizontally(tween(animMs)) { it / 5 * dir } + fadeIn(tween(animMs))) togetherWith
              (slideOutHorizontally(tween(animMs)) { -it / 5 * dir } + fadeOut(tween((animMs * 0.8f).toInt())))
          },
          label = "onboarding_page_transition",
          modifier = Modifier.fillMaxSize(),
        ) { page ->
          if (page < pages.size) {
            OnboardingFeaturePage(page = pages[page])
          } else {
            OnboardingPreferencesPage(
              preferences = preferences,
              onSelectTheme = onSelectTheme,
              onSelectAccentPreset = onSelectAccentPreset,
              onSelectFontFamily = onSelectFontFamily,
            )
          }
        }
      }

      HorizontalDivider(color = tokens.borderSubtle)

      // Bottom Navigation Bar: Dots + Back / Next / Start Building
      Column(
        modifier = Modifier.fillMaxWidth().background(tokens.surfaceCard).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val dotMs = if (tokens.animationsEnabled) 180 else 0
          repeat(totalPages) { idx ->
            val selected = currentPage == idx
            val width by animateDpAsState(
              targetValue = if (selected) 24.dp else 7.dp,
              animationSpec = tween(dotMs),
              label = "onboarding_dot_w",
            )
            val color by animateColorAsState(
              targetValue = if (selected) MaterialTheme.colorScheme.primary else tokens.borderStrong,
              animationSpec = tween(dotMs),
              label = "onboarding_dot_c",
            )
            Box(
              modifier =
                Modifier
                  .minimumInteractiveComponentSize()
                  .clip(CircleShape)
                  .clickable { currentPage = idx }
                  .padding(horizontal = 3.dp, vertical = 16.dp),
              contentAlignment = Alignment.Center,
            ) {
              Box(
                modifier =
                  Modifier
                    .height(7.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(color),
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (currentPage > 0) {
            OutlinedButton(
              onClick = { currentPage -= 1 },
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, tokens.borderSubtle),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("onboarding_back_btn"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(17.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings["onboarding_back"])
            }
          }

          val isLastPage = currentPage == totalPages - 1
          Button(
            onClick = {
              if (isLastPage) {
                onCompleteOnboarding()
              } else {
                currentPage += 1
              }
            },
            shape = RoundedCornerShape(10.dp),
            modifier =
              Modifier
                .weight(if (currentPage > 0) 1.35f else 1f)
                .heightIn(min = 48.dp)
                .testTag(if (isLastPage) "onboarding_finish_btn" else "onboarding_next_btn"),
          ) {
            Text(if (isLastPage) strings["onboarding_enter_studio"] else strings["onboarding_next"])
            Spacer(Modifier.width(6.dp))
            Icon(
              imageVector = if (isLastPage) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun OnboardingFeaturePage(page: OnboardingHeroPage) {
  val tokens = VoltLabThemeTokens.current
  val primary = MaterialTheme.colorScheme.primary

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // Technical Illustration Card
    VoltLabPanelCard(
      cornerRadius = 14.dp,
      containerColor = tokens.canvasBg,
      modifier = Modifier.fillMaxWidth().height(188.dp),
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        OnboardingCanvasArtwork(
          kind = page.artworkKind,
          primary = primary,
          gridColor = tokens.canvasGridMinor,
          strokeColor = tokens.textPrimary,
          mutedColor = tokens.textSecondary,
          modifier = Modifier.fillMaxSize(),
        )
        Surface(
          shape = RoundedCornerShape(7.dp),
          color = tokens.surfaceCard.copy(alpha = 0.92f),
          border = BorderStroke(1.dp, tokens.borderSubtle),
          modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(page.icon, contentDescription = null, tint = primary, modifier = Modifier.size(14.dp))
            Text(page.eyebrow, style = MaterialTheme.typography.labelSmall, color = primary)
          }
        }
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = page.title,
        style = MaterialTheme.typography.displayMedium,
        color = tokens.textPrimary,
      )
      Text(
        text = page.description,
        style = MaterialTheme.typography.bodyLarge,
        color = tokens.textSecondary,
      )
    }

    VoltLabPanelCard(
      cornerRadius = 12.dp,
      containerColor = tokens.surfaceCard,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        page.highlights.forEach { bullet ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Box(
              modifier =
                Modifier
                  .padding(top = 2.dp)
                  .size(18.dp)
                  .clip(CircleShape)
                  .background(tokens.accentSoftFill)
                  .border(1.dp, primary.copy(alpha = 0.35f), CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              Icon(Icons.Rounded.Check, contentDescription = null, tint = primary, modifier = Modifier.size(11.dp))
            }
            Text(
              text = bullet,
              style = MaterialTheme.typography.bodyMedium,
              color = tokens.textPrimary,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun OnboardingPreferencesPage(
  preferences: EditorPreferences,
  onSelectTheme: (ThemeMode) -> Unit,
  onSelectAccentPreset: (String) -> Unit,
  onSelectFontFamily: (String) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val curatedFontIds = remember {
    listOf("plus_jakarta_sans", "space_grotesk", "inter", "ibm_plex_sans", "jetbrains_mono", "merriweather")
  }
  val curatedFonts = remember { curatedFontIds.map { FontCatalog.find(it) } }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(strings["settings_cat_appearance"].uppercase(strings.language.locale), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
      Text(strings["onboarding_page6_title"], style = MaterialTheme.typography.displayMedium, color = tokens.textPrimary)
      Text(
        text = strings["onboarding_page6_sub"],
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.textSecondary,
      )
    }

    // Theme Selection
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(strings["settings_app_theme"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        VoltLabSegmentedControl(
          items = ThemeMode.entries,
          selected = preferences.themeMode,
          labelProvider = { strings.themeMode(it) },
          tagProvider = { "onboarding_theme_${it.name}" },
          onSelect = onSelectTheme,
        )
        Text(
          text =
            when (preferences.themeMode) {
              ThemeMode.SYSTEM -> strings["onboarding_theme_desc_system"]
              ThemeMode.LIGHT -> strings["onboarding_theme_desc_light"]
              ThemeMode.DARK -> strings["onboarding_theme_desc_dark"]
              ThemeMode.AMOLED -> strings["onboarding_theme_desc_amoled"]
            },
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
      }
    }

    // Accent Color Selection
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Rounded.ColorLens, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
          Text(strings["settings_accent_presets"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        }
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(vertical = 2.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          items(AccentPresets.all, key = { it.id }) { preset ->
            val selected = preferences.customAccentHex == null && preferences.accentPresetId == preset.id
            val rawSwatch = Color(preset.primaryHex)
            val displaySwatch =
              if (preset.id == AccentPresets.Monochrome.id) rawSwatch.adaptiveAccentFor(tokens.isLight)
              else rawSwatch
            Box(
              modifier =
                Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .clickable { onSelectAccentPreset(preset.id) }
                  .testTag("onboarding_accent_${preset.id}"),
              contentAlignment = Alignment.Center,
            ) {
              Box(
                modifier =
                  Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(displaySwatch)
                    .border(
                      width = if (selected) 2.5.dp else 1.2.dp,
                      color = if (selected) tokens.textPrimary else tokens.borderStrong,
                      shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
              ) {
                if (selected) {
                  Icon(
                    Icons.Rounded.Check,
                    contentDescription = strings.accentPresetName(preset.id, preset.name),
                    tint = displaySwatch.contrastingContentColor(),
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      }
    }

    // Typography Selection
    VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Rounded.TextFields, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
          Text(strings["settings_font_family"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        }
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("onboarding_font_row"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          curatedFonts.forEach { fontDef ->
            VoltLabFilterChip(
              selected = preferences.fontFamilyId == fontDef.id,
              label = fontDef.name,
              onClick = { onSelectFontFamily(fontDef.id) },
              modifier = Modifier.testTag("onboarding_font_${fontDef.id}"),
            )
          }
        }
        Surface(
          color = tokens.canvasBg,
          border = BorderStroke(1.dp, tokens.borderSubtle),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = strings.format("font_active_preview", FontCatalog.find(preferences.fontFamilyId).name),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = strings["font_preview_headline"],
              style = MaterialTheme.typography.bodyMedium,
              color = tokens.textPrimary,
            )
          }
        }
      }
    }
    Text(
      text = strings["onboarding_ready_note"],
      style = MaterialTheme.typography.bodySmall,
      color = tokens.textSecondary,
    )
    Spacer(Modifier.height(8.dp))
  }
}

@Composable
private fun OnboardingCanvasArtwork(
  kind: Int,
  primary: Color,
  gridColor: Color,
  strokeColor: Color,
  mutedColor: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    // Engineering grid backdrop
    val step = 28f
    var gx = step
    while (gx < size.width) {
      drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
      gx += step
    }
    var gy = step
    while (gy < size.height) {
      drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
      gy += step
    }

    val cx = size.width * 0.5f
    val cy = size.height * 0.56f

    when (kind) {
      0 -> {
        // Closed schematic loop: source -> resistor -> LED
        val left = cx - 150f
        val right = cx + 150f
        val top = cy - 48f
        val bot = cy + 56f
        val loopPath = Path().apply {
          moveTo(left, cy)
          lineTo(left, top)
          lineTo(cx - 48f, top)
          moveTo(cx + 48f, top)
          lineTo(right, top)
          lineTo(right, cy - 20f)
          moveTo(right, cy + 20f)
          lineTo(right, bot)
          lineTo(left, bot)
          lineTo(left, cy + 22f)
        }
        drawPath(loopPath, strokeColor.copy(alpha = 0.7f), style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // Battery symbol
        drawLine(primary, Offset(left - 22f, cy - 10f), Offset(left + 22f, cy - 10f), strokeWidth = 4.5f, cap = StrokeCap.Round)
        drawLine(strokeColor, Offset(left - 12f, cy + 8f), Offset(left + 12f, cy + 8f), strokeWidth = 3.5f, cap = StrokeCap.Round)
        // Resistor box
        drawRoundRect(
          color = primary.copy(alpha = 0.16f),
          topLeft = Offset(cx - 48f, top - 16f),
          size = Size(96f, 32f),
          cornerRadius = CornerRadius(6f, 6f),
        )
        drawRoundRect(
          color = primary,
          topLeft = Offset(cx - 48f, top - 16f),
          size = Size(96f, 32f),
          cornerRadius = CornerRadius(6f, 6f),
          style = Stroke(width = 3f),
        )
        // LED circle glow
        drawCircle(SuccessGreenColor.copy(alpha = 0.25f), radius = 26f, center = Offset(right, cy))
        drawCircle(SuccessGreenColor, radius = 14f, center = Offset(right, cy), style = Stroke(width = 3f))
      }

      1 -> {
        // Nodal voltage bars + current vectors
        val barWidth = 46f
        val heights = listOf(0.82f, 0.54f, 0.34f, 0.18f)
        val colors = listOf(primary, ActiveCurrentColor, SuccessGreenColor, WarningAmberColor)
        heights.forEachIndexed { idx, frac ->
          val bx = cx - 135f + idx * 78f
          val bh = 120f * frac
          val by = cy + 62f - bh
          drawRoundRect(
            color = colors[idx].copy(alpha = 0.22f),
            topLeft = Offset(bx, by),
            size = Size(barWidth, bh),
            cornerRadius = CornerRadius(8f, 8f),
          )
          drawRoundRect(
            color = colors[idx],
            topLeft = Offset(bx, by),
            size = Size(barWidth, bh),
            cornerRadius = CornerRadius(8f, 8f),
            style = Stroke(width = 2.5f),
          )
        }
      }

      2 -> {
        // Dual oscilloscope traces + trigger line
        val trigY = cy - 12f
        drawLine(WarningAmberColor.copy(alpha = 0.55f), Offset(28f, trigY), Offset(size.width - 28f, trigY), strokeWidth = 2f)
        val path1 = Path()
        val path2 = Path()
        val startX = 36f
        val width = size.width - 72f
        for (i in 0..80) {
          val t = i / 80f
          val x = startX + width * t
          val y1 = cy - sin(t * 4.0 * PI).toFloat() * 44f
          val y2 = cy + (if (sin(t * 4.0 * PI) >= 0) -26f else 26f)
          if (i == 0) {
            path1.moveTo(x, y1)
            path2.moveTo(x, y2)
          } else {
            path1.lineTo(x, y1)
            path2.lineTo(x, y2)
          }
        }
        drawPath(path2, WarningAmberColor.copy(alpha = 0.85f), style = Stroke(width = 3f, cap = StrokeCap.Round))
        drawPath(path1, primary, style = Stroke(width = 3.8f, cap = StrokeCap.Round))
      }

      3 -> {
        // 5-level stepped mastery ladder
        for (i in 0..4) {
          val bx = cx - 155f + i * 64f
          val bh = 28f + i * 18f
          val by = cy + 62f - bh
          val active = i <= 2
          drawRoundRect(
            color = if (active) primary.copy(alpha = 0.22f) else mutedColor.copy(alpha = 0.14f),
            topLeft = Offset(bx, by),
            size = Size(50f, bh),
            cornerRadius = CornerRadius(7f, 7f),
          )
          drawRoundRect(
            color = if (active) primary else mutedColor.copy(alpha = 0.45f),
            topLeft = Offset(bx, by),
            size = Size(50f, bh),
            cornerRadius = CornerRadius(7f, 7f),
            style = Stroke(width = 2.4f),
          )
        }
      }

      else -> {
        // Fault -> Repaired split diagnostic bridge
        val yLine = cy + 8f
        drawLine(WarningAmberColor, Offset(cx - 160f, yLine), Offset(cx - 24f, yLine), strokeWidth = 4f, cap = StrokeCap.Round)
        drawCircle(WarningAmberColor, radius = 12f, center = Offset(cx - 24f, yLine), style = Stroke(width = 3f))
        drawLine(SuccessGreenColor, Offset(cx + 24f, yLine), Offset(cx + 160f, yLine), strokeWidth = 4f, cap = StrokeCap.Round)
        drawCircle(SuccessGreenColor, radius = 12f, center = Offset(cx + 24f, yLine))
      }
    }
  }
}
