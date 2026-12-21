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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.coroutineContext

object ApkUpdateInstaller {
  private const val UPDATES_DIR_NAME = "updates"
  private val downloadMutex = Mutex()
  private const val MAX_REDIRECT_HOPS = 5
  internal const val MAX_APK_BYTES = 250L * 1024L * 1024L

  internal fun isValidHttpsUrl(urlStr: String?): Boolean {
    if (urlStr.isNullOrBlank()) return false
    val parsed = runCatching { URL(urlStr) }.getOrNull() ?: return false
    return parsed.protocol.equals("https", ignoreCase = true) && !parsed.host.isNullOrBlank()
  }

  internal fun resolveValidatedHttpsRedirect(currentUrl: String, locationHeader: String?): String? {
    if (locationHeader.isNullOrBlank()) return null
    val resolved = runCatching { URL(URL(currentUrl), locationHeader.trim()).toString() }.getOrNull() ?: return null
    return resolved.takeIf { isValidHttpsUrl(it) }
  }

  internal fun validateDownloadLengthBounds(
    advertisedSizeBytes: Long,
    responseContentLength: Long,
    maxBytes: Long = MAX_APK_BYTES,
  ): Result<Long> {
    if (responseContentLength > maxBytes || advertisedSizeBytes > maxBytes) {
      return Result.failure(IllegalArgumentException("APK size exceeds maximum allowed limit ($maxBytes bytes)"))
    }
    if (advertisedSizeBytes > 0L && responseContentLength > 0L && advertisedSizeBytes != responseContentLength) {
      return Result.failure(IllegalArgumentException("Content-Length ($responseContentLength) does not match advertised APK size ($advertisedSizeBytes)"))
    }
    val expectedSize = if (advertisedSizeBytes > 0L) advertisedSizeBytes else responseContentLength
    return Result.success(expectedSize)
  }

