package cz.carbol.gnssmonitor

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import org.json.JSONArray
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.*

class EarthGlobeView(context: Context) : FrameLayout(context) {
    private val renderer = EarthRenderer(context)
    private val glView = object : GLSurfaceView(context) {
        init {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = RENDERMODE_WHEN_DIRTY
        }
    }
    private val overlay = GlobeOverlayView(context, renderer)
    private var lastX = 0f
    private var lastY = 0f
    private var lastDistance = 0f
    private var maxZoom = 100f

    init {
        setBackgroundColor(Color.WHITE)
        addView(glView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(overlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        isClickable = true
    }


    fun setDarkMode(dark: Boolean) {
        val bg = if (dark) Color.rgb(2, 17, 29) else Color.WHITE
        setBackgroundColor(bg)
        renderer.darkMode = dark
        requestGlobeRender()
    }

    fun setCurrentLocation(latitude: Double?, longitude: Double?) {
        overlay.markerLat = latitude
        overlay.markerLon = longitude
        overlay.invalidate()
    }

    fun setSolarPosition(latitude: Double?, longitude: Double?) {
        overlay.sunLat = latitude
        overlay.sunLon = longitude
        renderer.setSolarPosition(latitude, longitude)
        requestGlobeRender()
    }

    fun setLanguageCzech(czech: Boolean) {
        overlay.czech = czech
        overlay.invalidate()
    }

    fun setRoute(
        fromLat: Double?, fromLon: Double?, fromCode: String?,
        toLat: Double?, toLon: Double?, toCode: String?
    ) {
        overlay.setRoute(fromLat, fromLon, fromCode, toLat, toLon, toCode)
        overlay.invalidate()
    }

    fun setMaximumZoom(value: Float) {
        maxZoom = value.coerceAtLeast(1f)
        overlay.maxZoom = maxZoom
        renderer.zoom = renderer.zoom.coerceAtMost(maxZoom)
        requestGlobeRender()
    }

    fun centerOn(latitude: Double, longitude: Double) {
        renderer.yaw = (-longitude).toFloat()
        renderer.pitch = (-latitude * 0.45).toFloat().coerceIn(-75f, 75f)
        requestGlobeRender()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                lastX = e.x
                lastY = e.y
                lastDistance = 0f
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                if (e.pointerCount >= 2) lastDistance = dist(e)
            }
            MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                if (e.pointerCount >= 2) {
                    val d = dist(e)
                    if (lastDistance > 10f && d > 10f) {
                        renderer.zoom = (renderer.zoom * (d / lastDistance)).coerceIn(1f, maxZoom)
                    }
                    lastDistance = d
                } else {
                    val dx = e.x - lastX
                    val dy = e.y - lastY
                    val highZoomFactor = when {
                        renderer.zoom >= 80f -> 0.008f
                        renderer.zoom >= 60f -> 0.012f
                        renderer.zoom >= 40f -> 0.020f
                        renderer.zoom >= 30f -> 0.035f
                        renderer.zoom >= 25f -> 0.050f
                        renderer.zoom >= 20f -> 0.075f
                        renderer.zoom >= 12f -> 0.40f
                        else -> 1f
                    }
                    val sx = (210f / width.coerceAtLeast(1)) * highZoomFactor
                    val sy = (170f / height.coerceAtLeast(1)) * highZoomFactor
                    renderer.yaw = (renderer.yaw + dx * sx) % 360f
                    renderer.pitch = (renderer.pitch + dy * sy).coerceIn(-85f, 85f)
                    lastX = e.x
                    lastY = e.y
                }
                requestGlobeRender()
            }
            MotionEvent.ACTION_POINTER_UP -> {
                lastDistance = 0f
                if (e.pointerCount > 1) {
                    val remaining = if (e.actionIndex == 0) 1 else 0
                    lastX = e.getX(remaining)
                    lastY = e.getY(remaining)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                lastDistance = 0f
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    private fun requestGlobeRender() {
        glView.requestRender()
        overlay.invalidate()
    }

    private fun dist(e: MotionEvent): Float {
        val dx = e.getX(0) - e.getX(1)
        val dy = e.getY(0) - e.getY(1)
        return sqrt(dx * dx + dy * dy)
    }
}

private data class OverlayCountry(
    val nameCs: String,
    val nameEn: String,
    val capital: String,
    val lat: Double,
    val lon: Double
)

private class GlobeOverlayView(context: Context, private val renderer: EarthRenderer) : View(context) {
    private val borders: List<List<Pair<Double, Double>>> = loadBorders(context)
    private val countries: List<OverlayCountry> = loadCountries(context)
    var czech: Boolean = true
    var maxZoom: Float = 100f
    var markerLat: Double? = null
    var markerLon: Double? = null
    var sunLat: Double? = null
    var sunLon: Double? = null

    private var fromLat: Double? = null
    private var fromLon: Double? = null
    private var fromCode: String? = null
    private var toLat: Double? = null
    private var toLon: Double? = null
    private var toCode: String? = null
    private var route: List<Pair<Double, Double>> = emptyList()

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 55, 65, 75)
        style = Paint.Style.STROKE
        strokeWidth = 1.35f * resources.displayMetrics.density
    }
    private val countryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(25, 35, 45)
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
    }
    private val capitalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(70, 75, 82)
        textAlign = Paint.Align.CENTER
    }
    private val routePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(245, 158, 11)
        style = Paint.Style.STROKE
        strokeWidth = 3.2f * resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND
    }
    private val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 183, 0)
        style = Paint.Style.FILL
    }
    private val nightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(38, 59, 91)
        style = Paint.Style.FILL
    }

    fun setRoute(fLat: Double?, fLon: Double?, fCode: String?, tLat: Double?, tLon: Double?, tCode: String?) {
        fromLat = fLat; fromLon = fLon; fromCode = fCode
        toLat = tLat; toLon = tLon; toCode = tCode
        route = if (fLat != null && fLon != null && tLat != null && tLon != null) {
            greatCircle(fLat, fLon, tLat, tLon, 96)
        } else emptyList()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        drawBorders(canvas)
        drawSolarOverlay(canvas)
        drawRoute(canvas)
        drawLabels(canvas)
        drawCurrentMarker(canvas)
    }

    private data class P(val x: Float, val y: Float, val front: Boolean, val z: Double)

    private fun project(lat: Double, lon: Double, radius: Float = 1.005f): P {
        val ph = Math.toRadians(lat)
        val la = Math.toRadians(lon)
        var x = cos(ph) * sin(la) * radius
        var y = sin(ph) * radius
        var z = cos(ph) * cos(la) * radius

        val yaw = Math.toRadians(renderer.yaw.toDouble())
        val cy = cos(yaw); val sy = sin(yaw)
        val x1 = cy * x + sy * z
        val z1 = -sy * x + cy * z
        x = x1; z = z1

        val pitch = Math.toRadians(renderer.pitch.toDouble())
        val cp = cos(pitch); val sp = sin(pitch)
        val y1 = cp * y - sp * z
        val z2 = sp * y + cp * z
        y = y1; z = z2

        val distance = renderer.cameraDistance()
        val depth = (distance - z).coerceAtLeast(0.05)
        val tanHalf = tan(Math.toRadians(42.0 / 2.0))
        val aspect = width.toDouble() / height.coerceAtLeast(1)
        val ndcX = (x / depth) / (tanHalf * aspect)
        val ndcY = (y / depth) / tanHalf
        val sx = ((ndcX + 1.0) * 0.5 * width).toFloat()
        val syScr = ((1.0 - ndcY) * 0.5 * height).toFloat()
        return P(sx, syScr, z > 0.015, z)
    }

    private fun drawBorders(canvas: Canvas) {
        borders.forEach { line ->
            var prev: P? = null
            line.forEach { (lat, lon) ->
                val p = project(lat, lon)
                val q = prev
                if (q != null && q.front && p.front && abs(p.x - q.x) < width * 0.45f && abs(p.y - q.y) < height * 0.45f) {
                    canvas.drawLine(q.x, q.y, p.x, p.y, borderPaint)
                }
                prev = p
            }
        }
    }

    private fun drawLabels(canvas: Canvas) {
        val zoom = renderer.zoom
        val density = resources.displayMetrics.density
        countryPaint.textSize = (10f + min(zoom, 24f) * 0.24f) * density
        capitalPaint.textSize = (8.5f + min(zoom, 24f) * 0.20f) * density

        // Popisky jsou schválně výrazně odložené: nejdřív body hlavních měst,
        // potom názvy států a teprve při velkém přiblížení názvy hlavních měst.
        val showCapitalDots = zoom >= 4f
        val showCountries = zoom >= 8f
        val showCapitalNames = zoom >= 20f

        countries.forEach { c ->
            val p = project(c.lat, c.lon, 1.012f)
            if (!p.front || p.x < -80 || p.x > width + 80 || p.y < -60 || p.y > height + 60) return@forEach
            if (showCapitalDots) {
                canvas.drawCircle(p.x, p.y + 1f * density, 2.2f * density, capitalPaint)
            }
            if (showCountries) {
                val country = if (czech) c.nameCs else c.nameEn
                canvas.drawText(country, p.x, p.y - 8f * density, countryPaint)
            }
            if (showCapitalNames) {
                canvas.drawText(c.capital, p.x, p.y + 13f * density, capitalPaint)
            }
        }
    }

    private fun drawSolarOverlay(canvas: Canvas) {
        val sLat = sunLat ?: return
        val sLon = sunLon ?: return
        if (!sLat.isFinite() || !sLon.isFinite()) return
        val d = resources.displayMetrics.density

        // Rozhraní dne a noci se nyní vykresluje přímo v GPU shaderu jako
        // plynulé ztmavení noční polokoule. Overlay ponechává jen polohu Slunce
        // a střed noční strany.

        val sunPoint = project(sLat, sLon, 1.024f)
        if (sunPoint.front) {
            val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(80, 255, 193, 7); style = Paint.Style.FILL }
            canvas.drawCircle(sunPoint.x, sunPoint.y, 9.5f*d, halo)
            canvas.drawCircle(sunPoint.x, sunPoint.y, 5.2f*d, sunPaint)
        }
        val antiLat = -sLat
        val antiLon = ((sLon + 180.0 + 540.0) % 360.0) - 180.0
        val nightPoint = project(antiLat, antiLon, 1.021f)
        if (nightPoint.front) {
            canvas.drawCircle(nightPoint.x, nightPoint.y, 4.2f*d, nightPaint)
        }
    }

    private fun drawCurrentMarker(canvas: Canvas) {
        val lat = markerLat ?: return
        val lon = markerLon ?: return
        if (!lat.isFinite() || !lon.isFinite()) return
        val p = project(lat, lon, 1.018f)
        if (!p.front) return
        val d = resources.displayMetrics.density
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val red = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(235, 55, 50) }
        canvas.drawCircle(p.x, p.y, 8.5f * d, white)
        canvas.drawCircle(p.x, p.y, 5.2f * d, red)
    }

    private fun drawRoute(canvas: Canvas) {
        if (route.isEmpty()) return
        var prev: P? = null
        route.forEach { (lat, lon) ->
            val p = project(lat, lon, 1.018f)
            val q = prev
            if (q != null && q.front && p.front && abs(p.x - q.x) < width * 0.45f) {
                canvas.drawLine(q.x, q.y, p.x, p.y, routePaint)
            }
            prev = p
        }
        drawAirport(canvas, fromLat, fromLon, fromCode, Color.rgb(0, 166, 125))
        drawAirport(canvas, toLat, toLon, toCode, Color.rgb(216, 67, 67))
    }

    private fun drawAirport(canvas: Canvas, lat: Double?, lon: Double?, code: String?, color: Int) {
        if (lat == null || lon == null) return
        val p = project(lat, lon, 1.022f)
        if (!p.front) return
        val d = resources.displayMetrics.density
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        canvas.drawCircle(p.x, p.y, 7.5f * d, white)
        canvas.drawCircle(p.x, p.y, 4.5f * d, fill)
        if (!code.isNullOrBlank()) {
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.rgb(25, 35, 45)
                textAlign = Paint.Align.CENTER
                textSize = 10f * d
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            canvas.drawText(code, p.x, p.y - 10f * d, tp)
        }
    }

    companion object {
        private fun loadBorders(context: Context): List<List<Pair<Double, Double>>> = runCatching {
            val root = JSONArray(context.assets.open("country_borders.json").bufferedReader().use { it.readText() })
            buildList {
                for (i in 0 until root.length()) {
                    val line = root.getJSONArray(i)
                    add(buildList {
                        for (j in 0 until line.length()) {
                            val p = line.getJSONArray(j)
                            add(p.getDouble(0) to p.getDouble(1))
                        }
                    })
                }
            }
        }.getOrElse { emptyList() }

        private fun loadCountries(context: Context): List<OverlayCountry> = runCatching {
            val root = JSONArray(context.assets.open("countries_meta.json").bufferedReader().use { it.readText() })
            buildList {
                for (i in 0 until root.length()) {
                    val o = root.getJSONObject(i)
                    add(OverlayCountry(
                        o.getString("name_cs"), o.getString("name_en"), o.getString("capital"),
                        o.getDouble("lat"), o.getDouble("lon")
                    ))
                }
            }
        }.getOrElse { emptyList() }

        private fun greatCircle(lat1: Double, lon1: Double, lat2: Double, lon2: Double, steps: Int): List<Pair<Double, Double>> {
            fun vec(lat: Double, lon: Double): DoubleArray {
                val p = Math.toRadians(lat); val l = Math.toRadians(lon)
                return doubleArrayOf(cos(p) * cos(l), cos(p) * sin(l), sin(p))
            }
            val a = vec(lat1, lon1); val b = vec(lat2, lon2)
            val dot = (a[0]*b[0] + a[1]*b[1] + a[2]*b[2]).coerceIn(-1.0, 1.0)
            val omega = acos(dot)
            if (omega < 1e-8) return listOf(lat1 to lon1, lat2 to lon2)
            val sinO = sin(omega)
            return (0..steps).map { i ->
                val t = i.toDouble() / steps
                val s1 = sin((1-t)*omega)/sinO; val s2 = sin(t*omega)/sinO
                val x = a[0]*s1 + b[0]*s2; val y = a[1]*s1 + b[1]*s2; val z = a[2]*s1 + b[2]*s2
                Math.toDegrees(atan2(z, sqrt(x*x+y*y))) to Math.toDegrees(atan2(y,x))
            }
        }
    }
}

