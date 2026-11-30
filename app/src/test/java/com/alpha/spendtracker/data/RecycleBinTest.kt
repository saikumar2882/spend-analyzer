package com.alpha.spendtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class RecycleBinTest {

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, hour, 0, 0)
        }.timeInMillis

    private val dayMs = 24L * 60 * 60 * 1000

    @Test
    fun `days left counts down from 30 and never goes negative`() {
        val now = at(2026, 11, 30)
        assertEquals(30, RecycleBin.daysLeft(now, now))
        assertEquals(29, RecycleBin.daysLeft(now - dayMs, now))
        assertEquals(1, RecycleBin.daysLeft(now - 29 * dayMs, now))
        assertEquals(0, RecycleBin.daysLeft(now - 30 * dayMs, now))
        assertEquals(0, RecycleBin.daysLeft(now - 45 * dayMs, now))
    }

    @Test
    fun `groups by local day, newest day and newest item first`() {
        val items = listOf(
            at(2026, 11, 28, 9),
            at(2026, 11, 30, 8),
            at(2026, 11, 28, 20),
            at(2026, 11, 30, 22)
        )
        val groups = RecycleBin.groupByDay(items) { it }
        assertEquals(2, groups.size)
        assertEquals(RecycleBin.dayStart(at(2026, 11, 30)), groups[0].dayStart)
        assertEquals(listOf(at(2026, 11, 30, 22), at(2026, 11, 30, 8)), groups[0].items)
        assertEquals(listOf(at(2026, 11, 28, 20), at(2026, 11, 28, 9)), groups[1].items)
    }

    private fun snapshot(id: String, spend: String, recordedAt: Long, amount: Double) = SpendHistory(
        historyUuid = id, spendUuid = spend, amount = amount,
        historyType = HistoryType.UPDATED, recordedAt = recordedAt
    )

    @Test
    fun `each edit is compared with the version that replaced it`() {
        // 100 -> (edit) 150 -> (edit) 200 (live)
        val first = snapshot("h1", "s1", 1_000, 100.0)
        val second = snapshot("h2", "s1", 2_000, 150.0)
        val live = Spend(uuid = "s1", amount = 200.0)

        val next = RecycleBin.nextVersions(listOf(second, first), listOf(live))

        assertEquals(150.0, next.getValue("h1")!!.amount, 0.0)
        assertEquals(200.0, next.getValue("h2")!!.amount, 0.0)
    }

    @Test
    fun `an edit of a spend that no longer exists has nothing to compare to`() {
        val next = RecycleBin.nextVersions(listOf(snapshot("h1", "gone", 1_000, 50.0)), emptyList())
        assertNull(next.getValue("h1"))
    }
}
