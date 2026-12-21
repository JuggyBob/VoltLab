package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.lab.CustomLabGenerationResult
import com.example.ai.lab.CustomLabGenerationStage
import com.example.ai.lab.CustomLabGenerator
import com.example.ai.model.AiProviderCatalog
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiSettings
import com.example.ai.network.AiEndpointValidator
import com.example.ai.security.AiKeyVault
import com.example.data.CustomLabRepository
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalStrings
import com.example.model.CustomLabDifficulty
import com.example.model.CustomLabStatus
import com.example.model.KnowledgeLevel
import com.example.ui.components.VoltLabBottomSheet
import com.example.ui.components.VoltLabDialog
import com.example.ui.components.VoltLabPageHeader
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSentenceKeyboardOptions
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.InfoCyanColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import com.example.ui.theme.contrastingContentColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CustomLabsHubScreen(
  customLabRepository: CustomLabRepository,
  customLabGenerator: CustomLabGenerator,
  aiSettings: AiSettings,
  aiKeyVault: AiKeyVault,
  selectedDifficultyName: String,
  selectedKnowledgeName: String,
  onUpdateDefaults: (difficulty: CustomLabDifficulty, knowledgeLevel: KnowledgeLevel) -> Unit,
  onOpenStudy: (String) -> Unit,
  onOpenSavedLabs: () -> Unit,
  onOpenAiSettings: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val activeLanguage = LocalAppLanguage.current
  val scope = rememberCoroutineScope()

  val savedLabs by customLabRepository.allLabs.collectAsStateWithLifecycle(initialValue = emptyList())
  var topicInput by rememberSaveable { mutableStateOf("") }
  var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
  var showSetupDialog by rememberSaveable { mutableStateOf(false) }

  val selectedDifficulty =
    CustomLabDifficulty.entries.firstOrNull { it.name == selectedDifficultyName }
      ?: CustomLabDifficulty.INTERMEDIATE
  val selectedKnowledge =
    KnowledgeLevel.entries.firstOrNull { it.name == selectedKnowledgeName }
      ?: KnowledgeLevel.BASIC

  var generationJob by remember { mutableStateOf<Job?>(null) }
  var generationStage by remember { mutableStateOf<CustomLabGenerationStage?>(null) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  var isAiConfigured by remember { mutableStateOf<Boolean?>(null) }
  val activeProvider = aiSettings.activeProvider
  val providerDescriptor = remember(activeProvider) { AiProviderCatalog.find(activeProvider) }

  LaunchedEffect(activeProvider, aiSettings.providerConfigs) {
    isAiConfigured =
      withContext(Dispatchers.IO) {
        if (activeProvider == AiProviderId.CUSTOM) {
          AiEndpointValidator.validateUrlSyntax(
            aiSettings.configFor(activeProvider).baseUrlOverride,
            allowHttpLocal = true,
            allowPrivateHosts = true,
          ).isSuccess
        } else {
          !aiKeyVault.getApiKey(activeProvider).isNullOrBlank()
        }
      }
  }

  val aiReady = isAiConfigured == true
  val aiCheckedAndMissing = isAiConfigured == false
  val isGenerating = generationStage != null
  val solvedCount = remember(savedLabs) { savedLabs.count { it.status == CustomLabStatus.SOLVED } }
  val animDur = if (tokens.animationsEnabled) 200 else 0

  val topicSuggestions =
    remember(strings) {
      listOf(
        strings["custom_lab_chip_1"] to strings["custom_lab_example_1"],
        strings["custom_lab_chip_2"] to strings["custom_lab_example_2"],
        strings["custom_lab_chip_3"] to strings["custom_lab_example_3"],
        strings["custom_lab_chip_4"] to strings["custom_lab_example_4"],
        strings["custom_lab_chip_5"] to strings["custom_lab_example_5"],
      ).filter { it.first.isNotBlank() && it.second.isNotBlank() }
    }

  val inputInteraction = remember { MutableInteractionSource() }
  val inputFocused by inputInteraction.collectIsFocusedAsState()
  val composerBorder by animateColorAsState(
    targetValue = if (inputFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.72f) else tokens.borderSubtle,
    animationSpec = tween(if (tokens.animationsEnabled) 160 else 0),
    label = "custom_lab_composer_border",
  )

  fun startGeneration() {
    val cleanTopic = topicInput.trim()
    if (isGenerating) return
    if (!aiReady) {
      showSetupDialog = true
      return
    }
    if (cleanTopic.isEmpty()) return
    errorMessage = null
    generationStage = CustomLabGenerationStage.Preparing
    generationJob?.cancel()
    generationJob =
      scope.launch {
        try {
          val apiKey = withContext(Dispatchers.IO) { aiKeyVault.getApiKey(activeProvider) }
          val extraSecrets = withContext(Dispatchers.IO) { aiKeyVault.allKnownSecretValues() }
          val result =
            customLabGenerator.generateCustomLab(
              topicPrompt = cleanTopic,
              difficulty = selectedDifficulty,
              knowledgeLevel = selectedKnowledge,
              responseLanguageName = activeLanguage.nativeName,
              settings = aiSettings,
              apiKey = apiKey,
              extraKnownSecrets = extraSecrets,
              onStageChanged = { stage -> generationStage = stage },
            )
          when (result) {
            is CustomLabGenerationResult.Success -> {
              val saved = customLabRepository.saveNewLab(result.spec)
              generationStage = null
              onOpenStudy(saved.spec.id)
            }
            is CustomLabGenerationResult.Failure -> {
              generationStage = null
              errorMessage = result.message
            }
          }
        } catch (e: CancellationException) {
          generationStage = null
          throw e
        } catch (e: Exception) {
          generationStage = null
          errorMessage = e.message ?: strings["custom_lab_error_generic"]
        }
      }
  }

  Column(
    modifier = modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    VoltLabPageHeader(
      icon = Icons.Rounded.AutoAwesome,
      title = strings["custom_labs_title"],
      subtitle =
        when {
          aiReady -> strings.format("custom_lab_provider_ready_short", providerDescriptor.displayName)
          aiCheckedAndMissing -> strings["custom_lab_provider_missing_short"]
          else -> strings.format("custom_labs_subtitle_stats", savedLabs.size, solvedCount)
        },
      leading = {
        VoltLabToolbarIconButton(
          icon = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = strings["common_back"],
          onClick = onNavigateBack,
          modifier = Modifier.testTag("custom_labs_back_btn"),
        )
      },
      trailing = {
        Box(contentAlignment = Alignment.Center) {
          VoltLabToolbarIconButton(
            icon = Icons.Rounded.Bookmarks,
            contentDescription = strings["custom_lab_cd_saved"],
            onClick = onOpenSavedLabs,
            modifier = Modifier.testTag("custom_labs_saved_btn"),
          )
          if (savedLabs.isNotEmpty()) {
            Box(
              modifier =
                Modifier
                  .align(Alignment.TopEnd)
                  .offset(x = (-3).dp, y = 3.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.primary)
                  .padding(horizontal = 4.dp, vertical = 1.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = if (savedLabs.size > 99) "99+" else "${savedLabs.size}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary.contrastingContentColor(),
                maxLines = 1,
              )
            }
          }
        }
      },
    )

    Column(
      modifier =
        Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(top = 2.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Prompt-first headline
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = strings["custom_lab_prompt_title"],
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
          color = tokens.textPrimary,
        )
        Text(
          text = strings["custom_lab_prompt_sub"],
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
      }

      // Focused Prompt Composer Surface
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = tokens.surfaceCard,
        border = BorderStroke(if (inputFocused) 1.5.dp else 1.dp, composerBorder),
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
              value = topicInput,
              onValueChange = {
                topicInput = it
                if (errorMessage != null) errorMessage = null
              },
              interactionSource = inputInteraction,
              placeholder = {
                Text(
                  text = strings["custom_lab_topic_placeholder"],
                  style = MaterialTheme.typography.bodyMedium,
                  color = tokens.textSecondary.copy(alpha = 0.72f),
                )
              },
              textStyle = MaterialTheme.typography.bodyLarge.copy(color = tokens.textPrimary),
              singleLine = false,
              minLines = 4,
              maxLines = 8,
              enabled = !isGenerating,
              keyboardOptions = VoltLabSentenceKeyboardOptions,
              shape = RoundedCornerShape(14.dp),
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedContainerColor = tokens.surfaceMuted,
                  unfocusedContainerColor = tokens.surfaceMuted,
                  disabledContainerColor = tokens.surfaceMuted.copy(alpha = 0.6f),
                  focusedBorderColor = Color.Transparent,
                  unfocusedBorderColor = Color.Transparent,
                  disabledBorderColor = Color.Transparent,
                  cursorColor = MaterialTheme.colorScheme.primary,
                ),
              modifier = Modifier.fillMaxWidth().testTag("custom_lab_topic_input"),
            )

            this@Column.AnimatedVisibility(
              visible = topicInput.isNotEmpty() && !isGenerating,
              enter = fadeIn(tween(animDur)) + scaleIn(tween(animDur), initialScale = 0.85f),
              exit = fadeOut(tween(animDur)) + scaleOut(tween(animDur), targetScale = 0.85f),
              modifier = Modifier.align(Alignment.TopEnd).padding(2.dp),
            ) {
              IconButton(
                onClick = {
                  topicInput = ""
                  errorMessage = null
                },
                modifier = Modifier.testTag("custom_lab_clear_prompt_btn"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = strings["custom_lab_cd_clear_prompt"],
                  tint = tokens.textSecondary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }

          // Compact active settings pill — sleek visual height with full accessible touch target
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            val diffCol = customLabDifficultyColor(selectedDifficulty)
            val knowCol = knowledgeLevelColor(selectedKnowledge, tokens.isLight)
            val configInteraction = remember { MutableInteractionSource() }
            Box(
              modifier =
                Modifier
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable(
                    enabled = !isGenerating,
                    interactionSource = configInteraction,
                    indication = ripple(),
                    onClick = { showSettingsSheet = true },
                  )
                  .testTag("custom_lab_active_config_btn"),
              contentAlignment = Alignment.CenterStart,
            ) {
              Row(
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(tokens.surfaceMuted)
                    .border(1.dp, tokens.borderSubtle, RoundedCornerShape(9.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  Box(Modifier.size(6.dp).clip(CircleShape).background(diffCol))
                  Text(
                    text = strings.customLabDifficultyLabel(selectedDifficulty),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Text("·", style = MaterialTheme.typography.labelMedium, color = tokens.textSecondary)
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  Box(Modifier.size(6.dp).clip(CircleShape).background(knowCol))
                  Text(
                    text = strings.knowledgeLevelLabel(selectedKnowledge),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Icon(
                  imageVector = Icons.Rounded.Tune,
                  contentDescription = null,
                  tint = tokens.textSecondary,
                  modifier = Modifier.size(14.dp),
                )
              }
            }
          }
        }
      }

      // Single-line horizontally scrollable example topic suggestions
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        topicSuggestions.forEachIndexed { idx, (label, fullPrompt) ->
          val isSelected = topicInput.trim() == fullPrompt.trim()
          val chipBg by animateColorAsState(
            targetValue = if (isSelected) tokens.accentSoftFill else tokens.surfaceCard,
            animationSpec = tween(if (tokens.animationsEnabled) 150 else 0),
            label = "example_chip_bg_$idx",
          )
          val chipBorder by animateColorAsState(
            targetValue = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else tokens.borderSubtle,
            animationSpec = tween(if (tokens.animationsEnabled) 150 else 0),
            label = "example_chip_border_$idx",
          )
          val chipInteraction = remember { MutableInteractionSource() }
          val pressed by chipInteraction.collectIsPressedAsState()
          val chipScale by animateFloatAsState(
            targetValue = if (pressed && tokens.animationsEnabled) 0.96f else 1f,
            animationSpec = tween(if (tokens.animationsEnabled) 90 else 0),
            label = "example_chip_scale_$idx",
          )
          Box(
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .scale(chipScale)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                  enabled = !isGenerating,
                  interactionSource = chipInteraction,
                  indication = ripple(),
                  onClick = {
                    topicInput = fullPrompt
                    errorMessage = null
                  },
                )
                .testTag("custom_lab_example_chip_$idx"),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier =
                Modifier
                  .clip(RoundedCornerShape(9.dp))
                  .background(chipBg)
                  .border(1.dp, chipBorder, RoundedCornerShape(9.dp))
                  .padding(horizontal = 11.dp, vertical = 6.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isSelected) MaterialTheme.colorScheme.primary else tokens.textSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      // Slim restrained AI setup notice — only shown when unconfigured
      AnimatedVisibility(
        visible = aiCheckedAndMissing,
        enter = fadeIn(tween(animDur)) + expandVertically(tween(animDur)),
        exit = fadeOut(tween(animDur)) + shrinkVertically(tween(animDur)),
      ) {
        Surface(
          color = WarningAmberColor.copy(alpha = if (tokens.isLight) 0.10f else 0.12f),
          border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.42f)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("custom_lab_ai_setup_banner"),
        ) {
          Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 0.dp, bottom = 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = null,
              tint = WarningAmberColor,
              modifier = Modifier.size(17.dp),
            )
            Text(
              text = strings.format("custom_lab_ai_setup_needed", providerDescriptor.displayName),
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            val cfgInteraction = remember { MutableInteractionSource() }
            Box(
              modifier =
                Modifier
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(9.dp))
                  .clickable(
                    interactionSource = cfgInteraction,
                    indication = ripple(),
                    onClick = onOpenAiSettings,
                  )
                  .testTag("custom_lab_configure_ai_btn"),
              contentAlignment = Alignment.Center,
            ) {
              Box(
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, WarningAmberColor.copy(alpha = 0.50f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = strings["ai_configure_cta"],
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = tokens.textPrimary,
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      // Staged generation progress
      AnimatedVisibility(
        visible = generationStage != null,
        enter = fadeIn(tween(animDur)) + expandVertically(tween(animDur)),
        exit = fadeOut(tween(animDur)) + shrinkVertically(tween(animDur)),
      ) {
        val stage = generationStage
        val (stageLabel, rawProgress) =
          when (stage) {
            is CustomLabGenerationStage.Preparing -> strings["custom_lab_stage_preparing"] to 0.15f
            is CustomLabGenerationStage.Generating ->
              strings.format("custom_lab_stage_generating", stage.attempt, stage.maxAttempts) to 0.45f
            is CustomLabGenerationStage.Validating ->
              strings.format("custom_lab_stage_validating", stage.attempt) to 0.80f
            is CustomLabGenerationStage.Repairing ->
              strings.format("custom_lab_stage_repairing", stage.attempt, stage.maxAttempts) to 0.62f
            null -> "" to 0f
          }
        val animatedProgress by animateFloatAsState(
          targetValue = rawProgress,
          animationSpec = tween(if (tokens.animationsEnabled) 280 else 0),
          label = "custom_lab_progress",
        )
        Surface(
          color = tokens.surfaceCard,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("custom_lab_generation_progress"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              AnimatedContent(
                targetState = stageLabel,
                transitionSpec = { fadeIn(tween(animDur)) togetherWith fadeOut(tween(animDur)) },
                label = "stage_label_anim",
                modifier = Modifier.weight(1f),
              ) { label ->
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelLarge,
                  color = tokens.textPrimary,
                )
              }
              TextButton(
                onClick = {
                  generationJob?.cancel()
                  generationStage = null
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("custom_lab_cancel_gen_btn"),
              ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["common_cancel"])
              }
            }
            LinearProgressIndicator(
              progress = { animatedProgress },
              modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
              color = MaterialTheme.colorScheme.primary,
              trackColor = tokens.surfaceMuted,
            )
          }
        }
      }

      // Error banner
      AnimatedVisibility(
        visible = errorMessage != null,
        enter = fadeIn(tween(animDur)) + expandVertically(tween(animDur)),
        exit = fadeOut(tween(animDur)) + shrinkVertically(tween(animDur)),
      ) {
        errorMessage?.let { err ->
          Surface(
            color = ErrorRedColor.copy(alpha = 0.11f),
            border = BorderStroke(1.dp, ErrorRedColor.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("custom_lab_error_banner"),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ErrorRedColor, modifier = Modifier.size(18.dp))
              Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f),
              )
              TextButton(
                onClick = { startGeneration() },
                modifier = Modifier.heightIn(min = 48.dp).testTag("custom_lab_retry_btn"),
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings["ai_retry_btn"])
              }
            }
          }
        }
      }

      // Primary Generate Action (always focused on creation — never duplicates Configure AI)
      val canTapGenerate = !isGenerating && topicInput.isNotBlank()
      Button(
        onClick = { startGeneration() },
        enabled = canTapGenerate,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("custom_lab_generate_btn"),
      ) {
        if (isGenerating) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            modifier = Modifier.size(19.dp),
          )
        }
        Spacer(Modifier.width(8.dp))
        Text(
          text = if (isGenerating) strings["custom_lab_btn_generating"] else strings["custom_lab_btn_generate"],
          style = MaterialTheme.typography.labelLarge,
        )
      }

      // Quiet entry point to Saved Custom Labs when labs exist
      AnimatedVisibility(
        visible = savedLabs.isNotEmpty(),
        enter = fadeIn(tween(animDur)) + expandVertically(tween(animDur)),
        exit = fadeOut(tween(animDur)) + shrinkVertically(tween(animDur)),
      ) {
        VoltLabPanelCard(
          onClick = onOpenSavedLabs,
          cornerRadius = 14.dp,
          modifier = Modifier.fillMaxWidth().testTag("custom_labs_open_saved_row"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier =
                Modifier
                  .size(36.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(tokens.surfaceMuted)
                  .border(1.dp, tokens.borderSubtle, RoundedCornerShape(10.dp)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Bookmarks,
                contentDescription = null,
                tint = tokens.textPrimary,
                modifier = Modifier.size(18.dp),
              )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
              Text(
                text = strings["custom_labs_saved_header"],
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = strings.format("custom_labs_subtitle_stats", savedLabs.size, solvedCount),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Text(
              text = strings["custom_lab_view_saved"],
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = tokens.textSecondary)
          }
        }
      }
    }
  }

  // Contextual Lab Generation Settings Sheet
  if (showSettingsSheet) {
    CustomLabSettingsSheet(
      selectedDifficulty = selectedDifficulty,
      selectedKnowledge = selectedKnowledge,
      providerName = providerDescriptor.displayName,
      modelId = aiSettings.resolvedModelId(activeProvider),
      isAiConfigured = aiReady,
      onSelectDifficulty = { diff -> onUpdateDefaults(diff, selectedKnowledge) },
      onSelectKnowledge = { level -> onUpdateDefaults(selectedDifficulty, level) },
      onOpenAiSettings = {
        showSettingsSheet = false
        onOpenAiSettings()
      },
      onDismiss = { showSettingsSheet = false },
    )
  }

  // Setup dialog shown only if user taps Generate without a configured AI provider
  if (showSetupDialog) {
    VoltLabDialog(
      onDismissRequest = { showSetupDialog = false },
      title = strings["custom_lab_setup_dialog_title"],
      subtitle = strings.format("custom_lab_setup_dialog_msg", providerDescriptor.displayName),
      buttons = {
        TextButton(onClick = { showSetupDialog = false }) {
          Text(strings["common_cancel"])
        }
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = {
            showSetupDialog = false
            onOpenAiSettings()
          },
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("custom_lab_setup_dialog_confirm_btn"),
        ) {
          Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings["ai_configure_cta"])
        }
      },
    ) {}
  }
}

