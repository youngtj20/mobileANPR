package com.platescan.anpr

import android.app.Application
import com.platescan.anpr.anpr.AnprEngine
import com.platescan.anpr.anpr.MobileApi
import com.platescan.anpr.data.AppDatabase
import com.platescan.anpr.data.DeviceStore
import com.platescan.anpr.data.ScanRepository
import com.platescan.anpr.data.SettingsRepository

class AnprApplication : Application() {
    lateinit var repository: ScanRepository
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var engine: AnprEngine
        private set
    lateinit var deviceStore: DeviceStore
        private set
    lateinit var mobileApi: MobileApi
        private set

    override fun onCreate() {
        super.onCreate()
        val database = AppDatabase.getInstance(this)
        repository = ScanRepository(database.scanDao(), this)
        settingsRepository = SettingsRepository(this)
        engine = AnprEngine(this)
        deviceStore = DeviceStore(this)
        mobileApi = MobileApi()
    }
}
