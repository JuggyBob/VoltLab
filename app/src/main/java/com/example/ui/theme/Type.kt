package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppFontDefinition
import com.example.model.FontCategory

val SpaceGroteskFontFamily = FontFamily(Font(R.font.space_grotesk, FontWeight.Normal))
val PlusJakartaSansFontFamily = FontFamily(Font(R.font.plus_jakarta_sans, FontWeight.Normal))
val JetBrainsMonoFontFamily = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))

object FontCatalog {
  val all: List<AppFontDefinition> =
    listOf(
      AppFontDefinition("plus_jakarta_sans", "Plus Jakarta Sans", FontCategory.SANS_SERIF, false, "Crisp geometric UI sans (default)"),
      AppFontDefinition("space_grotesk", "Space Grotesk", FontCategory.DISPLAY, false, "Technical engineering display sans"),
      AppFontDefinition("inter", "Inter", FontCategory.SANS_SERIF, false, "High-legibility screen interface font"),
      AppFontDefinition("poppins", "Poppins", FontCategory.SANS_SERIF, false, "Friendly geometric rounded curves"),
      AppFontDefinition("roboto", "Roboto", FontCategory.SANS_SERIF, false, "Clean Android system standard"),
      AppFontDefinition("roboto_condensed", "Roboto Condensed", FontCategory.SANS_SERIF, false, "Space-saving condensed technical sans"),
      AppFontDefinition("open_sans", "Open Sans", FontCategory.SANS_SERIF, false, "Neutral open humanist sans"),
      AppFontDefinition("lato", "Lato", FontCategory.SANS_SERIF, false, "Warm balanced semi-rounded sans"),
      AppFontDefinition("montserrat", "Montserrat", FontCategory.DISPLAY, false, "Bold architectural headline styling"),
      AppFontDefinition("nunito", "Nunito", FontCategory.SANS_SERIF, false, "Soft approachable classroom font"),
      AppFontDefinition("nunito_sans", "Nunito Sans", FontCategory.SANS_SERIF, false, "Clean balanced educational sans"),
      AppFontDefinition("source_sans_3", "Source Sans 3", FontCategory.SANS_SERIF, false, "Clear documentation and textbook sans"),
      AppFontDefinition("ibm_plex_sans", "IBM Plex Sans", FontCategory.SANS_SERIF, false, "Industrial scientific lab sans"),
      AppFontDefinition("ubuntu", "Ubuntu", FontCategory.SANS_SERIF, false, "Distinctive engineering workbench sans"),
      AppFontDefinition("dm_sans", "DM Sans", FontCategory.SANS_SERIF, false, "Low-contrast modern geometric sans"),
      AppFontDefinition("rubik", "Rubik", FontCategory.DISPLAY, false, "Slightly rounded technical display"),
      AppFontDefinition("merriweather", "Merriweather", FontCategory.SERIF, false, "Readable textbook serif"),
      AppFontDefinition("playfair_display", "Playfair Display", FontCategory.SERIF, false, "Editorial contrast serif"),
      AppFontDefinition("jetbrains_mono", "JetBrains Mono", FontCategory.MONOSPACE, true, "Tabular code & schematic monospace"),
      AppFontDefinition("source_code_pro", "Source Code Pro", FontCategory.MONOSPACE, true, "Precision monospace for measurements"),
      AppFontDefinition("ibm_plex_mono", "IBM Plex Mono", FontCategory.MONOSPACE, true, "Crisp engineering instrumentation mono"),
    )

  private val familyMap: Map<String, FontFamily> by lazy {
    mapOf(
      "plus_jakarta_sans" to PlusJakartaSansFontFamily,
      "space_grotesk" to SpaceGroteskFontFamily,
      "inter" to FontFamily(Font(R.font.inter, FontWeight.Normal)),
      "poppins" to FontFamily(Font(R.font.poppins, FontWeight.Normal)),
      "roboto" to FontFamily(Font(R.font.roboto, FontWeight.Normal)),
      "roboto_condensed" to FontFamily(Font(R.font.roboto_condensed, FontWeight.Normal)),
      "open_sans" to FontFamily(Font(R.font.open_sans, FontWeight.Normal)),
      "lato" to FontFamily(Font(R.font.lato, FontWeight.Normal)),
      "montserrat" to FontFamily(Font(R.font.montserrat, FontWeight.Normal)),
      "nunito" to FontFamily(Font(R.font.nunito, FontWeight.Normal)),
      "nunito_sans" to FontFamily(Font(R.font.nunito_sans, FontWeight.Normal)),
      "source_sans_3" to FontFamily(Font(R.font.source_sans_3, FontWeight.Normal)),
      "ibm_plex_sans" to FontFamily(Font(R.font.ibm_plex_sans, FontWeight.Normal)),
      "ubuntu" to FontFamily(Font(R.font.ubuntu, FontWeight.Normal)),
      "dm_sans" to FontFamily(Font(R.font.dm_sans, FontWeight.Normal)),
      "rubik" to FontFamily(Font(R.font.rubik, FontWeight.Normal)),
      "merriweather" to FontFamily(Font(R.font.merriweather, FontWeight.Normal)),
      "playfair_display" to FontFamily(Font(R.font.playfair_display, FontWeight.Normal)),
      "jetbrains_mono" to JetBrainsMonoFontFamily,
      "source_code_pro" to FontFamily(Font(R.font.source_code_pro, FontWeight.Normal)),
      "ibm_plex_mono" to FontFamily(Font(R.font.ibm_plex_mono, FontWeight.Normal)),
    )
  }

