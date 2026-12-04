package ua.rienquunreve.svitlyk.data.provider

import ua.rienquunreve.svitlyk.domain.model.Group
import ua.rienquunreve.svitlyk.domain.model.Region
import ua.rienquunreve.svitlyk.domain.model.RegionSnapshot

/**
 * A source of planned outage schedules for one region.
 *
 * Implementations must be polite: identify the app via User-Agent, never try to bypass
 * anti-bot protection, and rely on the repository's caching (≤ 1 request / 15 min).
 */
interface ScheduleProvider {
    /** Stable id, also used as region id in the database. */
    val id: String
    val region: Region

    /** Groups / queues available in this region. */
    suspend fun groups(): List<Group>

    /**
     * Fetches schedules for the requested [groupIds]. Providers whose source returns the whole
     * region at once may return more groups than requested.
     */
    suspend fun schedule(groupIds: Set<String>): RegionSnapshot
}

class ProviderException(
    message: String,
    cause: Throwable? = null,
    val httpCode: Int? = null,
) : Exception(message, cause)
