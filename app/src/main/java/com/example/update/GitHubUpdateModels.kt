package com.example.update

import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data class GitHubReleaseDto(
  val tag_name: String = "",
  val name: String = "",
  val body: String = "",
  val html_url: String = "",
  val draft: Boolean = false,
  val prerelease: Boolean = false,
  val published_at: String = "",
  val assets: List<GitHubReleaseAssetDto> = emptyList(),
)

@Serializable
data class GitHubReleaseAssetDto(
  val name: String = "",
  val size: Long = 0L,
  val content_type: String = "",
  val browser_download_url: String = "",
)

data class SemVer(
  val major: Int,
  val minor: Int,
  val patch: Int,
  val preRelease: List<String> = emptyList(),
) : Comparable<SemVer> {

  val normalized: String
    get() =
      buildString {
        append("$major.$minor.$patch")
        if (preRelease.isNotEmpty()) {
          append("-")
          append(preRelease.joinToString("."))
        }
      }

  override fun compareTo(other: SemVer): Int {
    if (major != other.major) return major.compareTo(other.major)
    if (minor != other.minor) return minor.compareTo(other.minor)
    if (patch != other.patch) return patch.compareTo(other.patch)

    if (preRelease.isEmpty() && other.preRelease.isEmpty()) return 0
    if (preRelease.isEmpty()) return 1 // Release > Pre-release
    if (other.preRelease.isEmpty()) return -1

    val count = maxOf(preRelease.size, other.preRelease.size)
    for (i in 0 until count) {
      val a = preRelease.getOrNull(i) ?: return -1
      val b = other.preRelease.getOrNull(i) ?: return 1
      val aNum = a.toLongOrNull()
      val bNum = b.toLongOrNull()
      val cmp =
        when {
          aNum != null && bNum != null -> aNum.compareTo(bNum)
          aNum != null -> -1 // Numeric identifiers have lower precedence than non-numeric
          bNum != null -> 1
          else -> a.compareTo(b)
        }
      if (cmp != 0) return cmp
    }
    return 0
  }

  companion object {
    fun parseOrNull(raw: String): SemVer? {
      val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('+').trim()
      if (cleaned.isEmpty()) return null
      val dashIdx = cleaned.indexOf('-')
      val corePart = if (dashIdx >= 0) cleaned.substring(0, dashIdx) else cleaned
      val prePart = if (dashIdx >= 0) cleaned.substring(dashIdx + 1) else ""
      val segments = corePart.split('.')
      if (segments.isEmpty() || segments.size > 3) return null
      val nums = segments.map { it.toIntOrNull() ?: return null }
      if (nums.any { it < 0 }) return null
      val preList =
        if (prePart.isBlank()) emptyList()
        else prePart.split('.').filter { it.isNotBlank() }
      return SemVer(
        major = nums[0],
        minor = nums.getOrElse(1) { 0 },
        patch = nums.getOrElse(2) { 0 },
        preRelease = preList,
      )
    }

    fun normalizeTag(raw: String): String {
      return parseOrNull(raw)?.normalized ?: raw.trim().removePrefix("v").removePrefix("V")
    }
  }
}

data class AvailableAppUpdate(
  val tagName: String,
  val normalizedVersion: String,
  val releaseTitle: String,
  val releaseNotes: String,
  val htmlUrl: String,
  val apkAssetName: String?,
  val apkDownloadUrl: String?,
  val apkSizeBytes: Long,
)

sealed interface UpdateCheckResult {
  data class UpdateAvailable(val update: AvailableAppUpdate) : UpdateCheckResult
  data class UpToDate(val currentVersion: String) : UpdateCheckResult
  data object NoPublishedReleases : UpdateCheckResult
  data object RateLimited : UpdateCheckResult
  data class NetworkError(val detail: String) : UpdateCheckResult
  data class InvalidResponse(val detail: String) : UpdateCheckResult
}

enum class UpdateDownloadError {
  NO_APK_ASSET,
  DOWNLOAD_FAILED,
  PACKAGE_MISMATCH,
  DOWNGRADE_BLOCKED,
  SIGNATURE_MISMATCH,
  INVALID_ARCHIVE,
  INSTALL_LAUNCH_FAILED,
}

sealed interface UpdateDownloadState {
  data object Idle : UpdateDownloadState
  data class Downloading(val bytesRead: Long, val totalBytes: Long) : UpdateDownloadState
  data object Verifying : UpdateDownloadState
  data class ReadyToInstall(val apkFile: File) : UpdateDownloadState
  data class NeedsInstallPermission(val apkFile: File) : UpdateDownloadState
  data class Failed(val errorType: UpdateDownloadError, val detail: String = "") : UpdateDownloadState
}
