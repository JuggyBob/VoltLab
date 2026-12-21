package com.example.ai.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.model.AiChatMessage
import com.example.ai.model.AiChatRole
import com.example.ai.model.AiComponentRef
import com.example.ai.model.AiConversationThread
import com.example.ai.model.AiPendingApproval
import com.example.ai.model.AiPermissionMode
import com.example.ai.model.AiProviderCatalog
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiSettings
import com.example.ai.model.AiToolActivityItem
import com.example.ai.model.AiToolActivityState
import com.example.ai.model.AiTutorContext
import com.example.ai.network.AiConnectionTestResult
import com.example.ai.network.AiEndpointValidator
import com.example.ai.network.AiProviderException
import com.example.ai.security.AiSecretRedactor
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalStrings
import com.example.model.CircuitProject
import com.example.model.SimulationSnapshot
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabSegmentedControl
import com.example.ui.components.VoltLabStatusPill
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.screens.AiProviderLogoBox
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import com.example.ui.theme.contrastingContentColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoltLabAiOverlay(
  aiViewModel: VoltLabAiViewModel,
  aiSettings: AiSettings,
  project: CircuitProject,
  simulation: SimulationSnapshot,
  selectedComponentIds: Set<String>,
  onClose: () -> Unit,
  onOpenAiSettings: () -> Unit = {},
  onSelectComponentFromAi: (AiComponentRef) -> Unit,
  tutorContext: AiTutorContext? = null,
) {
  VoltLabAiContent(
    aiViewModel = aiViewModel,
    aiSettings = aiSettings,
    project = project,
    simulation = simulation,
    selectedComponentIds = selectedComponentIds,
    onClose = onClose,
    onOpenAiSettings = onOpenAiSettings,
    onSelectComponentFromAi = onSelectComponentFromAi,
    isDocked = false,
    tutorContext = tutorContext,
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoltLabAiContent(
  aiViewModel: VoltLabAiViewModel,
  aiSettings: AiSettings,
  project: CircuitProject,
  simulation: SimulationSnapshot,
  selectedComponentIds: Set<String>,
  onClose: () -> Unit,
  onOpenAiSettings: () -> Unit = {},
  onSelectComponentFromAi: (AiComponentRef) -> Unit,
  isDocked: Boolean = false,
  modifier: Modifier = Modifier,
  tutorContext: AiTutorContext? = null,
) {
  var showQuickSettingsPopup by remember { mutableStateOf(false) }

  if (!isDocked) {
    BackHandler(enabled = !showQuickSettingsPopup, onBack = onClose)
    BackHandler(enabled = showQuickSettingsPopup) { showQuickSettingsPopup = false }
  }

  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val activeLanguage = LocalAppLanguage.current
  val density = LocalDensity.current
  val uiState by aiViewModel.uiState.collectAsStateWithLifecycle()

  val repoSettings by aiViewModel.settingsFlow.collectAsStateWithLifecycle(initialValue = null)
  val effectiveSettings = repoSettings ?: aiSettings

  LaunchedEffect(project, selectedComponentIds, effectiveSettings, strings, tutorContext) {
    aiViewModel.syncWorkspaceState(
      project = project,
      selectedComponentIds = selectedComponentIds,
      settings = effectiveSettings,
      strings = strings,
      tutorContext = tutorContext,
    )
  }

  var inputText by rememberSaveable { mutableStateOf("") }
  var showHistoryMenu by remember { mutableStateOf(false) }
  var pendingDeleteThread by remember { mutableStateOf<AiConversationThread?>(null) }
  val listState = rememberLazyListState()
  val imeBottomPx = WindowInsets.ime.getBottom(density)
  val isNearBottom by remember {
    derivedStateOf {
      val layoutInfo = listState.layoutInfo
      val totalCount = layoutInfo.totalItemsCount
      val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
      totalCount == 0 || lastVisible >= totalCount - 2
    }
  }

  LaunchedEffect(uiState.messages.size, uiState.pendingApproval) {
    val total = uiState.messages.size + if (uiState.pendingApproval != null) 1 else 0
    if (total > 0) {
      listState.animateScrollToItem(total - 1)
    }
  }

  LaunchedEffect(uiState.messages.lastOrNull()?.text?.length, imeBottomPx) {
    if (isNearBottom) {
      val total = uiState.messages.size + if (uiState.pendingApproval != null) 1 else 0
      if (total > 0) {
        listState.scrollToItem(total - 1)
      }
    }
  }

  val suggestedPrompts =
    remember(project.id, project.components.size, simulation.status, simulation.warnings.size, uiState.focusedComponent, strings, tutorContext) {
      aiViewModel.buildSuggestedPrompts(project, simulation, uiState.focusedComponent, strings, tutorContext)
    }

  val insetsMod =
    if (isDocked) Modifier.windowInsetsPadding(WindowInsets.ime)
    else Modifier.statusBarsPadding().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))

  Surface(
    color = MaterialTheme.colorScheme.background,
    modifier = modifier.fillMaxSize().testTag("voltlab_ai_overlay"),
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Column(
        modifier = Modifier.fillMaxSize().then(insetsMod),
      ) {
        // Stationary Top Header Bar
        Surface(
          color = tokens.surfaceCard,
          tonalElevation = 0.dp,
          modifier = Modifier.fillMaxWidth().testTag("ai_header_bar"),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Box(
                modifier =
                  Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.accentSoftFill)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  Icons.Rounded.AutoAwesome,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(19.dp),
                )
              }

              val activeThread =
                remember(uiState.threads, uiState.activeThreadId) {
                  uiState.threads.firstOrNull { it.id == uiState.activeThreadId }
                }
              val headerTitle =
                if (tutorContext != null) {
                  strings["custom_lab_tutor_title"]
                } else {
                  activeThread?.title?.takeIf { it.isNotBlank() } ?: strings["ai_title"]
                }
              var showFullTitlePopup by remember { mutableStateOf(false) }

              Box(modifier = Modifier.weight(1f)) {
                Column(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(8.dp))
                      .clickable(enabled = headerTitle.isNotBlank()) { showFullTitlePopup = true }
                      .padding(horizontal = 2.dp, vertical = 2.dp),
                ) {
                  Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("ai_header_thread_title"),
                  )
                  Text(
                    text = "${uiState.projectName.ifBlank { project.name }} • ${uiState.activeProviderName} · ${uiState.activeModelId.ifBlank { "—" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                DropdownMenu(
                  expanded = showFullTitlePopup,
                  onDismissRequest = { showFullTitlePopup = false },
                  containerColor = tokens.surfaceElevated,
                ) {
                  Column(
                    modifier = Modifier.widthIn(min = 200.dp, max = 300.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text = strings["ai_header_full_title_label"],
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                      text = headerTitle,
                      style = MaterialTheme.typography.titleSmall,
                      color = tokens.textPrimary,
                    )
                    Text(
                      text = "${uiState.projectName.ifBlank { project.name }} • ${uiState.activeProviderName} · ${uiState.activeModelId.ifBlank { "—" }}",
                      style = MaterialTheme.typography.labelSmall,
                      color = tokens.textSecondary,
                    )
                  }
                }
              }

              Box {
                VoltLabToolbarIconButton(
                  icon = Icons.Rounded.History,
                  contentDescription = strings["ai_cd_threads"],
                  onClick = { showHistoryMenu = true },
                  modifier = Modifier.testTag("ai_history_btn"),
                )
                DropdownMenu(
                  expanded = showHistoryMenu,
                  onDismissRequest = { showHistoryMenu = false },
                  containerColor = tokens.surfaceElevated,
                ) {
                  if (uiState.threads.isEmpty()) {
                    DropdownMenuItem(
                      text = { Text(strings["ai_threads_empty"], color = tokens.textSecondary) },
                      onClick = { showHistoryMenu = false },
                    )
                  } else {
                    uiState.threads.forEach { thread ->
                      val isActive = thread.id == uiState.activeThreadId
                      DropdownMenuItem(
                        text = {
                          Text(
                            text = thread.title,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isActive) MaterialTheme.colorScheme.primary else tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 260.dp),
                          )
                        },
                        trailingIcon = {
                          IconButton(
                            onClick = {
                              showHistoryMenu = false
                              pendingDeleteThread = thread
                            },
                            modifier = Modifier.size(48.dp),
                          ) {
                            Icon(
                              Icons.Rounded.DeleteOutline,
                              contentDescription = strings["ai_thread_delete"],
                              tint = tokens.textSecondary.copy(alpha = 0.78f),
                              modifier = Modifier.size(18.dp),
                            )
                          }
                        },
                        onClick = {
                          aiViewModel.switchThread(thread.id)
                          showHistoryMenu = false
                        },
                      )
                    }
                  }
                }
              }

              VoltLabToolbarIconButton(
                icon = Icons.Rounded.AddComment,
                contentDescription = strings["ai_cd_new_chat"],
                onClick = { aiViewModel.startNewThread() },
                modifier = Modifier.testTag("ai_new_chat_btn"),
              )
              VoltLabToolbarIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = strings["ai_cd_settings"],
                active = showQuickSettingsPopup,
                onClick = { showQuickSettingsPopup = !showQuickSettingsPopup },
                modifier = Modifier.testTag("ai_header_settings_btn"),
              )
              VoltLabToolbarIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = strings["ai_cd_close"],
                onClick = onClose,
                modifier = Modifier.testTag("ai_close_btn"),
              )
            }

            if (tutorContext != null) {
              Surface(
                color = tokens.accentSoftFill,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).testTag("tutor_mode_banner"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                  Text(
                    text = strings["custom_lab_tutor_banner"],
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            } else {
              // Permission Mode Selector Strip (Explain / Assist / Build)
              VoltLabSegmentedControl(
                items = AiPermissionMode.entries,
                selected = effectiveSettings.permissionMode,
                labelProvider = { mode ->
                  when (mode) {
                    AiPermissionMode.EXPLAIN -> strings["ai_mode_explain"]
                    AiPermissionMode.ASSIST -> strings["ai_mode_assist"]
                    AiPermissionMode.BUILD -> strings["ai_mode_build"]
                  }
                },
                tagProvider = { "ai_perm_mode_${it.name}" },
                onSelect = { mode ->
                  aiViewModel.setPermissionMode(mode)
                },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }
            HorizontalDivider(color = tokens.borderSubtle)
          }
        }

        // Setup / Error Banner
        val bannerDur = if (tokens.animationsEnabled) 170 else 0
        AnimatedVisibility(
          visible = uiState.needsSetupBanner || uiState.errorBanner != null,
          enter = fadeIn(tween(bannerDur)) + expandVertically(tween(bannerDur)),
          exit = fadeOut(tween(bannerDur)) + shrinkVertically(tween(bannerDur)),
        ) {
          val isError = uiState.errorBanner != null
          Surface(
            color = if (isError) ErrorRedColor.copy(alpha = 0.12f) else tokens.accentSoftFill,
            border = BorderStroke(1.dp, if (isError) ErrorRedColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (isError) ErrorRedColor else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = if (isError) uiState.errorBanner.orEmpty() else strings["ai_setup_needed_title"],
                  style = MaterialTheme.typography.labelLarge,
                  color = tokens.textPrimary,
                )
                if (!isError) {
                  Text(
                    text = strings.format("ai_setup_needed_desc", uiState.activeProviderName),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                  )
                }
              }
              if (isError && uiState.lastFailedPrompt != null) {
                TextButton(
                  onClick = {
                    uiState.lastFailedPrompt?.let {
                      aiViewModel.sendMessage(it, effectiveSettings, activeLanguage.nativeName, strings = strings)
                    }
                  },
                  modifier = Modifier.testTag("ai_retry_btn"),
                ) {
                  Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(strings["ai_retry_btn"])
                }
              }
              OutlinedButton(
                onClick = { showQuickSettingsPopup = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 36.dp).testTag("ai_open_settings_btn"),
              ) {
                Text(strings["ai_configure_cta"], style = MaterialTheme.typography.labelMedium)
              }
            }
          }
        }

        // Main Chat / Empty State Area (shrinks smoothly above IME without moving header)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          if (uiState.messages.isEmpty()) {
            Column(
              modifier =
                Modifier
                  .fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(horizontal = 20.dp, vertical = 20.dp),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Box(
                modifier =
                  Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(tokens.accentSoftFill)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  Icons.Rounded.AutoAwesome,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(26.dp),
                )
              }
              Spacer(Modifier.height(14.dp))
              Text(
                text = if (tutorContext != null) strings["custom_lab_tutor_empty_title"] else strings["ai_empty_title"],
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary,
              )
              Spacer(Modifier.height(6.dp))
              Text(
                text = if (tutorContext != null) strings["custom_lab_tutor_empty_sub"] else strings["ai_empty_subtitle"],
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
              )
              Spacer(Modifier.height(if (tutorContext != null) 12.dp else 16.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                suggestedPrompts.forEachIndexed { idx, promptText ->
                  Surface(
                    onClick = {
                      aiViewModel.sendMessage(promptText, effectiveSettings, activeLanguage.nativeName, strings = strings)
                    },
                    shape = RoundedCornerShape(9.dp),
                    color = tokens.surfaceCard,
                    border = BorderStroke(1.dp, tokens.borderSubtle),
                    modifier = Modifier.testTag("ai_suggested_prompt_$idx"),
                  ) {
                    Text(
                      text = promptText,
                      style = MaterialTheme.typography.bodySmall,
                      color = tokens.textPrimary,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                  }
                }
              }
            }
          } else {
            LazyColumn(
              state = listState,
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.fillMaxSize().testTag("ai_messages_list"),
            ) {
              items(uiState.messages, key = { it.id }) { msg ->
                AiMessageItemView(
                  message = msg,
                  onClickComponent = onSelectComponentFromAi,
                )
              }
              uiState.pendingApproval?.let { approval ->
                item(key = "pending_approval_${approval.approvalId}") {
                  AiPendingApprovalCard(approval = approval)
                }
              }
            }
          }
        }

        // Composer Area
        Surface(
          color = tokens.surfaceCard,
          tonalElevation = 0.dp,
          modifier = Modifier.fillMaxWidth().testTag("ai_composer_bar"),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = tokens.borderSubtle)
            if (uiState.focusedComponent != null) {
              val ref = uiState.focusedComponent!!
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = tokens.accentSoftFill,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                    Text(
                      text = strings.format("ai_context_focused", "${ref.label} (${ref.typeId})"),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                      Icons.Rounded.Close,
                      contentDescription = strings["common_clear"],
                      tint = MaterialTheme.colorScheme.primary,
                      modifier =
                        Modifier
                          .size(14.dp)
                          .clickable { aiViewModel.clearFocusedComponent() },
                    )
                  }
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.Bottom,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                  Text(
                    text = strings["ai_input_placeholder"],
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary.copy(alpha = 0.78f),
                  )
                },
                singleLine = false,
                minLines = 1,
                maxLines = 5,
                keyboardOptions = com.example.ui.components.VoltLabSentenceKeyboardOptions,
                colors =
                  OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = tokens.canvasBg,
                    unfocusedContainerColor = tokens.canvasBg,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = tokens.borderSubtle,
                  ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).testTag("ai_input_field"),
              )

              if (uiState.isSending) {
                Surface(
                  onClick = { aiViewModel.cancelGeneration() },
                  shape = RoundedCornerShape(12.dp),
                  color = ErrorRedColor.copy(alpha = 0.16f),
                  border = BorderStroke(1.dp, ErrorRedColor.copy(alpha = 0.55f)),
                  modifier = Modifier.size(48.dp).testTag("ai_stop_btn"),
                ) {
                  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Stop, contentDescription = strings["ai_cd_stop"], tint = ErrorRedColor, modifier = Modifier.size(22.dp))
                  }
                }
              } else {
                val canSend = inputText.isNotBlank()
                Surface(
                  onClick = {
                    if (canSend) {
                      val toSend = inputText
                      inputText = ""
                      aiViewModel.sendMessage(toSend, effectiveSettings, activeLanguage.nativeName, strings = strings)
                    }
                  },
                  enabled = canSend,
                  shape = RoundedCornerShape(12.dp),
                  color = if (canSend) MaterialTheme.colorScheme.primary else tokens.surfaceMuted,
                  modifier = Modifier.size(48.dp).testTag("ai_send_btn"),
                ) {
                  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                      Icons.AutoMirrored.Rounded.Send,
                      contentDescription = strings["ai_cd_send"],
                      tint = if (canSend) MaterialTheme.colorScheme.primary.contrastingContentColor() else tokens.textSecondary.copy(alpha = 0.78f),
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Anchored Contextual AI Tools Settings Popup (in-place near the gear button)
      val popupAnimDur = if (tokens.animationsEnabled) 180 else 0
      AnimatedVisibility(
        visible = showQuickSettingsPopup,
        enter = fadeIn(tween(popupAnimDur)),
        exit = fadeOut(tween((popupAnimDur * 0.8f).toInt())),
      ) {
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .background(Color.Black.copy(alpha = 0.30f))
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { showQuickSettingsPopup = false },
              )
              .testTag("ai_quick_settings_scrim"),
        )
      }

      AnimatedVisibility(
        visible = showQuickSettingsPopup,
        enter =
          fadeIn(tween(popupAnimDur)) +
            scaleIn(
              tween(popupAnimDur),
              initialScale = 0.92f,
              transformOrigin = TransformOrigin(0.92f, 0.04f),
            ),
        exit =
          fadeOut(tween((popupAnimDur * 0.8f).toInt())) +
            scaleOut(
              tween((popupAnimDur * 0.8f).toInt()),
              targetScale = 0.94f,
              transformOrigin = TransformOrigin(0.92f, 0.04f),
            ),
        modifier =
          Modifier
            .align(Alignment.TopEnd)
            .let { if (isDocked) it else it.statusBarsPadding().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)) }
            .padding(top = 56.dp, start = 14.dp, end = 10.dp, bottom = 12.dp),
      ) {
        AiQuickSettingsPopupCard(
          aiViewModel = aiViewModel,
          settings = effectiveSettings,
          onVaultChanged = {
            aiViewModel.syncWorkspaceState(
              project = project,
              selectedComponentIds = selectedComponentIds,
              settings = effectiveSettings,
              strings = strings,
              tutorContext = tutorContext,
            )
          },
          onDismiss = { showQuickSettingsPopup = false },
        )
      }

      pendingDeleteThread?.let { targetThread ->
        AlertDialog(
          onDismissRequest = { pendingDeleteThread = null },
          title = { Text(strings["ai_confirm_delete_thread_title"]) },
          text = { Text(strings.format("ai_confirm_delete_thread_msg", targetThread.title)) },
          confirmButton = {
            TextButton(
              onClick = {
                aiViewModel.deleteThread(targetThread.id)
                pendingDeleteThread = null
              },
            ) {
              Text(strings["common_delete"], color = ErrorRedColor)
            }
          },
          dismissButton = {
            TextButton(onClick = { pendingDeleteThread = null }) {
              Text(strings["common_cancel"])
            }
          },
        )
      }
    }
  }
}

