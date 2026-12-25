package io.github.stardust.myvodafone.data.local.history

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * One allowance's counter on one day, kept so the app can say what a line really spends.
 *
 * <p>A reading arrives every time the person refreshes, but the day is the unit the history is kept
 * in: the row for today is replaced, never appended, so a refresh every hour does not look like
 * seven times the consumption.
 */
@Entity(tableName = "usage_history", primaryKeys = ["lineId", "dateIso", "bucketType"])
data class UsageSnapshotRow(
    val lineId: String,
    val dateIso: String,
    val bucketType: String,
    val remaining: Double,
    val used: Double,
    val total: Double,
    val recordedAt: Long
)

@Dao
interface UsageHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(rows: List<UsageSnapshotRow>)

    @Query("SELECT * FROM usage_history WHERE lineId = :lineId AND bucketType = :bucketType AND dateIso >= :fromIso ORDER BY dateIso ASC")
    suspend fun since(lineId: String, bucketType: String, fromIso: String): List<UsageSnapshotRow>

    @Query("DELETE FROM usage_history WHERE dateIso < :beforeIso")
    suspend fun prune(beforeIso: String)
}

@Database(entities = [UsageSnapshotRow::class], version = 1, exportSchema = false)
abstract class UsageDatabase : RoomDatabase() {
    abstract fun history(): UsageHistoryDao

    companion object {
        @Volatile
        private var instance: UsageDatabase? = null

        @JvmStatic
        fun forContext(context: Context): UsageDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                UsageDatabase::class.java,
                "usage-history.db"
            ).build().also { instance = it }
        }
    }
}

/** One day's consumption of one allowance, as the chart draws it. */
data class DailyUsage(val dateIso: String, val amount: Double)

/**
 * The arithmetic behind the history, kept away from Android so it can be tested on its own.
 *
 * <p>Consumption is the difference between the counter on one day and the counter on the day before
 * it. A counter that goes backwards means the bundle renewed, so the new counter is what has been
 * spent since, and a gap in the history is spread over the days it covers rather than drawn as one
 * spike.
 */
object UsageStats {
    private const val DAY_MILLIS = 24L * 60L * 60L * 1000L

    fun dayOf(millis: Long, zone: TimeZone = TimeZone.getDefault()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }.format(Date(millis))

    fun parseDay(day: String): Long =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getDefault() }.parse(day)?.time ?: 0L

    /** The last [days] days, oldest first, ending with [today]. */
    fun dayWindow(today: String, days: Int): List<String> {
        val end = parseDay(today)
        return (days - 1 downTo 0).map { back -> dayOf(end - back * DAY_MILLIS) }
    }

    fun daysBetween(from: String, to: String): Int {
        val start = parseDay(from)
        val end = parseDay(to)
        if (start == 0L || end == 0L) return 1
        return Math.round((end - start).toDouble() / DAY_MILLIS).toInt()
    }

    /** One figure per day for the last [days] days, from the snapshots kept for one allowance. */
    fun daily(rows: List<UsageSnapshotRow>, today: String, days: Int = 7): List<DailyUsage> {
        if (rows.isEmpty()) return emptyList()
        val ordered = rows.sortedBy { it.dateIso }
        val perDay = LinkedHashMap<String, Double>()
        var previous: UsageSnapshotRow? = null
        for (row in ordered) {
            val prev = previous
            if (prev != null) {
                val gap = daysBetween(prev.dateIso, row.dateIso).coerceAtLeast(1)
                val delta = row.used - prev.used
                val amount = if (delta >= 0.0) delta / gap else row.used
                if (amount > 0.0) perDay[row.dateIso] = (perDay[row.dateIso] ?: 0.0) + amount
            }
            previous = row
        }
        return dayWindow(today, days).mapNotNull { day -> perDay[day]?.let { DailyUsage(day, it) } }
    }

    /** The mean of the days that have a figure, or null when there is nothing to average. */
    fun average(points: List<DailyUsage>): Double? =
        if (points.isEmpty()) null else points.sumOf { it.amount } / points.size
}

/** Reads and writes the history, and turns a reading into the rows it keeps. */
class UsageHistoryRepository(
    private val database: UsageDatabase,
    private val now: () -> Long = System::currentTimeMillis
) {
    suspend fun record(lineId: String, account: AccountSnapshot) {
        val at = now()
        val today = UsageStats.dayOf(at)
        val rows = account.quotaBuckets.map { bucket ->
            UsageSnapshotRow(
                lineId = lineId,
                dateIso = today,
                bucketType = bucket.type.ifBlank { bucket.titleAr },
                remaining = bucket.remaining,
                used = bucket.used,
                total = bucket.total,
                recordedAt = at
            )
        }
        if (rows.isEmpty()) return
        database.history().save(rows)
        // A month is enough for the chart and for an average that does not go stale; older days go.
        database.history().prune(UsageStats.dayWindow(today, 30).first())
    }

    /**
     * One figure per day for the last [days] days.
     *
     * <p>The day before the window is read as well: a day's consumption is the difference from the
     * day before it, so without that reading the first day of the window would have nothing to be
     * measured against and the chart would show six bars under a seven-day heading.
     */
    suspend fun daily(lineId: String, bucketType: String, days: Int = 7): List<DailyUsage> {
        val today = UsageStats.dayOf(now())
        val rows = database.history().since(lineId, bucketType, UsageStats.dayWindow(today, days + 1).first())
        return UsageStats.daily(rows, today, days)
    }

    /**
     * Debug builds only: a week of readings, so the chart can be photographed on an emulator that
     * has been running for one day. The figures are shaped like a real week: a little more each day.
     */
    suspend fun seedDemoWeek(lineId: String, bucket: io.github.stardust.myvodafone.domain.model.QuotaBucket) {
        val at = now()
        val today = UsageStats.dayOf(at)
        val days = UsageStats.dayWindow(today, 8)
        var used = 0.0
        val rows = ArrayList<UsageSnapshotRow>()
        for ((index, day) in days.withIndex()) {
            val step = (bucket.total / 40.0) * (index + 1)
            used += step
            rows.add(
                UsageSnapshotRow(
                    lineId = lineId,
                    dateIso = day,
                    bucketType = bucket.type,
                    remaining = (bucket.total - used).coerceAtLeast(0.0),
                    used = used,
                    total = bucket.total,
                    recordedAt = at - (days.size - 1 - index) * 86_400_000L
                )
            )
        }
        database.history().save(rows)
    }

    companion object {
        fun forContext(context: Context, now: () -> Long = System::currentTimeMillis): UsageHistoryRepository =
            UsageHistoryRepository(UsageDatabase.forContext(context), now)
    }
}
