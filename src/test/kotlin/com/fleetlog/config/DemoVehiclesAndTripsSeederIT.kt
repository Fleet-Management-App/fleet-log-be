package com.fleetlog.config

import com.fleetlog.BaseFleetLogBeIntegrationTest
import com.fleetlog.dto.TripResponse
import com.fleetlog.dto.VehicleResponse
import com.fleetlog.entity.FuelStatus
import com.fleetlog.entity.TripStatus
import com.fleetlog.entity.VehicleStatus
import com.fleetlog.fixtures.Accounts
import com.fleetlog.fixtures.withBearer
import io.kotest.extensions.spring.testContextManager
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.restassured.module.kotlin.extensions.Extract
import io.restassured.module.kotlin.extensions.Given
import io.restassured.module.kotlin.extensions.Then
import io.restassured.module.kotlin.extensions.When
import org.springframework.boot.DefaultApplicationArguments
import org.springframework.http.HttpStatus

/** The demo fleet (FLOG-63) is created on start in every environment, the test one included. */
class DemoVehiclesAndTripsSeederIT : BaseFleetLogBeIntegrationTest({

	fun loginAsPetr() = Accounts.login("petr@demo.fleetlog.app", DemoAccountsSeeder.DEMO_PASSWORD)

	fun getTrips(token: String): List<TripResponse> =
		Given {
			withBearer(token)
		} When {
			get("/api/trips")
		} Then {
			statusCode(HttpStatus.OK.value())
		} Extract {
			`as`(Array<TripResponse>::class.java).toList()
		}

	fun getVehicles(token: String): List<VehicleResponse> =
		Given {
			withBearer(token)
		} When {
			get("/api/vehicles")
		} Then {
			statusCode(HttpStatus.OK.value())
		} Extract {
			`as`(Array<VehicleResponse>::class.java).toList()
		}

	describe("demo fleet") {
		it("gives the demo driver trips in every status and fuel entries in every state") {
			val trips = getTrips(loginAsPetr())

			trips.map { it.status } shouldContainAll TripStatus.entries
			trips.mapNotNull { it.fuel?.status } shouldContainAll FuelStatus.entries
		}

		it("has a vehicle for each case of the vehicle picker") {
			val vehicles = getVehicles(loginAsPetr())

			vehicles.map { it.status } shouldContainAll VehicleStatus.entries
		}

		it("includes an odometer gap larger than the 10 km tolerance between two trips of one vehicle") {
			val completed = getTrips(loginAsPetr())
				.filter { it.status == TripStatus.COMPLETED }
				.groupBy { it.vehicleId }
				.values
				.flatMap { trips -> trips.sortedBy { it.dateTime }.zipWithNext() }

			completed.any { (previous, next) -> next.odometerStartKm!! - previous.odometerEndKm!! > 10 } shouldBe true
		}

		it("isn't created a second time when the app starts again") {
			val before = getTrips(loginAsPetr()).size

			testContextManager().testContext.applicationContext
				.getBean(DemoVehiclesAndTripsSeeder::class.java)
				.run(DefaultApplicationArguments())

			getTrips(loginAsPetr()).size shouldBe before
		}
	}

})
