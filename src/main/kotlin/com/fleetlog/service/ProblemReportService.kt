package com.fleetlog.service

import com.fleetlog.dto.ProblemReportCreateRequest
import com.fleetlog.dto.ProblemReportResponse
import com.fleetlog.entity.ProblemReport
import com.fleetlog.entity.Role
import com.fleetlog.entity.Trip
import com.fleetlog.entity.TripStatus
import com.fleetlog.exception.ConflictException
import com.fleetlog.exception.ErrorCode
import com.fleetlog.exception.NotFoundException
import com.fleetlog.mapper.ProblemReportMapper
import com.fleetlog.repository.AppUserRepository
import com.fleetlog.repository.OrganizationRepository
import com.fleetlog.repository.ProblemReportRepository
import com.fleetlog.repository.TripRepository
import com.fleetlog.security.CurrentUser
import org.springframework.security.access.AccessDeniedException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * Reporting problems with vehicles from trips (SPEC-03). A Driver or Fleet Manager reports from their own
 * trip; an Accountant can't report. Unlike on the trip endpoints, someone else's trip is a 404 here, not a
 * 403, so its existence isn't revealed (API-03).
 */
@Service
@Transactional
class ProblemReportService(
	private val currentUser: CurrentUser,
	private val problemReportRepository: ProblemReportRepository,
	private val tripRepository: TripRepository,
	private val organizationRepository: OrganizationRepository,
	private val userRepository: AppUserRepository,
	private val problemReportMapper: ProblemReportMapper,
) {

	/**
	 * Files a report from the caller's own trip (BR-19). The vehicle is the trip's, whatever its status:
	 * a suspended or in-service vehicle can still be reported on (BR-08).
	 */
	fun create(tripId: UUID, request: ProblemReportCreateRequest): ProblemReportResponse {
		requireDriverOrFleetManager()
		val trip = findTripInTenant(tripId)
		if (trip.driver.id != currentUser.getUserId()) throw tripNotFound()
		if (trip.status != TripStatus.PLAN_APPROVED && trip.status != TripStatus.COMPLETED) {
			throw ConflictException("A problem can only be reported from a plan-approved or completed trip", ErrorCode.TRIP_NOT_REPORTABLE)
		}
		val report = problemReportRepository.save(
			ProblemReport(
				organization = organizationRepository.getReferenceById(currentUser.getTenantId()),
				trip = trip,
				reportedBy = userRepository.getReferenceById(currentUser.getUserId()),
				severity = requireNotNull(request.severity),
				description = requireNotNull(request.description).trim(),
			),
		)
		return problemReportMapper.toResponse(report)
	}

	/** The trip's reports, newest first: a Driver sees them on their own trips, a Fleet Manager on any trip in the tenant. */
	@Transactional(readOnly = true)
	fun listForTrip(tripId: UUID): List<ProblemReportResponse> {
		requireDriverOrFleetManager()
		val trip = findTripInTenant(tripId)
		if (!currentUser.getPrincipal().hasRole(Role.FLEET_MANAGER) && trip.driver.id != currentUser.getUserId()) throw tripNotFound()
		return problemReportRepository.findAllByTripIdOrderByReportedAtDesc(trip.id).map(problemReportMapper::toResponse)
	}

	private fun findTripInTenant(tripId: UUID): Trip =
		tripRepository.findByIdAndOrganizationId(tripId, currentUser.getTenantId()) ?: throw tripNotFound()

	private fun tripNotFound() = NotFoundException("Trip not found", ErrorCode.TRIP_NOT_FOUND)

	private fun requireDriverOrFleetManager() {
		val principal = currentUser.getPrincipal()
		if (!principal.hasRole(Role.DRIVER) && !principal.hasRole(Role.FLEET_MANAGER)) throw AccessDeniedException("Not permitted on problem reports")
	}

}
