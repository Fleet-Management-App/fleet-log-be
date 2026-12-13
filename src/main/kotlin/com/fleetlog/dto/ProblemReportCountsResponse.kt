package com.fleetlog.dto

import com.fasterxml.jackson.annotation.JsonProperty
import io.swagger.v3.oas.annotations.media.Schema

/**
 * How many of the organization's reports are in each status, plus all of them, whatever the list's filter.
 * The JSON keys are the status names (`OPEN`, ..., `ALL`), as on API-03. Named on the getter for the
 * response and the OpenAPI schema and on the parameter for reading it back; required is set by hand,
 * since [com.fleetlog.config.KotlinRequiredPropertiesConverter] matches properties by their Kotlin name.
 */
data class ProblemReportCountsResponse(
	@get:JsonProperty("OPEN") @param:JsonProperty("OPEN") @get:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
	val open: Long,

	@get:JsonProperty("PENDING") @param:JsonProperty("PENDING") @get:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
	val pending: Long,

	@get:JsonProperty("RESOLVED") @param:JsonProperty("RESOLVED") @get:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
	val resolved: Long,

	@get:JsonProperty("ALL") @param:JsonProperty("ALL") @get:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
	val all: Long,
)
