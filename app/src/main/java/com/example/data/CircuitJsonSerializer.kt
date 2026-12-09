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

  fun encode(project: CircuitProject): String = json.encodeToString(project)

  fun decode(rawJson: String): Result<CircuitProject> =
    runCatching {
      val parsed = json.decodeFromString<CircuitProject>(rawJson)
      // Migrate older schemas seamlessly if needed
      parsed.copy(
        schemaVersion = CircuitProject.CURRENT_SCHEMA_VERSION,
        isDemo = false,
      )
    }
}
