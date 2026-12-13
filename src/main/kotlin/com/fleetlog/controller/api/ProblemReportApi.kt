package com.fleetlog.controller.api

import com.fleetlog.dto.ProblemReportCreateRequest
import com.fleetlog.dto.ProblemReportResponse
import com.fleetlog.exception.ApiProblem
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import java.util.UUID

@Tag(name = "Problem reports", description = "Reporting problems with vehicles from trips (SPEC-03, API-03)")
interface ProblemReportApi {

	@Operation(summary = "Report a problem from the caller's own plan-approved or completed trip; the vehicle is the trip's")
	@ApiResponse(responseCode = "201")
	@ApiResponse(
		responseCode = "404",
		description = "The trip doesn't exist or isn't the caller's own (TRIP_NOT_FOUND)",
		content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ApiProblem::class))],
	)
	@ApiResponse(
		responseCode = "409",
		description = "The trip is planned, plan rejected or cancelled (TRIP_NOT_REPORTABLE)",
		content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ApiProblem::class))],
	)
	@PostMapping("/api/trips/{tripId}/problem-reports")
	@ResponseStatus(HttpStatus.CREATED)
	fun createProblemReport(@PathVariable tripId: UUID, @Valid @RequestBody request: ProblemReportCreateRequest): ProblemReportResponse

	@Operation(summary = "The trip's problem reports, newest first; a Driver only for their own trip, a Fleet Manager for any")
	@ApiResponse(
		responseCode = "404",
		description = "The trip doesn't exist or the caller can't see it (TRIP_NOT_FOUND)",
		content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ApiProblem::class))],
	)
	@GetMapping("/api/trips/{tripId}/problem-reports")
	fun listTripProblemReports(@PathVariable tripId: UUID): List<ProblemReportResponse>

}