private class EarthRenderer(private val context: Context) : GLSurfaceView.Renderer {
    @Volatile var darkMode = false
    @Volatile var yaw = 0f
    @Volatile var pitch = 0f
    @Volatile var zoom = 1f
    @Volatile private var sunX = 0f
    @Volatile private var sunY = 0f
    @Volatile private var sunZ = 1f
    @Volatile private var hasSun = false

    fun setSolarPosition(latitude: Double?, longitude: Double?) {
        if (latitude == null || longitude == null || !latitude.isFinite() || !longitude.isFinite()) {
            hasSun = false
            return
        }
        val p = Math.toRadians(latitude)
        val l = Math.toRadians(longitude)
        sunX = (cos(p) * sin(l)).toFloat()
        sunY = sin(p).toFloat()
        sunZ = (cos(p) * cos(l)).toFloat()
        hasSun = true
    }

    private lateinit var vb: FloatBuffer
    private lateinit var tb: FloatBuffer
    private var count = 0
    private var program = 0
    private var texture = 0
    private val mvp = FloatArray(16)
    private val model = FloatArray(16)
    private val view = FloatArray(16)
    private val proj = FloatArray(16)
    private val tmp = FloatArray(16)

    fun cameraDistance(): Double = (3.25f / zoom.pow(0.32f)).coerceAtLeast(1.18f).toDouble()

