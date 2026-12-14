package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.i18n.LocalStrings
import com.example.ui.components.VoltLabDialog
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import java.util.Locale

private const val MAX_RELEASE_NOTES_CHARS = 4000

fun openExternalUrlSafely(context: Context, url: String): Boolean {
  val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return false
  val scheme = parsed.scheme?.lowercase(Locale.ROOT)
  if (scheme != "https") return false
  val intent =
    Intent(Intent.ACTION_VIEW, parsed).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  return runCatching {
    context.startActivity(intent)
    true
  }.getOrDefault(false)
}

fun formatByteSize(bytes: Long): String {
  if (bytes <= 0L) return ""
  return when {
    bytes >= 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MiB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.ROOT, "%.0f KiB", bytes / 1024.0)
    else -> "$bytes B"
  }
}

@Composable
fun VoltLabUpdateDialog(
  update: AvailableAppUpdate,
  downloadState: UpdateDownloadState,
  onDownloadUpdate: () -> Unit,
  onCancelDownload: () -> Unit,
  onDismiss: (suppressVersion: Boolean) -> Unit,
  onOpenInstallPermissionSettings: () -> Unit,
  onRetryInstall: () -> Unit,
  onOpenExternalRelease: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  var neverShowAgain by rememberSaveable(update.normalizedVersion) { mutableStateOf(false) }

  when (downloadState) {
    UpdateDownloadState.Idle -> {
      VoltLabDialog(
        onDismissRequest = { onDismiss(neverShowAgain) },
        title = strings["update_dialog_title"],
        subtitle = strings.format("update_dialog_subtitle", BuildConfig.VERSION_NAME, update.normalizedVersion),
        buttons = {
          TextButton(
            onClick = { onDismiss(neverShowAgain) },
            modifier = Modifier.testTag("update_cancel_btn"),
          ) {
            Text(strings["common_cancel"])
          }
          Spacer(Modifier.width(8.dp))
          if (update.apkDownloadUrl != null) {
            Button(
              onClick = onDownloadUpdate,
              shape = RoundedCornerShape(9.dp),
              modifier = Modifier.heightIn(min = 42.dp).testTag("update_download_btn"),
            ) {
              Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(17.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings["update_btn_download"])
            }
          } else {
            Button(
              onClick = onOpenExternalRelease,
              shape = RoundedCornerShape(9.dp),
              modifier = Modifier.heightIn(min = 42.dp).testTag("update_open_release_btn"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings["update_btn_view_release"])
            }
          }
        },
      ) {
        // Version comparison pill + release title
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(tokens.accentSoftFill)
              .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.SystemUpdate,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = update.releaseTitle,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = tokens.textPrimary,
            )
            val sizeLabel = formatByteSize(update.apkSizeBytes)
            val assetInfo =
              when {
                update.apkAssetName != null && sizeLabel.isNotEmpty() -> "${update.apkAssetName} • $sizeLabel"
                update.apkAssetName != null -> update.apkAssetName
                else -> strings["update_no_apk_note"]
              }
            Text(
              text = assetInfo,
              style = TabularMonoMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }

        if (update.releaseNotes.isNotBlank()) {
          val displayedNotes =
            remember(update.releaseNotes) {
              if (update.releaseNotes.length > MAX_RELEASE_NOTES_CHARS) {
                update.releaseNotes.take(MAX_RELEASE_NOTES_CHARS).trimEnd() + "…"
              } else {
                update.releaseNotes
              }
            }
          Surface(
            color = tokens.surfaceMuted,
            border = BorderStroke(1.dp, tokens.borderSubtle),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp),
          ) {
            Column(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .verticalScroll(rememberScrollState())
                  .padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = strings["update_release_notes_label"],
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
              )
              Text(
                text = displayedNotes,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textPrimary,
              )
            }
          }
        }

        // Never show again for this version checkbox
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(9.dp))
              .clickable { neverShowAgain = !neverShowAgain }
              .padding(vertical = 4.dp)
              .testTag("update_never_show_row"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Checkbox(
            checked = neverShowAgain,
            onCheckedChange = { neverShowAgain = it },
            modifier = Modifier.testTag("update_never_show_checkbox"),
          )
          Text(
            text = strings["update_never_show_version"],
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    is UpdateDownloadState.Downloading -> {
      val total = downloadState.totalBytes
      val read = downloadState.bytesRead
      val progress = if (total > 0L) (read.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
      VoltLabDialog(
        onDismissRequest = onCancelDownload,
        title = strings["update_downloading_title"],
        subtitle = update.apkAssetName ?: "VoltLab-${update.normalizedVersion}.apk",
        buttons = {
          TextButton(
            onClick = onCancelDownload,
            modifier = Modifier.testTag("update_cancel_download_btn"),
          ) {
            Text(strings["common_cancel"])
          }
        },
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (progress != null) {
            LinearProgressIndicator(
              progress = { progress },
              modifier = Modifier.fillMaxWidth(),
            )
            val readLabel = formatByteSize(read).ifEmpty { "0 B" }
            val totalLabel = formatByteSize(total)
            Text(
              text = "$readLabel / $totalLabel (${(progress * 100).toInt()}%)",
              style = TabularMonoMedium,
              color = tokens.textSecondary,
            )
          } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (read > 0L) {
              Text(
                text = formatByteSize(read),
                style = TabularMonoMedium,
                color = tokens.textSecondary,
              )
            }
          }
        }
      }
    }

    UpdateDownloadState.Verifying -> {
      VoltLabDialog(
        onDismissRequest = onCancelDownload,
        title = strings["update_verifying_title"],
        subtitle = strings["update_verifying_sub"],
        buttons = {
          TextButton(
            onClick = onCancelDownload,
            modifier = Modifier.testTag("update_cancel_verify_btn"),
          ) {
            Text(strings["common_cancel"])
          }
        },
      ) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }
    }

    is UpdateDownloadState.NeedsInstallPermission -> {
      VoltLabDialog(
        onDismissRequest = { onDismiss(false) },
        title = strings["update_perm_title"],
        subtitle = strings["update_perm_sub"],
        buttons = {
          TextButton(onClick = { onDismiss(false) }) { Text(strings["common_cancel"]) }
          Spacer(Modifier.width(8.dp))
          OutlinedButton(
            onClick = onRetryInstall,
            shape = RoundedCornerShape(9.dp),
          ) {
            Text(strings["update_perm_install_now"])
          }
          Spacer(Modifier.width(8.dp))
          Button(
            onClick = onOpenInstallPermissionSettings,
            shape = RoundedCornerShape(9.dp),
          ) {
            Text(strings["update_perm_open_settings"])
          }
        },
      ) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(WarningAmberColor.copy(alpha = 0.12f))
              .border(1.dp, WarningAmberColor.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
              .padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Rounded.Warning, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(20.dp))
          Text(
            text = strings["update_perm_detail"],
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textPrimary,
          )
        }
      }
    }

    is UpdateDownloadState.ReadyToInstall -> {
      VoltLabDialog(
        onDismissRequest = { onDismiss(false) },
        title = strings["update_ready_title"],
        subtitle = strings.format("update_ready_sub", update.normalizedVersion),
        buttons = {
          TextButton(onClick = { onDismiss(false) }) { Text(strings["common_close"]) }
          Spacer(Modifier.width(8.dp))
          Button(onClick = onRetryInstall, shape = RoundedCornerShape(9.dp)) {
            Text(strings["update_perm_install_now"])
          }
        },
      ) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(SuccessGreenColor.copy(alpha = 0.12f))
              .border(1.dp, SuccessGreenColor.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
              .padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = SuccessGreenColor, modifier = Modifier.size(20.dp))
          Text(
            text = downloadState.apkFile.name,
            style = TabularMonoMedium,
            color = tokens.textPrimary,
          )
        }
      }
    }

    is UpdateDownloadState.Failed -> {
      val reason =
        when (downloadState.errorType) {
          UpdateDownloadError.NO_APK_ASSET -> strings["update_err_no_apk"]
          UpdateDownloadError.DOWNLOAD_FAILED -> strings["update_err_download"]
          UpdateDownloadError.PACKAGE_MISMATCH -> strings["update_err_pkg_mismatch"]
          UpdateDownloadError.DOWNGRADE_BLOCKED -> strings["update_err_downgrade"]
          UpdateDownloadError.SIGNATURE_MISMATCH -> strings["update_err_sig_mismatch"]
          UpdateDownloadError.INVALID_ARCHIVE -> strings["update_err_invalid_apk"]
          UpdateDownloadError.INSTALL_LAUNCH_FAILED -> strings["update_err_install_launch"]
        }
      VoltLabDialog(
        onDismissRequest = { onDismiss(false) },
        title = strings["update_err_title"],
        subtitle = reason,
        buttons = {
          TextButton(onClick = { onDismiss(false) }) { Text(strings["common_close"]) }
          Spacer(Modifier.width(8.dp))
          OutlinedButton(onClick = onOpenExternalRelease, shape = RoundedCornerShape(9.dp)) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(strings["update_btn_view_release"])
          }
        },
      ) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(ErrorRedColor.copy(alpha = 0.10f))
              .border(1.dp, ErrorRedColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
              .padding(12.dp),
        ) {
          Text(
            text = if (downloadState.detail.isNotBlank()) "$reason (${downloadState.detail})" else reason,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textPrimary,
          )
        }
      }
    }
  }
}
