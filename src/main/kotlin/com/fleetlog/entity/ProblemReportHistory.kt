package com.fleetlog.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** One status change of a [ProblemReport]: the new status, the Fleet Manager's note, who and when (BR-17). */
@Entity
@Table(name = "problem_report_history")
class ProblemReportHistory(
	@Id
	val id: UUID = UUID.randomUUID(),

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "problem_report_id")
	val problemReport: ProblemReport,

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	val status: ProblemReportStatus,

	@Column(nullable = false)
	val note: String,

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "changed_by_id")
	val changedBy: AppUser,

	@Column(name = "changed_at", nullable = false)
	val changedAt: Instant = Instant.now(),
)