    override fun onSurfaceCreated(gl: javax.microedition.khronos.opengles.GL10?, config: javax.microedition.khronos.egl.EGLConfig?) {
        GLES20.glClearColor(1f, 1f, 1f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        buildSphere(128, 64)
        val vs = """attribute vec3 aPos; attribute vec2 aUv; uniform mat4 uMvp; varying vec2 vUv; varying vec3 vN; void main(){vUv=aUv; vN=normalize(aPos); gl_Position=uMvp*vec4(aPos,1.0);}"""
        val fs = """precision mediump float;
            varying vec2 vUv;
            varying vec3 vN;
            uniform sampler2D uTex;
            uniform vec3 uSunDir;
            uniform float uHasSun;
            void main(){
                vec3 c=texture2D(uTex,vUv).rgb;
                float solarDot=dot(normalize(vN),normalize(uSunDir));
                float daylight=smoothstep(-0.22,0.12,solarDot);
                float dayNight=mix(0.32,1.0,daylight);
                float relief=0.92+0.08*max(dot(normalize(vN),normalize(vec3(-0.30,0.42,0.86))),0.0);
                float light=mix(relief,dayNight*relief,uHasSun);
                gl_FragColor=vec4(c*light,1.0);
            }"""
        program = link(vs, fs)
        texture = loadTexture()
    }

    override fun onSurfaceChanged(gl: javax.microedition.khronos.opengles.GL10?, w: Int, h: Int) {
        GLES20.glViewport(0, 0, w, h)
        Matrix.perspectiveM(proj, 0, 42f, w.toFloat() / h.coerceAtLeast(1), 0.1f, 100f)
    }

    override fun onDrawFrame(gl: javax.microedition.khronos.opengles.GL10?) {
        if (darkMode) GLES20.glClearColor(2f/255f, 17f/255f, 29f/255f, 1f)
        else GLES20.glClearColor(1f, 1f, 1f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        Matrix.setIdentityM(model, 0)
        Matrix.rotateM(model, 0, pitch, 1f, 0f, 0f)
        Matrix.rotateM(model, 0, yaw, 0f, 1f, 0f)
        Matrix.setLookAtM(view, 0, 0f, 0f, cameraDistance().toFloat(), 0f, 0f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(tmp, 0, view, 0, model, 0)
        Matrix.multiplyMM(mvp, 0, proj, 0, tmp, 0)
        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uMvp"), 1, false, mvp, 0)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "uSunDir"), sunX, sunY, sunZ)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uHasSun"), if (hasSun) 1f else 0f)
        val p = GLES20.glGetAttribLocation(program, "aPos")
        val u = GLES20.glGetAttribLocation(program, "aUv")
        GLES20.glEnableVertexAttribArray(p)
        GLES20.glVertexAttribPointer(p, 3, GLES20.GL_FLOAT, false, 0, vb)
        GLES20.glEnableVertexAttribArray(u)
        GLES20.glVertexAttribPointer(u, 2, GLES20.GL_FLOAT, false, 0, tb)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTex"), 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count)
    }

    private fun buildSphere(lons: Int, lats: Int) {
        val v = ArrayList<Float>(); val t = ArrayList<Float>()
        fun add(lat: Double, lon: Double) {
            val ph = Math.toRadians(lat); val la = Math.toRadians(lon)
            v += (cos(ph) * sin(la)).toFloat(); v += sin(ph).toFloat(); v += (cos(ph) * cos(la)).toFloat()
            t += ((lon + 180.0) / 360.0).toFloat(); t += ((90.0 - lat) / 180.0).toFloat()
        }
        for (y in 0 until lats) {
            val a = 90.0 - y * 180.0 / lats; val b = 90.0 - (y + 1) * 180.0 / lats
            for (x in 0 until lons) {
                val l = -180.0 + x * 360.0 / lons; val r = -180.0 + (x + 1) * 360.0 / lons
                add(a,l); add(b,l); add(b,r); add(a,l); add(b,r); add(a,r)
            }
        }
        count = v.size / 3
        vb = ByteBuffer.allocateDirect(v.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { v.forEach { put(it) }; position(0) }
        tb = ByteBuffer.allocateDirect(t.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { t.forEach { put(it) }; position(0) }
    }

    private fun shader(type: Int, source: String): Int = GLES20.glCreateShader(type).also {
        GLES20.glShaderSource(it, source); GLES20.glCompileShader(it)
    }
    private fun link(vs: String, fs: String): Int = GLES20.glCreateProgram().also {
        GLES20.glAttachShader(it, shader(GLES20.GL_VERTEX_SHADER, vs)); GLES20.glAttachShader(it, shader(GLES20.GL_FRAGMENT_SHADER, fs)); GLES20.glLinkProgram(it)
    }
    private fun loadTexture(): Int {
        val id = IntArray(1); GLES20.glGenTextures(1, id, 0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        val bitmap = BitmapFactory.decodeResource(context.resources, R.drawable.earth_texture)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0); GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D); bitmap.recycle()
        return id[0]
    }
}
