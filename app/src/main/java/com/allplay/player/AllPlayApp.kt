package com.allplay.player

import android.app.Application

class AllPlayApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        CrashLog.install(this)
        AppLog.log("app", "Smart Player started")
    }
}
