package com.fleetlog.dto

import java.util.UUID

/** Just enough of a vehicle to name it in another resource, e.g. the vehicle a problem is about. */
data class VehicleSummaryResponse(
	val id: UUID,
	val plate: String,
	val make: String,
	val model: String,
)
