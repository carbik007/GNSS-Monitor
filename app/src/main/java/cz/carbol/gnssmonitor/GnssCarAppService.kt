package cz.carbol.gnssmonitor

import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.car.app.model.ActionStrip
import androidx.car.app.AppManager
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.Accelerometer
import androidx.car.app.hardware.info.CarSensors
import androidx.car.app.hardware.info.Compass
import androidx.car.app.hardware.info.Speed
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.navigation.model.MapTemplate
import androidx.car.app.model.Header
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class GnssCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.Builder(this)
        .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
        .build()
    override fun onCreateSession(): Session = GnssCarSession()
    override fun onCreateSession(sessionInfo: SessionInfo): Session = GnssCarSession()
}

private class GnssCarSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen = SurfaceTelemetryScreen(carContext)
}

/**
 * 1.9.27 Android Auto template width diagnostic.
 *
 * The normal template is intentionally almost static. Live telemetry is painted directly into
 * the host-provided Surface. This lets us test whether the 7–10 s delay observed with
 * GridTemplate/ListTemplate is caused by template invalidation throttling.
 */
private class SurfaceTelemetryScreen(
    carContext: CarContext
) : Screen(carContext), DefaultLifecycleObserver {

    private val repository = GnssRepository(carContext.applicationContext)
    private val scope = CoroutineScope(Dispatchers.Main)
    private var collectJob: Job? = null
    private var surfaceJob: Job? = null
    private var state = GnssUiState()

    private val prefs = carContext.getSharedPreferences("gnss_car_telemetry", android.content.Context.MODE_PRIVATE)
    private var maxSpeedKmh = prefs.getFloat("max_speed_kmh", 0f)

    private var carHardwareManager: CarHardwareManager? = null
    private var carSpeedKmh: Float? = null
    private var carAccelerationMs2: Float? = null
    private var carHeadingDeg: Float? = null
    private var carSpeedAvailable = false
    private var carAccelAvailable = false
    private var carCompassAvailable = false

    @Volatile private var surfaceContainer: SurfaceContainer? = null
    @Volatile private var visibleArea: Rect? = null

    private var maxHitArea: RectF? = null
    private var widthTestMode = false
    private var lastCanvasWidth = 0
    private var lastCanvasHeight = 0
    private fun toggleWidthTest() {
        widthTestMode = !widthTestMode
        invalidate()
    }

    private fun resetMaximum() {
        val current = if (carSpeedAvailable) carSpeedKmh else state.position.speedKmh
        maxSpeedKmh = current?.coerceAtLeast(0f) ?: 0f
        prefs.edit().putFloat("max_speed_kmh", maxSpeedKmh).apply()
        drawSurface()
    }

    private val surfaceCallback = object : SurfaceCallback {
        override fun onClick(x: Float, y: Float) {
            if (maxHitArea?.contains(x, y) == true) resetMaximum()
        }
        override fun onSurfaceAvailable(container: SurfaceContainer) {
            surfaceContainer = container
            drawSurface()
        }

        override fun onSurfaceDestroyed(container: SurfaceContainer) {
            if (surfaceContainer === container) surfaceContainer = null
        }

        override fun onVisibleAreaChanged(visibleArea: Rect) {
            this@SurfaceTelemetryScreen.visibleArea = Rect(visibleArea)
            drawSurface()
        }

        override fun onStableAreaChanged(stableArea: Rect) {
            // Visible area is preferred for the live dashboard. No template refresh is needed.
        }
    }

    private val speedListener = OnCarDataAvailableListener<Speed> { data ->
        val display = data.displaySpeedMetersPerSecond
        val raw = data.rawSpeedMetersPerSecond
        val selected = when {
            display.status == CarValue.STATUS_SUCCESS -> display.value
            raw.status == CarValue.STATUS_SUCCESS -> raw.value
            else -> null
        }
        if (selected != null && selected.isFinite()) {
            carSpeedKmh = abs(selected) * 3.6f
            carSpeedAvailable = true
            updateMax(carSpeedKmh!!)
        }
    }

    private val accelListener = OnCarDataAvailableListener<Accelerometer> { data ->
        val forces = data.forces
        val values = if (forces.status == CarValue.STATUS_SUCCESS) forces.value else null
        values?.getOrNull(1)?.takeIf { it.isFinite() }?.let {
            carAccelerationMs2 = it
            carAccelAvailable = true
        }
    }

    private val compassListener = OnCarDataAvailableListener<Compass> { data ->
        val orientations = data.orientations
        val values = if (orientations.status == CarValue.STATUS_SUCCESS) orientations.value else null
        values?.getOrNull(0)?.takeIf { it.isFinite() }?.let {
            carHeadingDeg = ((it % 360f) + 360f) % 360f
            carCompassAvailable = true
        }
    }

    init { lifecycle.addObserver(this) }

    override fun onStart(owner: LifecycleOwner) {
        repository.start()
        collectJob?.cancel()
        collectJob = scope.launch {
            repository.state.collectLatest { fresh ->
                state = fresh
                if (!carSpeedAvailable) fresh.position.speedKmh?.let { updateMax(it) }
            }
        }
        startCarHardware()

        // MapTemplate / Surface is Car App API 5+. Older hosts keep a safe list fallback.
        if (carContext.carAppApiLevel >= 5) {
            try {
                carContext.getCarService(AppManager::class.java).setSurfaceCallback(surfaceCallback)
            } catch (_: Throwable) { }
        }

        surfaceJob?.cancel()
        surfaceJob = scope.launch {
            while (true) {
                drawSurface()
                delay(200L)
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        collectJob?.cancel(); collectJob = null
        surfaceJob?.cancel(); surfaceJob = null
        if (carContext.carAppApiLevel >= 5) {
            try { carContext.getCarService(AppManager::class.java).setSurfaceCallback(null) } catch (_: Throwable) { }
        }
        surfaceContainer = null
        stopCarHardware()
        repository.stop()
    }

    private fun startCarHardware() {
        if (carContext.carAppApiLevel < 3) return
        try {
            val manager = carContext.getCarService(CarHardwareManager::class.java)
            carHardwareManager = manager
            manager.carInfo.addSpeedListener(carContext.mainExecutor, speedListener)
            manager.carSensors.addAccelerometerListener(CarSensors.UPDATE_RATE_FASTEST, carContext.mainExecutor, accelListener)
            manager.carSensors.addCompassListener(CarSensors.UPDATE_RATE_FASTEST, carContext.mainExecutor, compassListener)
        } catch (_: Throwable) { carHardwareManager = null }
    }

    private fun stopCarHardware() {
        try { carHardwareManager?.carInfo?.removeSpeedListener(speedListener) } catch (_: Throwable) {}
        try { carHardwareManager?.carSensors?.removeAccelerometerListener(accelListener) } catch (_: Throwable) {}
        try { carHardwareManager?.carSensors?.removeCompassListener(compassListener) } catch (_: Throwable) {}
        carHardwareManager = null
    }

    private fun updateMax(speed: Float) {
        if (speed > maxSpeedKmh) {
            maxSpeedKmh = speed
            prefs.edit().putFloat("max_speed_kmh", maxSpeedKmh).apply()
        }
    }

    override fun onGetTemplate(): Template {
        if (carContext.carAppApiLevel < 5) return fallbackList()

        if (widthTestMode) return diagnosticList()

        // EXPERIMENT: legacy MapTemplate (Car API 5+). Unlike MapWithContentTemplate,
        // the host may choose a different map/content split. It STILL requires a
        // content pane or list and a header; full-screen Surface is not guaranteed.
        val info = ItemList.Builder()
            .addItem(Row.Builder()
                .setTitle("MAX – reset")
                .setOnClickListener { resetMaximum() }
                .build())
            .build()
        return MapTemplate.Builder()
            .setHeader(Header.Builder().setTitle("GNSS").setStartHeaderAction(Action.APP_ICON).build())
            .setItemList(info)
            .setActionStrip(ActionStrip.Builder()
                .addAction(Action.Builder().setTitle("RESET MAX").setOnClickListener { resetMaximum() }.build())
                .addAction(Action.Builder().setTitle("TEST ŠÍŘKY").setOnClickListener { toggleWidthTest() }.build())
                .build())
            .build()
    }

    private fun diagnosticList(): Template {
        val s = snapshot()
        val a = visibleArea
        val geometry = if (a == null) "Visible area: zatím neznámá" else
            "Surface ${lastCanvasWidth}×${lastCanvasHeight}, visible ${a.width()}×${a.height()}, offset ${a.left},${a.top}"
        val list = ItemList.Builder()
            .addItem(Row.Builder().setTitle("ZPĚT NA SURFACE")
                .addText("Vrátit rychlý dashboard (200 ms)")
                .setOnClickListener { toggleWidthTest() }.build())
            .addItem(Row.Builder().setTitle("TEST: LIST TEMPLATE")
                .addText("Porovnej šířku tohoto seznamu se Surface obrazovkou").build())
            .addItem(Row.Builder().setTitle("RYCHLOST ${s.speed}")
                .addText("MAX ${s.max} • ${s.speedSource}").build())
            .addItem(Row.Builder().setTitle("VÝŠKA ${s.altitude} • SAT ${s.satellites}")
                .addText("SMĚR ${s.heading} • STÁŘÍ ${s.fixAge}").build())
            .addItem(Row.Builder().setTitle("SURFACE ROZMĚRY")
                .addText(geometry).build())
            .build()
        return ListTemplate.Builder().setTitle("GNSS • TEST ŠÍŘKY 1.9.27")
            .setHeaderAction(Action.APP_ICON).setSingleList(list).build()
    }

    private fun fallbackList(): Template {
        val s = snapshot()
        val list = ItemList.Builder()
            .addItem(Row.Builder().setTitle("RYCHLOST ${s.speed}").addText("Zdroj: ${s.speedSource}").build())
            .addItem(Row.Builder().setTitle("MAX ${s.max} • ZRYCHLENÍ ${s.accel}").build())
            .addItem(Row.Builder().setTitle("SAT ${s.satellites} • VÝŠKA ${s.altitude} • SMĚR ${s.heading}").build())
            .build()
        return ListTemplate.Builder()
            .setTitle("GNSS Monitor • 1.9.27")
            .setHeaderAction(Action.APP_ICON)
            .setSingleList(list)
            .build()
    }

    private fun snapshot(): SurfaceSnapshot {
        val p = state.position
        val ageMs = p.timestamp?.let { (System.currentTimeMillis() - it).coerceAtLeast(0L) }
        val speedKmh = if (carSpeedAvailable) carSpeedKmh else p.speedKmh
        val accelValue = if (carAccelAvailable) carAccelerationMs2 else p.accelerationMs2
        val headingValue = if (carCompassAvailable) carHeadingDeg else p.bearingDeg
        return SurfaceSnapshot(
            speed = speedKmh?.let { String.format(Locale.getDefault(), "%.0f km/h", it) } ?: "— km/h",
            speedSource = if (carSpeedAvailable) "AUTO" else "GPS",
            max = if (maxSpeedKmh > 0f) String.format(Locale.getDefault(), "%.0f km/h", maxSpeedKmh) else "— km/h",
            accel = accelValue?.let { String.format(Locale.getDefault(), "%+.1f m/s²", it) } ?: "— m/s²",
            accelSource = if (carAccelAvailable) "AUTO" else "GPS",
            altitude = (p.mslAltitudeMeters ?: p.altitudeMeters)?.let { String.format(Locale.getDefault(), "%.0f m", it) } ?: "—",
            satellites = "${state.usedCount} / ${state.visibleCount}",
            heading = headingValue?.let { "${it.roundToInt()}° ${cardinalDirection(it)}" } ?: "—",
            headingSource = if (carCompassAvailable) "AUTO" else "GPS",
            fixAge = ageMs?.let { String.format(Locale.getDefault(), "%.1f s", it / 1000.0) } ?: "—"
        )
    }

    private fun drawSurface() {
        val container = surfaceContainer ?: return
        val surface = container.surface ?: return
        if (!surface.isValid) return
        val s = snapshot()
        var canvas: Canvas? = null
        try {
            canvas = surface.lockCanvas(null)
            canvas.drawColor(Color.rgb(2, 17, 29))
            lastCanvasWidth = canvas.width
            lastCanvasHeight = canvas.height
            val area = visibleArea ?: Rect(0, 0, canvas.width, canvas.height)
            drawDashboard(canvas, area, s)
            drawDiagnosticOverlay(canvas, area)
        } catch (_: Throwable) {
        } finally {
            if (canvas != null) {
                try { surface.unlockCanvasAndPost(canvas) } catch (_: Throwable) { }
            }
        }
    }

    private fun drawDiagnosticOverlay(canvas: Canvas, area: Rect) {
        // A compact bottom-right label records the actual Surface/visible rectangle.
        // It does not change template allocation or GPS update timing.
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(169, 192, 208)
            textSize = (area.height() * 0.023f).coerceIn(9f, 16f)
        }
        val msg = "MAP  ${area.width()}x${area.height()} / ${lastCanvasWidth}x${lastCanvasHeight}"
        val maxTextWidth = area.width() * 0.95f
        while (p.measureText(msg) > maxTextWidth && p.textSize > 8f) p.textSize *= 0.92f
        canvas.drawText(msg, area.right - p.measureText(msg) - area.width() * 0.025f,
            area.bottom - area.height() * 0.012f, p)
    }

    private fun drawDashboard(canvas: Canvas, area: Rect, s: SurfaceSnapshot) {
        // Host controls the left MapWithContent panel. Fit all telemetry strictly into
        // the visible Surface rectangle, without relying on fixed pixel dimensions.
        val w = area.width().toFloat().coerceAtLeast(1f)
        val h = area.height().toFloat().coerceAtLeast(1f)
        val marginX = w * 0.045f
        val marginY = h * 0.045f
        val left = area.left + marginX
        val top = area.top + marginY
        val contentW = w - 2f * marginX
        val contentH = h - 2f * marginY
        if (contentW < 60f || contentH < 70f) return

        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(169, 192, 208) }
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(24, 224, 221); typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(11, 38, 55) }

        fun fit(paint: Paint, text: String, target: Float, maxWidth: Float, minimum: Float = 9f) {
            paint.textSize = target.coerceAtLeast(minimum)
            while (paint.measureText(text) > maxWidth && paint.textSize > minimum) {
                paint.textSize = (paint.textSize * 0.93f).coerceAtLeast(minimum)
            }
        }

        // Large speed, but constrained to the actual right-side surface width.
        val speedNumber = s.speed.substringBefore(" km/h")
        val speedH = contentH * 0.36f
        val numberTarget = (speedH * 0.76f).coerceAtMost(contentW * 0.27f)
        val unit = "km/h"
        fit(accent, speedNumber, numberTarget, contentW * 0.63f)
        fit(muted, unit, accent.textSize * 0.38f, contentW * 0.28f)
        val numberWidth = accent.measureText(speedNumber)
        val unitWidth = muted.measureText(unit)
        val totalWidth = numberWidth + contentW * 0.035f + unitWidth
        val speedX = left + ((contentW - totalWidth) / 2f).coerceAtLeast(0f)
        val baseline = top + speedH * 0.64f
        canvas.drawText(speedNumber, speedX, baseline, accent)
        canvas.drawText(unit, speedX + numberWidth + contentW * 0.035f, baseline, muted)
        val caption = "RYCHLOST • ${s.speedSource}"
        fit(muted, caption, contentH * 0.043f, contentW * 0.94f)
        canvas.drawText(caption, left + (contentW - muted.measureText(caption)) / 2f,
            top + speedH * 0.89f, muted)

        // Compact 2x3 telemetry cards use the rest of the available Surface.
        val gridTop = top + speedH + contentH * 0.035f
        val gridH = (top + contentH - gridTop).coerceAtLeast(1f)
        val gapX = contentW * 0.022f
        val gapY = gridH * 0.035f
        val cellW = (contentW - gapX) / 2f
        val cellH = (gridH - 2f * gapY) / 3f
        val values = arrayOf(
            "MAX ↺" to s.max, "ZRYCHLENÍ" to s.accel,
            "VÝŠKA" to s.altitude, "SATELITY" to s.satellites,
            "SMĚR" to s.heading, "GNSS STÁŘÍ" to s.fixAge
        )
        for (i in values.indices) {
            val col = i % 2
            val row = i / 2
            val x = left + col * (cellW + gapX)
            val y = gridTop + row * (cellH + gapY)
            if (i == 0) maxHitArea = RectF(x, y, x + cellW, y + cellH)
            canvas.drawRoundRect(x, y, x + cellW, y + cellH,
                (cellH * 0.13f).coerceAtMost(14f), (cellH * 0.13f).coerceAtMost(14f), card)
            val inset = cellW * 0.055f
            val label = values[i].first
            val value = values[i].second
            val lp = Paint(muted)
            val vp = Paint(white)
            fit(lp, label, cellH * 0.23f, cellW - 2f * inset, 8f)
            fit(vp, value, cellH * 0.39f, cellW - 2f * inset, 10f)
            canvas.drawText(label, x + inset, y + cellH * 0.34f, lp)
            canvas.drawText(value, x + inset, y + cellH * 0.79f, vp)
        }
    }

    private fun cardinalDirection(degrees: Float): String {
        val directions = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val normalized = ((degrees % 360f) + 360f) % 360f
        return directions[((normalized + 22.5f) / 45f).toInt() % 8]
    }
}

private data class SurfaceSnapshot(
    val speed: String,
    val speedSource: String,
    val max: String,
    val accel: String,
    val accelSource: String,
    val altitude: String,
    val satellites: String,
    val heading: String,
    val headingSource: String,
    val fixAge: String
)
