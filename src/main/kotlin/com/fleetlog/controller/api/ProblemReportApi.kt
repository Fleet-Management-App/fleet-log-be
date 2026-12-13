package com.fleetlog.controller.api

import com.fleetlog.dto.ProblemReportCreateRequest
import com.fleetlog.dto.ProblemReportListResponse
import com.fleetlog.dto.ProblemReportResponse
import com.fleetlog.dto.ProblemReportStatusChangeRequest
import com.fleetlog.entity.ProblemReportStatus
import com.fleetlog.exception.ApiProblem
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import java.util.UUID

@Tag(name = "Problem reports", description = "Reporting problems with vehicles from trips, and handling them (SPEC-03, API-03)")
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

	@Operation(summary = "Fleet Manager: the organization's reports with the given status (all without one), newest first, with counts per status across all reports")
	@GetMapping("/api/problem-reports")
	fun listProblemReports(@RequestParam(required = false) status: ProblemReportStatus?): ProblemReportListResponse

	@Operation(summary = "Fleet Manager: a report with its full history")
	@ApiResponse(
		responseCode = "404",
		description = "No such report in the active organization (PROBLEM_REPORT_NOT_FOUND)",
		content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ApiProblem::class))],
	)
	@GetMapping("/api/problem-reports/{reportId}")
	fun getProblemReport(@PathVariable reportId: UUID): ProblemReportResponse

	@Operation(summary = "Fleet Manager: change a report's status with a note; adds a history entry")
	@ApiResponse(
		responseCode = "404",
		description = "No such report in the active organization (PROBLEM_REPORT_NOT_FOUND)",
		content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ApiProblem::class))],
	)
	@ApiResponse(
		responseCode = "409",
		description = "The report is already resolved (PROBLEM_REPORT_RESOLVED), or the target status is OPEN (STATUS_CHANGE_NOT_ALLOWED)",
		content = [Content(mediaType = "application/problem+json", schema = Schema(implementation = ApiProblem::class))],
	)
	@PatchMapping("/api/problem-reports/{reportId}/status")
	fun changeProblemReportStatus(@PathVariable reportId: UUID, @Valid @RequestBody request: ProblemReportStatusChangeRequest): ProblemReportResponse

}
