package ua.rienquunreve.svitlyk.data.provider

import kotlinx.coroutines.CancellationException
import ua.rienquunreve.svitlyk.domain.model.Group
import ua.rienquunreve.svitlyk.domain.model.Region
import ua.rienquunreve.svitlyk.domain.model.RegionSnapshot
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

/**
 * Primary + fallback provider wrapper.
 * - Tries [primary] first; checks [fallback] on error, stale response, or incomplete coverage today.
 * - Prefers the snapshot covering more requested queues today. When coverage is equal it does
 *   not replace a newer snapshot with an older one.
 */
class CompositeScheduleProvider(
    val primary: ScheduleProvider,
    val fallback: ScheduleProvider,
    private val clock: Clock = Clock.systemUTC(),
) : ScheduleProvider {

    override val id: String get() = primary.id
    override val region: Region get() = primary.region

    override suspend fun groups(): List<Group> =
        runCatching { primary.groups() }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: fallback.groups()

    override suspend fun schedule(groupIds: Set<String>): RegionSnapshot {
        val today = KyivTime.today(Instant.now(clock))

        val primaryResult: Result<RegionSnapshot> = try {
            Result.success(primary.schedule(groupIds))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

        val primarySnap = primaryResult.getOrNull()
        val requested = groupIds.ifEmpty { primarySnap?.groups?.keys.orEmpty() }
        val primaryCoverage = primarySnap?.let { todayCoverage(it, requested, today) } ?: 0
        if (primarySnap != null && !primarySnap.isStale && requested.isNotEmpty() && primaryCoverage == requested.size) {
            return primarySnap
        }

        val fallbackResult: Result<RegionSnapshot> = try {
            Result.success(fallback.schedule(groupIds))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

        val fallbackSnap = fallbackResult.getOrNull()
        return when {
            primarySnap == null && fallbackSnap != null -> fallbackSnap
            primarySnap != null && fallbackSnap == null -> primarySnap
            primarySnap != null && fallbackSnap != null -> {
                val fallbackCoverage = todayCoverage(fallbackSnap, requested.ifEmpty { fallbackSnap.groups.keys }, today)
                when {
                    fallbackCoverage > primaryCoverage -> fallbackSnap
                    fallbackCoverage < primaryCoverage -> primarySnap
                    else -> pickByFreshness(primarySnap, fallbackSnap)
                }
            }
            else -> throw (primaryResult.exceptionOrNull() ?: ProviderException("All providers failed for $id"))
        }
    }

    private fun todayCoverage(snap: RegionSnapshot, requested: Set<String>, today: LocalDate): Int =
        requested.count { gid -> snap.groups[gid]?.any { it.date == today } == true }

    private fun pickByFreshness(primary: RegionSnapshot, fallback: RegionSnapshot): RegionSnapshot {
        if (primary.isStale && !fallback.isStale) {
            val pTs = primary.updatedAt
            val fTs = fallback.updatedAt
            if (pTs == null || fTs == null || !fTs.isBefore(pTs)) return fallback
        }
        val pTs = primary.updatedAt
        val fTs = fallback.updatedAt
        if (pTs != null && fTs != null && fTs.isAfter(pTs)) return fallback
        return primary
    }
}
