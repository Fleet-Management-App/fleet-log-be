package com.fleetlog.service

import com.fleetlog.dto.ProblemReportCountsResponse
import com.fleetlog.dto.ProblemReportCreateRequest
import com.fleetlog.dto.ProblemReportListResponse
import com.fleetlog.dto.ProblemReportResponse
import com.fleetlog.dto.ProblemReportStatusChangeRequest
import com.fleetlog.entity.ProblemReport
import com.fleetlog.entity.ProblemReportHistory
import com.fleetlog.entity.ProblemReportStatus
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
 * Reporting problems with vehicles from trips, and handling them (SPEC-03). A Driver or Fleet Manager
 * reports from their own trip; an Accountant can't report. Unlike on the trip endpoints, someone else's
 * trip is a 404 here, not a 403, so its existence isn't revealed (API-03). Handling is for the Fleet
 * Manager only; SecurityConfig enforces that on everything under `/api/problem-reports` as well.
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

	/** The tenant's reports with [status] (all without one), newest first, with counts across all of them. */
	@Transactional(readOnly = true)
	fun list(status: ProblemReportStatus?): ProblemReportListResponse {
		requireFleetManager()
		val tenantId = currentUser.getTenantId()
		val reports = if (status == null) {
			problemReportRepository.findAllByOrganizationIdOrderByReportedAtDesc(tenantId)
		} else {
			problemReportRepository.findAllByOrganizationIdAndStatusOrderByReportedAtDesc(tenantId, status)
		}
		val counts = problemReportRepository.countByStatus(tenantId).associate { it.status to it.count }
		fun countOf(status: ProblemReportStatus) = counts[status] ?: 0
		return ProblemReportListResponse(
			counts = ProblemReportCountsResponse(
				open = countOf(ProblemReportStatus.OPEN),
				pending = countOf(ProblemReportStatus.PENDING),
				resolved = countOf(ProblemReportStatus.RESOLVED),
				all = counts.values.sum(),
			),
			reports = reports.map(problemReportMapper::toResponse),
		)
	}

	@Transactional(readOnly = true)
	fun get(reportId: UUID): ProblemReportResponse {
		requireFleetManager()
		return problemReportMapper.toResponse(findInTenant(reportId))
	}

	/**
	 * Moves the report on and records the change with its note (BR-17). Allowed (BR-18): Open → Pending,
	 * Open → Resolved, Pending → Pending (a new note) and Pending → Resolved; a resolved report is final,
	 * and nothing goes back to Open.
	 */
	fun changeStatus(reportId: UUID, request: ProblemReportStatusChangeRequest): ProblemReportResponse {
		requireFleetManager()
		val report = findInTenant(reportId)
		val status = requireNotNull(request.status)
		if (report.status == ProblemReportStatus.RESOLVED) throw ConflictException("A resolved report can't be changed", ErrorCode.PROBLEM_REPORT_RESOLVED)
		if (status == ProblemReportStatus.OPEN) throw ConflictException("A report can't be moved back to Open", ErrorCode.STATUS_CHANGE_NOT_ALLOWED)
		report.status = status
		report.history += ProblemReportHistory(
			problemReport = report,
			status = status,
			note = requireNotNull(request.note).trim(),
			changedBy = userRepository.getReferenceById(currentUser.getUserId()),
		)
		return problemReportMapper.toResponse(report)
	}

	private fun findInTenant(reportId: UUID): ProblemReport =
		problemReportRepository.findByIdAndOrganizationId(reportId, currentUser.getTenantId())
			?: throw NotFoundException("Problem report not found", ErrorCode.PROBLEM_REPORT_NOT_FOUND)

	private fun findTripInTenant(tripId: UUID): Trip =
		tripRepository.findByIdAndOrganizationId(tripId, currentUser.getTenantId()) ?: throw tripNotFound()

	private fun tripNotFound() = NotFoundException("Trip not found", ErrorCode.TRIP_NOT_FOUND)

	private fun requireDriverOrFleetManager() {
		val principal = currentUser.getPrincipal()
		if (!principal.hasRole(Role.DRIVER) && !principal.hasRole(Role.FLEET_MANAGER)) throw AccessDeniedException("Not permitted on problem reports")
	}

	private fun requireFleetManager() {
		if (!currentUser.getPrincipal().hasRole(Role.FLEET_MANAGER)) throw AccessDeniedException("Fleet Manager role required")
	}

}
