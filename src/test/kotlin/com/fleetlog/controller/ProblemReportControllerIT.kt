package com.fleetlog.controller

import com.fleetlog.BaseFleetLogBeIntegrationTest
import com.fleetlog.dto.ProblemReportResponse
import com.fleetlog.dto.ProblemReportStatusChangeRequest
import com.fleetlog.dto.TripPlanDecisionRequest
import com.fleetlog.entity.ProblemReportStatus
import com.fleetlog.entity.ProblemSeverity
import com.fleetlog.entity.Role
import com.fleetlog.fixtures.Accounts
import com.fleetlog.fixtures.ProblemReports
import com.fleetlog.fixtures.Trips
import com.fleetlog.fixtures.Vehicles
import com.fleetlog.fixtures.withBearer
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.date.shouldBeAfter
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.restassured.module.kotlin.extensions.Extract
import io.restassured.module.kotlin.extensions.Given
import io.restassured.module.kotlin.extensions.Then
import io.restassured.module.kotlin.extensions.When
import org.hamcrest.Matchers.equalTo
import org.hamcrest.Matchers.hasItem
import org.springframework.http.HttpStatus
import java.time.Instant
import java.util.UUID

class ProblemReportControllerIT : BaseFleetLogBeIntegrationTest({

	/** A trip [driver] planned on [vehicleId] and [fleetManager] approved. */
	fun createApprovedTripId(fleetManager: String, driver: String, vehicleId: String): String {
		val tripId = Trips.createTripId(driver, vehicleId)
		Trips.approvePlan(fleetManager, tripId)
		return tripId
	}

	fun createCompletedTripId(fleetManager: String, driver: String, vehicleId: String): String {
		val tripId = createApprovedTripId(fleetManager, driver, vehicleId)
		Trips.logOdometer(driver, tripId, startKm = 10_000, endKm = 10_120)
		return tripId
	}

	/** A Fleet Manager's organization with one Open report a driver filed from a completed trip. */
	data class ReportedProblem(val fleetManager: String, val driver: String, val reportId: String)

	fun createReportedProblem(): ReportedProblem {
		val fleetManager = Accounts.createOrganization(Accounts.signUp(fullName = "Jana Fleet"))
		val driver = Accounts.memberOf(fleetManager, Role.DRIVER)
		val tripId = createCompletedTripId(fleetManager, driver, Vehicles.createVehicleId(fleetManager))
		return ReportedProblem(fleetManager, driver, ProblemReports.createProblemReport(driver, tripId).id.toString())
	}

	describe("POST /api/trips/{tripId}/problem-reports") {
		it("files an Open report on the driver's own completed trip, with the trip's vehicle and no history") {
			val fleetManager = Accounts.createOrganization()
			val vehicle = Vehicles.createVehicle(fleetManager)
			val driver = Accounts.memberOf(fleetManager, Role.DRIVER)
			val tripId = createCompletedTripId(fleetManager, driver, vehicle.id.toString())

			val report = ProblemReports.createProblemReport(driver, tripId, ProblemReports.reportBody(ProblemSeverity.HIGH, "The brakes squeal"))

			report.status shouldBe ProblemReportStatus.OPEN
			report.severity shouldBe ProblemSeverity.HIGH
			report.description shouldBe "The brakes squeal"
			report.trip.id.toString() shouldBe tripId
			report.vehicle.id shouldBe vehicle.id
			report.vehicle.plate shouldBe vehicle.plate
			report.reportedById.toString() shouldBe Accounts.getUserId(driver)
			report.reportedByName shouldBe Accounts.getMe(driver).fullName
			report.history.shouldBeEmpty()
			report.latestNote.shouldBeNull()
		}

		it("files a report on a plan-approved trip") {
			val fleetManager = Accounts.createOrganization()
			val driver = Accounts.memberOf(fleetManager, Role.DRIVER)
			val tripId = createApprovedTripId(fleetManager, driver, Vehicles.createVehicleId(fleetManager))

			ProblemReports.createProblemReport(driver, tripId).status shouldBe ProblemReportStatus.OPEN
		}

		it("files a report whatever the vehicle's status, suspended or in service included (BR-08)") {
			val fleetManager = Accounts.createOrganization()
			val driver = Accounts.memberOf(fleetManager, Role.DRIVER)
			val suspendedVehicleId = Vehicles.createVehicleId(fleetManager)
			val inServiceVehicleId = Vehicles.createVehicleId(fleetManager)
			val suspendedTripId = createApprovedTripId(fleetManager, driver, suspendedVehicleId)
			val inServiceTripId = createCompletedTripId(fleetManager, driver, inServiceVehicleId)
			jdbc.update("UPDATE vehicle SET status = 'SUSPENDED' WHERE id = ?", UUID.fromString(suspendedVehicleId))
			jdbc.update("UPDATE vehicle SET status = 'IN_SERVICE' WHERE id = ?", UUID.fromString(inServiceVehicleId))

			ProblemReports.createProblemReport(driver, suspendedTripId).vehicle.id.toString() shouldBe suspendedVehicleId
			ProblemReports.createProblemReport(driver, inServiceTripId).vehicle.id.toString() shouldBe inServiceVehicleId
		}

		it("lets a Fleet Manager report from their own trip") {
			val fleetManager = Accounts.createOrganization()
			val tripId = createApprovedTripId(fleetManager, fleetManager, Vehicles.createVehicleId(fleetManager))

			ProblemReports.createProblemReport(fleetManager, tripId).reportedById.toString() shouldBe Accounts.getUserId(fleetManager)
		}

		it("returns 409 TRIP_NOT_REPORTABLE for a planned, plan-rejected or cancelled trip (BR-19)") {
			val fleetManager = Accounts.createOrganization()
			val vehicleId = Vehicles.createVehicleId(fleetManager)
			val driver = Accounts.memberOf(fleetManager, Role.DRIVER)
			val plannedTripId = Trips.createTripId(driver, vehicleId)
			val rejectedTripId = Trips.createTripId(driver, vehicleId)
			Given {
				withBearer(fleetManager).body(TripPlanDecisionRequest(approved = false, rejectionReason = "Pick another car"))
			} When {
				patch("/api/trips/$rejectedTripId/plan-approval")
			} Then {
				statusCode(HttpStatus.OK.value())
			}
			val cancelledTripId = Trips.createTripId(driver, vehicleId)
			Given {
				withBearer(driver)
			} When {
				patch("/api/trips/$cancelledTripId/cancel")
			} Then {
				statusCode(HttpStatus.NO_CONTENT.value())
			}

			listOf(plannedTripId, rejectedTripId, cancelledTripId).forEach { tripId ->
				Given {
					withBearer(driver).body(ProblemReports.reportBody())
				} When {
					post("/api/trips/$tripId/problem-reports")
				} Then {
					statusCode(HttpStatus.CONFLICT.value())
					body("code", equalTo("TRIP_NOT_REPORTABLE"))
				}
			}
		}

		it("returns 404 TRIP_NOT_FOUND for another driver's trip and for another organization's trip") {
			val fleetManager = Accounts.createOrganization()
			val vehicleId = Vehicles.createVehicleId(fleetManager)
			val driver = Accounts.memberOf(fleetManager, Role.DRIVER)
			val otherDriversTripId = createApprovedTripId(fleetManager, Accounts.memberOf(fleetManager, Role.DRIVER), vehicleId)
			val secondOrgFleetManager = Accounts.createOrganization()
			val secondOrgTripId = createApprovedTripId(secondOrgFleetManager, secondOrgFleetManager, Vehicles.createVehicleId(secondOrgFleetManager))

			listOf(driver to otherDriversTripId, fleetManager to otherDriversTripId, driver to secondOrgTripId).forEach { (token, tripId) ->
				Given {
					withBearer(token).body(ProblemReports.reportBody())
				} When {
					post("/api/trips/$tripId/problem-reports")
				} Then {
					statusCode(HttpStatus.NOT_FOUND.value())
					body("code", equalTo("TRIP_NOT_FOUND"))
				}
			}
		}

		it("returns 400 VALIDATION_FAILED for a missing severity, a blank description or one over 2000 characters") {
			val fleetManager = Accounts.createOrganization()
			val tripId = createApprovedTripId(fleetManager, fleetManager, Vehicles.createVehicleId(fleetManager))

			listOf(
				ProblemReports.reportBody(severity = null) to "severity",
				ProblemReports.reportBody(description = "   ") to "description",
				ProblemReports.reportBody(description = "x".repeat(2001)) to "description",
			).forEach { (request, field) ->
				Given {
					withBearer(fleetManager).body(request)
				} When {
					post("/api/trips/$tripId/problem-reports")
				} Then {
					statusCode(HttpStatus.BAD_REQUEST.value())
					body("code", equalTo("VALIDATION_FAILED"))
					body("errors.field", hasItem(field))
				}
			}
		}

		it("returns 403 for an Accountant") {
			val fleetManager = Accounts.createOrganization()
			val tripId = createApprovedTripId(fleetManager, fleetManager, Vehicles.createVehicleId(fleetManager))

			Given {
				withBearer(Accounts.memberOf(fleetManager, Role.ACCOUNTANT)).body(ProblemReports.reportBody())
			} When {
				post("/api/trips/$tripId/problem-reports")
			} Then {
				statusCode(HttpStatus.FORBIDDEN.value())
			}
		}
	}

	describe("GET /api/trips/{tripId}/problem-reports") {
		it("lists the trip's reports newest first, each with its latest note") {
			val fleetManager = Accounts.createOrganization()
			val driver = Accounts.memberOf(fleetManager, Role.DRIVER)
			val tripId = createCompletedTripId(fleetManager, driver, Vehicles.createVehicleId(fleetManager))
			val older = ProblemReports.createProblemReport(driver, tripId)
			val newer = ProblemReports.createProblemReport(driver, tripId)
			ProblemReports.changeStatus(fleetManager, older.id.toString(), ProblemReportStatus.PENDING, "Booked in at the garage")

			val reports = ProblemReports.getTripProblemReports(driver, tripId)

			reports.map { it.id } shouldContainExactly listOf(newer.id, older.id)
			reports.map { it.latestNote } shouldContainExactly listOf(null, "Booked in at the garage")
			reports.last().history.single().changedByName shouldBe Accounts.getMe(fleetManager).fullName
		}

		it("returns 404 TRIP_NOT_FOUND to a Driver for someone else's trip, while a Fleet Manager sees any trip's reports") {
			val fleetManager = Accounts.createOrganization()
			val driver = Accounts.memberOf(fleetManager, Role.DRIVER)
			val tripId = createApprovedTripId(fleetManager, driver, Vehicles.createVehicleId(fleetManager))
			val report = ProblemReports.createProblemReport(driver, tripId)

			Given {
				withBearer(Accounts.memberOf(fleetManager, Role.DRIVER))
			} When {
				get("/api/trips/$tripId/problem-reports")
			} Then {
				statusCode(HttpStatus.NOT_FOUND.value())
				body("code", equalTo("TRIP_NOT_FOUND"))
			}
			val reports = Given {
				withBearer(Accounts.memberOf(fleetManager, Role.FLEET_MANAGER))
			} When {
				get("/api/trips/$tripId/problem-reports")
			} Then {
				statusCode(HttpStatus.OK.value())
			} Extract {
				`as`(Array<ProblemReportResponse>::class.java).toList()
			}
			reports.single().id shouldBe report.id
		}
	}

	describe("PATCH /api/problem-reports/{reportId}/status") {
		it("moves an Open report to Pending with one history entry naming the Fleet Manager, the time and the note") {
			val (fleetManager, _, reportId) = createReportedProblem()
			val before = Instant.now()

			val report = ProblemReports.changeStatus(fleetManager, reportId, ProblemReportStatus.PENDING, "Booked in for Thursday")

			report.status shouldBe ProblemReportStatus.PENDING
			val entry = report.history.single()
			entry.status shouldBe ProblemReportStatus.PENDING
			entry.note shouldBe "Booked in for Thursday"
			entry.changedById.toString() shouldBe Accounts.getUserId(fleetManager)
			entry.changedByName shouldBe "Jana Fleet"
			entry.changedAt shouldBeAfter before.minusSeconds(1)
			report.latestNote shouldBe "Booked in for Thursday"
		}

		it("resolves an Open report straight away") {
			val (fleetManager, _, reportId) = createReportedProblem()

			ProblemReports.changeStatus(fleetManager, reportId, ProblemReportStatus.RESOLVED).status shouldBe ProblemReportStatus.RESOLVED
		}

		it("keeps a report Pending with a new note, adding a second history entry (BR-18)") {
			val (fleetManager, _, reportId) = createReportedProblem()
			ProblemReports.changeStatus(fleetManager, reportId, ProblemReportStatus.PENDING, "Ordered the part")

			val report = ProblemReports.changeStatus(fleetManager, reportId, ProblemReportStatus.PENDING, "The part arrives on Friday")

			report.status shouldBe ProblemReportStatus.PENDING
			report.history.map { it.note } shouldContainExactly listOf("Ordered the part", "The part arrives on Friday")
		}

		it("resolves a Pending report, the resolving note becoming the latest one") {
			val (fleetManager, _, reportId) = createReportedProblem()
			ProblemReports.changeStatus(fleetManager, reportId, ProblemReportStatus.PENDING, "Ordered the part")

			val report = ProblemReports.changeStatus(fleetManager, reportId, ProblemReportStatus.RESOLVED, "The new part is on")

			report.status shouldBe ProblemReportStatus.RESOLVED
			report.latestNote shouldBe "The new part is on"
			report.history.map { it.status } shouldContainExactly listOf(ProblemReportStatus.PENDING, ProblemReportStatus.RESOLVED)
		}

		it("returns 409 PROBLEM_REPORT_RESOLVED for any change to a Resolved report (BR-18)") {
			val (fleetManager, _, reportId) = createReportedProblem()
			ProblemReports.changeStatus(fleetManager, reportId, ProblemReportStatus.RESOLVED)

			listOf(ProblemReportStatus.PENDING, ProblemReportStatus.RESOLVED).forEach { status ->
				Given {
					withBearer(fleetManager).body(ProblemReportStatusChangeRequest(status, "Once more"))
				} When {
					patch("/api/problem-reports/$reportId/status")
				} Then {
					statusCode(HttpStatus.CONFLICT.value())
					body("code", equalTo("PROBLEM_REPORT_RESOLVED"))
				}
			}
		}

		it("returns 409 STATUS_CHANGE_NOT_ALLOWED for moving a report back to Open (BR-18)") {
			val (fleetManager, _, reportId) = createReportedProblem()
			ProblemReports.changeStatus(fleetManager, reportId, ProblemReportStatus.PENDING)

			Given {
				withBearer(fleetManager).body(ProblemReportStatusChangeRequest(ProblemReportStatus.OPEN, "Reopening"))
			} When {
				patch("/api/problem-reports/$reportId/status")
			} Then {
				statusCode(HttpStatus.CONFLICT.value())
				body("code", equalTo("STATUS_CHANGE_NOT_ALLOWED"))
			}
		}

		it("returns 400 VALIDATION_FAILED for a missing or blank note (BR-17)") {
			val (fleetManager, _, reportId) = createReportedProblem()

			listOf(null, "   ").forEach { note ->
				Given {
					withBearer(fleetManager).body(ProblemReportStatusChangeRequest(ProblemReportStatus.PENDING, note))
				} When {
					patch("/api/problem-reports/$reportId/status")
				} Then {
					statusCode(HttpStatus.BAD_REQUEST.value())
					body("code", equalTo("VALIDATION_FAILED"))
					body("errors.field", hasItem("note"))
				}
			}
			ProblemReports.getProblemReport(fleetManager, reportId).history.shouldBeEmpty()
		}
	}

	describe("GET /api/problem-reports") {
		it("filters by status, newest first, with the same counts with and without the filter") {
			val fleetManager = Accounts.createOrganization()
			val driver = Accounts.memberOf(fleetManager, Role.DRIVER)
			val tripId = createCompletedTripId(fleetManager, driver, Vehicles.createVehicleId(fleetManager))
			val olderOpen = ProblemReports.createProblemReport(driver, tripId)
			val pending = ProblemReports.createProblemReport(driver, tripId)
			val resolved = ProblemReports.createProblemReport(driver, tripId)
			val newerOpen = ProblemReports.createProblemReport(driver, tripId)
			ProblemReports.changeStatus(fleetManager, pending.id.toString(), ProblemReportStatus.PENDING)
			ProblemReports.changeStatus(fleetManager, resolved.id.toString(), ProblemReportStatus.RESOLVED)

			val openOnly = ProblemReports.listProblemReports(fleetManager, ProblemReportStatus.OPEN)
			val all = ProblemReports.listProblemReports(fleetManager)

			openOnly.reports.map { it.id } shouldContainExactly listOf(newerOpen.id, olderOpen.id)
			all.reports.map { it.id } shouldContainExactly listOf(newerOpen.id, resolved.id, pending.id, olderOpen.id)
			openOnly.counts shouldBe all.counts
			all.counts.open shouldBe 2
			all.counts.pending shouldBe 1
			all.counts.resolved shouldBe 1
			all.counts.all shouldBe 4
		}

		it("never lists another organization's reports") {
			createReportedProblem()

			val list = ProblemReports.listProblemReports(Accounts.createOrganization())

			list.reports.shouldBeEmpty()
			list.counts.all shouldBe 0
		}
	}

	describe("GET /api/problem-reports/{reportId}") {
		it("returns the report with its full history") {
			val (fleetManager, _, reportId) = createReportedProblem()
			ProblemReports.changeStatus(fleetManager, reportId, ProblemReportStatus.PENDING)
			ProblemReports.changeStatus(fleetManager, reportId, ProblemReportStatus.RESOLVED)

			ProblemReports.getProblemReport(fleetManager, reportId).history shouldHaveSize 2
		}

		it("returns 404 PROBLEM_REPORT_NOT_FOUND for an unknown report and for another organization's report") {
			val (_, _, otherOrgReportId) = createReportedProblem()

			listOf(UUID.randomUUID().toString(), otherOrgReportId).forEach { reportId ->
				Given {
					withBearer(Accounts.createOrganization())
				} When {
					get("/api/problem-reports/$reportId")
				} Then {
					statusCode(HttpStatus.NOT_FOUND.value())
					body("code", equalTo("PROBLEM_REPORT_NOT_FOUND"))
				}
			}
		}
	}

	describe("handling endpoints for other roles") {
		it("return 403 to a Driver and an Accountant on the list, the detail and the status change") {
			val (fleetManager, driver, reportId) = createReportedProblem()
			val accountant = Accounts.memberOf(fleetManager, Role.ACCOUNTANT)

			listOf(driver, accountant).forEach { token ->
				Given {
					withBearer(token)
				} When {
					get("/api/problem-reports")
				} Then {
					statusCode(HttpStatus.FORBIDDEN.value())
				}
				Given {
					withBearer(token)
				} When {
					get("/api/problem-reports/$reportId")
				} Then {
					statusCode(HttpStatus.FORBIDDEN.value())
				}
				Given {
					withBearer(token).body(ProblemReportStatusChangeRequest(ProblemReportStatus.PENDING, "Looked into it"))
				} When {
					patch("/api/problem-reports/$reportId/status")
				} Then {
					statusCode(HttpStatus.FORBIDDEN.value())
				}
			}
		}
	}

})
