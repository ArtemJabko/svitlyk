package ua.rienquunreve.svitlyk.data.provider

import kotlinx.coroutines.CancellationException
import ua.rienquunreve.svitlyk.domain.model.Group
import ua.rienquunreve.svitlyk.domain.model.Region
import ua.rienquunreve.svitlyk.domain.model.RegionSnapshot
import ua.rienquunreve.svitlyk.domain.time.KyivTime
import java.time.Clock
import java.time.Instant

/**
 * Primary + fallback provider wrapper.
 * - Tries [primary] first; on error, stale response, or missing today's data, falls back to [fallback].
 * - Never downgrades a fresher primary snapshot to an older fallback snapshot.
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
        if (primarySnap != null && !primarySnap.isStale && hasCurrentData(primarySnap, groupIds, today)) {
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
            primarySnap != null && fallbackSnap != null -> pickBetter(primarySnap, fallbackSnap, groupIds, today)
            else -> throw (primaryResult.exceptionOrNull() ?: ProviderException("All providers failed for $id"))
        }
    }

    private fun hasCurrentData(snap: RegionSnapshot, requested: Set<String>, today: java.time.LocalDate): Boolean {
        val keysToCheck = requested.ifEmpty { snap.groups.keys }
        if (keysToCheck.isEmpty()) return false
        return keysToCheck.any { gid ->
            snap.groups[gid]?.any { !it.date.isBefore(today) } == true
        }
    }

    private fun pickBetter(
        primary: RegionSnapshot,
        fallback: RegionSnapshot,
        requested: Set<String>,
        today: java.time.LocalDate,
    ): RegionSnapshot {
        val pHas = hasCurrentData(primary, requested, today)
        val fHas = hasCurrentData(fallback, requested, today)
        if (!pHas && fHas) return fallback
        if (pHas && !fHas) return primary
        // Both have data: prefer non-stale, and never overwrite fresher updatedAt with older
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
