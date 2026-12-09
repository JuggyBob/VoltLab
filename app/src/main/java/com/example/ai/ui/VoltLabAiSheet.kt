package com.example.ai.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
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
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.model.AiChatMessage
import com.example.ai.model.AiChatRole
import com.example.ai.model.AiComponentRef
import com.example.ai.model.AiPendingApproval
import com.example.ai.model.AiPermissionMode
import com.example.ai.model.AiSettings
import com.example.ai.model.AiToolActivityItem
import com.example.ai.model.AiToolActivityState
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalStrings
import com.example.model.CircuitProject
import com.example.model.SimulationSnapshot
import com.example.ui.components.VoltLabSegmentedControl
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import com.example.ui.theme.contrastingContentColor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoltLabAiOverlay(
  aiViewModel: VoltLabAiViewModel,
  aiSettings: AiSettings,
  project: CircuitProject,
  simulation: SimulationSnapshot,
  selectedComponentIds: Set<String>,
  onClose: () -> Unit,
  onOpenAiSettings: () -> Unit,
  onSelectComponentFromAi: (AiComponentRef) -> Unit,
) {
  BackHandler(onBack = onClose)

  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val activeLanguage = LocalAppLanguage.current
  val uiState by aiViewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(project, selectedComponentIds, aiSettings) {
    aiViewModel.syncWorkspaceState(project, selectedComponentIds, aiSettings)
  }

  var inputText by rememberSaveable { mutableStateOf("") }
  var showHistoryMenu by remember { mutableStateOf(false) }
  val listState = rememberLazyListState()

  LaunchedEffect(uiState.messages.size, uiState.messages.lastOrNull()?.text?.length, uiState.pendingApproval) {
    val total = uiState.messages.size + if (uiState.pendingApproval != null) 1 else 0
    if (total > 0) {
      listState.animateScrollToItem(total - 1)
    }
  }

  val suggestedPrompts =
    remember(project.id, project.components.size, simulation.status, simulation.warnings.size, uiState.focusedComponent, strings) {
      aiViewModel.buildSuggestedPrompts(project, simulation, uiState.focusedComponent, strings)
    }

  Surface(
    color = MaterialTheme.colorScheme.background,
    modifier = Modifier.fillMaxSize().testTag("voltlab_ai_overlay"),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding()
          .imePadding(),
    ) {
      // Top Header Bar
      Surface(
        color = tokens.surfaceCard,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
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

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = strings["ai_title"],
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary,
                maxLines = 1,
              )
              Text(
                text = "${uiState.projectName.ifBlank { project.name }} • ${uiState.activeProviderName} · ${uiState.activeModelId.ifBlank { "—" }}",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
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
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                          Text(
                            text = thread.title,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isActive) MaterialTheme.colorScheme.primary else tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                          )
                          IconButton(
                            onClick = {
                              aiViewModel.deleteThread(thread.id)
                            },
                            modifier = Modifier.size(28.dp),
                          ) {
                            Icon(
                              Icons.Rounded.DeleteOutline,
                              contentDescription = strings["ai_thread_delete"],
                              tint = tokens.textSecondary.copy(alpha = 0.78f),
                              modifier = Modifier.size(16.dp),
                            )
                          }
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
              onClick = onOpenAiSettings,
              modifier = Modifier.testTag("ai_header_settings_btn"),
            )
            VoltLabToolbarIconButton(
              icon = Icons.Rounded.Close,
              contentDescription = strings["ai_cd_close"],
              onClick = onClose,
              modifier = Modifier.testTag("ai_close_btn"),
            )
          }

          // Permission Mode Selector Strip (Explain / Assist / Build)
          VoltLabSegmentedControl(
            items = AiPermissionMode.entries,
            selected = aiSettings.permissionMode,
            labelProvider = { mode ->
              when (mode) {
                AiPermissionMode.EXPLAIN -> strings["ai_mode_explain"]
                AiPermissionMode.ASSIST -> strings["ai_mode_assist"]
                AiPermissionMode.BUILD -> strings["ai_mode_build"]
              }
            },
            tagProvider = { "ai_perm_mode_${it.name}" },
            onSelect = { aiViewModel.setPermissionMode(it) },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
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
                    aiViewModel.sendMessage(it, aiSettings, activeLanguage.nativeName)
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
              onClick = onOpenAiSettings,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.heightIn(min = 36.dp).testTag("ai_open_settings_btn"),
            ) {
              Text(strings["ai_configure_cta"], style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      }

      // Main Chat / Empty State Area
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        if (uiState.messages.isEmpty()) {
          Column(
            modifier =
              Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 24.dp),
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
              text = strings["ai_empty_title"],
              style = MaterialTheme.typography.titleMedium,
              color = tokens.textPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
              text = strings["ai_empty_subtitle"],
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textSecondary,
            )
            Spacer(Modifier.height(18.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              suggestedPrompts.forEachIndexed { idx, promptText ->
                Surface(
                  onClick = {
                    aiViewModel.sendMessage(promptText, aiSettings, activeLanguage.nativeName)
                  },
                  shape = RoundedCornerShape(10.dp),
                  color = tokens.surfaceCard,
                  border = BorderStroke(1.dp, tokens.borderSubtle),
                  modifier = Modifier.testTag("ai_suggested_prompt_$idx"),
                ) {
                  Text(
                    text = promptText,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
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
        modifier = Modifier.fillMaxWidth(),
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
              maxLines = 4,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
              keyboardActions =
                KeyboardActions(
                  onSend = {
                    if (!uiState.isSending && inputText.isNotBlank()) {
                      val toSend = inputText
                      inputText = ""
                      aiViewModel.sendMessage(toSend, aiSettings, activeLanguage.nativeName)
                    }
                  }
                ),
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
                Box(contentAlignment = Alignment.Center) {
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
                    aiViewModel.sendMessage(toSend, aiSettings, activeLanguage.nativeName)
                  }
                },
                enabled = canSend,
                shape = RoundedCornerShape(12.dp),
                color = if (canSend) MaterialTheme.colorScheme.primary else tokens.surfaceMuted,
                modifier = Modifier.size(48.dp).testTag("ai_send_btn"),
              ) {
                Box(contentAlignment = Alignment.Center) {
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