@Composable
private fun AiQuickSettingsPopupCard(
  aiViewModel: VoltLabAiViewModel,
  settings: AiSettings,
  onVaultChanged: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val scope = rememberCoroutineScope()

  var vaultRev by remember { mutableIntStateOf(0) }
  var keyMetaMap by remember { mutableStateOf<Map<AiProviderId, com.example.ai.security.AiKeyMetadata>>(emptyMap()) }
  LaunchedEffect(vaultRev) {
    keyMetaMap = aiViewModel.keyMetadataMapAsync()
  }

  val activeProvider = settings.activeProvider
  val descriptor = remember(activeProvider) { AiProviderCatalog.find(activeProvider) }
  val config = remember(settings, activeProvider) { settings.configFor(activeProvider) }
  val keyMeta = keyMetaMap[activeProvider]

  var keyDraft by remember(activeProvider) { mutableStateOf("") }
  var showKeyField by remember(activeProvider) { mutableStateOf(false) }
  var showKeyText by remember(activeProvider) { mutableStateOf(false) }

  var modelDraft by remember(activeProvider) { mutableStateOf(config.selectedModelId) }
  var modelDirty by remember(activeProvider) { mutableStateOf(false) }
  LaunchedEffect(activeProvider, config.selectedModelId) {
    if (!modelDirty && config.selectedModelId != modelDraft) {
      modelDraft = config.selectedModelId
    }
  }
  LaunchedEffect(activeProvider, modelDraft, modelDirty) {
    if (modelDirty) {
      kotlinx.coroutines.delay(350)
      aiViewModel.updateProviderConfig(activeProvider) { it.copy(selectedModelId = modelDraft) }
      modelDirty = false
    }
  }

  var customUrlDraft by remember(activeProvider) { mutableStateOf(config.baseUrlOverride) }
  var urlDirty by remember(activeProvider) { mutableStateOf(false) }
  LaunchedEffect(activeProvider, config.baseUrlOverride) {
    if (!urlDirty && config.baseUrlOverride != customUrlDraft) {
      customUrlDraft = config.baseUrlOverride
    }
  }
  LaunchedEffect(activeProvider, customUrlDraft, urlDirty) {
    if (urlDirty) {
      kotlinx.coroutines.delay(350)
      aiViewModel.updateProviderConfig(activeProvider) { it.copy(baseUrlOverride = customUrlDraft) }
      urlDirty = false
    }
  }
  DisposableEffect(activeProvider) {
    onDispose {
      val pendingModel = if (modelDirty) modelDraft else null
      val pendingUrl = if (urlDirty) customUrlDraft else null
      if (pendingModel != null || pendingUrl != null) {
        aiViewModel.flushProviderConfig(
          providerId = activeProvider,
          selectedModelId = pendingModel,
          baseUrlOverride = pendingUrl,
        )
      }
    }
  }

  var showDeleteKeyConfirm by remember(activeProvider) { mutableStateOf(false) }

  var isRefreshing by remember(activeProvider) { mutableStateOf(false) }
  var modelError by remember(activeProvider) { mutableStateOf<String?>(null) }
  var isTesting by remember(activeProvider) { mutableStateOf(false) }
  var testResult by remember(activeProvider) { mutableStateOf<AiConnectionTestResult?>(null) }

  val isCustom = activeProvider == AiProviderId.CUSTOM
  val customUrlValidation =
    remember(customUrlDraft, isCustom) {
      if (!isCustom || customUrlDraft.isBlank()) null
      else AiEndpointValidator.validateUrlSyntax(customUrlDraft, allowHttpLocal = true, allowPrivateHosts = true)
    }
  val isCustomConfigUrlValid =
    remember(config.baseUrlOverride, isCustom) {
      !isCustom ||
        AiEndpointValidator.validateUrlSyntax(config.baseUrlOverride, allowHttpLocal = true, allowPrivateHosts = true).isSuccess
    }
  val isConfigured = if (isCustom) isCustomConfigUrlValid else keyMeta?.isConfigured == true
  val hasError = testResult?.success == false || !modelError.isNullOrBlank() || (isCustom && customUrlValidation?.isFailure == true)
  val (statusText, statusColor) =
    when {
      hasError -> strings["ai_status_error"] to ErrorRedColor
      testResult?.success == true || isConfigured -> strings["ai_status_configured"] to SuccessGreenColor
      else -> strings["ai_status_unconfigured"] to WarningAmberColor
    }

  Surface(
    color = tokens.surfaceElevated,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, tokens.borderStrong),
    shadowElevation = 10.dp,
    tonalElevation = 0.dp,
    modifier =
      Modifier
        .widthIn(max = 380.dp)
        .heightIn(max = 520.dp)
        .pointerInput(Unit) {
          detectTapGestures {}
        }
        .testTag("ai_quick_settings_popup"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      // Popup Header
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = strings["ai_settings_title"],
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary,
            maxLines = 1,
          )
          Text(
            text = "${descriptor.displayName} • ${settings.resolvedModelId(activeProvider)}",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        VoltLabStatusPill(text = statusText, color = statusColor)
        VoltLabToolbarIconButton(
          icon = Icons.Rounded.Close,
          contentDescription = strings["common_close"],
          buttonSize = 34.dp,
          iconSize = 18.dp,
          onClick = onDismiss,
          modifier = Modifier.testTag("ai_quick_settings_close_btn"),
        )
      }
      HorizontalDivider(color = tokens.borderSubtle)

      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Provider Selector Row
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth().testTag("ai_quick_provider_row"),
        ) {
          items(AiProviderCatalog.all, key = { it.id.name }) { desc ->
            val selected = desc.id == activeProvider
            val ready =
              if (desc.id == AiProviderId.CUSTOM) {
                AiEndpointValidator.validateUrlSyntax(
                  settings.configFor(desc.id).baseUrlOverride,
                  allowHttpLocal = true,
                  allowPrivateHosts = true,
                ).isSuccess
              } else {
                keyMetaMap[desc.id]?.isConfigured == true
              }
            Surface(
              onClick = {
                scope.launch { aiViewModel.selectActiveProvider(desc.id) }
              },
              shape = RoundedCornerShape(10.dp),
              color = if (selected) tokens.accentSoftFill else tokens.surfaceCard,
              border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else tokens.borderSubtle),
              modifier = Modifier.testTag("ai_quick_provider_${desc.id.name}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
              ) {
                AiProviderLogoBox(providerId = desc.id, selected = selected, size = 22.dp)
                Text(
                  text = desc.displayName,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (selected) tokens.textPrimary else tokens.textSecondary,
                  maxLines = 1,
                )
                Box(
                  modifier =
                    Modifier
                      .size(7.dp)
                      .clip(CircleShape)
                      .background(if (ready) SuccessGreenColor else tokens.borderStrong),
                )
              }
            }
          }
        }

        // API Key Inline Card
        Surface(
          color = tokens.surfaceMuted,
          border = BorderStroke(1.dp, tokens.borderSubtle),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(strings["ai_settings_api_key"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                Text(
                  text =
                    if (keyMeta?.isConfigured == true) "${strings["ai_settings_key_stored"]} (${keyMeta.maskedPreview})"
                    else if (isCustom) strings["ai_settings_key_optional_custom"]
                    else strings["ai_settings_key_not_set"],
                  style = MaterialTheme.typography.labelSmall,
                  color = if (keyMeta?.isConfigured == true) SuccessGreenColor else tokens.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              if (keyMeta?.isConfigured == true) {
                IconButton(
                  onClick = { showDeleteKeyConfirm = true },
                  modifier = Modifier.size(34.dp).testTag("ai_quick_delete_key_btn"),
                ) {
                  Icon(Icons.Rounded.DeleteOutline, contentDescription = strings["ai_settings_delete_key"], tint = ErrorRedColor, modifier = Modifier.size(18.dp))
                }
              }
              OutlinedButton(
                onClick = {
                  keyDraft = ""
                  showKeyText = false
                  showKeyField = !showKeyField
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.heightIn(min = 36.dp).testTag("ai_quick_key_toggle_btn"),
              ) {
                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                  text = if (keyMeta?.isConfigured == true) strings["ai_settings_replace_key"] else strings["ai_settings_enter_key"],
                  style = MaterialTheme.typography.labelMedium,
                )
              }
            }

            AnimatedVisibility(visible = showKeyField) {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                  value = keyDraft,
                  onValueChange = { keyDraft = it },
                  label = { Text(strings["ai_settings_api_key"]) },
                  placeholder = { Text(descriptor.keyPlaceholder) },
                  singleLine = true,
                  visualTransformation = if (showKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                  trailingIcon = {
                    IconButton(onClick = { showKeyText = !showKeyText }) {
                      Icon(if (showKeyText) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = null)
                    }
                  },
                  shape = RoundedCornerShape(9.dp),
                  modifier = Modifier.fillMaxWidth().testTag("ai_quick_key_input"),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                  TextButton(onClick = { showKeyField = false; keyDraft = "" }) { Text(strings["common_cancel"]) }
                  Spacer(Modifier.width(6.dp))
                  Button(
                    enabled = keyDraft.isNotBlank(),
                    onClick = {
                      val toSave = keyDraft
                      scope.launch {
                        val saved = aiViewModel.saveApiKeyAsync(activeProvider, toSave)
                        keyDraft = ""
                        showKeyField = false
                        showKeyText = false
                        vaultRev++
                        testResult = if (!saved) AiConnectionTestResult(false, strings["ai_settings_keystore_error"]) else null
                        onVaultChanged()
                      }
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("ai_quick_save_key_btn"),
                  ) {
                    Text(strings["common_save"])
                  }
                }
              }
            }
          }
        }

        // Custom Endpoint URL or Region Presets
        if (isCustom) {
          val isCustomUrlError = customUrlValidation?.isFailure == true
          val isPlaintextHttp =
            !isCustomUrlError &&
              customUrlDraft.trim().startsWith("http://", ignoreCase = true)
          OutlinedTextField(
            value = customUrlDraft,
            onValueChange = { url ->
              customUrlDraft = url
              urlDirty = true
            },
            label = { Text(strings["ai_settings_custom_base_url"]) },
            placeholder = { Text("https://api.example.com/v1") },
            isError = isCustomUrlError,
            supportingText =
              when {
                isCustomUrlError -> {
                  { Text(strings["ai_endpoint_invalid"], color = ErrorRedColor) }
                }
                isPlaintextHttp -> {
                  { Text(strings["ai_endpoint_http_warning"], color = WarningAmberColor) }
                }
                else -> null
              },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().testTag("ai_quick_custom_base_url"),
          )
        } else if (descriptor.endpointPresets.isNotEmpty()) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            items(descriptor.endpointPresets, key = { it.id }) { preset ->
              val selected =
                config.endpointPresetId == preset.id ||
                  (config.endpointPresetId.isBlank() && preset == descriptor.endpointPresets.first())
              VoltLabFilterChip(
                selected = selected,
                label = strings[preset.labelKey],
                onClick = {
                  scope.launch {
                    aiViewModel.updateProviderConfig(activeProvider) {
                      it.copy(endpointPresetId = preset.id, baseUrlOverride = preset.baseUrl)
                    }
                  }
                },
              )
            }
          }
        }

        // Model Input + Reset + Refresh + Horizontal Chips
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = modelDraft,
            onValueChange = { mid ->
              modelDraft = mid
              modelDirty = true
            },
            label = { Text(strings["ai_settings_model_id"]) },
            placeholder = { Text(descriptor.defaultModelId.ifBlank { "model-id" }) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f).testTag("ai_quick_model_input"),
          )
          if (descriptor.defaultModelId.isNotBlank()) {
            val canReset = modelDraft.trim() != descriptor.defaultModelId
            Surface(
              onClick = {
                modelDraft = descriptor.defaultModelId
                modelDirty = false
                scope.launch {
                  aiViewModel.updateProviderConfig(activeProvider) { it.copy(selectedModelId = descriptor.defaultModelId) }
                }
              },
              enabled = canReset,
              shape = RoundedCornerShape(10.dp),
              color = if (canReset) tokens.surfaceMuted else tokens.surfaceMuted.copy(alpha = 0.55f),
              border = BorderStroke(1.dp, if (canReset) tokens.borderStrong else tokens.borderSubtle),
              modifier = Modifier.padding(top = 8.dp).size(56.dp).testTag("ai_quick_reset_model_btn"),
            ) {
              Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                  Icons.AutoMirrored.Rounded.Undo,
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
                  isRefreshing = true
                  modelError = null
                  try {
                    val effectiveForCall =
                      settings.copy(
                        providerConfigs =
                          settings.providerConfigs +
                            (activeProvider to config.copy(selectedModelId = modelDraft, baseUrlOverride = if (isCustom) customUrlDraft else config.baseUrlOverride))
                      )
                    aiViewModel.refreshProviderModels(activeProvider, effectiveForCall)
                  } catch (e: CancellationException) {
                    throw e
                  } catch (e: AiProviderException) {
                    val secrets = runCatching { aiViewModel.knownSecretValuesAsync() }.getOrDefault(emptyList())
                    modelError =
                      if (e.httpStatus == 404 || e.httpStatus == 405) strings["ai_models_discovery_unavailable"]
                      else AiSecretRedactor.redact(e.message.ifBlank { strings["ai_err_fetch_models"] }, secrets)
                  } catch (e: Exception) {
                    val secrets = runCatching { aiViewModel.knownSecretValuesAsync() }.getOrDefault(emptyList())
                    modelError = AiSecretRedactor.redact(e.message ?: strings["ai_err_fetch_models"], secrets)
                  } finally {
                    isRefreshing = false
                  }
                }
              },
              enabled = !isRefreshing,
              shape = RoundedCornerShape(10.dp),
              color = tokens.surfaceMuted,
              border = BorderStroke(1.dp, tokens.borderStrong),
              modifier = Modifier.padding(top = 8.dp).size(56.dp).testTag("ai_quick_refresh_models_btn"),
            ) {
              Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (isRefreshing) {
                  CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                  Icon(Icons.Rounded.Refresh, contentDescription = strings["ai_settings_refresh_models"], tint = tokens.textPrimary, modifier = Modifier.size(20.dp))
                }
              }
            }
          }
        }

        if (!modelError.isNullOrBlank()) {
          Text(modelError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = ErrorRedColor)
        }

        val quickModels =
          remember(descriptor.curatedModels, config.discoveredModels) {
            val seen = mutableSetOf<String>()
            buildList {
              descriptor.curatedModels.forEach { if (seen.add(it.id)) add(it) }
              config.discoveredModels.take(12).forEach { if (seen.add(it.id)) add(it) }
            }
          }
        if (quickModels.isNotEmpty()) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            items(quickModels, key = { "q_${it.id}" }) { m ->
              val selected = modelDraft.trim().ifBlank { descriptor.defaultModelId } == m.id
              VoltLabFilterChip(
                selected = selected,
                label = m.displayName,
                onClick = {
                  modelDraft = m.id
                  modelDirty = false
                  scope.launch {
                    aiViewModel.updateProviderConfig(activeProvider) { it.copy(selectedModelId = m.id) }
                  }
                },
              )
            }
          }
        }

        // Quick Toggles: Streaming & Tools
        Surface(
          color = tokens.surfaceMuted,
          border = BorderStroke(1.dp, tokens.borderSubtle),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(strings["ai_settings_streaming"], style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary, modifier = Modifier.weight(1f))
              Switch(
                checked = settings.streamingEnabled,
                onCheckedChange = { enabled ->
                  scope.launch { aiViewModel.updateSettings { it.copy(streamingEnabled = enabled) } }
                },
                modifier = Modifier.testTag("ai_quick_streaming_switch"),
              )
            }
            HorizontalDivider(color = tokens.borderSubtle)
            Row(
              modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(strings["ai_settings_tool_calling"], style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary, modifier = Modifier.weight(1f))
              Switch(
                checked = settings.toolCallingEnabled,
                onCheckedChange = { enabled ->
                  scope.launch { aiViewModel.updateSettings { it.copy(toolCallingEnabled = enabled) } }
                },
                modifier = Modifier.testTag("ai_quick_tools_switch"),
              )
            }
          }
        }

        // Connection Test Action & Feedback
        Button(
          onClick = {
            scope.launch {
              isTesting = true
              testResult = null
              try {
                val effectiveForTest =
                  settings.copy(
                    providerConfigs =
                      settings.providerConfigs +
                        (activeProvider to config.copy(selectedModelId = modelDraft, baseUrlOverride = if (isCustom) customUrlDraft else config.baseUrlOverride))
                  )
                testResult = aiViewModel.testProviderConnection(activeProvider, effectiveForTest)
              } catch (e: CancellationException) {
                throw e
              } catch (e: Exception) {
                val secrets = runCatching { aiViewModel.knownSecretValuesAsync() }.getOrDefault(emptyList())
                testResult =
                  AiConnectionTestResult(
                    false,
                    AiSecretRedactor.redact(e.message ?: strings["ai_err_test_connection"], secrets),
                  )
              } finally {
                isTesting = false
              }
            }
          },
          enabled = !isTesting,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp).testTag("ai_quick_test_btn"),
        ) {
          if (isTesting) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            Spacer(Modifier.width(8.dp))
          }
          Text(strings["ai_settings_test_connection"])
        }

        testResult?.let { res ->
          Surface(
            color = if (res.success) SuccessGreenColor.copy(alpha = 0.12f) else ErrorRedColor.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, if (res.success) SuccessGreenColor.copy(alpha = 0.45f) else ErrorRedColor.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(9.dp),
            modifier = Modifier.fillMaxWidth().testTag("ai_quick_test_result"),
          ) {
            Text(
              text = if (res.latencyMs > 0) "${res.message} (${res.latencyMs} ms)" else res.message,
              style = MaterialTheme.typography.bodySmall,
              color = if (res.success) SuccessGreenColor else ErrorRedColor,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
          }
        }
      }
    }
  }

  if (showDeleteKeyConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteKeyConfirm = false },
      title = { Text(strings["ai_confirm_delete_key_title"]) },
      text = { Text(strings.format("ai_confirm_delete_key_msg", descriptor.displayName)) },
      confirmButton = {
        TextButton(
          onClick = {
            showDeleteKeyConfirm = false
            scope.launch {
              aiViewModel.deleteApiKeyAsync(activeProvider)
              vaultRev++
              testResult = null
              onVaultChanged()
            }
          },
        ) {
          Text(strings["common_delete"], color = ErrorRedColor)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteKeyConfirm = false }) {
          Text(strings["common_cancel"])
        }
      },
    )
  }
}

