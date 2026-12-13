package com.fleetlog.entity

import jakarta.persistence.CascadeType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.OrderBy
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/**
 * A problem with a vehicle, reported from one of the reporter's own trips (SPEC-03). The vehicle is the
 * trip's (BR-19): a reportable trip is plan approved or completed, so its vehicle can't change any more.
 */
@Entity
@Table(name = "problem_report")
class ProblemReport(
	@Id
	val id: UUID = UUID.randomUUID(),

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "organization_id")
	val organization: Organization,

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "trip_id")
	val trip: Trip,

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "reported_by_id")
	val reportedBy: AppUser,

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	val severity: ProblemSeverity,

	@Column(nullable = false)
	val description: String,

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	var status: ProblemReportStatus = ProblemReportStatus.OPEN,

	@Column(name = "reported_at", nullable = false)
	val reportedAt: Instant = Instant.now(),
) {

	/** Every status change, oldest first (BR-17). */
	@OneToMany(mappedBy = "problemReport", cascade = [CascadeType.ALL], orphanRemoval = true)
	@OrderBy("changedAt")
	val history: MutableList<ProblemReportHistory> = mutableListOf()

}
