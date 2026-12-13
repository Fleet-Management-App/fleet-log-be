package com.fleetlog.dto

data class ProblemReportListResponse(
	/** Across all of the organization's reports, whatever the filter. */
	val counts: ProblemReportCountsResponse,
	/** The reports with the requested status (all without one), newest first. */
	val reports: List<ProblemReportResponse>,
)
