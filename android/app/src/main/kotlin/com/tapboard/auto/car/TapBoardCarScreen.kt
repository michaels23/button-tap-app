package com.tapboard.auto.car

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.tapboard.auto.data.ApiSettingsStore
import com.tapboard.auto.data.ButtonDefinition
import com.tapboard.auto.data.TapBoardRepository
import kotlinx.coroutines.launch

class TapBoardCarScreen(
  carContext: CarContext,
  private val settingsStore: ApiSettingsStore,
  private val repository: TapBoardRepository,
) : Screen(carContext), DefaultLifecycleObserver {

  private var isLoading: Boolean = true
  private var buttons: List<ButtonDefinition> = emptyList()
  private var errorMessage: String? = null
  private var lastTapSummary: String? = null

  init {
    lifecycle.addObserver(this)
  }

  override fun onCreate(owner: LifecycleOwner) {
    loadButtons()
  }

  override fun onGetTemplate(): Template {
    val refreshAction = Action.Builder()
      .setTitle("Refresh")
      .setOnClickListener { loadButtons() }
      .build()

    val templateBuilder = ListTemplate.Builder()
      .setTitle(lastTapSummary?.let { "TapBoard ($it)" } ?: "TapBoard")
      .setHeaderAction(Action.APP_ICON)
      .setActionStrip(ActionStrip.Builder().addAction(refreshAction).build())

    if (isLoading) {
      return templateBuilder.setLoading(true).build()
    }

    val listBuilder = ItemList.Builder()
    val maxRows = resolveListLimit()

    if (errorMessage != null) {
      listBuilder.setNoItemsMessage("Error: $errorMessage")
    } else if (buttons.isEmpty()) {
      listBuilder.setNoItemsMessage("No buttons returned by API.")
    } else {
      buttons.take(maxRows).forEach { button ->
        val rowBuilder = Row.Builder()
          .setTitle(button.label)
          .setOnClickListener { onButtonTapped(button) }

        val subtitle = buildString {
          if (button.category.isNotBlank()) append(button.category)
          if (button.description.isNotBlank()) {
            if (isNotEmpty()) append(" · ")
            append(button.description)
          }
        }
        if (subtitle.isNotBlank()) {
          rowBuilder.addText(subtitle)
        }
        listBuilder.addItem(rowBuilder.build())
      }
    }

    return templateBuilder
      .setSingleList(listBuilder.build())
      .build()
  }

  private fun resolveListLimit(): Int {
    return try {
      carContext.getCarService(ConstraintManager::class.java)
        .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        .coerceAtLeast(1)
    } catch (_: Exception) {
      DEFAULT_ROW_LIMIT
    }
  }

  private fun loadButtons() {
    isLoading = true
    errorMessage = null
    invalidate()

    lifecycleScope.launch {
      try {
        buttons = repository.fetchButtons(settingsStore.getBaseUrl(), settingsStore.getSheetId())
        errorMessage = null
      } catch (e: Exception) {
        buttons = emptyList()
        errorMessage = e.message ?: "Unable to reach TapBoard API"
      } finally {
        isLoading = false
        invalidate()
      }
    }
  }

  private fun onButtonTapped(button: ButtonDefinition) {
    lifecycleScope.launch {
      try {
        val record = repository.postButtonTap(
          settingsStore.getBaseUrl(),
          settingsStore.getSheetId(),
          button.label,
        )
        lastTapSummary = "Sent ${record.label}"
        CarToast.makeText(
          carContext,
          "Posted: ${record.label}",
          CarToast.LENGTH_SHORT,
        ).show()
      } catch (e: Exception) {
        CarToast.makeText(
          carContext,
          "Failed: ${e.message ?: "Network error"}",
          CarToast.LENGTH_LONG,
        ).show()
      }
      invalidate()
    }
  }

  companion object {
    private const val DEFAULT_ROW_LIMIT = 12
  }
}
