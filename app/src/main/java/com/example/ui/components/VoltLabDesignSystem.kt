package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.i18n.LocalStrings
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens

val VoltLabSentenceKeyboardOptions =
  KeyboardOptions(
    capitalization = KeyboardCapitalization.Sentences,
    autoCorrectEnabled = true,
    keyboardType = KeyboardType.Text,
    imeAction = ImeAction.Default,
  )

@Composable
fun VoltLabPanelCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  selected: Boolean = false,
  containerColor: Color = VoltLabThemeTokens.current.surfaceCard,
  cornerRadius: Dp = 12.dp,
  content: @Composable ColumnScope.() -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (onClick != null && pressed && tokens.animationsEnabled) 0.985f else 1f,
    animationSpec =
      if (tokens.animationsEnabled) {
        spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
      } else {
        tween(0)
      },
    label = "panel_press_scale",
  )
  val borderColor by animateColorAsState(
    targetValue = if (selected) MaterialTheme.colorScheme.primary else tokens.borderSubtle,
    animationSpec = tween(if (tokens.animationsEnabled) 160 else 0),
    label = "panel_border_color",
  )
  val shape = RoundedCornerShape(cornerRadius)
  Surface(
    modifier =
      modifier
        .scale(scale)
        .then(
          if (onClick != null) {
            Modifier.clip(shape).clickable(interactionSource = interactionSource, indication = androidx.compose.material3.ripple(), onClick = onClick)
          } else {
            Modifier
          }
        ),
    shape = shape,
    color = containerColor,
    border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    tonalElevation = 0.dp,
  ) {
    Column(content = content)
  }
}