  internal fun sanitizeApkFileName(rawAssetName: String?, normalizedVersion: String): String {
    val fallbackVersion = normalizedVersion.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "update" }
    val fallback = "VoltLab-$fallbackVersion.apk"
    val raw = rawAssetName?.substringAfterLast('/')?.substringAfterLast('\\')?.trim().orEmpty()
    if (raw.isEmpty() || raw == "." || raw == ".." || raw.startsWith(".")) return fallback
    val cleaned = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").trimStart('.')
    if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") return fallback
    val withExt = if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
    return if (withExt.length > 100) {
      withExt.take(96).trimEnd('.') + ".apk"
    } else {
      withExt
    }
  }

  suspend fun downloadAndVerifyApk(
    context: Context,
    update: AvailableAppUpdate,
    currentVersionCode: Long,
    currentVersionName: String,
    onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
    onVerifying: () -> Unit,
  ): UpdateDownloadState {
    val downloadUrl = update.apkDownloadUrl
    if (downloadUrl.isNullOrBlank() || !isValidHttpsUrl(downloadUrl)) {
      return UpdateDownloadState.Failed(UpdateDownloadError.NO_APK_ASSET)
    }

    return downloadMutex.withLock {
      val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }
      // Remove previous cached update artifacts before downloading a fresh package.
      updatesDir.listFiles()?.forEach { oldFile ->
        runCatching { oldFile.delete() }
      }

      val safeName = sanitizeApkFileName(update.apkAssetName, update.normalizedVersion)
      val partFile = File(updatesDir, "$safeName.part")
      val finalFile = File(updatesDir, safeName)

      val downloadFailure =
      withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
          var currentUrl: String = downloadUrl
          var status = -1
          for (hop in 0..MAX_REDIRECT_HOPS) {
            coroutineContext.ensureActive()
            val candidate = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
              requestMethod = "GET"
              connectTimeout = 15_000
              readTimeout = 20_000
              instanceFollowRedirects = false
              setRequestProperty("Accept", "application/vnd.android.package-archive, application/octet-stream")
              setRequestProperty("User-Agent", "VoltLab-Android/$currentVersionName")
            }
            conn = candidate
            status = candidate.responseCode
            if (status in listOf(301, 302, 303, 307, 308)) {
              val nextUrl = resolveValidatedHttpsRedirect(currentUrl, candidate.getHeaderField("Location"))
              candidate.disconnect()
              conn = null
              if (nextUrl == null) {
                return@withContext UpdateDownloadState.Failed(
                  UpdateDownloadError.DOWNLOAD_FAILED,
                  "Blocked non-HTTPS or invalid redirect",
                )
              }
              if (hop == MAX_REDIRECT_HOPS) {
                return@withContext UpdateDownloadState.Failed(
                  UpdateDownloadError.DOWNLOAD_FAILED,
                  "Too many redirects",
                )
              }
              currentUrl = nextUrl
              continue
            }
            break
          }

          val activeConn = conn ?: return@withContext UpdateDownloadState.Failed(UpdateDownloadError.DOWNLOAD_FAILED, "Connection unavailable")
          if (status !in 200..299) {
            return@withContext UpdateDownloadState.Failed(
              UpdateDownloadError.DOWNLOAD_FAILED,
              "HTTP $status",
            )
          }

          val rawContentLength =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
              activeConn.contentLengthLong
            } else {
              activeConn.contentLength.toLong()
            }
          val expectedSize =
            validateDownloadLengthBounds(
              advertisedSizeBytes = update.apkSizeBytes,
              responseContentLength = rawContentLength,
            ).getOrElse { err ->
              return@withContext UpdateDownloadState.Failed(
                UpdateDownloadError.DOWNLOAD_FAILED,
                err.message ?: "Invalid APK size",
              )
            }

          withContext(Dispatchers.Main) {
            onProgress(0L, expectedSize.coerceAtLeast(0L))
          }
          val buffer = ByteArray(16 * 1024)
          var totalRead = 0L
          var lastReportedBytes = 0L

          activeConn.inputStream.use { input ->
            FileOutputStream(partFile).use { output ->
              while (true) {
                coroutineContext.ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) {
                  val nextTotal = totalRead + count
                  if (nextTotal > MAX_APK_BYTES || (expectedSize > 0L && nextTotal > expectedSize)) {
                    throw IllegalStateException("APK payload exceeded expected size limit")
                  }
                  output.write(buffer, 0, count)
                  totalRead = nextTotal
                  if (totalRead - lastReportedBytes >= 32 * 1024 || (expectedSize > 0L && totalRead >= expectedSize)) {
                    lastReportedBytes = totalRead
                    withContext(Dispatchers.Main) {
                      onProgress(totalRead, expectedSize.coerceAtLeast(0L))
                    }
                  }
                }
              }
            }
          }

          if (totalRead <= 0L || !partFile.exists()) {
            partFile.delete()
            return@withContext UpdateDownloadState.Failed(UpdateDownloadError.DOWNLOAD_FAILED, "Empty APK payload")
          }
          if (expectedSize > 0L && totalRead != expectedSize) {
            partFile.delete()
            return@withContext UpdateDownloadState.Failed(
              UpdateDownloadError.DOWNLOAD_FAILED,
              "Incomplete APK download ($totalRead / $expectedSize bytes)",
            )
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
        return@withLock downloadFailure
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
        return@withLock verificationResult
      }

      if (canInstallPackages(context)) {
        UpdateDownloadState.ReadyToInstall(finalFile)
      } else {
        UpdateDownloadState.NeedsInstallPermission(finalFile)
      }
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
        archiveInfo.packageName.orEmpty(),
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
    if (installedDigests.isEmpty() || archiveDigests.isEmpty() || installedDigests.intersect(archiveDigests).isEmpty()) {
      return UpdateDownloadState.Failed(UpdateDownloadError.SIGNATURE_MISMATCH)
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
        signingInfo?.apkContentsSigners ?: emptyArray()
      } else {
        info.signatures ?: emptyArray()
      }
    return sigs.map { sha256Hex(it.toByteArray()) }.toSet()
  }

  private fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { String.format(Locale.ROOT, "%02x", it) }
  }
}
