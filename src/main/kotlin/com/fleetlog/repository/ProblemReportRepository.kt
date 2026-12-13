package com.fleetlog.repository

import com.fleetlog.entity.ProblemReport
import com.fleetlog.entity.ProblemReportStatus
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface ProblemReportRepository : JpaRepository<ProblemReport, UUID> {

	/** The reports filed from one trip, newest first; the trip has already been looked up in the tenant. */
	fun findAllByTripIdOrderByReportedAtDesc(tripId: UUID): List<ProblemReport>

	fun existsByOrganizationId(organizationId: UUID): Boolean

	fun findByIdAndOrganizationId(id: UUID, organizationId: UUID): ProblemReport?

	fun findAllByOrganizationIdOrderByReportedAtDesc(organizationId: UUID): List<ProblemReport>

	fun findAllByOrganizationIdAndStatusOrderByReportedAtDesc(organizationId: UUID, status: ProblemReportStatus): List<ProblemReport>

	/** How many of the tenant's reports are in each status; a status without any report is left out. */
	@Query("SELECT r.status AS status, COUNT(r) AS count FROM ProblemReport r WHERE r.organization.id = :organizationId GROUP BY r.status")
	fun countByStatus(organizationId: UUID): List<StatusCount>

	interface StatusCount {
		val status: ProblemReportStatus
		val count: Long
	}

}
