package com.fleetlog.config

import com.fleetlog.entity.AppUser
import com.fleetlog.entity.FuelStatus
import com.fleetlog.entity.Organization
import com.fleetlog.entity.Role
import com.fleetlog.entity.Trip
import com.fleetlog.entity.TripStatus
import com.fleetlog.entity.Vehicle
import com.fleetlog.entity.VehicleFuelType
import com.fleetlog.entity.VehicleStatus
import com.fleetlog.repository.AppUserRepository
import com.fleetlog.repository.FuelReceiptRepository
import com.fleetlog.repository.MembershipRepository
import com.fleetlog.repository.TripRepository
import com.fleetlog.repository.VehicleRepository
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.core.annotation.Order
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Demo vehicles and trips in "Demo Fleet s.r.o." (FLOG-63), on top of the demo accounts from
 * [DemoAccountsSeeder], so every trip flow can be tested without first clicking the data together:
 *
 * - vehicles for each case the Plan a Trip form shows: available, vignette ending within 30 days,
 *   vignette expired (warns, BR-02), suspended and STK expired (can't be picked, BR-01), in service
 * - petr's trips in every status: planned, plan approved (odometer can be logged), plan rejected
 *   (to edit and resubmit, BR-07), completed and cancelled
 * - fuel entries in every state: pending (for jana to decide), approved, and rejected (to resubmit)
 * - an odometer gap: one completed trip starts 35 km above where the car's previous trip ended,
 *   more than the default 10 km tolerance (BR-10/11)
 *
 * "Horská doprava a.s." deliberately gets no vehicles, so its Plan a Trip form shows the no-vehicles state.
 *
 * All dates are relative to the day the data is created. Runs once: skipped when the first demo
 * vehicle already exists. It doesn't depend on the accounts being new, so a database that already has
 * them (e.g. the Railway development one) gets the fleet on its next start.
 */
@Component
@Order(2)
@ConditionalOnProperty(name = ["fleetlog.demo-data.enabled"], havingValue = "true")
class DemoVehiclesAndTripsSeeder(
	private val userRepository: AppUserRepository,
	private val membershipRepository: MembershipRepository,
	private val vehicleRepository: VehicleRepository,
	private val tripRepository: TripRepository,
	private val fuelReceiptRepository: FuelReceiptRepository,
) : ApplicationRunner {

	@Transactional
	override fun run(args: ApplicationArguments) {
		val jana = userRepository.findByEmail("jana@demo.fleetlog.app") ?: return
		val petr = userRepository.findByEmail("petr@demo.fleetlog.app") ?: return
		// Found through jana's Fleet Manager membership, not by name: anyone can create an organization with that name
		val demoFleet = membershipRepository.findAllByUserIdOrderByCreatedAt(jana.id)
			.firstOrNull { Role.FLEET_MANAGER in it.roles && it.organization.name == DEMO_FLEET_NAME }
			?.organization ?: return
		if (vehicleRepository.existsByOrganizationIdAndPlateIgnoringSpaces(demoFleet.id, OCTAVIA_PLATE)) return

		createTrips(demoFleet, petr, createVehicles(demoFleet))

		log.info("Demo fleet created in '{}': 6 vehicles and petr's trips in every status", DEMO_FLEET_NAME)
	}

	private fun createVehicles(organization: Organization): DemoVehicles {
		fun createVehicle(
			plate: String,
			vin: String,
			make: String,
			model: String,
			fuelType: VehicleFuelType,
			odometerKm: Int,
			status: VehicleStatus = VehicleStatus.ACTIVE,
			stkDueInDays: Long = 400,
			vignetteDueInDays: Long = 200,
		) = vehicleRepository.save(
			Vehicle(
				organization = organization,
				plate = plate,
				vin = vin,
				make = make,
				model = model,
				fuelType = fuelType,
				odometerKm = odometerKm,
				status = status,
				stkDueDate = today.plusDays(stkDueInDays),
				insuranceDueDate = today.plusDays(250),
				vignetteDueDate = today.plusDays(vignetteDueInDays),
			),
		)

		val vehicles = DemoVehicles(
			octavia = createVehicle(OCTAVIA_PLATE, "TMBJJ7NX5MY000101", "Škoda", "Octavia Combi", VehicleFuelType.DIESEL, odometerKm = 84_210),
			// The FE warns about a vignette that ends within 30 days of the trip
			fabia = createVehicle("5DF 0002", "TMBEP6NJ3NZ000202", "Škoda", "Fabia", VehicleFuelType.PETROL, odometerKm = 41_420, vignetteDueInDays = 12),
			passat = createVehicle("5DF 0003", "WVWZZZ3CZPE000303", "Volkswagen", "Passat Variant", VehicleFuelType.DIESEL, odometerKm = 152_300, vignetteDueInDays = -3),
		)
		createVehicle("5DF 0004", "SB1K93BE10E000404", "Toyota", "Corolla", VehicleFuelType.HYBRID, odometerKm = 63_050, status = VehicleStatus.SUSPENDED)
		createVehicle("5DF 0005", "WF0XXXTTGXPA00505", "Ford", "Transit", VehicleFuelType.DIESEL, odometerKm = 198_700, stkDueInDays = -10)
		createVehicle("5DF 0006", "TMBJC9NY1PF000606", "Škoda", "Enyaq iV", VehicleFuelType.ELECTRIC, odometerKm = 22_480, status = VehicleStatus.IN_SERVICE)
		return vehicles
	}

	private fun createTrips(organization: Organization, driver: AppUser, vehicles: DemoVehicles) {
		val receiptPhoto = ClassPathResource("demo/fuel-receipt.png").contentAsByteArray

		fun createTrip(
			vehicle: Vehicle,
			inDays: Long,
			from: String,
			to: String,
			purpose: String,
			status: TripStatus,
			rejectionReason: String? = null,
			odometerKm: Pair<Int, Int>? = null,
		): Trip {
			val dateTime = today.plusDays(inDays).atTime(8, 0).atZone(ZONE).toInstant()
			return tripRepository.save(
				Trip(
					organization = organization,
					vehicle = vehicle,
					driver = driver,
					dateTime = dateTime,
					fromLocation = from,
					toLocation = to,
					purpose = purpose,
					status = status,
					rejectionReason = rejectionReason,
					odometerStartKm = odometerKm?.first,
					odometerEndKm = odometerKm?.second,
					// Planned a few days ahead, as a real plan would be; lists are ordered by this
					createdAt = minOf(dateTime, Instant.now()).minusSeconds(3 * 24 * 3600),
				),
			)
		}

		fun Trip.withFuel(liters: String, price: String, status: FuelStatus, rejectionReason: String? = null) {
			fuelLiters = BigDecimal(liters)
			fuelPrice = BigDecimal(price)
			fuelStatus = status
			fuelRejectionReason = rejectionReason
			fuelReceiptRepository.saveOrReplace(id, "image/png", receiptPhoto)
		}

		val (octavia, fabia, passat) = vehicles

		// The Octavia's history: the first two trips join up at 83 810, the third starts at 84 055,
		// 35 km above where the second ended (84 020): the odometer gap
		createTrip(octavia, -14, "Praha", "Brno", "Client meeting", TripStatus.COMPLETED, odometerKm = 83_600 to 83_810)
			.withFuel("45.20", "1785.40", FuelStatus.APPROVED)
		createTrip(octavia, -10, "Brno", "Praha", "Return from client meeting", TripStatus.COMPLETED, odometerKm = 83_810 to 84_020)
		createTrip(octavia, -7, "Praha", "Kolín", "Warehouse inspection", TripStatus.COMPLETED, odometerKm = 84_055 to 84_210)
			.withFuel("38.70", "1528.65", FuelStatus.PENDING)
		createTrip(fabia, -4, "Praha", "Mladá Boleslav", "Supplier visit", TripStatus.COMPLETED, odometerKm = 41_300 to 41_420)
			.withFuel("32.10", "1290.40", FuelStatus.REJECTED, "The receipt is dated a day before the trip, please attach the right one.")
		createTrip(octavia, -2, "Praha", "Beroun", "Training cancelled by the organiser", TripStatus.CANCELLED)
		// Driven yesterday, the odometer is still to be logged
		createTrip(octavia, -1, "Praha", "Pardubice", "Trade fair", TripStatus.PLAN_APPROVED)
		createTrip(octavia, 2, "Praha", "Plzeň", "Contract signing", TripStatus.PLANNED)
		createTrip(fabia, 3, "Praha", "Liberec", "Branch office audit", TripStatus.PLANNED)
		createTrip(
			passat, 5, "Praha", "Ostrava", "Staff training", TripStatus.PLAN_REJECTED,
			rejectionReason = "The Passat's vignette has expired, please pick another car.",
		)
	}

	/** The vehicles the trips are planned on; the others only show up in the vehicle picker. */
	private data class DemoVehicles(val octavia: Vehicle, val fabia: Vehicle, val passat: Vehicle)

	private val today: LocalDate get() = LocalDate.now(ZONE)

	companion object {
		private const val DEMO_FLEET_NAME = "Demo Fleet s.r.o."
		private const val OCTAVIA_PLATE = "5DF 0001"
		private val ZONE = ZoneId.of("Europe/Prague")
		private val log = LoggerFactory.getLogger(DemoVehiclesAndTripsSeeder::class.java)
	}

}
