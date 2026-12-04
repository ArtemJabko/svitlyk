package ua.rienquunreve.svitlyk.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ua.rienquunreve.svitlyk.data.db.FetchStateEntity
import ua.rienquunreve.svitlyk.data.db.PlaceEntity
import ua.rienquunreve.svitlyk.data.db.SvitlykDatabase
import ua.rienquunreve.svitlyk.data.db.ScheduleDayEntity
import ua.rienquunreve.svitlyk.data.provider.ProviderRegistry
import ua.rienquunreve.svitlyk.domain.model.DaySchedule
import ua.rienquunreve.svitlyk.domain.model.Place
import ua.rienquunreve.svitlyk.domain.model.PlaceIcon
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

class PlacesRepository(private val db: SvitlykDatabase, private val clock: Clock = Clock.systemUTC()) {
    val places: Flow<List<Place>> = db.places().observeAll().map { list -> list.map { it.toModel() } }

    suspend fun all(): List<Place> = db.places().getAll().map { it.toModel() }
    suspend fun get(id: Long): Place? = db.places().get(id)?.toModel()

    suspend fun add(name: String, regionId: String, groupId: String, icon: PlaceIcon): Long =
        db.places().insert(
            PlaceEntity(
                name = name,
                regionId = regionId,
                groupId = groupId,
                icon = icon.name,
                sortOrder = db.places().nextSortOrder(),
                createdAt = clock.millis(),
            ),
        )

    suspend fun update(place: Place) {
        val existing = db.places().get(place.id) ?: return
        db.places().upsert(
            existing.copy(
                name = place.name,
                regionId = place.regionId,
                groupId = place.groupId,
                icon = place.icon.name,
            ),
        )
    }

    suspend fun delete(id: Long) = db.places().delete(id)

    suspend fun reorder(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id ->
            val existing = db.places().get(id) ?: return@forEachIndexed
            if (existing.sortOrder != index) {
                db.places().upsert(existing.copy(sortOrder = index))
            }
        }
    }

    private fun PlaceEntity.toModel() = Place(
        id = id,
        name = name,
        regionId = regionId,
        groupId = groupId,
        icon = runCatching { PlaceIcon.valueOf(icon) }.getOrDefault(PlaceIcon.OTHER),
        sortOrder = sortOrder,
    )
}

data class FetchState(
    val regionId: String,
    val lastAttemptAt: Instant,
    val lastSuccessAt: Instant?,
    val sourceUpdatedAt: Instant?,
    val sourceUrl: String?,
    val sourceName: String? = null,
    val notice: String? = null,
    val isStale: Boolean = false,
    val lastError: String?,
)

data class RefreshResult(val refreshed: List<String>, val skipped: List<String>, val failed: Map<String, String>) {
    val ok: Boolean get() = failed.isEmpty()
}

