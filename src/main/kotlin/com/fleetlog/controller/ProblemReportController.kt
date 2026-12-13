package com.fleetlog.controller

import com.fleetlog.controller.api.ProblemReportApi
import com.fleetlog.dto.ProblemReportCreateRequest
import com.fleetlog.service.ProblemReportService
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class ProblemReportController(
	private val problemReportService: ProblemReportService,
) : ProblemReportApi {

	override fun createProblemReport(tripId: UUID, request: ProblemReportCreateRequest) = problemReportService.create(tripId, request)

	override fun listTripProblemReports(tripId: UUID) = problemReportService.listForTrip(tripId)

}
