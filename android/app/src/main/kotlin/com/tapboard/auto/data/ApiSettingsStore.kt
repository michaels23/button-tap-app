package com.tapboard.auto.data

import android.content.Context

class ApiSettingsStore(context: Context) {
  private val prefs =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun getBaseUrl(): String {
    val saved = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL)?.trim()
    return if (saved.isNullOrEmpty()) DEFAULT_BASE_URL else saved.trimEnd('/')
  }

  fun setBaseUrl(url: String) {
    val normalized = url.trim().trimEnd('/')
    if (normalized.isNotEmpty()) {
      prefs.edit().putString(KEY_BASE_URL, normalized).apply()
    }
  }

  fun getSheetId(): String {
    return prefs.getString(KEY_SHEET_ID, "")?.trim().orEmpty()
  }

  fun setSheetId(sheetId: String) {
    prefs.edit().putString(KEY_SHEET_ID, sheetId.trim()).apply()
  }

  fun resetDefaults() {
    prefs.edit()
      .putString(KEY_BASE_URL, DEFAULT_BASE_URL)
      .putString(KEY_SHEET_ID, "")
      .apply()
  }

  companion object {
    private const val PREFS_NAME = "tapboard_settings"
    private const val KEY_BASE_URL = "api_base_url"
    private const val KEY_SHEET_ID = "sheet_id"

    const val DEFAULT_BASE_URL = "https://mikesteigerwald.com/api/sheet.php"
  }
}
