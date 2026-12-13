package com.fleetlog.dto

import com.fleetlog.entity.ProblemReportStatus
import java.time.Instant
import java.util.UUID

data class ProblemReportHistoryResponse(
	val status: ProblemReportStatus,
	val note: String,
	val changedById: UUID,
	val changedByName: String,
	val changedAt: Instant,
)