@Composable
private fun AiMessageItemView(
  message: AiChatMessage,
  onClickComponent: (AiComponentRef) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current

  if (message.role == AiChatRole.USER) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.End,
    ) {
      Surface(
        color = tokens.accentSoftFill,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(14.dp, 14.dp, 4.dp, 14.dp),
        modifier = Modifier.fillMaxWidth(0.86f),
      ) {
        Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          if (message.selectedComponentContext != null) {
            Text(
              text = strings.format("ai_context_focused", message.selectedComponentContext.label),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Text(
            text = message.text,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textPrimary,
          )
        }
      }
    }
    return
  }

  var toolsExpanded by remember(message.id, message.isStreaming) { mutableStateOf(message.isStreaming) }

  Surface(
    color = tokens.surfaceCard,
    border =
      BorderStroke(
        1.dp,
        if (message.isError) ErrorRedColor.copy(alpha = 0.45f) else tokens.borderSubtle,
      ),
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(
            Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = if (message.modelId.isNotBlank()) "${message.providerName} · ${message.modelId}" else strings["ai_title"],
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
          )
        }
        if (message.isStreaming) {
          CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
        } else if (message.wasCancelled) {
          Text(
            text = strings["ai_cancelled_tag"],
            style = MaterialTheme.typography.labelSmall,
            color = WarningAmberColor,
          )
        }
      }

      if (message.toolActivities.isNotEmpty()) {
        Surface(
          color = tokens.surfaceMuted.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, tokens.borderSubtle),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.fillMaxWidth().testTag("ai_tool_activity_panel"),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clickable { toolsExpanded = !toolsExpanded }
                  .padding(horizontal = 10.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Rounded.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
              Text(
                text = strings.format("ai_tools_used", message.toolActivities.size),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f),
              )
              Icon(
                if (toolsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = tokens.textSecondary,
                modifier = Modifier.size(16.dp),
              )
            }
            AnimatedVisibility(visible = toolsExpanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
              Column(
                modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                message.toolActivities.forEach { act ->
                  ToolActivityRow(act)
                }
              }
            }
          }
        }
      }

      if (message.text.isNotBlank()) {
        VoltLabMarkdown(markdown = message.text)
      }

      if (message.referencedComponents.isNotEmpty()) {
        VoltLabComponentRefChips(
          refs = message.referencedComponents,
          onClickComponent = onClickComponent,
        )
      }
    }
  }
}

