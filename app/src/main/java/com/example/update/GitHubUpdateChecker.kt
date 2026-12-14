package com.example.update

import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class HttpTextResponse(
  val statusCode: Int,
  val body: String,
)

interface UpdateHttpTransport {
  fun getText(url: String): HttpTextResponse
}

class UrlConnectionUpdateHttpTransport(
  private val userAgent: String = "VoltLab-Android",
) : UpdateHttpTransport {
  companion object {
    private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
  }

  override fun getText(url: String): HttpTextResponse {
    val conn = (URL(url).openConnection() as HttpURLConnection)
    try {
      conn.requestMethod = "GET"
      conn.connectTimeout = 10_000
      conn.readTimeout = 15_000
      conn.instanceFollowRedirects = true
      conn.setRequestProperty("Accept", "application/vnd.github+json")
      conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
      conn.setRequestProperty("User-Agent", userAgent)

      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else conn.errorStream
      val text =
        stream?.use { input ->
          val out = ByteArrayOutputStream()
          val buf = ByteArray(8 * 1024)
          var total = 0
          while (true) {
            val read = input.read(buf)
            if (read < 0) break
            if (read > 0) {
              if (total + read > MAX_RESPONSE_BYTES) {
                throw IOException("Release metadata payload exceeded $MAX_RESPONSE_BYTES bytes")
              }
              out.write(buf, 0, read)
              total += read
            }
          }
          out.toString(Charsets.UTF_8.name())
        }.orEmpty()
      return HttpTextResponse(statusCode = code, body = text)
    } finally {
      conn.disconnect()
    }
  }
}

object VoltLabLinks {
  const val REPO_URL = "https://github.com/JuggyBob/VoltLab"
  const val RELEASES_PAGE_URL = "https://github.com/JuggyBob/VoltLab/releases"
  const val LATEST_RELEASE_API_URL = "https://api.github.com/repos/JuggyBob/VoltLab/releases/latest"
  const val DEVELOPER_GITHUB_URL = "https://github.com/JuggyBob/"
  const val YOUTUBE_JUGGYBOB_URL = "https://www.youtube.com/@JuggyBob"
  const val YOUTUBE_JUGGYCODE_URL = "https://www.youtube.com/@JuggyCode"
}

class GitHubUpdateChecker(
  private val transport: UpdateHttpTransport = UrlConnectionUpdateHttpTransport(),
  private val endpointUrl: String = VoltLabLinks.LATEST_RELEASE_API_URL,
) {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }
  private val checkMutex = Mutex()

  suspend fun checkForUpdates(currentVersionName: String): UpdateCheckResult {
    return checkMutex.withLock {
      withContext(Dispatchers.IO) {
        val response =
          try {
            transport.getText(endpointUrl)
          } catch (e: CancellationException) {
            throw e
          } catch (e: IOException) {
            return@withContext UpdateCheckResult.NetworkError(e.message ?: "Network unavailable")
          } catch (e: Exception) {
            return@withContext UpdateCheckResult.NetworkError(e.message ?: "Request failed")
          }

        when (response.statusCode) {
          404 -> return@withContext UpdateCheckResult.NoPublishedReleases
          403, 429 -> return@withContext UpdateCheckResult.RateLimited
          !in 200..299 -> return@withContext UpdateCheckResult.NetworkError("HTTP ${response.statusCode}")
        }

        val dto =
          try {
            json.decodeFromString<GitHubReleaseDto>(response.body)
          } catch (e: Exception) {
            return@withContext UpdateCheckResult.InvalidResponse(e.message ?: "Invalid release JSON")
          }

        if (dto.draft || dto.prerelease) {
          return@withContext UpdateCheckResult.NoPublishedReleases
        }

        val remoteSemVer =
          SemVer.parseOrNull(dto.tag_name)
            ?: return@withContext UpdateCheckResult.InvalidResponse("Unparseable version tag: ${dto.tag_name}")
        val currentSemVer =
          SemVer.parseOrNull(currentVersionName)
            ?: return@withContext UpdateCheckResult.UpToDate(currentVersionName)

        if (remoteSemVer > currentSemVer) {
          val apkAsset = selectBestApkAsset(dto.assets)
          val fallbackPage = dto.html_url.takeIf { it.startsWith("https://") } ?: VoltLabLinks.RELEASES_PAGE_URL
          UpdateCheckResult.UpdateAvailable(
            AvailableAppUpdate(
              tagName = dto.tag_name.ifBlank { "v${remoteSemVer.normalized}" },
              normalizedVersion = remoteSemVer.normalized,
              releaseTitle = dto.name.ifBlank { dto.tag_name.ifBlank { "VoltLab v${remoteSemVer.normalized}" } },
              releaseNotes = dto.body.trim(),
              htmlUrl = fallbackPage,
              apkAssetName = apkAsset?.name,
              apkDownloadUrl = apkAsset?.browser_download_url?.takeIf { it.startsWith("https://") },
              apkSizeBytes = apkAsset?.size ?: 0L,
            )
          )
        } else {
          UpdateCheckResult.UpToDate(currentVersionName)
        }
      }
    }
  }

  internal fun selectBestApkAsset(assets: List<GitHubReleaseAssetDto>): GitHubReleaseAssetDto? {
    val apks =
      assets.filter {
        it.name.endsWith(".apk", ignoreCase = true) &&
          it.browser_download_url.startsWith("https://", ignoreCase = true)
      }
    if (apks.isEmpty()) return null
    val sizedOrAll = apks.filter { it.size > 0L }.ifEmpty { apks }
    val supportedAbis = (Build.SUPPORTED_ABIS ?: emptyArray()).map { it.lowercase(Locale.ROOT) }
    val knownAbiTokens = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
    return sizedOrAll.maxByOrNull { asset ->
      val lower = asset.name.lowercase(Locale.ROOT)
      var score = 0
      if ("voltlab" in lower) score += 20
      if ("release" in lower) score += 15
      if ("universal" in lower) score += 12
      val matchingAbiIdx = supportedAbis.indexOfFirst { abi -> abi in lower }
      if (matchingAbiIdx >= 0) {
        score += (30 - matchingAbiIdx * 5).coerceAtLeast(10)
      } else if (knownAbiTokens.any { it in lower } && "universal" !in lower) {
        score -= 25
      }
      if ("unsigned" in lower) score -= 50
      if ("debug" in lower) score -= 40
      score
    }
  }
}
