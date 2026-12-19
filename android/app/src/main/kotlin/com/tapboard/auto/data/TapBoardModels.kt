package com.tapboard.auto.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ButtonDefinition(
  val id: String = "",
  val label: String,
  val category: String = "Action",
  val color: String = "#2563eb",
  val description: String = "",
)

@Serializable
data class TapPayload(
  val timestamp: String,
  val label: String,
)

@Serializable
data class TapEventRecord(
  val id: String = "",
  val label: String = "",
  val timestamp: String = "",
  @SerialName("receivedAt") val receivedAt: String = "",
)