@Composable
private fun ToolActivityRow(item: AiToolActivityItem) {
  val tokens = VoltLabThemeTokens.current
  val statusColor =
    when (item.state) {
      AiToolActivityState.RUNNING -> MaterialTheme.colorScheme.primary
      AiToolActivityState.SUCCEEDED -> SuccessGreenColor
      AiToolActivityState.RETRY_RECOVERED -> WarningAmberColor
      AiToolActivityState.REJECTED -> WarningAmberColor
      AiToolActivityState.FAILED -> ErrorRedColor
    }
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(7.dp),
  ) {
    when (item.state) {
      AiToolActivityState.RUNNING ->
        CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = statusColor)
      AiToolActivityState.SUCCEEDED, AiToolActivityState.RETRY_RECOVERED ->
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = statusColor, modifier = Modifier.size(14.dp))
      AiToolActivityState.REJECTED ->
        Icon(Icons.Rounded.Block, contentDescription = null, tint = statusColor, modifier = Modifier.size(14.dp))
      AiToolActivityState.FAILED ->
        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = statusColor, modifier = Modifier.size(14.dp))
    }
    Text(
      text = item.summary,
      style = MaterialTheme.typography.bodySmall,
      color = tokens.textSecondary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun AiPendingApprovalCard(approval: AiPendingApproval) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current

  Surface(
    color = tokens.surfaceElevated,
    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.fillMaxWidth().testTag("ai_approval_card"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Rounded.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(strings["ai_approval_badge"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          Text(approval.title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        approval.items.forEach { item ->
          Surface(
            color = if (item.isDestructive) ErrorRedColor.copy(alpha = 0.09f) else tokens.surfaceMuted.copy(alpha = 0.65f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
              Text(
                text = item.actionTitle,
                style = MaterialTheme.typography.labelLarge,
                color = if (item.isDestructive) ErrorRedColor else tokens.textPrimary,
              )
              if (item.detail.isNotBlank()) {
                Text(
                  text = item.detail,
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textSecondary,
                )
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = { approval.onDecision(false) },
          modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("ai_approval_reject_btn"),
        ) {
          Text(strings["ai_approval_reject"])
        }
        Button(
          onClick = { approval.onDecision(true) },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.primary.contrastingContentColor(),
            ),
          modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("ai_approval_approve_btn"),
        ) {
          Text(strings["ai_approval_approve"])
        }
      }
    }
  }
}
