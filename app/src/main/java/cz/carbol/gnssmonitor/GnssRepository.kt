package cz.carbol.gnssmonitor

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.OnNmeaMessageListener
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class GnssRepository(private val context: Context) {
    private var previousSpeedMs: Float? = null
    private var previousElapsedNanos: Long? = null
    private var filteredAccelerationMs2: Float? = null
    private var started = false
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val _state = MutableStateFlow(GnssUiState())
    val state: StateFlow<GnssUiState> = _state.asStateFlow()

    private val locationListener = LocationListener { location -> updateLocation(location) }

    private val nmeaListener = OnNmeaMessageListener { message, _ ->
        parseNmeaDop(message)
    }

    private val gnssCallback = object : GnssStatus.Callback() {
        override fun onStarted() {
            _state.value = _state.value.copy(gnssRunning = true, error = null)
        }

        override fun onStopped() {
            _state.value = _state.value.copy(gnssRunning = false)
        }

        override fun onFirstFix(ttffMillis: Int) {
            _state.value = _state.value.copy(firstFixMs = ttffMillis)
        }

        override fun onSatelliteStatusChanged(status: GnssStatus) {
            val sats = buildList {
                for (i in 0 until status.satelliteCount) {
                    add(
                        SatelliteInfo(
                            svid = status.getSvid(i),
                            constellation = constellationName(status.getConstellationType(i)),
                            cn0DbHz = status.getCn0DbHz(i).takeIf { it.isFinite() } ?: 0f,
                            elevationDeg = status.getElevationDegrees(i).takeIf { it.isFinite() } ?: 0f,
                            azimuthDeg = status.getAzimuthDegrees(i).takeIf { it.isFinite() } ?: 0f,
                            usedInFix = status.usedInFix(i)
                        )
                    )
                }
            }
                .distinctBy { it.constellation to it.svid }
                .sortedWith(compareByDescending<SatelliteInfo> { it.usedInFix }.thenByDescending { it.cn0DbHz })
            _state.value = _state.value.copy(satellites = sats, error = null)
        }
    }

    fun hasPermission(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun start() {
        if (started) return
        if (!hasPermission()) {
            _state.value = _state.value.copy(error = "Aplikace potřebuje oprávnění k přesné poloze.")
            return
        }
        if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            _state.value = _state.value.copy(error = "GNSS/GPS je v telefonu vypnuté.")
            return
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                locationManager.registerGnssStatusCallback(context.mainExecutor, gnssCallback)
            } else {
                @Suppress("DEPRECATION")
                locationManager.registerGnssStatusCallback(gnssCallback, null)
            }
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                500L,
                0f,
                locationListener
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                locationManager.addNmeaListener(nmeaListener)
            }
            started = true
        } catch (e: Exception) {
            started = false
            _state.value = _state.value.copy(error = e.message ?: "GNSS nelze spustit.")
        }
    }

    fun stop() {
        if (!started) return
        runCatching { locationManager.unregisterGnssStatusCallback(gnssCallback) }
        runCatching { locationManager.removeUpdates(locationListener) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { locationManager.removeNmeaListener(nmeaListener) }
        }
        started = false
        _state.value = _state.value.copy(gnssRunning = false)
    }

    private fun updateLocation(location: Location) {
        val speedMs = if (location.hasSpeed()) location.speed else null
        val elapsedNanos = location.elapsedRealtimeNanos.takeIf { it > 0L }

        if (speedMs != null && elapsedNanos != null) {
            val prevSpeed = previousSpeedMs
            val prevTime = previousElapsedNanos
            if (prevSpeed != null && prevTime != null) {
                val dt = (elapsedNanos - prevTime) / 1_000_000_000f
                if (dt in 0.15f..3.0f) {
                    val raw = ((speedMs - prevSpeed) / dt).coerceIn(-8f, 8f)
                    filteredAccelerationMs2 = filteredAccelerationMs2?.let { old ->
                        old * 0.45f + raw * 0.55f
                    } ?: raw
                    if (kotlin.math.abs(filteredAccelerationMs2 ?: 0f) < 0.06f) {
                        filteredAccelerationMs2 = 0f
                    }
                }
            }
            previousSpeedMs = speedMs
            previousElapsedNanos = elapsedNanos
        } else {
            previousSpeedMs = null
            previousElapsedNanos = null
            filteredAccelerationMs2 = null
        }

        val msl = if (Build.VERSION.SDK_INT >= 34 && location.hasMslAltitude()) {
            location.mslAltitudeMeters
        } else null
        _state.value = _state.value.copy(
            position = PositionInfo(
                latitude = location.latitude,
                longitude = location.longitude,
                altitudeMeters = if (location.hasAltitude()) location.altitude else null,
                mslAltitudeMeters = msl,
                speedKmh = speedMs?.times(3.6f),
                accelerationMs2 = filteredAccelerationMs2,
                bearingDeg = if (location.hasBearing()) location.bearing else null,
                accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
                timestamp = location.time
            ),
            error = null
        )
    }

    private fun parseNmeaDop(message: String) {
        // GSA sentences expose PDOP/HDOP/VDOP. Different receivers use GP/GN/GL/GA prefixes.
        if (!message.contains("GSA,")) return
        val fields = message.substringBefore('*').split(',')
        if (fields.size < 18) return
        val pdop = fields.getOrNull(fields.size - 3)?.toFloatOrNull()?.takeIf { it.isFinite() }
        val hdop = fields.getOrNull(fields.size - 2)?.toFloatOrNull()?.takeIf { it.isFinite() }
        val vdop = fields.getOrNull(fields.size - 1)?.toFloatOrNull()?.takeIf { it.isFinite() }
        if (pdop != null || hdop != null || vdop != null) {
            _state.value = _state.value.copy(
                pdop = pdop ?: _state.value.pdop,
                hdop = hdop ?: _state.value.hdop,
                vdop = vdop ?: _state.value.vdop
            )
        }
    }

    private fun constellationName(type: Int): String = when (type) {
        GnssStatus.CONSTELLATION_GPS -> "GPS"
        GnssStatus.CONSTELLATION_SBAS -> "SBAS"
        GnssStatus.CONSTELLATION_GLONASS -> "GLONASS"
        GnssStatus.CONSTELLATION_QZSS -> "QZSS"
        GnssStatus.CONSTELLATION_BEIDOU -> "BeiDou"
        GnssStatus.CONSTELLATION_GALILEO -> "Galileo"
        GnssStatus.CONSTELLATION_IRNSS -> "NavIC"
        else -> "Jiné"
    }
}
