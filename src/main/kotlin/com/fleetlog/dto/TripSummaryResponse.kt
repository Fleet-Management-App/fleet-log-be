package com.fleetlog.dto

import java.time.Instant
import java.util.UUID

/** Just enough of a trip to name it in another resource, e.g. the trip a problem was reported from. */
data class TripSummaryResponse(
	val id: UUID,
	val dateTime: Instant,
	val fromLocation: String,
	val toLocation: String,
)