@Composable
private fun CustomLabSettingsSheet(
  selectedDifficulty: CustomLabDifficulty,
  selectedKnowledge: KnowledgeLevel,
  providerName: String,
  modelId: String,
  isAiConfigured: Boolean,
  onSelectDifficulty: (CustomLabDifficulty) -> Unit,
  onSelectKnowledge: (KnowledgeLevel) -> Unit,
  onOpenAiSettings: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current

  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 18.dp, vertical = 6.dp)
          .testTag("custom_lab_settings_sheet"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = strings["custom_lab_settings_title"],
          style = MaterialTheme.typography.titleLarge,
          color = tokens.textPrimary,
        )
        Text(
          text = strings["custom_lab_settings_sub"],
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
      }

      // Challenge Difficulty Section
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = strings["custom_lab_diff_header"],
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary,
          )
          Text(
            text = strings["custom_lab_diff_explainer"],
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          CustomLabDifficulty.entries.chunked(2).forEach { rowItems ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              rowItems.forEach { diff ->
                SettingsOptionCard(
                  label = strings.customLabDifficultyLabel(diff),
                  description = strings.customLabDifficultyDesc(diff),
                  dotColor = customLabDifficultyColor(diff),
                  selected = selectedDifficulty == diff,
                  onClick = { onSelectDifficulty(diff) },
                  modifier = Modifier.weight(1f).testTag("custom_lab_diff_${diff.name}"),
                )
              }
            }
          }
        }
      }

      HorizontalDivider(color = tokens.borderSubtle)

      // Knowledge Level Section
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = strings["custom_lab_know_header"],
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary,
          )
          Text(
            text = strings["custom_lab_know_explainer"],
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          KnowledgeLevel.entries.chunked(2).forEach { rowItems ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              rowItems.forEach { level ->
                SettingsOptionCard(
                  label = strings.knowledgeLevelLabel(level),
                  description = strings.knowledgeLevelDesc(level),
                  dotColor = knowledgeLevelColor(level, tokens.isLight),
                  selected = selectedKnowledge == level,
                  onClick = { onSelectKnowledge(level) },
                  modifier = Modifier.weight(1f).testTag("custom_lab_know_${level.name}"),
                )
              }
            }
          }
        }
      }

      HorizontalDivider(color = tokens.borderSubtle)

      // AI Provider Row inside Settings Sheet
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = tokens.surfaceMuted,
        border = BorderStroke(1.dp, tokens.borderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = if (isAiConfigured) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (isAiConfigured) SuccessGreenColor else WarningAmberColor,
            modifier = Modifier.size(18.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = strings["custom_lab_ai_provider_label"],
              style = MaterialTheme.typography.labelMedium,
              color = tokens.textPrimary,
            )
            Text(
              text = "$providerName · ${modelId.ifBlank { "—" }}",
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          TextButton(
            onClick = onOpenAiSettings,
            modifier = Modifier.heightIn(min = 48.dp).testTag("custom_lab_settings_manage_ai_btn"),
          ) {
            Text(
              text = if (isAiConfigured) strings["custom_lab_ai_manage_btn"] else strings["ai_configure_cta"],
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }

      Button(
        onClick = onDismiss,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("custom_lab_settings_done_btn"),
      ) {
        Text(strings["custom_lab_settings_done"])
      }

      Spacer(Modifier.height(10.dp))
    }
  }
}

