package com.fleetlog.dto

import com.fleetlog.entity.ProblemReportStatus
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size

/** Nullable with @NotNull/@NotBlank, so a missing field is a VALIDATION_FAILED naming it. Every change needs a note (BR-17). */
data class ProblemReportStatusChangeRequest(
	@field:NotNull
	val status: ProblemReportStatus?,

	@field:NotBlank @field:Size(max = 1000)
	val note: String?,
)
