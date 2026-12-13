package com.fleetlog.config

import com.fleetlog.entity.AppUser
import com.fleetlog.entity.ProblemReport
import com.fleetlog.entity.ProblemReportHistory
import com.fleetlog.entity.ProblemReportStatus
import com.fleetlog.entity.ProblemSeverity
import com.fleetlog.entity.Role
import com.fleetlog.entity.Trip
import com.fleetlog.repository.AppUserRepository
import com.fleetlog.repository.MembershipRepository
import com.fleetlog.repository.ProblemReportRepository
import com.fleetlog.repository.TripRepository
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Duration

/**
 * Demo problem reports in "Demo Fleet s.r.o." (FLOG-66), one in each status, filed by petr from his trips
 * created by [DemoVehiclesAndTripsSeeder]:
 *
 * - Open, High, on the Praha → Kolín trip (Octavia)
 * - Pending, Medium, with jana's note, on the Praha → Mladá Boleslav trip (Fabia)
 * - Resolved, Low, with a Pending step before it, on the Brno → Praha trip (Octavia)
 *
 * A seeder of its own rather than part of the trips one, which runs only once: a database that already
 * has the demo trips (e.g. the Railway one) gets the reports on its next start. Skipped when the demo
 * fleet already has any report, or when one of the trips is missing.
 */
@Component
@Order(3)
@ConditionalOnProperty(name = ["fleetlog.demo-data.enabled"], havingValue = "true")
class DemoProblemReportsSeeder(
	private val userRepository: AppUserRepository,
	private val membershipRepository: MembershipRepository,
	private val tripRepository: TripRepository,
	private val problemReportRepository: ProblemReportRepository,
) : ApplicationRunner {

	@Transactional
	override fun run(args: ApplicationArguments) {
		val jana = userRepository.findByEmail("jana@demo.fleetlog.app") ?: return
		val petr = userRepository.findByEmail("petr@demo.fleetlog.app") ?: return
		// Found through jana's Fleet Manager membership, not by name: anyone can create an organization with that name
		val demoFleet = membershipRepository.findAllByUserIdOrderByCreatedAt(jana.id)
			.firstOrNull { Role.FLEET_MANAGER in it.roles && it.organization.name == DEMO_FLEET_NAME }
			?.organization ?: return
		if (problemReportRepository.existsByOrganizationId(demoFleet.id)) return

		val petrsTrips = tripRepository.findAllByOrganizationIdAndDriverIdOrderByCreatedAt(demoFleet.id, petr.id)
		fun findTrip(from: String, to: String) = petrsTrips.firstOrNull { it.fromLocation == from && it.toLocation == to }
		val toKolin = findTrip("Praha", "Kolín") ?: return
		val toMladaBoleslav = findTrip("Praha", "Mladá Boleslav") ?: return
		val fromBrno = findTrip("Brno", "Praha") ?: return

		fun createReport(trip: Trip, severity: ProblemSeverity, description: String) = ProblemReport(
			organization = demoFleet,
			trip = trip,
			reportedBy = petr,
			severity = severity,
			description = description,
			// The evening after the trip
			reportedAt = trip.dateTime.plus(Duration.ofHours(10)),
		)

		fun ProblemReport.changeStatus(status: ProblemReportStatus, note: String, by: AppUser, daysAfterReport: Long) {
			this.status = status
			history += ProblemReportHistory(problemReport = this, status = status, note = note, changedBy = by, changedAt = reportedAt.plus(Duration.ofDays(daysAfterReport)))
		}

		problemReportRepository.saveAll(
			listOf(
				createReport(toKolin, ProblemSeverity.HIGH, "The brake pedal goes almost to the floor before the car stops."),
				createReport(toMladaBoleslav, ProblemSeverity.MEDIUM, "The engine warning light came on halfway there and stayed on.").apply {
					changeStatus(ProblemReportStatus.PENDING, "Booked the Fabia in at the garage for Thursday, the warning light will be read out there.", jana, daysAfterReport = 1)
				},
				createReport(fromBrno, ProblemSeverity.LOW, "The rear wiper leaves streaks on the glass.").apply {
					changeStatus(ProblemReportStatus.PENDING, "Ordered a new wiper blade.", jana, daysAfterReport = 1)
					changeStatus(ProblemReportStatus.RESOLVED, "The new wiper blade is on.", jana, daysAfterReport = 4)
				},
			),
		)

		log.info("Demo problem reports created in '{}': one Open, one Pending and one Resolved", DEMO_FLEET_NAME)
	}

	companion object {
		private const val DEMO_FLEET_NAME = "Demo Fleet s.r.o."
		private val log = LoggerFactory.getLogger(DemoProblemReportsSeeder::class.java)
	}

}
