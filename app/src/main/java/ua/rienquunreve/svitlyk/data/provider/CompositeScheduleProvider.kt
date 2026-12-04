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
 * Checks the fallback when the primary fails, is stale, or lacks today's data for a requested queue.
 * Prefers better coverage without replacing useful primary data with an older or stale fallback.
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
        if (primarySnap != null && !primarySnap.isStale) {
            val queues = groupIds.ifEmpty { primarySnap.groups.keys }
            if (queues.isNotEmpty() && coverage(primarySnap, queues) { it == today } == queues.size) {
                return primarySnap
            }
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

    private inline fun coverage(
        snap: RegionSnapshot,
        requested: Set<String>,
        matches: (LocalDate) -> Boolean,
    ): Int = requested.ifEmpty { snap.groups.keys }.count { gid ->
        snap.groups[gid]?.any { matches(it.date) } == true
    }

    private fun pickBetter(
        primary: RegionSnapshot,
        fallback: RegionSnapshot,
        requested: Set<String>,
        today: LocalDate,
    ): RegionSnapshot {
        val pFuture = coverage(primary, requested) { !it.isBefore(today) }
        val fFuture = coverage(fallback, requested) { !it.isBefore(today) }
        val pTs = primary.updatedAt
        val fTs = fallback.updatedAt
        val fallbackOlder = pTs != null && fTs != null && fTs.isBefore(pTs)
        val fallbackNewer = pTs != null && fTs != null && fTs.isAfter(pTs)
        val staleDowngrade = !primary.isStale && fallback.isStale

        // A missing schedule can be intentional (e.g. emergency shutdowns).
        if (!primary.isStale && primary.notice != null && (!fallbackNewer || fallback.isStale)) return primary

        val pToday = coverage(primary, requested) { it == today }
        val fToday = coverage(fallback, requested) { it == today }
        if (pToday != fToday) {
            if (pToday > fToday || (pToday > 0 && fallbackOlder) || (pFuture > 0 && staleDowngrade)) return primary
            return fallback
        }
        if (pFuture > 0 && (fallbackOlder || staleDowngrade)) return primary
        if (pFuture != fFuture) return if (fFuture > pFuture) fallback else primary

        if (primary.isStale && !fallback.isStale && !fallbackOlder) return fallback
        if (fallbackNewer && !staleDowngrade) return fallback
        return primary
    }
}
