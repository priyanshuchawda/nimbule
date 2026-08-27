package app.nimbule

import android.app.Application
import app.nimbule.workers.WeatherRefreshWorker

class NimbuleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        WeatherRefreshWorker.enqueue(this)
    }
}