  fun find(id: String): AppFontDefinition = all.firstOrNull { it.id == id } ?: all.first()

  fun fontFamilyFor(id: String): FontFamily = familyMap[id] ?: PlusJakartaSansFontFamily

  fun monoFontFamilyFor(id: String): FontFamily {
    val def = find(id)
    return if (def.isMonospace) fontFamilyFor(id) else JetBrainsMonoFontFamily
  }
}

fun buildVoltLabTypography(
  fontId: String = "plus_jakarta_sans",
  scale: Float = 1.0f,
  isCjk: Boolean = false,
): Typography {
  val s = scale.coerceIn(0.85f, 1.35f)
  val uiFont = FontCatalog.fontFamilyFor(fontId)
  val headingFont =
    if (fontId == "plus_jakarta_sans") SpaceGroteskFontFamily else uiFont
  val monoFont = FontCatalog.monoFontFamilyFor(fontId)

  return Typography(
    displayLarge =
      TextStyle(
        fontFamily = headingFont,
        fontWeight = FontWeight.Bold,
        fontSize = (32f * s).sp,
        lineHeight = (38f * s).sp,
        letterSpacing = if (isCjk) 0.sp else (-0.5).sp,
      ),
    displayMedium =
      TextStyle(
        fontFamily = headingFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = (26f * s).sp,
        lineHeight = (32f * s).sp,
        letterSpacing = if (isCjk) 0.sp else (-0.3).sp,
      ),
    headlineLarge =
      TextStyle(
        fontFamily = headingFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = (22f * s).sp,
        lineHeight = (28f * s).sp,
        letterSpacing = if (isCjk) 0.sp else (-0.25).sp,
      ),
    headlineMedium =
      TextStyle(
        fontFamily = headingFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = (19f * s).sp,
        lineHeight = (24f * s).sp,
        letterSpacing = if (isCjk) 0.sp else (-0.15).sp,
      ),
    headlineSmall =
      TextStyle(
        fontFamily = headingFont,
        fontWeight = FontWeight.Medium,
        fontSize = (16f * s).sp,
        lineHeight = (22f * s).sp,
        letterSpacing = 0.sp,
      ),
    titleLarge =
      TextStyle(
        fontFamily = headingFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = (17f * s).sp,
        lineHeight = (22f * s).sp,
        letterSpacing = if (isCjk) 0.sp else (-0.1).sp,
      ),
    titleMedium =
      TextStyle(
        fontFamily = uiFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = (15f * s).sp,
        lineHeight = (20f * s).sp,
        letterSpacing = 0.sp,
      ),
    titleSmall =
      TextStyle(
        fontFamily = uiFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = (13.5f * s).sp,
        lineHeight = (18f * s).sp,
        letterSpacing = 0.sp,
      ),
    bodyLarge =
      TextStyle(
        fontFamily = uiFont,
        fontWeight = FontWeight.Normal,
        fontSize = (14.5f * s).sp,
        lineHeight = (21f * s).sp,
      ),
    bodyMedium =
      TextStyle(
        fontFamily = uiFont,
        fontWeight = FontWeight.Normal,
        fontSize = (13.5f * s).sp,
        lineHeight = (19f * s).sp,
      ),
    bodySmall =
      TextStyle(
        fontFamily = uiFont,
        fontWeight = FontWeight.Normal,
        fontSize = (12f * s).sp,
        lineHeight = (16f * s).sp,
      ),
    labelLarge =
      TextStyle(
        fontFamily = uiFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = (12.5f * s).sp,
        lineHeight = (16f * s).sp,
        letterSpacing = if (isCjk) 0.sp else 0.1.sp,
      ),
    labelMedium =
      TextStyle(
        fontFamily = monoFont,
        fontWeight = FontWeight.Medium,
        fontSize = (11.5f * s).sp,
        lineHeight = (15f * s).sp,
        fontFeatureSettings = "tnum",
      ),
    labelSmall =
      TextStyle(
        fontFamily = monoFont,
        fontWeight = FontWeight.Normal,
        fontSize = (10.5f * s).sp,
        lineHeight = (14f * s).sp,
        fontFeatureSettings = "tnum",
      ),
  )
}

val VoltLabTypography = buildVoltLabTypography()

val TabularMonoLarge =
  TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 16.sp,
    lineHeight = 20.sp,
    fontFeatureSettings = "tnum",
  )

val TabularMonoMedium =
  TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 13.sp,
    lineHeight = 17.sp,
    fontFeatureSettings = "tnum",
  )
