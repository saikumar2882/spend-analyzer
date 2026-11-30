package com.alpha.spendtracker.data

import java.util.Calendar

/**
 * Pure helpers behind the three Recycle Bin / Update History screens (History, Dues, Notes).
 * No Android or Compose types, so the grouping and "what changed" rules are unit-testable.
 */
object RecycleBin {
    /** Matches the 30-day purge in `cleanupOldHistory`. */
    const val RETENTION_DAYS = 30
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** Whole days before an item recorded at [recordedAt] is purged; 0 = goes today. */
    fun daysLeft(recordedAt: Long, now: Long): Int {
        val elapsedDays = (now - recordedAt).coerceAtLeast(0L) / DAY_MS
        return (RETENTION_DAYS - elapsedDays).toInt().coerceAtLeast(0)
    }

    /** Local midnight of [timestamp]'s day. Uses [Calendar], never `n * DAY_MS` (DST). */
    fun dayStart(timestamp: Long): Long = Calendar.getInstance().apply {
        timeInMillis = timestamp
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    data class DayGroup<T>(val dayStart: Long, val items: List<T>)

    /** Items bucketed by the local day they were recorded on: newest day first, newest item first. */
    fun <T> groupByDay(items: List<T>, recordedAt: (T) -> Long): List<DayGroup<T>> =
        items.sortedByDescending(recordedAt)
            .groupBy { dayStart(recordedAt(it)) }
            .map { (day, list) -> DayGroup(day, list) }

    /**
     * For every "UPDATED" snapshot (the record *before* an edit), the version that replaced it:
     * the next newer snapshot of the same spend, or the live spend for the newest snapshot.
     * `null` when the spend no longer exists (deleted since), so there is nothing to compare to.
     */
    fun nextVersions(edited: List<SpendHistory>, current: List<Spend>): Map<String, Spend?> {
        val live = current.associateBy { it.uuid }
        val result = HashMap<String, Spend?>(edited.size)
        edited.groupBy { it.spendUuid }.forEach { (spendUuid, snapshots) ->
            val ordered = snapshots.sortedBy { it.recordedAt }
            ordered.forEachIndexed { i, snapshot ->
                result[snapshot.historyUuid] = ordered.getOrNull(i + 1)?.asSpend() ?: live[spendUuid]
            }
        }
        return result
    }
}

/** A history snapshot rendered as the [Spend] it captured, so it can reuse the spend row helpers. */
fun SpendHistory.asSpend(): Spend = Spend(
    uuid = spendUuid,
    userId = userId,
    appName = appName,
    amount = amount,
    purpose = purpose,
    category = category,
    timestamp = timestamp,
    notes = notes,
    noteUuid = noteUuid
)
