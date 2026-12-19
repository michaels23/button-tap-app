package com.tapboard.auto.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.tapboard.auto.data.ButtonDefinition
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** UI tests for [com.tapboard.auto.ui.main.MainScreenContent]. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Before
  fun setup() {
    composeTestRule.setContent {
      MainScreenContent(
        state = MainUiState(isLoading = false, buttons = FAKE_BUTTONS),
        onApplyConfig = { _, _ -> },
        onRefresh = {},
        onTapButton = {},
      )
    }
  }

  @Test
  fun buttons_areRendered() {
    FAKE_BUTTONS.forEach { composeTestRule.onNodeWithText(it.label).assertExists() }
  }
}

private val FAKE_BUTTONS = listOf(
  ButtonDefinition("1", "Check In"),
  ButtonDefinition("2", "Trigger Deploy"),
)
