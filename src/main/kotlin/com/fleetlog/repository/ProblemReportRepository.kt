package com.fleetlog.repository

import com.fleetlog.entity.ProblemReport
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface ProblemReportRepository : JpaRepository<ProblemReport, UUID> {

	/** The reports filed from one trip, newest first; the trip has already been looked up in the tenant. */
	fun findAllByTripIdOrderByReportedAtDesc(tripId: UUID): List<ProblemReport>

	fun existsByOrganizationId(organizationId: UUID): Boolean

}