@Composable
private fun SettingsOptionCard(
  label: String,
  description: String,
  dotColor: Color,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val dur = if (tokens.animationsEnabled) 160 else 0
  val bg by animateColorAsState(
    targetValue = if (selected) tokens.accentSoftFill else tokens.surfaceMuted,
    animationSpec = tween(dur),
    label = "setting_opt_bg",
  )
  val border by animateColorAsState(
    targetValue = if (selected) MaterialTheme.colorScheme.primary else tokens.borderSubtle,
    animationSpec = tween(dur),
    label = "setting_opt_border",
  )
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed && tokens.animationsEnabled) 0.97f else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
    label = "setting_opt_scale",
  )
  Surface(
    onClick = onClick,
    interactionSource = interaction,
    shape = RoundedCornerShape(12.dp),
    color = bg,
    border = BorderStroke(if (selected) 1.5.dp else 1.dp, border),
    modifier = modifier.heightIn(min = 76.dp).scale(scale),
  ) {
    Column(
      modifier = Modifier.padding(11.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier =
            Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(if (selected) dotColor else dotColor.copy(alpha = 0.5f)),
        )
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
          color = tokens.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = description,
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textSecondary,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
internal fun CompactBadge(text: String, color: Color) {
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = color.copy(alpha = 0.13f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.36f)),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = color,
      maxLines = 1,
      softWrap = false,
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
    )
  }
}

