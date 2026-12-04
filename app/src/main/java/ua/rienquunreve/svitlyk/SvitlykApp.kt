package ua.rienquunreve.svitlyk

import android.app.Application
import android.content.Context

class SvitlykApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notifier.ensureChannels()
        container.work.ensurePeriodicRefresh()
    }
}

val Context.container: AppContainer get() = (applicationContext as SvitlykApp).container
