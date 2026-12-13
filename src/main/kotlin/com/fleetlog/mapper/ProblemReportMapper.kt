package com.fleetlog.mapper

import com.fleetlog.dto.ProblemReportHistoryResponse
import com.fleetlog.dto.ProblemReportResponse
import com.fleetlog.dto.TripSummaryResponse
import com.fleetlog.dto.VehicleSummaryResponse
import com.fleetlog.entity.ProblemReport
import com.fleetlog.entity.ProblemReportHistory
import com.fleetlog.entity.Trip
import com.fleetlog.entity.Vehicle
import org.mapstruct.Mapper
import org.mapstruct.Mapping

@Mapper(componentModel = "spring")
abstract class ProblemReportMapper {

	@Mapping(source = "trip.vehicle", target = "vehicle")
	@Mapping(source = "reportedBy.id", target = "reportedById")
	@Mapping(source = "reportedBy.fullName", target = "reportedByName")
	@Mapping(target = "latestNote", expression = "java(getLatestNote(report))")
	abstract fun toResponse(report: ProblemReport): ProblemReportResponse

	abstract fun toTripSummary(trip: Trip): TripSummaryResponse

	abstract fun toVehicleSummary(vehicle: Vehicle): VehicleSummaryResponse

	@Mapping(source = "changedBy.id", target = "changedById")
	@Mapping(source = "changedBy.fullName", target = "changedByName")
	abstract fun toHistoryResponse(entry: ProblemReportHistory): ProblemReportHistoryResponse

	/** History is ordered oldest first, so the newest note is the last one. */
	fun getLatestNote(report: ProblemReport): String? = report.history.lastOrNull()?.note

}