@Composable
fun VoltLabSearchField(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  modifier: Modifier = Modifier,
  testTag: String? = null,
  keyboardOptions: KeyboardOptions = VoltLabSentenceKeyboardOptions,
) {
  val tokens = VoltLabThemeTokens.current
  val interactionSource = remember { MutableInteractionSource() }
  val focused by interactionSource.collectIsFocusedAsState()
  val borderColor by animateColorAsState(
    targetValue = if (focused) MaterialTheme.colorScheme.primary else tokens.borderSubtle,
    animationSpec = tween(if (tokens.animationsEnabled) 150 else 0),
    label = "search_focus_border",
  )
  val shape = RoundedCornerShape(10.dp)
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(shape)
        .background(tokens.surfaceCard)
        .border(if (focused) 1.5.dp else 1.dp, borderColor, shape)
        .padding(start = 12.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = Icons.Rounded.Search,
      contentDescription = null,
      tint = if (focused) MaterialTheme.colorScheme.primary else tokens.textSecondary,
      modifier = Modifier.size(18.dp),
    )
    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
      if (value.isEmpty()) {
        Text(
          text = placeholder,
          style = MaterialTheme.typography.bodyMedium,
          color = tokens.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        keyboardOptions = keyboardOptions,
        interactionSource = interactionSource,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier =
          Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
      )
    }
    val clearDur = if (tokens.animationsEnabled) 120 else 0
    AnimatedVisibility(
      visible = value.isNotEmpty(),
      enter = fadeIn(tween(clearDur)) + scaleIn(tween(clearDur), initialScale = 0.8f),
      exit = fadeOut(tween(clearDur)) + scaleOut(tween(clearDur), targetScale = 0.8f),
    ) {
      IconButton(
        onClick = { onValueChange("") },
      ) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = LocalStrings.current["cd_clear_search"],
          tint = tokens.textSecondary,
          modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}

@Composable
fun VoltLabFilterChip(
  selected: Boolean,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  leadingColor: Color? = null,
) {
  val tokens = VoltLabThemeTokens.current
  val dur = if (tokens.animationsEnabled) 140 else 0
  val bg by animateColorAsState(
    targetValue = if (selected) tokens.accentSoftFill else tokens.surfaceCard,
    animationSpec = tween(dur),
    label = "chip_bg",
  )
  val border by animateColorAsState(
    targetValue = if (selected) MaterialTheme.colorScheme.primary else tokens.borderSubtle,
    animationSpec = tween(dur),
    label = "chip_border",
  )
  val textCol by animateColorAsState(
    targetValue = if (selected) MaterialTheme.colorScheme.primary else tokens.textSecondary,
    animationSpec = tween(dur),
    label = "chip_text",
  )
  val chipInteraction = remember { MutableInteractionSource() }
  val pressed by chipInteraction.collectIsPressedAsState()
  val chipScale by animateFloatAsState(
    targetValue = if (pressed && tokens.animationsEnabled) 0.96f else 1f,
    animationSpec = tween(if (tokens.animationsEnabled) 90 else 0),
    label = "chip_press_scale",
  )
  Surface(
    onClick = onClick,
    interactionSource = chipInteraction,
    shape = RoundedCornerShape(8.dp),
    color = bg,
    border = BorderStroke(1.dp, border),
    modifier = modifier.scale(chipScale).heightIn(min = 36.dp).semantics { this.selected = selected },
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
      if (leadingColor != null) {
        Box(
          modifier =
            Modifier
              .size(7.dp)
              .clip(CircleShape)
              .background(if (selected) leadingColor else leadingColor.copy(alpha = 0.45f)),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = textCol,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun <T> VoltLabSegmentedControl(
  items: List<T>,
  selected: T,
  labelProvider: (T) -> String,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
  tagProvider: ((T) -> String)? = null,
) {
  val tokens = VoltLabThemeTokens.current
  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(10.dp))
        .background(tokens.surfaceMuted)
        .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp))
        .padding(3.dp),
    horizontalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    items.forEach { item ->
      key(item) {
        SegmentedControlItem(
          label = labelProvider(item),
          isSelected = item == selected,
          onClick = { onSelect(item) },
          tag = tagProvider?.invoke(item),
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun SegmentedControlItem(
  label: String,
  isSelected: Boolean,
  onClick: () -> Unit,
  tag: String?,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val dur = if (tokens.animationsEnabled) 160 else 0
  val bg by animateColorAsState(
    targetValue = if (isSelected) tokens.surfaceCard else Color.Transparent,
    animationSpec = tween(dur),
    label = "seg_bg",
  )
  val border by animateColorAsState(
    targetValue = if (isSelected) tokens.borderStrong else Color.Transparent,
    animationSpec = tween(dur),
    label = "seg_border",
  )
  val fg by animateColorAsState(
    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else tokens.textSecondary,
    animationSpec = tween(dur),
    label = "seg_fg",
  )
  Box(
    modifier =
      modifier
        .heightIn(min = 38.dp)
        .clip(RoundedCornerShape(7.dp))
        .background(bg)
        .border(1.dp, border, RoundedCornerShape(7.dp))
        .selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
        .then(if (tag != null) Modifier.testTag(tag) else Modifier)
        .padding(horizontal = 8.dp, vertical = 7.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
      color = fg,
      textAlign = TextAlign.Center,
      maxLines = 2,
      softWrap = true,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun VoltLabStatusPill(
  text: String,
  color: Color,
  pulsing: Boolean = false,
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val inf = rememberInfiniteTransition(label = "status_pulse")
  val animatedAlpha by inf.animateFloat(
    initialValue = 1f,
    targetValue = 0.28f,
    animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "dot_alpha",
  )
  val dotAlpha = if (pulsing && tokens.animationsEnabled) animatedAlpha else 1f

  val shape = RoundedCornerShape(8.dp)
  Surface(
    onClick = onClick ?: {},
    enabled = onClick != null,
    shape = shape,
    color = color.copy(alpha = 0.12f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
    modifier = modifier.heightIn(min = 32.dp),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = dotAlpha)),
      )
      Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun VoltLabToolbarIconButton(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  active: Boolean = false,
  tint: Color? = null,
  buttonSize: Dp = 40.dp,
  iconSize: Dp = 20.dp,
) {
  val tokens = VoltLabThemeTokens.current
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (enabled && pressed && tokens.animationsEnabled) 0.92f else 1f,
    animationSpec = tween(if (tokens.animationsEnabled) 90 else 0),
    label = "toolbar_icon_press_scale",
  )
  val targetTint =
    when {
      !enabled -> tokens.textSecondary.copy(alpha = 0.38f)
      tint != null -> tint
      active -> MaterialTheme.colorScheme.primary
      else -> tokens.textPrimary
    }
  val iconTint by animateColorAsState(
    targetValue = targetTint,
    animationSpec = tween(if (tokens.animationsEnabled) 140 else 0),
    label = "toolbar_icon_tint",
  )
  val bg by animateColorAsState(
    targetValue = if (active) tokens.accentSoftFill else Color.Transparent,
    animationSpec = tween(if (tokens.animationsEnabled) 140 else 0),
    label = "toolbar_icon_bg",
  )
  val border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else null
  Surface(
    onClick = onClick,
    enabled = enabled,
    interactionSource = interactionSource,
    shape = RoundedCornerShape(10.dp),
    color = bg,
    border = border,
    modifier = modifier.size(buttonSize).scale(scale),
  ) {
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = iconTint,
        modifier = Modifier.size(iconSize),
      )
    }
  }
}

@Composable
fun VoltLabPageHeader(
  icon: ImageVector,
  title: String,
  subtitle: String,
  modifier: Modifier = Modifier,
  iconTint: Color = MaterialTheme.colorScheme.primary,
  iconContainerBg: Color = VoltLabThemeTokens.current.accentSoftFill,
  iconBorderColor: Color = iconTint.copy(alpha = 0.4f),
  leading: (@Composable () -> Unit)? = null,
  trailing: (@Composable () -> Unit)? = null,
) {
  val tokens = VoltLabThemeTokens.current
  Row(
    modifier = modifier.fillMaxWidth().padding(top = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (leading != null) {
      leading()
    }
    Box(
      modifier =
        Modifier
          .size(40.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(iconContainerBg)
          .border(1.dp, iconBorderColor, RoundedCornerShape(10.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(21.dp),
      )
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = tokens.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (trailing != null) {
      trailing()
    }
  }
}

@Composable
fun VoltLabSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  trailing: String? = null,
) {
  val tokens = VoltLabThemeTokens.current
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelLarge,
      color = tokens.textSecondary,
    )
    if (trailing != null) {
      Text(
        text = trailing,
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textSecondary,
      )
    }
  }
}

@Composable
fun VoltLabMetricTile(
  label: String,
  value: String,
  valueColor: Color = MaterialTheme.colorScheme.primary,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(10.dp))
        .background(tokens.surfaceMuted)
        .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp))
        .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = tokens.textSecondary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = value,
      style = TabularMonoMedium,
      color = valueColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun VoltLabEmptyState(
  icon: ImageVector,
  title: String,
  subtitle: String,
  modifier: Modifier = Modifier,
  action: (@Composable () -> Unit)? = null,
) {
  val tokens = VoltLabThemeTokens.current
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      modifier =
        Modifier
          .size(56.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(tokens.surfaceCard)
          .border(1.dp, tokens.borderSubtle, RoundedCornerShape(14.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(28.dp),
      )
    }
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = tokens.textPrimary,
      textAlign = TextAlign.Center,
    )
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodySmall,
      color = tokens.textSecondary,
      textAlign = TextAlign.Center,
    )
    if (action != null) {
      Spacer(Modifier.height(2.dp))
      action()
    }
  }
}

@Composable
fun VoltLabDialog(
  onDismissRequest: () -> Unit,
  title: String,
  subtitle: String? = null,
  buttons: (@Composable RowScope.() -> Unit)? = null,
  onCloseClick: (() -> Unit)? = null,
  closeButtonTestTag: String? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  Dialog(
    onDismissRequest = onDismissRequest,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = tokens.surfaceCard,
      border = BorderStroke(1.dp, tokens.borderSubtle),
      tonalElevation = 0.dp,
      modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 460.dp),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleLarge,
              color = tokens.textPrimary,
            )
            if (subtitle != null) {
              Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
              )
            }
          }
          if (onCloseClick != null) {
            IconButton(
              onClick = onCloseClick,
              modifier = Modifier.then(if (closeButtonTestTag != null) Modifier.testTag(closeButtonTestTag) else Modifier),
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = s["common_close"],
                tint = tokens.textSecondary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
        Column(
          modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          content = content,
        )
        if (buttons != null) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
            content = buttons,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoltLabBottomSheet(
  onDismissRequest: () -> Unit,
  sheetGesturesEnabled: Boolean = true,
  dragHandle: (@Composable () -> Unit)? = {
    Box(
      modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier
            .size(width = 36.dp, height = 4.dp)
            .clip(CircleShape)
            .background(VoltLabThemeTokens.current.borderStrong),
      )
    }
  },
  content: @Composable ColumnScope.() -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val sheetState = rememberModalBottomSheetState(
    skipPartiallyExpanded = true,
    confirmValueChange = { targetValue -> sheetGesturesEnabled || targetValue != SheetValue.Hidden },
  )
  val blockSheetGesturesConnection = remember {
    object : NestedScrollConnection {
      override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        Offset(0f, available.y)

      override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        available
    }
  }
  ModalBottomSheet(
    onDismissRequest = onDismissRequest,
    sheetState = sheetState,
    modifier = Modifier.statusBarsPadding(),
    containerColor = tokens.surfaceCard,
    contentColor = tokens.textPrimary,
    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
    dragHandle = dragHandle,
    contentWindowInsets = { WindowInsets.navigationBars.union(WindowInsets.ime) },
    content = {
      if (sheetGesturesEnabled) {
        content()
      } else {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .nestedScroll(blockSheetGesturesConnection),
          content = content,
        )
      }
    },
  )
}

@Composable
fun VoltLabBulletRow(
  text: String,
  modifier: Modifier = Modifier,
  style: TextStyle = MaterialTheme.typography.bodySmall,
  color: Color = VoltLabThemeTokens.current.textSecondary,
  bulletColor: Color = MaterialTheme.colorScheme.primary,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Box(
      modifier = Modifier.width(12.dp),
      contentAlignment = Alignment.TopCenter,
    ) {
      Text(
        text = "•",
        style = style.copy(fontWeight = FontWeight.Bold),
        color = bulletColor,
      )
    }
    VoltLabRichMathText(
      text = text,
      style = style,
      color = color,
      modifier = Modifier.weight(1f),
    )
  }
}
