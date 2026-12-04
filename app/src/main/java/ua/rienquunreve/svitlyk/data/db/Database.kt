package ua.rienquunreve.svitlyk.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "places")
data class PlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "region_id") val regionId: String,
    @ColumnInfo(name = "group_id") val groupId: String,
    val icon: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** One stored day of a group's schedule. Kept as history for statistics. */
@Entity(tableName = "schedule_days", primaryKeys = ["region_id", "group_id", "date"])
data class ScheduleDayEntity(
    @ColumnInfo(name = "region_id") val regionId: String,
    @ColumnInfo(name = "group_id") val groupId: String,
    /** ISO-8601 local date (Kyiv). */
    val date: String,
    /** 48 chars: '1' on, '0' off, '?' maybe. */
    val slots: String,
    @ColumnInfo(name = "source_updated_at") val sourceUpdatedAt: Long?,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
)

@Entity(tableName = "fetch_state")
data class FetchStateEntity(
    @PrimaryKey @ColumnInfo(name = "region_id") val regionId: String,
    @ColumnInfo(name = "last_attempt_at") val lastAttemptAt: Long,
    @ColumnInfo(name = "last_success_at") val lastSuccessAt: Long?,
    @ColumnInfo(name = "source_updated_at") val sourceUpdatedAt: Long?,
    @ColumnInfo(name = "source_url") val sourceUrl: String?,
    @ColumnInfo(name = "source_name") val sourceName: String? = null,
    val notice: String? = null,
    @ColumnInfo(name = "is_stale") val isStale: Boolean = false,
    @ColumnInfo(name = "last_error") val lastError: String?,
)

@Dao
interface PlaceDao {
    @Query("SELECT * FROM places ORDER BY sort_order, id")
    fun observeAll(): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM places ORDER BY sort_order, id")
    suspend fun getAll(): List<PlaceEntity>

    @Query("SELECT * FROM places WHERE id = :id")
    suspend fun get(id: Long): PlaceEntity?

    @Insert
    suspend fun insert(place: PlaceEntity): Long

    @Upsert
    suspend fun upsert(place: PlaceEntity)

    @Query("DELETE FROM places WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM places")
    suspend fun nextSortOrder(): Int
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedule_days WHERE region_id = :regionId AND group_id = :groupId AND date >= :from AND date <= :to ORDER BY date")
    fun observeRange(regionId: String, groupId: String, from: String, to: String): Flow<List<ScheduleDayEntity>>

    @Query("SELECT * FROM schedule_days WHERE region_id = :regionId AND group_id = :groupId AND date >= :from AND date <= :to ORDER BY date")
    suspend fun getRange(regionId: String, groupId: String, from: String, to: String): List<ScheduleDayEntity>

    @Upsert
    suspend fun upsertAll(days: List<ScheduleDayEntity>)

    @Query("DELETE FROM schedule_days WHERE date < :before")
    suspend fun deleteOlderThan(before: String)
}

@Dao
interface FetchStateDao {
    @Query("SELECT * FROM fetch_state WHERE region_id = :regionId")
    suspend fun get(regionId: String): FetchStateEntity?

    @Query("SELECT * FROM fetch_state")
    fun observeAll(): Flow<List<FetchStateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(state: FetchStateEntity)
}

@Database(
    entities = [PlaceEntity::class, ScheduleDayEntity::class, FetchStateEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class SvitlykDatabase : RoomDatabase() {
    abstract fun places(): PlaceDao
    abstract fun schedules(): ScheduleDao
    abstract fun fetchState(): FetchStateDao
}
