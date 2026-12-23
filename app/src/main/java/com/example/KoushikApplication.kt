package com.example

import android.app.Application
import com.example.data.AttendanceRepository
import com.example.data.NetworkConnectivityObserver
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesManager

class KoushikApplication : Application() {
  lateinit var database: AppDatabase
    private set
  lateinit var preferences: PreferencesManager
    private set
  lateinit var repository: AttendanceRepository
    private set
  lateinit var connectivityObserver: NetworkConnectivityObserver
    private set

  override fun onCreate() {
    super.onCreate()
    database = AppDatabase.getInstance(this)
    preferences = PreferencesManager(this)
    connectivityObserver = NetworkConnectivityObserver(this)
    repository = AttendanceRepository(database, preferences, connectivity = connectivityObserver)
  }
}
