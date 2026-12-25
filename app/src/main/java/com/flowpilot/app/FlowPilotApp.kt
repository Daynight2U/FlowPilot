package com.flowpilot.app

import android.app.Application
import android.graphics.Bitmap
import com.flowpilot.app.data.FlowRepository
import com.flowpilot.app.data.TemplateStorage
import com.flowpilot.app.engine.AndroidAutomationDriver
import com.flowpilot.app.engine.FlowRunner

class FlowPilotApp : Application() {

    lateinit var flowRepository: FlowRepository
        private set

    lateinit var templateStorage: TemplateStorage
        private set

    lateinit var driver: AndroidAutomationDriver
        private set

    lateinit var flowRunner: FlowRunner
        private set

    @Volatile
    var pendingCropBitmap: Bitmap? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        flowRepository = FlowRepository(this)
        templateStorage = TemplateStorage(this)
        driver = AndroidAutomationDriver(this, templateStorage)
        flowRunner = FlowRunner(driver)
    }

    companion object {
        @Volatile
        lateinit var instance: FlowPilotApp
            private set
    }
}
