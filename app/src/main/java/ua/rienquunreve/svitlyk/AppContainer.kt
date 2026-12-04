package ua.rienquunreve.svitlyk

import android.content.Context
import androidx.room.Room
import ua.rienquunreve.svitlyk.data.db.SvitlykDatabase
import ua.rienquunreve.svitlyk.data.prefs.SettingsRepository
import ua.rienquunreve.svitlyk.data.provider.HttpFetcher
import ua.rienquunreve.svitlyk.data.provider.OkHttpFetcher
import ua.rienquunreve.svitlyk.data.provider.ProviderRegistry
import ua.rienquunreve.svitlyk.data.provider.YasnoAddressLookup
import ua.rienquunreve.svitlyk.data.repo.PlacesRepository
import ua.rienquunreve.svitlyk.data.repo.ScheduleRepository
import ua.rienquunreve.svitlyk.data.update.UpdateChecker
import ua.rienquunreve.svitlyk.notify.AlarmScheduler
import ua.rienquunreve.svitlyk.notify.LiveCountdownNotifier
import ua.rienquunreve.svitlyk.notify.Notifier
import ua.rienquunreve.svitlyk.sync.ScheduleSync
import ua.rienquunreve.svitlyk.sync.WorkScheduler

/** Manual dependency container - small app, no DI framework needed. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val http: HttpFetcher = OkHttpFetcher()

    val database: SvitlykDatabase = Room.databaseBuilder(appContext, SvitlykDatabase::class.java, "svitlyk.db")
        .fallbackToDestructiveMigration()
        .build()

    val registry: ProviderRegistry = ProviderRegistry.production(http)
    val yasnoLookup = YasnoAddressLookup(http)
    val updateChecker = UpdateChecker(http)

    val settings = SettingsRepository(appContext)
    val places = PlacesRepository(database)
    val schedules = ScheduleRepository(database, registry)
    val notifier = Notifier(appContext)
    val liveCountdownNotifier = LiveCountdownNotifier(appContext)
    val alarms = AlarmScheduler(appContext)
    val work = WorkScheduler(appContext)
    val sync = ScheduleSync(appContext, places, schedules, settings, notifier, alarms, liveCountdownNotifier)
}
