package dev.herdr.android.ui.fleet

import dev.herdr.android.protocol.AgentStateWord
import dev.herdr.android.protocol.TerminalSummary

enum class FleetInboxBucket {
    URGENT,
    READY,
    WORKING,
    QUIET
}

data class FleetInboxBucketCounts(
    val urgent: Int = 0,
    val ready: Int = 0,
    val working: Int = 0,
    val quiet: Int = 0
) {
    fun toStatusCountMap(): Map<AgentStateWord, Int> = mapOf(
        AgentStateWord.BLOCKED to urgent,
        AgentStateWord.WORKING to working,
        AgentStateWord.DONE to ready,
        AgentStateWord.IDLE to quiet
    )
}

fun classifyFleetInboxBucket(
    summary: TerminalSummary,
    acknowledgedDoneTurns: Map<String, Int>
): FleetInboxBucket = when (summary.agentStatus) {
    AgentStateWord.BLOCKED, AgentStateWord.ERROR -> FleetInboxBucket.URGENT
    AgentStateWord.DONE -> {
        if (acknowledgedDoneTurns[summary.address] == summary.turn) {
            FleetInboxBucket.QUIET
        } else {
            FleetInboxBucket.READY
        }
    }
    AgentStateWord.WORKING -> FleetInboxBucket.WORKING
    AgentStateWord.IDLE, AgentStateWord.NONE -> FleetInboxBucket.QUIET
}

fun matchesFleetStatusFilter(
    summary: TerminalSummary,
    filter: AgentStateWord?,
    acknowledgedDoneTurns: Map<String, Int>
): Boolean {
    if (filter == null) return true
    val bucket = classifyFleetInboxBucket(summary, acknowledgedDoneTurns)
    return when (filter) {
        AgentStateWord.BLOCKED, AgentStateWord.ERROR -> bucket == FleetInboxBucket.URGENT
        AgentStateWord.DONE -> bucket == FleetInboxBucket.READY
        AgentStateWord.WORKING -> bucket == FleetInboxBucket.WORKING
        AgentStateWord.IDLE, AgentStateWord.NONE -> bucket == FleetInboxBucket.QUIET
    }
}

fun countFleetInboxBuckets(
    liveTerminals: List<TerminalSummary>,
    acknowledgedDoneTurns: Map<String, Int>
): FleetInboxBucketCounts {
    var urgent = 0
    var ready = 0
    var working = 0
    var quiet = 0
    for (terminal in liveTerminals) {
        when (classifyFleetInboxBucket(terminal, acknowledgedDoneTurns)) {
            FleetInboxBucket.URGENT -> urgent++
            FleetInboxBucket.READY -> ready++
            FleetInboxBucket.WORKING -> working++
            FleetInboxBucket.QUIET -> quiet++
        }
    }
    return FleetInboxBucketCounts(
        urgent = urgent,
        ready = ready,
        working = working,
        quiet = quiet
    )
}
