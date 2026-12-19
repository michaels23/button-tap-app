package com.tapboard.auto.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

interface TapBoardRepository {
  suspend fun fetchButtons(baseUrl: String, sheetId: String = ""): List<ButtonDefinition>

  suspend fun postButtonTap(baseUrl: String, sheetId: String = "", label: String): TapEventRecord
}

class HttpTapBoardRepository(
  private val json: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
  },
) : TapBoardRepository {

  override suspend fun fetchButtons(baseUrl: String, sheetId: String): List<ButtonDefinition> =
    withContext(Dispatchers.IO) {
      val endpoint = buildButtonsEndpoint(baseUrl, sheetId)
      if (needsSheetId(endpoint)) {
        throw IOException("Sheet ID (?id=...) is required for sheet.php. Enter it in the phone app.")
      }

      val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 20_000
        readTimeout = 20_000
        setRequestProperty("Accept", "application/json")
      }

      try {
        val code = connection.responseCode
        val body = readBody(connection, code)
        if (code !in 200..299) {
          throw IOException("GET $endpoint failed ($code): ${extractErrorMessage(body) ?: body}")
        }
        parseButtonsJson(body)
      } finally {
        connection.disconnect()
      }
    }

  override suspend fun postButtonTap(
    baseUrl: String,
    sheetId: String,
    label: String,
  ): TapEventRecord =
    withContext(Dispatchers.IO) {
      val endpoint = buildButtonsEndpoint(baseUrl, sheetId)
      if (needsSheetId(endpoint)) {
        throw IOException("Sheet ID (?id=...) is required for sheet.php.")
      }

      val payload = TapPayload(timestamp = Instant.now().toString(), label = label)
      val encoded = json.encodeToString(TapPayload.serializer(), payload)

      val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        connectTimeout = 20_000
        readTimeout = 20_000
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("Accept", "application/json")
      }

      try {
        connection.outputStream.use { out ->
          out.write(encoded.toByteArray(Charsets.UTF_8))
        }
        val code = connection.responseCode
        val body = readBody(connection, code)
        if (code !in 200..299) {
          throw IOException("POST $endpoint failed ($code): ${extractErrorMessage(body) ?: body}")
        }

        extractErrorMessage(body)?.let { serverError ->
          throw IOException(serverError)
        }

        if (body.isBlank()) {
          TapEventRecord(label = payload.label, timestamp = payload.timestamp)
        } else {
          val parsed = runCatching {
            json.decodeFromString(TapEventRecord.serializer(), body)
          }.getOrNull()
          TapEventRecord(
            id = parsed?.id.orEmpty(),
            label = parsed?.label?.takeIf { it.isNotBlank() } ?: payload.label,
            timestamp = parsed?.timestamp?.takeIf { it.isNotBlank() } ?: payload.timestamp,
            receivedAt = parsed?.receivedAt.orEmpty(),
          )
        }
      } finally {
        connection.disconnect()
      }
    }

  internal fun parseButtonsJson(rawJson: String): List<ButtonDefinition> {
    val root = json.parseToJsonElement(rawJson)
    if (root is JsonObject) {
      val status = root["status"]?.jsonPrimitiveOrNull()?.contentOrNull
      if (status.equals("error", ignoreCase = true)) {
        val message = root["message"]?.jsonPrimitiveOrNull()?.contentOrNull ?: "API returned an error."
        throw IOException(message)
      }
    }

    val array = extractButtonArray(root)
      ?: throw IOException("API response did not contain a button array.")

    return array.mapIndexed { index, element ->
      parseButtonElement(element, index)
    }
  }

  internal fun buildButtonsEndpoint(baseUrl: String, sheetId: String = ""): String {
    val trimmed = baseUrl.trim().trimEnd('/')
    val cleanId = sheetId.trim()

    val isFullEndpoint = trimmed.contains(".php", ignoreCase = true) ||
      trimmed.contains("?") ||
      trimmed.endsWith("/api/buttons")

    val baseEndpoint = if (isFullEndpoint) trimmed else "$trimmed/api/buttons"
    if (cleanId.isEmpty() || Regex("[?&]id=").containsMatchIn(baseEndpoint)) {
      return baseEndpoint
    }

    val separator = if (baseEndpoint.contains("?")) "&" else "?"
    val encodedId = URLEncoder.encode(cleanId, "UTF-8")
    return "$baseEndpoint${separator}id=$encodedId"
  }

  internal fun needsSheetId(endpoint: String): Boolean {
    return endpoint.contains("sheet.php", ignoreCase = true) &&
      !Regex("[?&]id=").containsMatchIn(endpoint)
  }

  private fun extractButtonArray(root: JsonElement): JsonArray? {
    if (root is JsonArray) return root
    if (root is JsonObject) {
      val candidateKeys = listOf("buttons", "items", "data", "rows", "values", "records")
      for (key in candidateKeys) {
        val value = root[key]
        if (value is JsonArray) return value
      }
    }
    return null
  }

  private fun parseButtonElement(element: JsonElement, index: Int): ButtonDefinition {
    return when (element) {
      is JsonPrimitive -> ButtonDefinition(
        id = "btn-${index + 1}",
        label = element.content,
      )
      is JsonArray -> {
        val first = element.getOrNull(0)?.jsonPrimitiveOrNull()?.contentOrNull ?: "Button ${index + 1}"
        val second = element.getOrNull(1)?.jsonPrimitiveOrNull()?.contentOrNull ?: "Action"
        val third = element.getOrNull(2)?.jsonPrimitiveOrNull()?.contentOrNull ?: ""
        ButtonDefinition(
          id = "btn-${index + 1}",
          label = first,
          category = second,
          description = third,
        )
      }
      is JsonObject -> {
        val label = element["label"]?.jsonPrimitiveOrNull()?.contentOrNull
          ?: element["text"]?.jsonPrimitiveOrNull()?.contentOrNull
          ?: element["title"]?.jsonPrimitiveOrNull()?.contentOrNull
          ?: element["name"]?.jsonPrimitiveOrNull()?.contentOrNull
          ?: element["button"]?.jsonPrimitiveOrNull()?.contentOrNull
          ?: "Button ${index + 1}"
        ButtonDefinition(
          id = element["id"]?.jsonPrimitiveOrNull()?.contentOrNull ?: "btn-${index + 1}",
          label = label,
          category = element["category"]?.jsonPrimitiveOrNull()?.contentOrNull ?: "Action",
          color = element["color"]?.jsonPrimitiveOrNull()?.contentOrNull ?: "#2563eb",
          description = element["description"]?.jsonPrimitiveOrNull()?.contentOrNull ?: "",
        )
      }
    }
  }

  private fun extractErrorMessage(rawJson: String): String? {
    if (rawJson.isBlank()) return null
    val parsed = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() as? JsonObject ?: return null
    val status = parsed["status"]?.jsonPrimitiveOrNull()?.contentOrNull
    return if (status.equals("error", ignoreCase = true)) {
      parsed["message"]?.jsonPrimitiveOrNull()?.contentOrNull ?: "Server returned error status."
    } else {
      null
    }
  }

  private fun JsonElement.jsonPrimitiveOrNull(): JsonPrimitive? = this as? JsonPrimitive

  private fun readBody(connection: HttpURLConnection, statusCode: Int): String {
    val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
    return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
  }
}
