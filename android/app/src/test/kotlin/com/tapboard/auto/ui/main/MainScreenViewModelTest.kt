package com.tapboard.auto.ui.main

import com.tapboard.auto.data.ButtonDefinition
import com.tapboard.auto.data.HttpTapBoardRepository
import com.tapboard.auto.data.TapBoardRepository
import com.tapboard.auto.data.TapEventRecord
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainScreenViewModelTest {
  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setup() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun refreshButtons_loadsButtonDefinitions() = runTest(testDispatcher) {
    val repo = FakeTapBoardRepository()
    val viewModel = MainScreenViewModel(repo, "https://mikesteigerwald.com/api/sheet.php", "my-sheet")
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isLoading)
    assertEquals(2, state.buttons.size)
    assertEquals("Check In", state.buttons.first().label)
    assertEquals("my-sheet", repo.lastSheetId)
  }

  @Test
  fun tapButton_postsLabelAndUpdatesLastTap() = runTest(testDispatcher) {
    val repo = FakeTapBoardRepository()
    val viewModel = MainScreenViewModel(repo, "https://mikesteigerwald.com/api/sheet.php", "my-sheet")
    advanceUntilIdle()

    val button = viewModel.uiState.value.buttons.last()
    viewModel.tapButton(button)
    advanceUntilIdle()

    assertEquals("Trigger Deploy", repo.lastPostedLabel)
    assertEquals("Trigger Deploy", viewModel.uiState.value.lastTap?.label)
  }

  @Test
  fun buildButtonsEndpoint_preservesSheetPhpAndAppendsId() {
    val repo = HttpTapBoardRepository()
    assertEquals(
      "https://mikesteigerwald.com/api/sheet.php?id=abc123",
      repo.buildButtonsEndpoint("https://mikesteigerwald.com/api/sheet.php", "abc123"),
    )
    assertEquals(
      "https://mikesteigerwald.com/api/sheet.php?id=existing",
      repo.buildButtonsEndpoint("https://mikesteigerwald.com/api/sheet.php?id=existing", "abc123"),
    )
    assertEquals(
      "http://10.0.2.2:5055/api/buttons",
      repo.buildButtonsEndpoint("http://10.0.2.2:5055/", ""),
    )
  }

  @Test
  fun parseButtonsJson_supportsStringArrayAndWrappedArrays() {
    val repo = HttpTapBoardRepository()
    val strings = repo.parseButtonsJson("""["Check In","Take Break"]""")
    assertEquals(listOf("Check In", "Take Break"), strings.map { it.label })

    val wrapped = repo.parseButtonsJson("""{"data":[{"label":"Deploy"}]}""")
    assertEquals("Deploy", wrapped.single().label)
  }

  @Test(expected = IOException::class)
  fun parseButtonsJson_throwsOnErrorStatusObject() {
    HttpTapBoardRepository().parseButtonsJson(
      """{"status":"error","message":"Missing required 'id' parameter in query string."}""",
    )
  }
}

private class FakeTapBoardRepository : TapBoardRepository {
  var lastPostedLabel: String? = null
  var lastSheetId: String? = null

  override suspend fun fetchButtons(baseUrl: String, sheetId: String): List<ButtonDefinition> {
    lastSheetId = sheetId
    return listOf(
      ButtonDefinition("btn-1", "Check In", "Attendance", "#2563eb", "Log arrival"),
      ButtonDefinition("btn-2", "Trigger Deploy", "Operations", "#ea580c", "Dispatch release"),
    )
  }

  override suspend fun postButtonTap(
    baseUrl: String,
    sheetId: String,
    label: String,
  ): TapEventRecord {
    lastSheetId = sheetId
    lastPostedLabel = label
    return TapEventRecord(id = "tap-1", label = label, timestamp = "2026-12-19T19:45:00Z")
  }
}
