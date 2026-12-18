package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ai.data.AiPreferencesRepository
import com.example.ai.model.AiEndpointPreset
import com.example.ai.model.AiPermissionMode
import com.example.ai.model.AiProviderCatalog
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiResponseStyle
import com.example.ai.model.AiSettings
import com.example.ai.model.CustomAuthScheme
import com.example.ai.model.OpenAiTokenParamMode
import com.example.ai.network.AiConnectionTestResult
import com.example.ai.network.AiEndpointValidator
import com.example.ai.network.AiProviderException
import com.example.ai.network.AiProviderRouter
import com.example.ai.security.AiKeyVault
import com.example.ai.security.AiSecretRedactor
import com.example.i18n.LocalStrings
import com.example.model.UnitFormatter
import com.example.ui.components.VoltLabDialog
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.components.VoltLabSegmentedControl
import com.example.ui.components.VoltLabStatusPill
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import com.example.ui.theme.contrastingContentColor
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun AiToolsSettingsSubscreen(
  aiSettings: AiSettings,
  aiKeyVault: AiKeyVault,
  aiPreferencesRepository: AiPreferencesRepository,
  providerRouter: AiProviderRouter = remember { AiProviderRouter() },
  onBack: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val scope = rememberCoroutineScope()

  var vaultRevision by remember { mutableIntStateOf(0) }
  var keyMetadataMap by remember { mutableStateOf<Map<AiProviderId, com.example.ai.security.AiKeyMetadata>>(emptyMap()) }
  LaunchedEffect(vaultRevision) {
    keyMetadataMap = withContext(Dispatchers.IO) { aiKeyVault.getAllKeyMetadata() }
  }

  val activeProvider = aiSettings.activeProvider
  val descriptor = remember(activeProvider) { AiProviderCatalog.find(activeProvider) }
  val config = remember(aiSettings, activeProvider) { aiSettings.configFor(activeProvider) }
  val activeKeyMeta = keyMetadataMap[activeProvider]

  var keyDraft by remember(activeProvider) { mutableStateOf("") }
  var editingKey by remember(activeProvider) { mutableStateOf(false) }
  var showDraftKey by remember(activeProvider) { mutableStateOf(false) }

  var isRefreshingModels by remember(activeProvider) { mutableStateOf(false) }
  var modelError by remember(activeProvider) { mutableStateOf<String?>(null) }

  var isTesting by remember(activeProvider) { mutableStateOf(false) }
  var testResult by remember(activeProvider) { mutableStateOf<AiConnectionTestResult?>(null) }

  var customAdvancedExpanded by remember(activeProvider) { mutableStateOf(false) }
  var advancedTuningExpanded by remember { mutableStateOf(false) }
  var pendingPresetOverwrite by remember(activeProvider) { mutableStateOf<AiEndpointPreset?>(null) }

  val animDur = if (tokens.animationsEnabled) 180 else 0

  SettingsSubpageScaffold(
    title = strings["ai_settings_title"],
    subtitle = strings["ai_settings_subtitle"],
    onBack = onBack,
  ) {
    // 1. Single Horizontally Scrollable Provider Carousel
    VoltLabSectionHeader(
      title = strings["ai_settings_provider_section"],
      trailing = "${AiProviderCatalog.all.indexOfFirst { it.id == activeProvider } + 1}/${AiProviderCatalog.all.size}",
    )
    Text(
      text = strings["ai_settings_provider_desc"],
      style = MaterialTheme.typography.bodySmall,
      color = tokens.textSecondary,
    )

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      contentPadding = PaddingValues(vertical = 2.dp),
      modifier = Modifier.fillMaxWidth().testTag("ai_provider_carousel"),
    ) {
      items(AiProviderCatalog.all, key = { it.id.name }) { desc ->
        val selected = desc.id == activeProvider
        val hasKey = keyMetadataMap[desc.id]?.isConfigured == true
        val customConfig = if (desc.id == AiProviderId.CUSTOM) aiSettings.configFor(desc.id) else null
        val customUrl = customConfig?.baseUrlOverride?.trim().orEmpty()
        val customValidUrl =
          desc.id == AiProviderId.CUSTOM &&
            customUrl.isNotBlank() &&
            AiEndpointValidator.validateUrlSyntax(customUrl, allowHttpLocal = true).isSuccess
        val customLocalHost = customValidUrl && AiEndpointValidator.isLocalOrLanUrl(customUrl)
        val isReady = if (desc.id == AiProviderId.CUSTOM) customValidUrl && (hasKey || customLocalHost) else hasKey

        val cardBg by animateColorAsState(
          targetValue = if (selected) tokens.accentSoftFill else tokens.surfaceCard,
          animationSpec = tween(animDur),
          label = "provider_card_bg",
        )
        val borderColor by animateColorAsState(
          targetValue = if (selected) MaterialTheme.colorScheme.primary else tokens.borderSubtle,
          animationSpec = tween(animDur),
          label = "provider_card_border",
        )

        Surface(
          onClick = { scope.launch { aiPreferencesRepository.selectActiveProvider(desc.id) } },
          shape = RoundedCornerShape(12.dp),
          color = cardBg,
          border = BorderStroke(if (selected) 1.75.dp else 1.dp, borderColor),
          tonalElevation = 0.dp,
          modifier =
            Modifier
              .width(108.dp)
              .heightIn(min = 84.dp)
              .testTag("ai_provider_chip_${desc.id.name}"),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              AiProviderLogoBox(
                providerId = desc.id,
                selected = selected,
                size = 28.dp,
              )
              Box(
                modifier =
                  Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                      when {
                        isReady -> SuccessGreenColor
                        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        else -> tokens.borderStrong
                      }
                    ),
              )
            }
            Spacer(Modifier.height(8.dp))
            Text(
              text = desc.displayName,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
              color = if (selected) tokens.textPrimary else tokens.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    // 2. Cohesive Provider Configuration Card (Credentials + Endpoint + Model + Connection Test)
    VoltLabSectionHeader(title = "${descriptor.displayName} · ${strings["ai_settings_config_section"]}")
    VoltLabPanelCard(cornerRadius = 14.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Active Provider Summary & Readiness Badge
        val isCustom = activeProvider == AiProviderId.CUSTOM
        val activeUrlTrimmed = config.baseUrlOverride.trim()
        val validCustomUrl =
          isCustom &&
            activeUrlTrimmed.isNotBlank() &&
            AiEndpointValidator.validateUrlSyntax(activeUrlTrimmed, allowHttpLocal = true).isSuccess
        val isLocalCustom = validCustomUrl && AiEndpointValidator.isLocalOrLanUrl(activeUrlTrimmed)
        val hasStoredKey = activeKeyMeta?.isConfigured == true
        val isConfigured =
          if (isCustom) validCustomUrl && (hasStoredKey || isLocalCustom)
          else hasStoredKey
        val hasConnError = testResult?.success == false || !modelError.isNullOrBlank()
        val (statusLabel, statusColor) =
          when {
            hasConnError -> strings["ai_status_error"] to ErrorRedColor
            testResult?.success == true || isConfigured -> strings["ai_status_configured"] to SuccessGreenColor
            else -> strings["ai_status_unconfigured"] to WarningAmberColor
          }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          AiProviderLogoBox(providerId = activeProvider, selected = true, size = 38.dp)
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(descriptor.displayName, style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
            Text(
              text = aiSettings.resolvedBaseUrl(activeProvider).ifBlank { strings["ai_settings_custom_base_url"] },
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          VoltLabStatusPill(
            text = statusLabel,
            color = statusColor,
            modifier = Modifier.testTag("ai_provider_status_pill"),
          )
        }

        HorizontalDivider(color = tokens.borderSubtle)

        // Credentials / API Key
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (activeKeyMeta?.isConfigured == true) SuccessGreenColor.copy(alpha = 0.14f) else tokens.surfaceMuted)
                .border(
                  1.dp,
                  if (activeKeyMeta?.isConfigured == true) SuccessGreenColor.copy(alpha = 0.4f) else tokens.borderSubtle,
                  RoundedCornerShape(8.dp),
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              Icons.Rounded.Security,
              contentDescription = null,
              tint = if (activeKeyMeta?.isConfigured == true) SuccessGreenColor else tokens.textSecondary,
              modifier = Modifier.size(18.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(strings["ai_settings_api_key"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            Text(
              text =
                if (activeKeyMeta?.isConfigured == true) {
                  "${strings["ai_settings_key_stored"]} (${activeKeyMeta.maskedPreview})"
                } else {
                  if (isCustom) strings["ai_settings_key_optional_custom"]
                  else strings["ai_settings_key_not_set"]
                },
              style = MaterialTheme.typography.bodySmall,
              color = if (activeKeyMeta?.isConfigured == true) SuccessGreenColor else tokens.textSecondary,
              modifier = Modifier.testTag("ai_key_status_text"),
            )
          }
          if (activeKeyMeta?.isConfigured == true) {
            IconButton(
              onClick = {
                scope.launch {
                  withContext(Dispatchers.IO) { aiKeyVault.deleteApiKey(activeProvider) }
                  vaultRevision++
                  testResult = null
                }
              },
              modifier = Modifier.testTag("ai_delete_key_btn"),
            ) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = strings["ai_settings_delete_key"], tint = ErrorRedColor)
            }
          }
          OutlinedButton(
            onClick = {
              keyDraft = ""
              showDraftKey = false
              editingKey = !editingKey
            },
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(9.dp),
            border = BorderStroke(1.dp, tokens.borderStrong),
            modifier = Modifier.heightIn(min = 40.dp).testTag("ai_set_key_btn"),
          ) {
            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(if (activeKeyMeta?.isConfigured == true) strings["ai_settings_replace_key"] else strings["ai_settings_enter_key"])
          }
        }

        AnimatedVisibility(
          visible = editingKey,
          enter = fadeIn(tween(animDur)) + expandVertically(tween(animDur)),
          exit = fadeOut(tween(animDur)) + shrinkVertically(tween(animDur)),
        ) {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.surfaceMuted)
                .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = keyDraft,
              onValueChange = { keyDraft = it },
              label = { Text(strings["ai_settings_api_key"]) },
              placeholder = { Text(descriptor.keyPlaceholder) },
              singleLine = true,
              visualTransformation = if (showDraftKey) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(onClick = { showDraftKey = !showDraftKey }) {
                  Icon(
                    if (showDraftKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = null,
                  )
                }
              },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().testTag("ai_key_input_field"),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              TextButton(onClick = { editingKey = false; keyDraft = "" }) {
                Text(strings["common_cancel"])
              }
              Spacer(Modifier.width(8.dp))
              Button(
                onClick = {
                  val toSave = keyDraft.trim()
                  if (toSave.isEmpty()) return@Button
                  scope.launch {
                    val saved = withContext(Dispatchers.IO) { aiKeyVault.saveApiKey(activeProvider, toSave) }
                    keyDraft = ""
                    showDraftKey = false
                    editingKey = false
                    vaultRevision++
                    testResult =
                      if (!saved) AiConnectionTestResult(false, strings["ai_settings_keystore_error"])
                      else null
                  }
                },
                enabled = keyDraft.trim().isNotEmpty(),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.testTag("ai_save_key_btn"),
              ) {
                Text(strings["common_save"])
              }
            }
          }
        }

        // Provider-specific regional endpoint presets (xAI, MiniMax, Alibaba Cloud)
        if (descriptor.endpointPresets.isNotEmpty()) {
          HorizontalDivider(color = tokens.borderSubtle)
          Text(strings["ai_settings_endpoint_region"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            items(descriptor.endpointPresets, key = { it.id }) { preset ->
              val overrideTrim = config.baseUrlOverride.trim().trimEnd('/')
              val selected =
                if (overrideTrim.isNotBlank()) {
                  overrideTrim.equals(preset.baseUrl.trimEnd('/'), ignoreCase = true)
                } else {
                  config.endpointPresetId == preset.id ||
                    (config.endpointPresetId.isBlank() && preset == descriptor.endpointPresets.first())
                }
              VoltLabFilterChip(
                selected = selected,
                label = strings[preset.labelKey],
                onClick = {
                  val hasCustomOverride =
                    overrideTrim.isNotBlank() &&
                      descriptor.endpointPresets.none { it.baseUrl.trimEnd('/').equals(overrideTrim, ignoreCase = true) }
                  if (hasCustomOverride) {
                    pendingPresetOverwrite = preset
                  } else {
                    scope.launch {
                      aiPreferencesRepository.updateProviderConfig(activeProvider) {
                        it.copy(endpointPresetId = preset.id, baseUrlOverride = preset.baseUrl)
                      }
                    }
                  }
                },
                modifier = Modifier.testTag("ai_region_chip_${preset.id}"),
              )
            }
          }
        }

        // Custom OpenAI-Compatible Endpoint Configuration
        if (isCustom) {
          var customUrlDraft by remember(activeProvider) { mutableStateOf(config.baseUrlOverride) }
          var pendingUrlSync by remember(activeProvider) { mutableStateOf<String?>(null) }
          LaunchedEffect(activeProvider, config.baseUrlOverride) {
            if (pendingUrlSync == config.baseUrlOverride) pendingUrlSync = null
            else if (pendingUrlSync == null && config.baseUrlOverride != customUrlDraft) customUrlDraft = config.baseUrlOverride
          }
          var customPathDraft by remember(activeProvider) { mutableStateOf(config.customChatPath) }
          var pendingPathSync by remember(activeProvider) { mutableStateOf<String?>(null) }
          LaunchedEffect(activeProvider, config.customChatPath) {
            if (pendingPathSync == config.customChatPath) pendingPathSync = null
            else if (pendingPathSync == null && config.customChatPath != customPathDraft) customPathDraft = config.customChatPath
          }

          val urlTrimmed = customUrlDraft.trim()
          val urlValid =
            urlTrimmed.isNotEmpty() &&
              AiEndpointValidator.validateUrlSyntax(urlTrimmed, allowHttpLocal = true).isSuccess
          val urlInvalid = urlTrimmed.isNotEmpty() && !urlValid
          val urlIsHttpLocal = urlValid && urlTrimmed.startsWith("http://", ignoreCase = true)

          HorizontalDivider(color = tokens.borderSubtle)
          OutlinedTextField(
            value = customUrlDraft,
            onValueChange = { url ->
              customUrlDraft = url
              val clean = url.trim()
              if (clean.isEmpty() || AiEndpointValidator.validateUrlSyntax(clean, allowHttpLocal = true).isSuccess) {
                pendingUrlSync = clean
                scope.launch {
                  aiPreferencesRepository.updateProviderConfig(AiProviderId.CUSTOM) { it.copy(baseUrlOverride = clean) }
                }
              }
            },
            label = { Text(strings["ai_settings_custom_base_url"]) },
            placeholder = { Text("https://api.example.com/v1") },
            isError = urlInvalid,
            supportingText =
              when {
                urlInvalid -> ({ Text(strings["ai_endpoint_invalid"]) })
                urlIsHttpLocal -> ({ Text(strings["ai_endpoint_http_warning"], color = WarningAmberColor) })
                else -> null
              },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().testTag("ai_custom_base_url"),
          )
          OutlinedTextField(
            value = customPathDraft,
            onValueChange = { path ->
              customPathDraft = path
              val trimmed = path.trim()
              if (trimmed.none { it.isWhitespace() || it.isISOControl() }) {
                val normalized =
                  if (trimmed.isEmpty()) "" else if (trimmed.startsWith("/")) trimmed else "/$trimmed"
                pendingPathSync = normalized
                scope.launch {
                  aiPreferencesRepository.updateProviderConfig(AiProviderId.CUSTOM) { it.copy(customChatPath = normalized) }
                }
              }
            },
            label = { Text(strings["ai_settings_custom_chat_path"]) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().testTag("ai_custom_chat_path"),
          )

          // Expandable Custom Endpoint Capabilities & Auth Header
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(tokens.surfaceMuted)
                .border(1.dp, tokens.borderSubtle, RoundedCornerShape(9.dp))
                .clickable { customAdvancedExpanded = !customAdvancedExpanded }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(strings["ai_settings_custom_endpoint_opts"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
            Icon(
              if (customAdvancedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
              contentDescription = null,
              tint = tokens.textSecondary,
            )
          }

          AnimatedVisibility(
            visible = customAdvancedExpanded,
            enter = fadeIn(tween(animDur)) + expandVertically(tween(animDur)),
            exit = fadeOut(tween(animDur)) + shrinkVertically(tween(animDur)),
          ) {
            Column(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .background(tokens.surfaceMuted)
                  .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp))
                  .padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(strings["ai_settings_custom_auth_scheme"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CustomAuthScheme.entries, key = { it.name }) { scheme ->
                  VoltLabFilterChip(
                    selected = config.customAuthScheme == scheme,
                    label = scheme.name.replace('_', ' '),
                    onClick = {
                      scope.launch {
                        aiPreferencesRepository.updateProviderConfig(AiProviderId.CUSTOM) { it.copy(customAuthScheme = scheme) }
                      }
                    },
                  )
                }
              }
              if (config.customAuthScheme == CustomAuthScheme.CUSTOM_HEADER) {
                var customHeaderDraft by remember(activeProvider) { mutableStateOf(config.customAuthHeaderName) }
                var pendingHeaderSync by remember(activeProvider) { mutableStateOf<String?>(null) }
                LaunchedEffect(activeProvider, config.customAuthHeaderName) {
                  if (pendingHeaderSync == config.customAuthHeaderName) pendingHeaderSync = null
                  else if (pendingHeaderSync == null && config.customAuthHeaderName != customHeaderDraft) customHeaderDraft = config.customAuthHeaderName
                }
                val headerTrimmed = customHeaderDraft.trim()
                val headerInvalid = headerTrimmed.isNotEmpty() && !AiEndpointValidator.isValidHeaderName(headerTrimmed)
                OutlinedTextField(
                  value = customHeaderDraft,
                  onValueChange = { hdr ->
                    customHeaderDraft = hdr
                    val clean = hdr.trim()
                    if (clean.isEmpty() || AiEndpointValidator.isValidHeaderName(clean)) {
                      pendingHeaderSync = clean
                      scope.launch {
                        aiPreferencesRepository.updateProviderConfig(AiProviderId.CUSTOM) { it.copy(customAuthHeaderName = clean) }
                      }
                    }
                  },
                  label = { Text(strings["ai_settings_custom_header_name"]) },
                  isError = headerInvalid,
                  supportingText = if (headerInvalid) ({ Text(strings["ai_custom_header_invalid"]) }) else null,
                  singleLine = true,
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.fillMaxWidth().testTag("ai_custom_header_name"),
                )
              }
              Text(strings["ai_settings_token_param_mode"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
              VoltLabSegmentedControl(
                items = OpenAiTokenParamMode.entries,
                selected = config.customTokenParamMode,
                labelProvider = { m ->
                  when (m) {
                    OpenAiTokenParamMode.AUTO -> strings["ai_token_mode_auto"]
                    OpenAiTokenParamMode.MAX_TOKENS -> "max_tokens"
                    OpenAiTokenParamMode.MAX_COMPLETION_TOKENS -> "max_completion"
                  }
                },
                onSelect = { m ->
                  scope.launch {
                    aiPreferencesRepository.updateProviderConfig(AiProviderId.CUSTOM) { it.copy(customTokenParamMode = m) }
                  }
                },
              )
              AiSwitchRow(
                title = strings["ai_settings_custom_supports_tools"],
                checked = config.customSupportsTools,
                onCheckedChange = { v ->
                  scope.launch { aiPreferencesRepository.updateProviderConfig(AiProviderId.CUSTOM) { it.copy(customSupportsTools = v) } }
                },
              )
              AiSwitchRow(
                title = strings["ai_settings_custom_supports_streaming"],
                checked = config.customSupportsStreaming,
                onCheckedChange = { v ->
                  scope.launch { aiPreferencesRepository.updateProviderConfig(AiProviderId.CUSTOM) { it.copy(customSupportsStreaming = v) } }
                },
              )
            }
          }
        }

        HorizontalDivider(color = tokens.borderSubtle)

        val modelSaveGen = remember(activeProvider) { AtomicInteger(0) }
        val modelSaveMutex = remember(activeProvider) { Mutex() }
        var modelSaveJob by remember(activeProvider) { mutableStateOf<Job?>(null) }
        var completedModelSaveGen by remember(activeProvider) { mutableIntStateOf(0) }
        var modelDraft by remember(activeProvider) { mutableStateOf(config.selectedModelId) }
        var pendingModelSync by remember(activeProvider) { mutableStateOf<String?>(null) }
        val persistModelId: (String) -> Unit = { target ->
          val provider = activeProvider
          val clean = target.trim()
          val gen = modelSaveGen.incrementAndGet()
          modelSaveJob?.cancel()
          pendingModelSync = clean
          modelSaveJob =
            scope.launch {
              modelSaveMutex.withLock {
                if (gen != modelSaveGen.get()) return@withLock
                aiPreferencesRepository.updateProviderConfig(provider) { cfg ->
                  if (gen != modelSaveGen.get()) cfg else cfg.copy(selectedModelId = clean)
                }
                if (gen == modelSaveGen.get()) {
                  completedModelSaveGen = gen
                }
              }
            }
        }
        LaunchedEffect(activeProvider, config.selectedModelId, completedModelSaveGen) {
          val pending = pendingModelSync
          if (pending != null) {
            if (config.selectedModelId == pending && completedModelSaveGen == modelSaveGen.get()) {
              pendingModelSync = null
            }
          } else if (config.selectedModelId != modelDraft) {
            modelDraft = config.selectedModelId
          }
        }

        // Model Input, Reset-to-Default, Discovery & Curated + Discovered Chip Strips
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = modelDraft,
            onValueChange = { mid ->
              modelDraft = mid
              persistModelId(mid)
            },
            label = { Text(strings["ai_settings_model_id"]) },
            placeholder = { Text(descriptor.defaultModelId.ifBlank { "model-id" }) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f).testTag("ai_model_id_input"),
          )
          if (descriptor.defaultModelId.isNotBlank()) {
            val canReset = modelDraft.trim() != descriptor.defaultModelId
            Surface(
              onClick = {
                modelDraft = descriptor.defaultModelId
                persistModelId(descriptor.defaultModelId)
              },
              enabled = canReset,
              shape = RoundedCornerShape(10.dp),
              color = if (canReset) tokens.surfaceMuted else tokens.surfaceMuted.copy(alpha = 0.55f),
              border = BorderStroke(1.dp, if (canReset) tokens.borderStrong else tokens.borderSubtle),
              tonalElevation = 0.dp,
              modifier =
                Modifier
                  .padding(top = 8.dp)
                  .size(56.dp)
                  .testTag("ai_reset_model_btn"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.Undo,
                  contentDescription = strings["ai_settings_reset_model"],
                  tint = if (canReset) tokens.textPrimary else tokens.textSecondary.copy(alpha = 0.45f),
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
          if (descriptor.supportsModelDiscovery) {
            Surface(
              onClick = {
                scope.launch {
                  isRefreshingModels = true
                  modelError = null
                  val apiKey = withContext(Dispatchers.IO) { aiKeyVault.getApiKey(activeProvider) }
                  try {
                    val models = providerRouter.fetchModels(activeProvider, aiSettings, apiKey)
                    aiPreferencesRepository.updateProviderConfig(activeProvider) {
                      it.copy(
                        discoveredModels = models,
                        lastModelRefreshMillis = System.currentTimeMillis(),
                      )
                    }
                  } catch (e: CancellationException) {
                    throw e
                  } catch (e: AiProviderException) {
                    modelError =
                      if (e.httpStatus == 404 || e.httpStatus == 405) {
                        strings["ai_models_discovery_unavailable"]
                      } else {
                        AiSecretRedactor.redact(e.message, listOfNotNull(apiKey))
                      }
                  } catch (e: Exception) {
                    modelError = AiSecretRedactor.redact(e.message ?: "Failed to fetch models", listOfNotNull(apiKey))
                  } finally {
                    isRefreshingModels = false
                  }
                }
              },
              enabled = !isRefreshingModels,
              shape = RoundedCornerShape(10.dp),
              color = tokens.surfaceMuted,
              border = BorderStroke(1.dp, tokens.borderStrong),
              tonalElevation = 0.dp,
              modifier =
                Modifier
                  .padding(top = 8.dp)
                  .size(56.dp)
                  .testTag("ai_refresh_models_btn"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                if (isRefreshingModels) {
                  CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                  Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = strings["ai_settings_refresh_models"],
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }
          }
        }

        if (modelError != null) {
          Text(modelError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = ErrorRedColor)
        }

        if (descriptor.curatedModels.isNotEmpty()) {
          Text(
            text = strings["ai_models_recommended_label"],
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
          )
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("ai_recommended_models_row"),
          ) {
            items(descriptor.curatedModels, key = { "cur_${it.id}" }) { m ->
              val selected = aiSettings.resolvedModelId(activeProvider) == m.id
              VoltLabFilterChip(
                selected = selected,
                label = m.displayName,
                onClick = {
                  modelDraft = m.id
                  persistModelId(m.id)
                },
                modifier = Modifier.testTag("ai_model_chip_${m.id}"),
              )
            }
          }
        }

        val discoveredExtra =
          remember(config.discoveredModels, descriptor.curatedModels) {
            val curatedIds = descriptor.curatedModels.map { it.id }.toSet()
            config.discoveredModels.filterNot { it.id in curatedIds }.take(18)
          }
        if (discoveredExtra.isNotEmpty()) {
          Text(
            text = strings["ai_models_discovered_label"],
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
          )
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("ai_discovered_models_row"),
          ) {
            items(discoveredExtra, key = { "disc_${it.id}" }) { m ->
              val selected = aiSettings.resolvedModelId(activeProvider) == m.id
              VoltLabFilterChip(
                selected = selected,
                label = m.displayName,
                onClick = {
                  modelDraft = m.id
                  persistModelId(m.id)
                },
                modifier = Modifier.testTag("ai_model_chip_${m.id}"),
              )
            }
          }
        }

        // Connection Test Action + Status Banner
        Button(
          onClick = {
            scope.launch {
              isTesting = true
              testResult = null
              var apiKey: String? = null
              try {
                apiKey = withContext(Dispatchers.IO) { aiKeyVault.getApiKey(activeProvider) }
                testResult = providerRouter.testConnection(activeProvider, aiSettings, apiKey)
              } catch (e: CancellationException) {
                throw e
              } catch (e: Exception) {
                testResult =
                  AiConnectionTestResult(
                    false,
                    AiSecretRedactor.redact(e.message ?: "Connection test failed", listOfNotNull(apiKey)),
                  )
              } finally {
                isTesting = false
              }
            }
          },
          enabled = !isTesting,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.primary.contrastingContentColor(),
            ),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("ai_test_connection_btn"),
        ) {
          if (isTesting) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.primary.contrastingContentColor(),
            )
            Spacer(Modifier.width(8.dp))
          } else {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
          }
          Text(strings["ai_settings_test_connection"])
        }

        AnimatedVisibility(visible = testResult != null) {
          testResult?.let { res ->
            Surface(
              color = if (res.success) SuccessGreenColor.copy(alpha = 0.12f) else ErrorRedColor.copy(alpha = 0.12f),
              border = BorderStroke(1.dp, if (res.success) SuccessGreenColor.copy(alpha = 0.45f) else ErrorRedColor.copy(alpha = 0.45f)),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().testTag("ai_test_result_banner"),
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = if (res.success) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                  contentDescription = null,
                  tint = if (res.success) SuccessGreenColor else ErrorRedColor,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = if (res.latencyMs > 0) "${res.message} · ${res.latencyMs} ms" else res.message,
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textPrimary,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }
      }
    }

    // 3. Common Assistant Behavior & Context Card
    VoltLabSectionHeader(title = strings["ai_settings_behavior_section"])
    VoltLabPanelCard(cornerRadius = 14.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(strings["ai_settings_permission_mode"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        VoltLabSegmentedControl(
          items = AiPermissionMode.entries,
          selected = aiSettings.permissionMode,
          labelProvider = { m ->
            when (m) {
              AiPermissionMode.EXPLAIN -> strings["ai_mode_explain"]
              AiPermissionMode.ASSIST -> strings["ai_mode_assist"]
              AiPermissionMode.BUILD -> strings["ai_mode_build"]
            }
          },
          tagProvider = { "ai_settings_perm_${it.name}" },
          onSelect = { mode -> scope.launch { aiPreferencesRepository.updateSettings { it.copy(permissionMode = mode) } } },
        )
        Text(
          text =
            when (aiSettings.permissionMode) {
              AiPermissionMode.EXPLAIN -> strings["ai_mode_explain_desc"]
              AiPermissionMode.ASSIST -> strings["ai_mode_assist_desc"]
              AiPermissionMode.BUILD -> strings["ai_mode_build_desc"]
            },
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )

        HorizontalDivider(color = tokens.borderSubtle)

        Text(strings["ai_settings_response_style"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        VoltLabSegmentedControl(
          items = AiResponseStyle.entries,
          selected = aiSettings.responseStyle,
          labelProvider = { s ->
            when (s) {
              AiResponseStyle.CONCISE -> strings["ai_style_concise"]
              AiResponseStyle.BALANCED -> strings["ai_style_balanced"]
              AiResponseStyle.TEACHING -> strings["ai_style_teaching"]
            }
          },
          onSelect = { style -> scope.launch { aiPreferencesRepository.updateSettings { it.copy(responseStyle = style) } } },
        )

        HorizontalDivider(color = tokens.borderSubtle)

        AiSwitchRow(
          title = strings["ai_settings_streaming"],
          checked = aiSettings.streamingEnabled,
          onCheckedChange = { v -> scope.launch { aiPreferencesRepository.updateSettings { it.copy(streamingEnabled = v) } } },
          tag = "ai_toggle_streaming",
        )
        AiSwitchRow(
          title = strings["ai_settings_tool_calling"],
          checked = aiSettings.toolCallingEnabled,
          onCheckedChange = { v -> scope.launch { aiPreferencesRepository.updateSettings { it.copy(toolCallingEnabled = v) } } },
          tag = "ai_toggle_tools",
        )
        AiSwitchRow(
          title = strings["ai_settings_confirm_destructive"],
          checked = aiSettings.confirmDestructiveInBuildMode,
          onCheckedChange = { v -> scope.launch { aiPreferencesRepository.updateSettings { it.copy(confirmDestructiveInBuildMode = v) } } },
          tag = "ai_toggle_confirm_destructive",
        )
        AiSwitchRow(
          title = strings["ai_settings_auto_context"],
          checked = aiSettings.includeCircuitContextAutomatically,
          onCheckedChange = { v -> scope.launch { aiPreferencesRepository.updateSettings { it.copy(includeCircuitContextAutomatically = v) } } },
        )
        AiSwitchRow(
          title = strings["ai_settings_include_measurements"],
          checked = aiSettings.includeSimulationValuesInContext,
          onCheckedChange = { v -> scope.launch { aiPreferencesRepository.updateSettings { it.copy(includeSimulationValuesInContext = v) } } },
        )
      }
    }

    // 4. Expandable Advanced Model Parameters Card
    VoltLabPanelCard(cornerRadius = 14.dp, modifier = Modifier.fillMaxWidth()) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clickable { advancedTuningExpanded = !advancedTuningExpanded }
              .padding(horizontal = 14.dp, vertical = 14.dp)
              .testTag("ai_advanced_toggle"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(tokens.surfaceMuted)
                .border(1.dp, tokens.borderSubtle, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(strings["ai_settings_advanced_title"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            Text(
              "${aiSettings.maxOutputTokens} tok · ${aiSettings.maxToolSteps} steps · ${aiSettings.requestTimeoutSec}s",
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
            )
          }
          Icon(
            if (advancedTuningExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = tokens.textSecondary,
          )
        }

        AnimatedVisibility(
          visible = advancedTuningExpanded,
          enter = fadeIn(tween(animDur)) + expandVertically(tween(animDur)),
          exit = fadeOut(tween(animDur)) + shrinkVertically(tween(animDur)),
        ) {
          Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HorizontalDivider(color = tokens.borderSubtle)

            var stepsDraft by remember { mutableIntStateOf(aiSettings.maxToolSteps) }
            LaunchedEffect(aiSettings.maxToolSteps) { stepsDraft = aiSettings.maxToolSteps }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(strings["ai_settings_max_tool_steps"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
              Text("$stepsDraft", style = TabularMonoMedium, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
              value = stepsDraft.toFloat(),
              onValueChange = { v -> stepsDraft = v.roundToInt().coerceIn(2, 16) },
              onValueChangeFinished = {
                val committed = stepsDraft
                scope.launch { aiPreferencesRepository.updateSettings { it.copy(maxToolSteps = committed) } }
              },
              valueRange = 2f..16f,
              steps = 13,
            )

            val isReasoning = AiProviderCatalog.isReasoningModelId(aiSettings.resolvedModelId())
            var tempDraft by remember { mutableFloatStateOf(aiSettings.temperature) }
            LaunchedEffect(aiSettings.temperature) { tempDraft = aiSettings.temperature }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(strings["ai_settings_temperature"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
              Text(
                if (isReasoning) strings["ai_settings_temp_reasoning_locked"] else UnitFormatter.formatNumber(tempDraft.toDouble(), 2),
                style = TabularMonoMedium,
                color = if (isReasoning) WarningAmberColor else MaterialTheme.colorScheme.primary,
              )
            }
            Slider(
              value = tempDraft,
              enabled = !isReasoning,
              onValueChange = { v -> tempDraft = (v * 20).roundToInt() / 20f },
              onValueChangeFinished = {
                val committed = tempDraft
                scope.launch { aiPreferencesRepository.updateSettings { it.copy(temperature = committed) } }
              },
              valueRange = 0f..1.5f,
            )

            Text(strings["ai_settings_max_tokens"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(listOf(1024, 2048, 4096, 8192), key = { it }) { tok ->
                VoltLabFilterChip(
                  selected = aiSettings.maxOutputTokens == tok,
                  label = "$tok",
                  onClick = { scope.launch { aiPreferencesRepository.updateSettings { it.copy(maxOutputTokens = tok) } } },
                )
              }
            }

            var timeoutDraft by remember { mutableIntStateOf(aiSettings.requestTimeoutSec) }
            LaunchedEffect(aiSettings.requestTimeoutSec) { timeoutDraft = aiSettings.requestTimeoutSec }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(strings["ai_settings_timeout"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
              Text("$timeoutDraft s", style = TabularMonoMedium, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
              value = timeoutDraft.toFloat(),
              onValueChange = { v -> timeoutDraft = ((v / 5f).roundToInt() * 5).coerceIn(15, 120) },
              onValueChangeFinished = {
                val committed = timeoutDraft
                scope.launch { aiPreferencesRepository.updateSettings { it.copy(requestTimeoutSec = committed) } }
              },
              valueRange = 15f..120f,
              steps = 20,
            )
          }
        }
      }
    }

    pendingPresetOverwrite?.let { preset ->
      VoltLabDialog(
        onDismissRequest = { pendingPresetOverwrite = null },
        title = strings["ai_region_overwrite_title"],
        subtitle = strings.format("ai_region_overwrite_sub", strings[preset.labelKey]),
        buttons = {
          TextButton(onClick = { pendingPresetOverwrite = null }) {
            Text(strings["common_cancel"])
          }
          Spacer(Modifier.width(8.dp))
          Button(
            onClick = {
              pendingPresetOverwrite = null
              scope.launch {
                aiPreferencesRepository.updateProviderConfig(activeProvider) {
                  it.copy(endpointPresetId = preset.id, baseUrlOverride = preset.baseUrl)
                }
              }
            },
            shape = RoundedCornerShape(9.dp),
          ) {
            Text(strings["common_confirm"])
          }
        },
      ) {}
    }
  }
}

@Composable
internal fun AiProviderLogoBox(
  providerId: AiProviderId,
  selected: Boolean,
  size: Dp = 30.dp,
) {
  val tokens = VoltLabThemeTokens.current
  val brandAccent =
    when (providerId) {
      AiProviderId.GEMINI -> Color(0xFF4285F4)
      AiProviderId.OPENAI -> Color(0xFF10A37F)
      AiProviderId.ANTHROPIC -> Color(0xFFD97757)
      AiProviderId.MISTRAL -> Color(0xFFFF7000)
      AiProviderId.XAI -> if (tokens.isLight) Color(0xFF111318) else Color(0xFFF3F3F5)
      AiProviderId.OPENROUTER -> Color(0xFF6466F1)
      AiProviderId.MINIMAX -> Color(0xFFEF4444)
      AiProviderId.ALIBABA_CLOUD -> Color(0xFFFF6A00)
      AiProviderId.CUSTOM -> MaterialTheme.colorScheme.primary
    }

  Box(
    modifier =
      Modifier
        .size(size)
        .clip(RoundedCornerShape(8.dp))
        .background(brandAccent.copy(alpha = if (selected) 0.18f else 0.10f))
        .border(
          1.dp,
          brandAccent.copy(alpha = if (selected) 0.55f else 0.28f),
          RoundedCornerShape(8.dp),
        ),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(size * 0.62f)) {
      val w = this.size.width
      val h = this.size.height
      val cx = w / 2f
      val cy = h / 2f
      val sw = (w * 0.11f).coerceAtLeast(1.6f)
      when (providerId) {
        AiProviderId.GEMINI -> {
          val p =
            Path().apply {
              moveTo(cx, 0f)
              quadraticTo(cx, cy, w, cy)
              quadraticTo(cx, cy, cx, h)
              quadraticTo(cx, cy, 0f, cy)
              quadraticTo(cx, cy, cx, 0f)
              close()
            }
          drawPath(p, color = brandAccent)
        }
        AiProviderId.OPENAI -> {
          val r = w * 0.25f
          for (i in 0 until 6) {
            val ang = Math.toRadians((i * 60.0))
            val ox = cx + (cos(ang) * w * 0.19f).toFloat()
            val oy = cy + (sin(ang) * h * 0.19f).toFloat()
            drawCircle(
              color = brandAccent,
              radius = r,
              center = Offset(ox, oy),
              style = Stroke(width = sw * 0.8f),
            )
          }
        }
        AiProviderId.ANTHROPIC -> {
          drawLine(brandAccent, Offset(w * 0.18f, h * 0.85f), Offset(w * 0.45f, h * 0.15f), strokeWidth = sw, cap = StrokeCap.Round)
          drawLine(brandAccent, Offset(w * 0.45f, h * 0.15f), Offset(w * 0.68f, h * 0.85f), strokeWidth = sw, cap = StrokeCap.Round)
          drawLine(brandAccent, Offset(w * 0.60f, h * 0.15f), Offset(w * 0.86f, h * 0.85f), strokeWidth = sw, cap = StrokeCap.Round)
        }
        AiProviderId.MISTRAL -> {
          val barH = h * 0.18f
          drawRect(Color(0xFFFFD800), Offset(w * 0.1f, h * 0.14f), Size(w * 0.24f, barH))
          drawRect(Color(0xFFFFAF00), Offset(w * 0.66f, h * 0.14f), Size(w * 0.24f, barH))
          drawRect(Color(0xFFFF8205), Offset(w * 0.1f, h * 0.38f), Size(w * 0.48f, barH))
          drawRect(Color(0xFFFF8205), Offset(w * 0.42f, h * 0.38f), Size(w * 0.48f, barH))
          drawRect(Color(0xFFFA500F), Offset(w * 0.1f, h * 0.64f), Size(w * 0.80f, barH))
        }
        AiProviderId.XAI -> {
          drawLine(brandAccent, Offset(w * 0.18f, h * 0.84f), Offset(w * 0.82f, h * 0.16f), strokeWidth = sw * 1.15f, cap = StrokeCap.Round)
          drawLine(brandAccent, Offset(w * 0.20f, h * 0.20f), Offset(w * 0.44f, h * 0.46f), strokeWidth = sw * 1.05f, cap = StrokeCap.Round)
          drawLine(brandAccent, Offset(w * 0.56f, h * 0.54f), Offset(w * 0.82f, h * 0.84f), strokeWidth = sw * 1.05f, cap = StrokeCap.Round)
        }
        AiProviderId.OPENROUTER -> {
          drawLine(brandAccent, Offset(w * 0.2f, h * 0.30f), Offset(w * 0.78f, h * 0.30f), strokeWidth = sw, cap = StrokeCap.Round)
          drawLine(brandAccent, Offset(w * 0.2f, h * 0.70f), Offset(w * 0.78f, h * 0.70f), strokeWidth = sw, cap = StrokeCap.Round)
          drawLine(brandAccent, Offset(w * 0.35f, h * 0.30f), Offset(w * 0.65f, h * 0.70f), strokeWidth = sw, cap = StrokeCap.Round)
          drawCircle(brandAccent, radius = w * 0.11f, center = Offset(w * 0.78f, h * 0.30f))
          drawCircle(brandAccent, radius = w * 0.11f, center = Offset(w * 0.78f, h * 0.70f))
        }
        AiProviderId.MINIMAX -> {
          val p =
            Path().apply {
              moveTo(w * 0.10f, h * 0.75f)
              lineTo(w * 0.28f, h * 0.25f)
              lineTo(w * 0.50f, h * 0.62f)
              lineTo(w * 0.72f, h * 0.25f)
              lineTo(w * 0.90f, h * 0.75f)
            }
          drawPath(p, color = brandAccent, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        AiProviderId.ALIBABA_CLOUD -> {
          drawRoundRect(
            color = brandAccent,
            topLeft = Offset(w * 0.12f, h * 0.22f),
            size = Size(w * 0.76f, h * 0.56f),
            cornerRadius = CornerRadius(w * 0.18f, h * 0.18f),
            style = Stroke(width = sw),
          )
          drawLine(brandAccent, Offset(w * 0.34f, cy), Offset(w * 0.66f, cy), strokeWidth = sw, cap = StrokeCap.Round)
        }
        AiProviderId.CUSTOM -> {
          drawRoundRect(
            color = brandAccent,
            topLeft = Offset(w * 0.14f, h * 0.18f),
            size = Size(w * 0.72f, h * 0.64f),
            cornerRadius = CornerRadius(w * 0.16f, h * 0.16f),
            style = Stroke(width = sw),
          )
          drawCircle(brandAccent, radius = w * 0.10f, center = Offset(w * 0.38f, cy))
          drawCircle(brandAccent, radius = w * 0.10f, center = Offset(w * 0.62f, cy))
        }
      }
    }
  }
}

@Composable
private fun AiSwitchRow(
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  tag: String? = null,
) {
  val tokens = VoltLabThemeTokens.current
  Row(
    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.bodyMedium,
      color = tokens.textPrimary,
      modifier = Modifier.weight(1f).padding(end = 10.dp),
    )
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = if (tag != null) Modifier.testTag(tag) else Modifier,
    )
  }
}
