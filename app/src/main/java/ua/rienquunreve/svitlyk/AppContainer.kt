package ua.rienquunreve.svitlyk

import android.content.Context
import androidx.room.Room
import ua.rienquunreve.svitlyk.data.db.SvitlykDatabase
import ua.rienquunreve.svitlyk.data.prefs.SettingsRepository
import ua.rienquunreve.svitlyk.data.provider.FakeScheduleProvider
import ua.rienquunreve.svitlyk.data.provider.ProviderRegistry
import ua.rienquunreve.svitlyk.data.repo.PlacesRepository
import ua.rienquunreve.svitlyk.data.repo.ScheduleRepository
import ua.rienquunreve.svitlyk.notify.AlarmScheduler
import ua.rienquunreve.svitlyk.notify.Notifier
import ua.rienquunreve.svitlyk.sync.ScheduleSync
import ua.rienquunreve.svitlyk.sync.WorkScheduler

/** Manual dependency container - small app, no DI framework needed. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: SvitlykDatabase = Room.databaseBuilder(appContext, SvitlykDatabase::class.java, "svitlyk.db")
        .fallbackToDestructiveMigration()
        .build()

    val registry: ProviderRegistry = ProviderRegistry(
        ProviderRegistry.demoRegions().map { FakeScheduleProvider(it) } +
            FakeScheduleProvider(FakeScheduleProvider.DEMO_REGION),
    )

    val settings = SettingsRepository(appContext)
    val places = PlacesRepository(database)
    val schedules = ScheduleRepository(database, registry)
    val notifier = Notifier(appContext)
    val alarms = AlarmScheduler(appContext)
    val work = WorkScheduler(appContext)
    val sync = ScheduleSync(appContext, places, schedules, settings, notifier, alarms)
}
