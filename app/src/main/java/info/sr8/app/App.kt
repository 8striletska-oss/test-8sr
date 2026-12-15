package info.sr8.app

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Session.init(this)
    }
}
