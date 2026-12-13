package com.fleetlog.config

import com.fleetlog.BaseFleetLogBeIntegrationTest
import com.fleetlog.dto.TripResponse
import com.fleetlog.entity.ProblemReportStatus
import com.fleetlog.entity.ProblemSeverity
import com.fleetlog.fixtures.Accounts
import com.fleetlog.fixtures.ProblemReports
import com.fleetlog.fixtures.withBearer
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.restassured.module.kotlin.extensions.Extract
import io.restassured.module.kotlin.extensions.Given
import io.restassured.module.kotlin.extensions.Then
import io.restassured.module.kotlin.extensions.When
import org.springframework.http.HttpStatus

/** The demo problem reports (FLOG-66) are created on start in every environment, the test one included. */
class DemoProblemReportsSeederIT : BaseFleetLogBeIntegrationTest({

	describe("demo problem reports") {
		it("gives petr's trips one report in each status, the Resolved one with a Pending step before it") {
			val petr = Accounts.login("petr@demo.fleetlog.app", DemoAccountsSeeder.DEMO_PASSWORD)
			val trips = Given {
				withBearer(petr)
			} When {
				get("/api/trips")
			} Then {
				statusCode(HttpStatus.OK.value())
			} Extract {
				`as`(Array<TripResponse>::class.java).toList()
			}
			fun getReports(from: String, to: String) =
				ProblemReports.getTripProblemReports(petr, trips.single { it.fromLocation == from && it.toLocation == to }.id.toString())

			val open = getReports("Praha", "Kolín").single()
			open.status shouldBe ProblemReportStatus.OPEN
			open.severity shouldBe ProblemSeverity.HIGH

			val pending = getReports("Praha", "Mladá Boleslav").single()
			pending.status shouldBe ProblemReportStatus.PENDING
			pending.severity shouldBe ProblemSeverity.MEDIUM
			pending.latestNote.shouldNotBeNull()
			pending.history.single().changedByName shouldBe "Jana Nováková"

			val resolved = getReports("Brno", "Praha").single()
			resolved.status shouldBe ProblemReportStatus.RESOLVED
			resolved.severity shouldBe ProblemSeverity.LOW
			resolved.history.map { it.status } shouldContainExactly listOf(ProblemReportStatus.PENDING, ProblemReportStatus.RESOLVED)
		}
	}

})
