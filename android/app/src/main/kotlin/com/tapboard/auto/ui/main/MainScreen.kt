package com.tapboard.auto.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.tapboard.auto.R
import com.tapboard.auto.data.ApiSettingsStore
import com.tapboard.auto.data.ButtonDefinition
import com.tapboard.auto.data.HttpTapBoardRepository
import com.tapboard.auto.data.TapEventRecord
import com.tapboard.auto.ui.theme.TapBoardAutoTheme

@Composable
fun MainScreen(
  onItemClick: (NavKey) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current.applicationContext
  val settingsStore = remember(context) { ApiSettingsStore(context) }
  val viewModel: MainScreenViewModel = viewModel {
    MainScreenViewModel(
      repository = HttpTapBoardRepository(),
      initialBaseUrl = settingsStore.getBaseUrl(),
      initialSheetId = settingsStore.getSheetId(),
      onPersistConfig = { url, id ->
        settingsStore.setBaseUrl(url)
        settingsStore.setSheetId(id)
      },
    )
  }

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  MainScreenContent(
    state = uiState,
    onApplyConfig = viewModel::updateConfig,
    onRefresh = viewModel::refreshButtons,
    onTapButton = viewModel::tapButton,
    modifier = modifier,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScreenContent(
  state: MainUiState,
  onApplyConfig: (String, String) -> Unit,
  onRefresh: () -> Unit,
  onTapButton: (ButtonDefinition) -> Unit,
  modifier: Modifier = Modifier,
) {
  var urlInput by remember(state.baseUrl) { mutableStateOf(state.baseUrl) }
  var sheetIdInput by remember(state.sheetId) { mutableStateOf(state.sheetId) }

  Scaffold(
    modifier = modifier,
    topBar = {
      CenterAlignedTopAppBar(
        title = { Text(stringResource(R.string.app_name)) },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          titleContentColor = MaterialTheme.colorScheme.primary,
        ),
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedTextField(
        value = urlInput,
        onValueChange = { urlInput = it },
        label = { Text("TapBoard API URL") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      OutlinedTextField(
        value = sheetIdInput,
        onValueChange = { sheetIdInput = it },
        label = { Text("Sheet ID (?id=...)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onApplyConfig(urlInput, sheetIdInput) }) {
          Text("Apply & Reload")
        }
        OutlinedButton(onClick = onRefresh) {
          Text("Refresh")
        }
      }

      state.lastTap?.let { tap ->
        Card(
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
          ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text(
              text = "Last POST: ${tap.label}",
              style = MaterialTheme.typography.titleSmall,
            )
            Text(
              text = tap.timestamp,
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
      }

      state.errorMessage?.let { error ->
        Card(
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
          ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = error,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      if (state.isLoading) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator()
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(state.buttons, key = { it.id.ifEmpty { it.label } }) { button ->
            val isPosting = state.postingButtonId == button.id
            Button(
              onClick = { onTapButton(button) },
              enabled = !isPosting,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 4.dp),
              ) {
                Text(
                  text = if (isPosting) "${button.label} (Sending…)" else button.label,
                  style = MaterialTheme.typography.titleMedium,
                )
                if (button.description.isNotBlank()) {
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = button.description,
                    style = MaterialTheme.typography.bodySmall,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun MainScreenPreview() {
  TapBoardAutoTheme {
    MainScreenContent(
      state = MainUiState(
        isLoading = false,
        buttons = listOf(
          ButtonDefinition("1", "Check In", "Attendance", "#2563eb", "Log arrival"),
          ButtonDefinition("2", "Trigger Deploy", "Operations", "#ea580c", "Dispatch release"),
        ),
        lastTap = TapEventRecord("abc", "Check In", "2026-12-19T19:45:00Z"),
      ),
      onApplyConfig = { _, _ -> },
      onRefresh = {},
      onTapButton = {},
    )
  }
}
