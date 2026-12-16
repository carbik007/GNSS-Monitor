package cz.carbol.gnssmonitor

data class SatelliteInfo(
    val svid: Int,
    val constellation: String,
    val cn0DbHz: Float,
    val elevationDeg: Float,
    val azimuthDeg: Float,
    val usedInFix: Boolean
)

data class PositionInfo(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeMeters: Double? = null,
    val mslAltitudeMeters: Double? = null,
    val speedKmh: Float? = null,
    val accelerationMs2: Float? = null,
    val bearingDeg: Float? = null,
    val accuracyMeters: Float? = null,
    val timestamp: Long? = null
)

data class GnssUiState(
    val satellites: List<SatelliteInfo> = emptyList(),
    val position: PositionInfo = PositionInfo(),
    val gnssRunning: Boolean = false,
    val firstFixMs: Int? = null,
    val pdop: Float? = null,
    val hdop: Float? = null,
    val vdop: Float? = null,
    val error: String? = null
) {
    val visibleCount: Int get() = satellites.size
    val usedCount: Int get() = satellites.count { it.usedInFix }
}
