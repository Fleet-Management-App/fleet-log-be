package com.fleetlog.dto

import com.fleetlog.entity.ProblemReportStatus
import com.fleetlog.entity.ProblemSeverity
import java.time.Instant
import java.util.UUID

data class ProblemReportResponse(
	val id: UUID,
	val trip: TripSummaryResponse,
	/** The trip's vehicle (BR-19). */
	val vehicle: VehicleSummaryResponse,
	val severity: ProblemSeverity,
	val description: String,
	val status: ProblemReportStatus,
	val reportedById: UUID,
	val reportedByName: String,
	val reportedAt: Instant,
	/** The newest history entry's note; null while the report has no status change yet. */
	val latestNote: String?,
	/** Oldest first; empty for a new report, creating it isn't a status change. */
	val history: List<ProblemReportHistoryResponse>,
)