internal fun customLabDifficultyColor(diff: CustomLabDifficulty): Color =
  when (diff) {
    CustomLabDifficulty.BEGINNER -> SuccessGreenColor
    CustomLabDifficulty.INTERMEDIATE -> InfoCyanColor
    CustomLabDifficulty.ADVANCED -> WarningAmberColor
    CustomLabDifficulty.EXAM_READY -> ErrorRedColor
  }

internal fun knowledgeLevelColor(level: KnowledgeLevel, isLight: Boolean = false): Color =
  when (level) {
    KnowledgeLevel.NONE -> if (isLight) Color(0xFF475569) else Color(0xFF94A3B8)
    KnowledgeLevel.BASIC -> if (isLight) Color(0xFF0284C7) else InfoCyanColor
    KnowledgeLevel.INTERMEDIATE -> if (isLight) Color(0xFF4F46E5) else Color(0xFF818CF8)
    KnowledgeLevel.ADVANCED -> SuccessGreenColor
  }

internal fun customLabStatusColor(status: CustomLabStatus, isLight: Boolean = false): Color =
  when (status) {
    CustomLabStatus.NOT_STARTED -> if (isLight) Color(0xFF475569) else Color(0xFF94A3B8)
    CustomLabStatus.STUDYING -> if (isLight) Color(0xFF0284C7) else InfoCyanColor
    CustomLabStatus.IN_PROGRESS -> WarningAmberColor
    CustomLabStatus.SOLVED -> SuccessGreenColor
  }
