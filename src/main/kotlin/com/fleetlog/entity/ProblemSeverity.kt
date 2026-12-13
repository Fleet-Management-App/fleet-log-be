package com.fleetlog.entity

import io.swagger.v3.oas.annotations.media.Schema

/** How serious the reporter says a problem is (SPEC-03); only the reporter sets it. */
@Schema(enumAsRef = true)
enum class ProblemSeverity {
	LOW,
	MEDIUM,
	HIGH,
}
