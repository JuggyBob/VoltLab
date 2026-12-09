package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

object ApkUpdateInstaller {
  private const val UPDATES_DIR_NAME = "updates"

  suspend fun downloadAndVerifyApk(
    context: Context,
    update: AvailableAppUpdate,
    currentVersionCode: Long,
    currentVersionName: String,
    onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
    onVerifying: () -> Unit,
  ): UpdateDownloadState {
    val downloadUrl = update.apkDownloadUrl
    if (downloadUrl.isNullOrBlank() || !downloadUrl.startsWith("https://", ignoreCase = true)) {
      return UpdateDownloadState.Failed(UpdateDownloadError.NO_APK_ASSET)
    }

    val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }
    // Remove previous cached update artifacts before downloading a fresh package.
    updatesDir.listFiles()?.forEach { oldFile ->
      runCatching { oldFile.delete() }
    }

    val safeName =
      (update.apkAssetName ?: "VoltLab-${update.normalizedVersion}.apk")
        .replace(Regex("[^A-Za-z0-9._-]"), "_")
    val partFile = File(updatesDir, "$safeName.part")
    val finalFile = File(updatesDir, safeName)

    val downloadFailure =
      withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
          conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.android.package-archive, application/octet-stream")
            setRequestProperty("User-Agent", "VoltLab-Android/$currentVersionName")
          }

          val status = conn.responseCode
          if (status !in 200..299) {
            return@withContext UpdateDownloadState.Failed(
              UpdateDownloadError.DOWNLOAD_FAILED,
              "HTTP $status",
            )
          }

          val contentLength =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
              conn.contentLengthLong.takeIf { it > 0L } ?: update.apkSizeBytes
            } else {
              conn.contentLength.toLong().takeIf { it > 0L } ?: update.apkSizeBytes
            }

          onProgress(0L, contentLength)
          val buffer = ByteArray(16 * 1024)
          var totalRead = 0L
          var lastReportedBytes = 0L

          conn.inputStream.use { input ->
            FileOutputStream(partFile).use { output ->
              while (true) {
                coroutineContext.ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) {
                  output.write(buffer, 0, count)
                  totalRead += count
                  if (totalRead - lastReportedBytes >= 32 * 1024 || (contentLength > 0 && totalRead >= contentLength)) {
                    lastReportedBytes = totalRead
                    onProgress(totalRead, contentLength)
                  }
                }
              }
            }
          }

          if (totalRead <= 0L || !partFile.exists()) {
            partFile.delete()
            return@withContext UpdateDownloadState.Failed(UpdateDownloadError.DOWNLOAD_FAILED, "Empty APK payload")
          }
          if (finalFile.exists()) finalFile.delete()
          if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
          }
          null
        } catch (e: kotlinx.coroutines.CancellationException) {
          partFile.delete()
          throw e
        } catch (e: Exception) {
          partFile.delete()
          UpdateDownloadState.Failed(UpdateDownloadError.DOWNLOAD_FAILED, e.message ?: "Download error")
        } finally {
          conn?.disconnect()
        }
      }

    if (downloadFailure != null) {
      return downloadFailure
    }

    onVerifying()

    val verificationResult =
      withContext(Dispatchers.IO) {
        verifyDownloadedApk(
          context = context,
          apkFile = finalFile,
          currentVersionCode = currentVersionCode,
          currentVersionName = currentVersionName,
        )
      }
    if (verificationResult != null) {
      runCatching { finalFile.delete() }
      return verificationResult
    }

    return if (canInstallPackages(context)) {
      UpdateDownloadState.ReadyToInstall(finalFile)
    } else {
      UpdateDownloadState.NeedsInstallPermission(finalFile)
    }
  }

  fun canInstallPackages(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    } else {
      true
    }
  }

  fun launchUnknownSourcesSettings(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    val intent =
      Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    return runCatching {
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }

  fun launchApkInstaller(context: Context, apkFile: File): Boolean {
    if (!apkFile.exists()) return false
    return runCatching {
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
      val intent =
        Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(uri, "application/vnd.android.package-archive")
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }

  private fun verifyDownloadedApk(
    context: Context,
    apkFile: File,
    currentVersionCode: Long,
    currentVersionName: String,
  ): UpdateDownloadState.Failed? {
    val pm = context.packageManager
    val archiveInfo = getPackageArchiveInfoCompat(pm, apkFile.absolutePath)
      ?: return UpdateDownloadState.Failed(UpdateDownloadError.INVALID_ARCHIVE)

    if (archiveInfo.packageName != context.packageName) {
      return UpdateDownloadState.Failed(
        UpdateDownloadError.PACKAGE_MISMATCH,
        archiveInfo.packageName ?: "",
      )
    }

    val archiveVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo)
    val archiveSemVer = archiveInfo.versionName?.let { SemVer.parseOrNull(it) }
    val currentSemVer = SemVer.parseOrNull(currentVersionName)
    val isUpgrade =
      when {
        archiveVersionCode > currentVersionCode -> true
        archiveVersionCode < currentVersionCode -> false
        archiveSemVer != null && currentSemVer != null -> archiveSemVer > currentSemVer
        else -> false
      }
    if (!isUpgrade) {
      return UpdateDownloadState.Failed(
        UpdateDownloadError.DOWNGRADE_BLOCKED,
        "v${archiveInfo.versionName ?: archiveVersionCode}",
      )
    }

    val installedDigests = getInstalledCertDigests(pm, context.packageName)
    val archiveDigests = extractCertDigests(archiveInfo)
    if (installedDigests.isNotEmpty()) {
      if (archiveDigests.isEmpty() || installedDigests.intersect(archiveDigests).isEmpty()) {
        return UpdateDownloadState.Failed(UpdateDownloadError.SIGNATURE_MISMATCH)
      }
    }

    return null
  }

  @Suppress("DEPRECATION")
  private fun getPackageArchiveInfoCompat(pm: PackageManager, archivePath: String): PackageInfo? {
    val flags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
      } else {
        PackageManager.GET_SIGNATURES
      }
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      pm.getPackageArchiveInfo(archivePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
    } else {
      pm.getPackageArchiveInfo(archivePath, flags)
    }
  }

  @Suppress("DEPRECATION")
  private fun getInstalledCertDigests(pm: PackageManager, packageName: String): Set<String> {
    val flags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
      } else {
        PackageManager.GET_SIGNATURES
      }
    val info =
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
          pm.getPackageInfo(packageName, flags)
        }
      }.getOrNull() ?: return emptySet()
    return extractCertDigests(info)
  }

  @Suppress("DEPRECATION")
  private fun extractCertDigests(info: PackageInfo): Set<String> {
    val sigs: Array<Signature> =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val signingInfo = info.signingInfo
        when {
          signingInfo == null -> emptyArray()
          signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
          else -> signingInfo.signingCertificateHistory
        }
      } else {
        info.signatures ?: emptyArray()
      }
    return sigs.map { sha256Hex(it.toByteArray()) }.toSet()
  }

  private fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
  }
}
