package com.breakthebarriers.unbar.model

import kotlinx.serialization.Serializable

/** Core NetworkTestResult JSON (core/nettest.go). */
@Serializable
data class NetTestRow(
    val resolver: String = "",
    val system: Boolean = false,
    val plainUdp: String = "",
    val plainTcp: String = "",
    val zoneUdp: String = "",
    val zoneTcp: String = "",
    val zoneAaaa: String = "",
    val poisoned: Boolean = false,
    val rttMs: Long = 0,
    val verified: Boolean = false,
    val transport: String = "",
    val recordType: String = "",
    val answerLimit: Int = 0,
    val tunnelRttMs: Long = 0
)

@Serializable
data class NetTestSummary(
    val tested: Int = 0,
    val plainWorks: Int = 0,
    val poisoned: Int = 0,
    val directTcp: Boolean = false,
    val directTcpState: String = "",
    val zoneReach: Int = 0,
    val zoneReachUdp: Int = 0,
    val zoneReachTcp: Int = 0,
    val verified: Int = 0,
    val verifiedUdp: Int = 0,
    val verifiedTcp: Int = 0,
    val onlyAaaa: Boolean = false,
    val verdict: String = "",
    val recTcpMode: String = "",
    val recMaxAnswer: Int = 0,
    val hasRec: Boolean = false,
    val bestResolvers: String = ""
)

@Serializable
data class NetTestResult(
    val running: Boolean = false,
    val stage: Int = 0,
    val startedAt: Long = 0,
    val finishedAt: Long = 0,
    val canceled: Boolean = false,
    val noServer: Boolean = false,
    val rows: List<NetTestRow> = emptyList(),
    val summary: NetTestSummary = NetTestSummary(),
    val report: String = ""
)
