package com.fleetlog.entity

import io.swagger.v3.oas.annotations.media.Schema

/** A problem report's state (SPEC-03); the allowed moves between them are BR-18. */
@Schema(enumAsRef = true)
enum class ProblemReportStatus {
	OPEN,
	PENDING,
	RESOLVED,
}
