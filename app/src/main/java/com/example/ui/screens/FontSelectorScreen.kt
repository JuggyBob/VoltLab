package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.FontCategory
import com.example.model.FontScalePreset
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSearchField
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.theme.FontCatalog
import com.example.ui.theme.VoltLabThemeTokens

@Composable
fun FontSelectorScreen(
  selectedFontId: String,
  fontScalePreset: FontScalePreset,
  onSelectFont: (String) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  var query by rememberSaveable { mutableStateOf("") }
  var selectedCategory by rememberSaveable { mutableStateOf<FontCategory?>(null) }
  val listState = rememberLazyListState()

  val currentFont = remember(selectedFontId) { FontCatalog.find(selectedFontId) }
  val currentFamily = remember(selectedFontId) { FontCatalog.fontFamilyFor(selectedFontId) }

  val filtered =
    remember(query, selectedCategory, catalog, strings.language) {
      val loc = strings.language.locale
      val q = query.trim().lowercase(loc)
      FontCatalog.all.filter { f ->
        val locSub = catalog.fontSubtitle(f).lowercase(loc)
        val catOk = selectedCategory == null || f.category == selectedCategory
        val qOk = q.isEmpty() || f.name.lowercase(loc).contains(q) || f.subtitle.lowercase(loc).contains(q) || locSub.contains(q)
        catOk && qOk
      }
    }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Spacer(Modifier.height(4.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      VoltLabToolbarIconButton(
        icon = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = strings["font_back_to_appearance"],
        onClick = onNavigateBack,
        modifier = Modifier.testTag("font_picker_back_btn"),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(strings["font_picker_title"], style = MaterialTheme.typography.headlineMedium, color = tokens.textPrimary)
        Text(strings.format("font_picker_subtitle", FontCatalog.all.size, fontScalePreset.summary), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
      }
    }

    // Live Typography Preview Card
    VoltLabPanelCard(
      selected = true,
      containerColor = tokens.surfaceElevated,
      cornerRadius = 12.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Rounded.TextFields, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
          Text(
            text = strings.format("font_active_preview", currentFont.name),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Text(
          text = strings["font_preview_headline"],
          fontFamily = currentFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = (16f * fontScalePreset.multiplier).sp,
          color = tokens.textPrimary,
        )
        Text(
          text = catalog.fontPreviewSample(currentFont),
          fontFamily = currentFamily,
          fontSize = (13f * fontScalePreset.multiplier).sp,
          color = tokens.textSecondary,
        )
      }
    }

    VoltLabSearchField(
      value = query,
      onValueChange = { query = it },
      placeholder = strings.format("font_search_placeholder", FontCatalog.all.size),
      testTag = "font_search_input",
    )

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      VoltLabFilterChip(
        selected = selectedCategory == null,
        label = strings.format("common_all_count", FontCatalog.all.size),
        onClick = { selectedCategory = null },
      )
      FontCategory.entries.forEach { cat ->
        VoltLabFilterChip(
          selected = selectedCategory == cat,
          label = strings.fontCategory(cat),
          onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
        )
      }
    }

    LazyColumn(
      state = listState,
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(filtered, key = { it.id }) { fontDef ->
        val isSelected = fontDef.id == selectedFontId
        val previewFamily = remember(fontDef.id) { FontCatalog.fontFamilyFor(fontDef.id) }
        VoltLabPanelCard(
          onClick = { onSelectFont(fontDef.id) },
          selected = isSelected,
          cornerRadius = 11.dp,
          modifier = Modifier.fillMaxWidth().testTag("font_card_${fontDef.id}"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier =
                Modifier
                  .size(42.dp)
                  .clip(RoundedCornerShape(9.dp))
                  .background(if (isSelected) tokens.accentSoftFill else tokens.surfaceMuted)
                  .border(
                    1.dp,
                    if (isSelected) MaterialTheme.colorScheme.primary else tokens.borderSubtle,
                    RoundedCornerShape(9.dp),
                  ),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "Aa",
                fontFamily = previewFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else tokens.textPrimary,
              )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  text = fontDef.name,
                  fontFamily = previewFamily,
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 15.sp,
                  color = tokens.textPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Surface(
                  shape = RoundedCornerShape(5.dp),
                  color = tokens.surfaceMuted,
                  border = BorderStroke(1.dp, tokens.borderSubtle),
                ) {
                  Text(
                    text = strings.fontCategory(fontDef.category),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }
              }
              Text(
                text = catalog.fontSubtitle(fontDef),
                fontFamily = previewFamily,
                fontSize = 12.sp,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "V = 5.00 V  •  R = 4.7 kΩ  •  f = 1.59 kHz",
                fontFamily = previewFamily,
                fontSize = 11.5.sp,
                color = tokens.textPrimary.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (isSelected) {
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = strings["common_selected"],
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }
      }
    }
  }
}