class ScheduleRepository(
    private val db: SvitlykDatabase,
    private val registry: ProviderRegistry,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val mutex = Mutex()

    fun observeDays(regionId: String, groupId: String, from: LocalDate, to: LocalDate): Flow<List<DaySchedule>> =
        db.schedules().observeRange(regionId, groupId, from.toString(), to.toString())
            .map { list -> list.mapNotNull { it.toModel() } }

    suspend fun days(regionId: String, groupId: String, from: LocalDate, to: LocalDate): List<DaySchedule> =
        db.schedules().getRange(regionId, groupId, from.toString(), to.toString()).mapNotNull { it.toModel() }

    val fetchStates: Flow<Map<String, FetchState>> = db.fetchState().observeAll().map { list ->
        list.associate { e ->
            e.regionId to FetchState(
                regionId = e.regionId,
                lastAttemptAt = Instant.ofEpochMilli(e.lastAttemptAt),
                lastSuccessAt = e.lastSuccessAt?.let(Instant::ofEpochMilli),
                sourceUpdatedAt = e.sourceUpdatedAt?.let(Instant::ofEpochMilli),
                sourceUrl = e.sourceUrl,
                sourceName = e.sourceName,
                notice = e.notice,
                isStale = e.isStale,
                lastError = e.lastError,
            )
        }
    }

    /**
     * Refreshes every region that has at least one saved place. Respects a per-source minimum
     * interval of [MIN_INTERVAL]; regions refreshed recently are reported as skipped.
     */
    suspend fun refresh(places: List<Place>, force: Boolean = false): RefreshResult = mutex.withLock {
        val now = Instant.now(clock)
        val refreshed = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        val failed = mutableMapOf<String, String>()
        places.groupBy { it.regionId }.forEach { (regionId, regionPlaces) ->
            val provider = registry[regionId]
            if (provider == null) {
                failed[regionId] = "Unknown region"
                return@forEach
            }
            val state = db.fetchState().get(regionId)
            // Polite: one request per source per 15 min. After an error allow a quicker retry,
            // and demo sources (no network) may be refreshed any time on user request.
            val minInterval = when {
                state?.lastError != null -> RETRY_INTERVAL
                force && provider.region.isDemo -> Duration.ZERO
                else -> MIN_INTERVAL
            }
            val last = state?.lastAttemptAt?.let(Instant::ofEpochMilli)
            val todayStr = KyivTime.today(now).toString()
            val groupsMissingData = regionPlaces.any {
                db.schedules().getRange(regionId, it.groupId, todayStr, todayStr).isEmpty()
            }
            val effectiveInterval = if (groupsMissingData) minOf(minInterval, RETRY_INTERVAL) else minInterval
            if (last != null && Duration.between(last, now) < effectiveInterval) {
                skipped += regionId
                return@forEach
            }
            try {
                val snapshot = provider.schedule(regionPlaces.map { it.groupId }.toSet())
                val cachedUpdatedAt = state?.sourceUpdatedAt?.let(Instant::ofEpochMilli)
                val incomingOlderThanCache = snapshot.updatedAt != null &&
                    cachedUpdatedAt != null &&
                    snapshot.updatedAt.isBefore(cachedUpdatedAt) &&
                    !groupsMissingData

                if (!incomingOlderThanCache) {
                    val entities = snapshot.groups.flatMap { (groupId, days) ->
                        days.map { day ->
                            ScheduleDayEntity(
                                regionId = regionId,
                                groupId = groupId,
                                date = day.date.toString(),
                                slots = day.encode(),
                                sourceUpdatedAt = snapshot.updatedAt?.toEpochMilli(),
                                fetchedAt = snapshot.fetchedAt.toEpochMilli(),
                            )
                        }
                    }
                    if (entities.isNotEmpty()) {
                        db.schedules().upsertAll(entities)
                    }
                }
                db.fetchState().put(
                    FetchStateEntity(
                        regionId = regionId,
                        lastAttemptAt = now.toEpochMilli(),
                        lastSuccessAt = now.toEpochMilli(),
                        sourceUpdatedAt = if (incomingOlderThanCache) state?.sourceUpdatedAt else snapshot.updatedAt?.toEpochMilli(),
                        sourceUrl = snapshot.sourceUrl ?: state?.sourceUrl,
                        sourceName = snapshot.sourceName ?: state?.sourceName,
                        notice = snapshot.notice,
                        isStale = snapshot.isStale || incomingOlderThanCache,
                        lastError = null,
                    ),
                )
                refreshed += regionId
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: e.javaClass.simpleName
                db.fetchState().put(
                    FetchStateEntity(
                        regionId = regionId,
                        lastAttemptAt = now.toEpochMilli(),
                        lastSuccessAt = state?.lastSuccessAt,
                        sourceUpdatedAt = state?.sourceUpdatedAt,
                        sourceUrl = state?.sourceUrl,
                        sourceName = state?.sourceName,
                        notice = state?.notice,
                        isStale = state?.isStale ?: false,
                        lastError = msg,
                    ),
                )
                failed[regionId] = msg
            }
        }
        // Keep ~4 months of history for statistics.
        db.schedules().deleteOlderThan(KyivTime.today(now).minusDays(HISTORY_DAYS).toString())
        RefreshResult(refreshed, skipped, failed)
    }

    private fun ScheduleDayEntity.toModel(): DaySchedule? = runCatching {
        DaySchedule.decode(LocalDate.parse(date), slots)
    }.getOrNull()

    companion object {
        val MIN_INTERVAL: Duration = Duration.ofMinutes(15)
        val RETRY_INTERVAL: Duration = Duration.ofMinutes(2)
        const val HISTORY_DAYS = 120L
    }
}
