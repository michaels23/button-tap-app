package com.tapboard.auto.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tapboard.auto.data.ApiSettingsStore
import com.tapboard.auto.data.ButtonDefinition
import com.tapboard.auto.data.TapBoardRepository
import com.tapboard.auto.data.TapEventRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
  val baseUrl: String = ApiSettingsStore.DEFAULT_BASE_URL,
  val sheetId: String = "",
  val isLoading: Boolean = true,
  val buttons: List<ButtonDefinition> = emptyList(),
  val errorMessage: String? = null,
  val postingButtonId: String? = null,
  val lastTap: TapEventRecord? = null,
)

class MainScreenViewModel(
  private val repository: TapBoardRepository,
  initialBaseUrl: String = ApiSettingsStore.DEFAULT_BASE_URL,
  initialSheetId: String = "",
  private val onPersistConfig: (String, String) -> Unit = { _, _ -> },
) : ViewModel() {

  private val _uiState = MutableStateFlow(
    MainUiState(baseUrl = initialBaseUrl, sheetId = initialSheetId),
  )
  val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

  init {
    refreshButtons()
  }

  fun updateConfig(newUrl: String, newSheetId: String) {
    val trimmedUrl = newUrl.trim().trimEnd('/')
    val trimmedId = newSheetId.trim()
    if (trimmedUrl.isEmpty()) return
    onPersistConfig(trimmedUrl, trimmedId)
    _uiState.update { it.copy(baseUrl = trimmedUrl, sheetId = trimmedId) }
    refreshButtons()
  }

  fun refreshButtons() {
    val current = _uiState.value
    _uiState.update { it.copy(isLoading = true, errorMessage = null) }

    viewModelScope.launch {
      try {
        val loaded = repository.fetchButtons(current.baseUrl, current.sheetId)
        _uiState.update {
          it.copy(
            isLoading = false,
            buttons = loaded,
            errorMessage = null,
          )
        }
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            isLoading = false,
            buttons = emptyList(),
            errorMessage = e.message ?: "Failed to load buttons from ${current.baseUrl}",
          )
        }
      }
    }
  }

  fun tapButton(button: ButtonDefinition) {
    val current = _uiState.value
    _uiState.update { it.copy(postingButtonId = button.id, errorMessage = null) }

    viewModelScope.launch {
      try {
        val record = repository.postButtonTap(current.baseUrl, current.sheetId, button.label)
        _uiState.update {
          it.copy(
            postingButtonId = null,
            lastTap = record,
          )
        }
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            postingButtonId = null,
            errorMessage = e.message ?: "Failed to post button tap",
          )
        }
      }
    }
  }
}
