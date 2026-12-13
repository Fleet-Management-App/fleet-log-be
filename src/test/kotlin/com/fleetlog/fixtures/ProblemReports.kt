package com.fleetlog.fixtures

import com.fleetlog.dto.ProblemReportCreateRequest
import com.fleetlog.dto.ProblemReportListResponse
import com.fleetlog.dto.ProblemReportResponse
import com.fleetlog.dto.ProblemReportStatusChangeRequest
import com.fleetlog.entity.ProblemReportStatus
import com.fleetlog.entity.ProblemSeverity
import io.restassured.module.kotlin.extensions.Extract
import io.restassured.module.kotlin.extensions.Given
import io.restassured.module.kotlin.extensions.Then
import io.restassured.module.kotlin.extensions.When
import org.springframework.http.HttpStatus

/** Files, reads and handles problem reports through the real HTTP API. */
object ProblemReports {

	// Not named "body": inside a `Given { }` block that name resolves to RequestSpecification's own member
	fun reportBody(
		severity: ProblemSeverity? = ProblemSeverity.MEDIUM,
		description: String? = "Rattling from the front left wheel above 80 km/h",
	) = ProblemReportCreateRequest(severity = severity, description = description)

	/** Files a report from [token]'s own trip [tripId]. */
	fun createProblemReport(token: String, tripId: String, request: ProblemReportCreateRequest = reportBody()): ProblemReportResponse =
		Given {
			withBearer(token).body(request)
		} When {
			post("/api/trips/$tripId/problem-reports")
		} Then {
			statusCode(HttpStatus.CREATED.value())
		} Extract {
			`as`(ProblemReportResponse::class.java)
		}

	fun getTripProblemReports(token: String, tripId: String): List<ProblemReportResponse> =
		Given {
			withBearer(token)
		} When {
			get("/api/trips/$tripId/problem-reports")
		} Then {
			statusCode(HttpStatus.OK.value())
		} Extract {
			`as`(Array<ProblemReportResponse>::class.java).toList()
		}

	/** Changes the report's status as [fleetManagerToken]; the move must be allowed (BR-18). */
	fun changeStatus(fleetManagerToken: String, reportId: String, status: ProblemReportStatus, note: String = "Looked into it"): ProblemReportResponse =
		Given {
			withBearer(fleetManagerToken).body(ProblemReportStatusChangeRequest(status, note))
		} When {
			patch("/api/problem-reports/$reportId/status")
		} Then {
			statusCode(HttpStatus.OK.value())
		} Extract {
			`as`(ProblemReportResponse::class.java)
		}

	fun listProblemReports(fleetManagerToken: String, status: ProblemReportStatus? = null): ProblemReportListResponse =
		Given {
			withBearer(fleetManagerToken).apply { if (status != null) queryParam("status", status.name) }
		} When {
			get("/api/problem-reports")
		} Then {
			statusCode(HttpStatus.OK.value())
		} Extract {
			`as`(ProblemReportListResponse::class.java)
		}

	fun getProblemReport(fleetManagerToken: String, reportId: String): ProblemReportResponse =
		Given {
			withBearer(fleetManagerToken)
		} When {
			get("/api/problem-reports/$reportId")
		} Then {
			statusCode(HttpStatus.OK.value())
		} Extract {
			`as`(ProblemReportResponse::class.java)
		}

}
