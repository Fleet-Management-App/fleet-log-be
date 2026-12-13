package com.fleetlog.controller

import com.fleetlog.BaseFleetLogBeIntegrationTest
import com.fleetlog.dto.ProblemReportResponse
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
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.restassured.module.kotlin.extensions.Extract
import io.restassured.module.kotlin.extensions.Given
import io.restassured.module.kotlin.extensions.Then
import io.restassured.module.kotlin.extensions.When
import org.hamcrest.Matchers.equalTo
import org.hamcrest.Matchers.hasItem
import org.springframework.http.HttpStatus
import java.sql.Timestamp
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
			// Status changes come with FLOG-67; until then the history entry is arranged directly
			jdbc.update(
				"INSERT INTO problem_report_history (id, problem_report_id, status, note, changed_by_id, changed_at) VALUES (?, ?, 'PENDING', ?, ?, ?)",
				UUID.randomUUID(), older.id, "Booked in at the garage", UUID.fromString(Accounts.getUserId(fleetManager)), Timestamp.from(Instant.now()),
			)
			jdbc.update("UPDATE problem_report SET status = 'PENDING' WHERE id = ?", older.id)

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

})
