package ua.rienquunreve.svitlyk.domain.model

import java.time.Instant
import java.time.LocalDate
import java.util.Locale

/** State of the grid for one time slot. */
enum class SlotState(val code: Char) {
    ON('1'),
    OFF('0'),
    MAYBE('?');

    val isOutage: Boolean get() = this != ON

    companion object {
        fun fromCode(c: Char): SlotState = when (c) {
            '1' -> ON
            '0' -> OFF
            '?' -> MAYBE
            else -> throw IllegalArgumentException("Unknown slot code '$c'")
        }
    }
}

const val SLOT_MINUTES = 30
const val SLOTS_PER_DAY = 24 * 60 / SLOT_MINUTES

/**
 * Normalized schedule for one calendar day (Europe/Kyiv wall clock).
 * Slot `i` covers local wall-clock time `[i*30min, (i+1)*30min)`.
 */
data class DaySchedule(
    val date: LocalDate,
    val slots: List<SlotState>,
) {
    init {
        require(slots.size == SLOTS_PER_DAY) { "Expected $SLOTS_PER_DAY slots, got ${slots.size}" }
    }

    fun encode(): String = String(CharArray(slots.size) { slots[it].code })

    val hasOutages: Boolean get() = slots.any { it.isOutage }

    companion object {
        fun decode(date: LocalDate, encoded: String): DaySchedule =
            DaySchedule(date, encoded.map(SlotState::fromCode))

        fun allOn(date: LocalDate) = DaySchedule(date, List(SLOTS_PER_DAY) { SlotState.ON })

        /**
         * Build a day from hour-granular states (24 entries) – many sources publish hourly.
         */
        fun fromHourly(date: LocalDate, hours: List<SlotState>): DaySchedule {
            require(hours.size == 24) { "Expected 24 hourly states, got ${hours.size}" }
            return DaySchedule(date, hours.flatMap { listOf(it, it) })
        }
    }
}

/** A simple localized label (uk is the canonical/default language). */
data class LocalizedText(val uk: String, val en: String = uk, val ru: String = uk) {
    fun get(locale: Locale = Locale.getDefault()): String = when (locale.language) {
        "en" -> en
        "ru" -> ru
        else -> uk
    }
}

data class Region(
    val id: String,
    val name: LocalizedText,
    /** Short operator / source name shown in UI, e.g. "ДТЕК Київські електромережі". */
    val operator: LocalizedText,
    /** Hint explaining where to find your group / queue number. */
    val groupHint: LocalizedText,
    /** Official page where a user can look up their group by address. */
    val lookupUrl: String?,
    /** True if this region is backed by demo data only. */
    val isDemo: Boolean = false,
)

data class Group(val id: String, val label: String = id)

enum class PlaceIcon { HOME, WORK, PARENTS, COUNTRY, OTHER }

data class Place(
    val id: Long,
    val name: String,
    val regionId: String,
    val groupId: String,
    val icon: PlaceIcon,
    val sortOrder: Int = 0,
)

/** Result of a fetch from one provider (one region). */
data class RegionSnapshot(
    val regionId: String,
    val groups: Map<String, List<DaySchedule>>,
    /** When the source says the schedule was last updated (if known). */
    val updatedAt: Instant?,
    val sourceUrl: String?,
    val fetchedAt: Instant,
    /** Human-readable name of the source that supplied this snapshot, e.g. "YASNO API". */
    val sourceName: String? = null,
    /** Optional operator notice / emergency shutdown banner text. */
    val notice: String? = null,
    /** True when the upstream source flagged stale/degraded data (e.g., mirror ok=false). */
    val isStale: Boolean = false,
)

/** Natural numeric sort for queue / group IDs: "1.1", "1.2", "2.1", ..., "10.1", ..., "60.1" and "1".."12". */
object GroupSort {
    val comparator: Comparator<String> = Comparator { a, b ->
        val pa = a.split('.')
        val pb = b.split('.')
        val len = minOf(pa.size, pb.size)
        for (i in 0 until len) {
            val na = pa[i].toIntOrNull()
            val nb = pb[i].toIntOrNull()
            val cmp = if (na != null && nb != null) na.compareTo(nb) else pa[i].compareTo(pb[i])
            if (cmp != 0) return@Comparator cmp
        }
        pa.size.compareTo(pb.size)
    }

    fun sortIds(ids: Iterable<String>): List<String> = ids.sortedWith(comparator)
    fun sortGroups(groups: Iterable<Group>): List<Group> = groups.sortedWith(compareBy(comparator) { it.id })
}
