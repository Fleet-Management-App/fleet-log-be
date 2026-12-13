package com.fleetlog.dto

import com.fleetlog.entity.ProblemSeverity
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size

/**
 * Nullable with @NotNull/@NotBlank instead of non-nullable, so a missing field is a VALIDATION_FAILED
 * naming it, like a blank one, rather than a MALFORMED_REQUEST. The vehicle is never sent: it is the trip's (BR-19).
 */
data class ProblemReportCreateRequest(
	@field:NotNull
	val severity: ProblemSeverity?,

	@field:NotBlank @field:Size(max = 2000)
	val description: String?,
)
