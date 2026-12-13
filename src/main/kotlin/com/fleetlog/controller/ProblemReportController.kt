package com.fleetlog.controller

import com.fleetlog.controller.api.ProblemReportApi
import com.fleetlog.dto.ProblemReportCreateRequest
import com.fleetlog.dto.ProblemReportStatusChangeRequest
import com.fleetlog.entity.ProblemReportStatus
import com.fleetlog.service.ProblemReportService
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class ProblemReportController(
	private val problemReportService: ProblemReportService,
) : ProblemReportApi {

	override fun createProblemReport(tripId: UUID, request: ProblemReportCreateRequest) = problemReportService.create(tripId, request)

	override fun listTripProblemReports(tripId: UUID) = problemReportService.listForTrip(tripId)

	override fun listProblemReports(status: ProblemReportStatus?) = problemReportService.list(status)

	override fun getProblemReport(reportId: UUID) = problemReportService.get(reportId)

	override fun changeProblemReportStatus(reportId: UUID, request: ProblemReportStatusChangeRequest) = problemReportService.changeStatus(reportId, request)

}
