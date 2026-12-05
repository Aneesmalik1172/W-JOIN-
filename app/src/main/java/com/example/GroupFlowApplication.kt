package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.GroupManagerRepository
import com.example.system.ConnectivityObserver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GroupFlowApplication : Application() {

  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
  val repository: GroupManagerRepository by lazy { GroupManagerRepository(database) }
  val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(this) }
  val connectivityObserver: ConnectivityObserver by lazy { ConnectivityObserver(this) }

  override fun onCreate() {
    super.onCreate()
    // Recover cleanly if Android terminated the process during an active session
    appScope.launch { repository.markInterruptedIfWasRunning() }
  }
}
