package com.tapboard.auto.car

import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.validation.HostValidator
import com.tapboard.auto.data.ApiSettingsStore
import com.tapboard.auto.data.HttpTapBoardRepository

class TapBoardCarAppService : CarAppService() {
  override fun createHostValidator(): HostValidator {
    val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    return if (isDebuggable) {
      HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    } else {
      HostValidator.Builder(applicationContext)
        .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
        .build()
    }
  }

  override fun onCreateSession(sessionInfo: SessionInfo): Session {
    return TapBoardCarSession()
  }
}

class TapBoardCarSession : Session() {
  override fun onCreateScreen(intent: Intent): Screen {
    val settingsStore = ApiSettingsStore(carContext)
    val repository = HttpTapBoardRepository()
    return TapBoardCarScreen(carContext, settingsStore, repository)
  }
}
