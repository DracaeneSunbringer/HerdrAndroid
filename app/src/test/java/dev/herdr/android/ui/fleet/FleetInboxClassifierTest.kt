package dev.herdr.android.ui.fleet

import dev.herdr.android.protocol.AgentStateWord
import dev.herdr.android.protocol.TerminalSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FleetInboxClassifierTest {

    private fun terminal(
        address: String,
        status: AgentStateWord,
        turn: Int = 1,
        state: String = "live"
    ): TerminalSummary = TerminalSummary(
        address = address,
        name = address,
        state = state,
        agentStatus = status,
        turn = turn
    )

    @Test
    fun unacknowledgedDoneClassifiesAsReadyAndMatchesDoneFilter() {
        val term = terminal("t1", AgentStateWord.DONE, turn = 4)
        val acked = emptyMap<String, Int>()

        assertEquals(FleetInboxBucket.READY, classifyFleetInboxBucket(term, acked))
        assertTrue(matchesFleetStatusFilter(term, AgentStateWord.DONE, acked))
        assertFalse(matchesFleetStatusFilter(term, AgentStateWord.IDLE, acked))
        assertTrue(matchesFleetStatusFilter(term, null, acked))
    }

    @Test
    fun acknowledgedDoneClassifiesAsQuietAndMovesFromDoneToIdleFilter() {
        val term = terminal("t1", AgentStateWord.DONE, turn = 4)
        val acked = mapOf("t1" to 4)

        assertEquals(FleetInboxBucket.QUIET, classifyFleetInboxBucket(term, acked))
        assertFalse(matchesFleetStatusFilter(term, AgentStateWord.DONE, acked))
        assertTrue(matchesFleetStatusFilter(term, AgentStateWord.IDLE, acked))
        assertTrue(matchesFleetStatusFilter(term, null, acked))
    }

    @Test
    fun newerTurnAfterAcknowledgmentReturnsToReady() {
        val term = terminal("t1", AgentStateWord.DONE, turn = 5)
        val acked = mapOf("t1" to 4)

        assertEquals(FleetInboxBucket.READY, classifyFleetInboxBucket(term, acked))
        assertTrue(matchesFleetStatusFilter(term, AgentStateWord.DONE, acked))
        assertFalse(matchesFleetStatusFilter(term, AgentStateWord.IDLE, acked))
    }

    @Test
    fun blockedAndErrorClassifyAsUrgentAndMatchBlockedFilter() {
        val blocked = terminal("t2", AgentStateWord.BLOCKED)
        val error = terminal("t3", AgentStateWord.ERROR)
        val acked = emptyMap<String, Int>()

        assertEquals(FleetInboxBucket.URGENT, classifyFleetInboxBucket(blocked, acked))
        assertEquals(FleetInboxBucket.URGENT, classifyFleetInboxBucket(error, acked))
        assertTrue(matchesFleetStatusFilter(blocked, AgentStateWord.BLOCKED, acked))
        assertTrue(matchesFleetStatusFilter(error, AgentStateWord.BLOCKED, acked))
    }

    @Test
    fun idleAndNoneClassifyAsQuietAndMatchIdleFilter() {
        val idle = terminal("t4", AgentStateWord.IDLE)
        val none = terminal("t5", AgentStateWord.NONE)
        val acked = emptyMap<String, Int>()

        assertEquals(FleetInboxBucket.QUIET, classifyFleetInboxBucket(idle, acked))
        assertEquals(FleetInboxBucket.QUIET, classifyFleetInboxBucket(none, acked))
        assertTrue(matchesFleetStatusFilter(idle, AgentStateWord.IDLE, acked))
        assertTrue(matchesFleetStatusFilter(none, AgentStateWord.IDLE, acked))
    }

    @Test
    fun countsMatchFilteredListsAcrossAllBuckets() {
        val live = listOf(
            terminal("u1", AgentStateWord.BLOCKED, turn = 1),
            terminal("u2", AgentStateWord.ERROR, turn = 2),
            terminal("r1", AgentStateWord.DONE, turn = 3),
            terminal("r2", AgentStateWord.DONE, turn = 6),
            terminal("w1", AgentStateWord.WORKING, turn = 2),
            terminal("q1", AgentStateWord.DONE, turn = 4),
            terminal("q2", AgentStateWord.IDLE, turn = 1),
            terminal("q3", AgentStateWord.NONE, turn = 0)
        )
        val acked = mapOf(
            "q1" to 4, // acknowledged on current turn -> QUIET
            "r2" to 5  // acknowledged on older turn -> READY again
        )

        val counts = countFleetInboxBuckets(live, acked)
        assertEquals(2, counts.urgent)
        assertEquals(2, counts.ready)
        assertEquals(1, counts.working)
        assertEquals(3, counts.quiet)

        assertEquals(counts.urgent, live.count { matchesFleetStatusFilter(it, AgentStateWord.BLOCKED, acked) })
        assertEquals(counts.ready, live.count { matchesFleetStatusFilter(it, AgentStateWord.DONE, acked) })
        assertEquals(counts.working, live.count { matchesFleetStatusFilter(it, AgentStateWord.WORKING, acked) })
        assertEquals(counts.quiet, live.count { matchesFleetStatusFilter(it, AgentStateWord.IDLE, acked) })
        assertEquals(live.size, live.count { matchesFleetStatusFilter(it, null, acked) })
    }
}
