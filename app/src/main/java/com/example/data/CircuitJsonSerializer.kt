package com.example.data

import com.example.model.CircuitProject
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object CircuitJsonSerializer {
  private val json =
    Json {
      prettyPrint = true
      ignoreUnknownKeys = true
      encodeDefaults = true
    }

  private val compactJson =
    Json {
      prettyPrint = false
      ignoreUnknownKeys = true
      encodeDefaults = false
    }

  fun encode(project: CircuitProject): String = json.encodeToString(project)

  fun encodeCompact(project: CircuitProject): String = compactJson.encodeToString(project)

  fun encodeWorkspace(projects: List<CircuitProject>): String = json.encodeToString(projects)

  fun decode(rawJson: String): Result<CircuitProject> =
    runCatching {
      val parsed = json.decodeFromString<CircuitProject>(rawJson)
      require(parsed.schemaVersion <= CircuitProject.CURRENT_SCHEMA_VERSION) {
        "Unsupported schemaVersion ${parsed.schemaVersion} (max ${CircuitProject.CURRENT_SCHEMA_VERSION})"
      }
      // Migrate older schemas seamlessly if needed
      parsed.copy(
        schemaVersion = CircuitProject.CURRENT_SCHEMA_VERSION,
        isDemo = false,
      )
    }

  fun decodeWorkspace(rawJson: String): Result<List<CircuitProject>> =
    runCatching {
      val trimmed = rawJson.trimStart()
      val parsedList =
        if (trimmed.startsWith("[")) {
          json.decodeFromString<List<CircuitProject>>(rawJson)
        } else {
          listOf(json.decodeFromString<CircuitProject>(rawJson))
        }
      require(parsedList.isNotEmpty()) { "Backup contains no projects" }
      parsedList.map { parsed ->
        require(parsed.schemaVersion <= CircuitProject.CURRENT_SCHEMA_VERSION) {
          "Unsupported schemaVersion ${parsed.schemaVersion} (max ${CircuitProject.CURRENT_SCHEMA_VERSION})"
        }
        parsed.copy(
          schemaVersion = CircuitProject.CURRENT_SCHEMA_VERSION,
          isDemo = false,
        )
      }
    }
}
