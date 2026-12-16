package cz.carbol.gnssmonitor

import android.Manifest
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Shapes
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.round
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.io.File
import org.json.JSONArray
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

class MainActivity : ComponentActivity() {
    private val viewModel: GnssViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GnssMonitorApp(viewModel) }
        if (savedInstanceState == null) UpdateChecker.check(this, false)
    }

    override fun onStart() {
        super.onStart()
        if (viewModel.hasPermission()) viewModel.start()
    }

    override fun onStop() {
        viewModel.stop()
        super.onStop()
    }
}

private enum class AppLanguage { CZ, SK, EN, PL, DE, FR, ES, IT }
private enum class AppTheme { LIGHT, DARK }
private enum class UnitSystem { METRIC, IMPERIAL, NAUTICAL }
private enum class CoordinateFormat { DECIMAL, DMS, DDM }

private data class TrackPoint(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double?,
    val speedKmh: Float?,
    val time: Long
)

private enum class PositionDetail { MAIN, SATELLITES, DIAGNOSTICS }

private data class Airport(
    val code: String,
    val city: String,
    val country: String,
    val latitude: Double,
    val longitude: Double
) {
    val label: String get() = "$code – $city, $country"
}

private val worldAirports = listOf(
    Airport("AMS", "Amsterdam", "Netherlands", 52.3105, 4.7683),
    Airport("ATH", "Athens", "Greece", 37.9364, 23.9445),
    Airport("BCN", "Barcelona", "Spain", 41.2974, 2.0833),
    Airport("BEG", "Belgrade", "Serbia", 44.8184, 20.3091),
    Airport("BER", "Berlin", "Germany", 52.3667, 13.5033),
    Airport("BRU", "Brussels", "Belgium", 50.9010, 4.4844),
    Airport("BTS", "Bratislava", "Slovakia", 48.1702, 17.2127),
    Airport("BRQ", "Brno", "Czechia", 49.1513, 16.6944),
    Airport("BUD", "Budapest", "Hungary", 47.4369, 19.2556),
    Airport("CPH", "Copenhagen", "Denmark", 55.6180, 12.6508),
    Airport("DUB", "Dublin", "Ireland", 53.4213, -6.2701),
    Airport("DUS", "Düsseldorf", "Germany", 51.2895, 6.7668),
    Airport("EDI", "Edinburgh", "United Kingdom", 55.9500, -3.3725),
    Airport("FAO", "Faro", "Portugal", 37.0144, -7.9659),
    Airport("FCO", "Rome Fiumicino", "Italy", 41.8003, 12.2389),
    Airport("FRA", "Frankfurt", "Germany", 50.0379, 8.5622),
    Airport("GVA", "Geneva", "Switzerland", 46.2381, 6.1089),
    Airport("HAM", "Hamburg", "Germany", 53.6304, 9.9882),
    Airport("HEL", "Helsinki", "Finland", 60.3172, 24.9633),
    Airport("IST", "Istanbul", "Türkiye", 41.2753, 28.7519),
    Airport("KEF", "Reykjavík", "Iceland", 63.9850, -22.6056),
    Airport("KRK", "Kraków", "Poland", 50.0777, 19.7848),
    Airport("KTW", "Katowice", "Poland", 50.4743, 19.0800),
    Airport("KLV", "Karlovy Vary", "Czechia", 50.2030, 12.9150),
    Airport("LCA", "Larnaca", "Cyprus", 34.8751, 33.6249),
    Airport("LGW", "London Gatwick", "United Kingdom", 51.1537, -0.1821),
    Airport("LHR", "London Heathrow", "United Kingdom", 51.4700, -0.4543),
    Airport("LIS", "Lisbon", "Portugal", 38.7742, -9.1342),
    Airport("LJU", "Ljubljana", "Slovenia", 46.2237, 14.4576),
    Airport("MAD", "Madrid", "Spain", 40.4983, -3.5676),
    Airport("MAN", "Manchester", "United Kingdom", 53.3537, -2.2750),
    Airport("MUC", "Munich", "Germany", 48.3538, 11.7861),
    Airport("MXP", "Milan Malpensa", "Italy", 45.6306, 8.7281),
    Airport("NAP", "Naples", "Italy", 40.8860, 14.2908),
    Airport("NCE", "Nice", "France", 43.6653, 7.2150),
    Airport("OSL", "Oslo", "Norway", 60.1939, 11.1004),
    Airport("OSR", "Ostrava", "Czechia", 49.6963, 18.1111),
    Airport("OTP", "Bucharest", "Romania", 44.5711, 26.0850),
    Airport("PRG", "Prague", "Czechia", 50.1008, 14.2600),
    Airport("RIX", "Riga", "Latvia", 56.9236, 23.9711),
    Airport("PMI", "Palma de Mallorca", "Spain", 39.5517, 2.7388),
    Airport("SOF", "Sofia", "Bulgaria", 42.6952, 23.4062),
    Airport("SPU", "Split", "Croatia", 43.5389, 16.2980),
    Airport("STN", "London Stansted", "United Kingdom", 51.8850, 0.2350),
    Airport("STR", "Stuttgart", "Germany", 48.6899, 9.2219),
    Airport("TLL", "Tallinn", "Estonia", 59.4133, 24.8328),
    Airport("VCE", "Venice", "Italy", 45.5053, 12.3519),
    Airport("VIE", "Vienna", "Austria", 48.1103, 16.5697),
    Airport("VNO", "Vilnius", "Lithuania", 54.6341, 25.2858),
    Airport("WAW", "Warsaw", "Poland", 52.1657, 20.9671),
    Airport("ZAG", "Zagreb", "Croatia", 45.7429, 16.0688),
    Airport("ZRH", "Zurich", "Switzerland", 47.4581, 8.5555),
    Airport("AYT", "Antalya", "Türkiye", 36.8987, 30.8005),
    Airport("ADB", "Izmir", "Türkiye", 38.2924, 27.1570),
    Airport("DLM", "Dalaman", "Türkiye", 36.7131, 28.7925),
    Airport("BJV", "Bodrum", "Türkiye", 37.2506, 27.6643),
    Airport("SAW", "Istanbul Sabiha Gökçen", "Türkiye", 40.8986, 29.3092),
    Airport("ASR", "Kayseri", "Türkiye", 38.7704, 35.4954),
    Airport("GZP", "Alanya Gazipaşa", "Türkiye", 36.2992, 32.3006),
    Airport("SZF", "Samsun", "Türkiye", 41.2545, 36.5671),
    Airport("ESB", "Ankara", "Türkiye", 40.1281, 32.9951),
    Airport("PFO", "Paphos", "Cyprus", 34.7180, 32.4857),
    Airport("HER", "Heraklion", "Greece", 35.3397, 25.1803),
    Airport("RHO", "Rhodes", "Greece", 36.4054, 28.0862),
    Airport("CFU", "Corfu", "Greece", 39.6019, 19.9117),
    Airport("CHQ", "Chania", "Greece", 35.5317, 24.1497),
    Airport("SKG", "Thessaloniki", "Greece", 40.5197, 22.9709),
    Airport("KGS", "Kos", "Greece", 36.7933, 27.0917),
    Airport("ZTH", "Zakynthos", "Greece", 37.7509, 20.8843),
    Airport("JTR", "Santorini", "Greece", 36.3992, 25.4793),
    Airport("TIA", "Tirana", "Albania", 41.4147, 19.7206),
    Airport("PRN", "Pristina", "Kosovo", 42.5728, 21.0358),
    Airport("SKP", "Skopje", "North Macedonia", 41.9616, 21.6214),
    Airport("TIV", "Tivat", "Montenegro", 42.4047, 18.7233),
    Airport("DBV", "Dubrovnik", "Croatia", 42.5614, 18.2682),
    Airport("PUY", "Pula", "Croatia", 44.8935, 13.9222),
    Airport("ZAD", "Zadar", "Croatia", 44.1083, 15.3467),
    Airport("BZO", "Bolzano", "Italy", 46.4602, 11.3264),
    Airport("BGY", "Milan Bergamo", "Italy", 45.6739, 9.7042),
    Airport("LIN", "Milan Linate", "Italy", 45.4451, 9.2767),
    Airport("CIA", "Rome Ciampino", "Italy", 41.7994, 12.5949),
    Airport("PSA", "Pisa", "Italy", 43.6839, 10.3927),
    Airport("BLQ", "Bologna", "Italy", 44.5354, 11.2887),
    Airport("BRI", "Bari", "Italy", 41.1389, 16.7606),
    Airport("CTA", "Catania", "Italy", 37.4668, 15.0664),
    Airport("PMO", "Palermo", "Italy", 38.1759, 13.0910),
    Airport("CAG", "Cagliari", "Italy", 39.2515, 9.0543),
    Airport("NUE", "Nuremberg", "Germany", 49.4987, 11.0781),
    Airport("LEJ", "Leipzig/Halle", "Germany", 51.4239, 12.2364),
    Airport("CGN", "Cologne Bonn", "Germany", 50.8659, 7.1427),
    Airport("BRE", "Bremen", "Germany", 53.0475, 8.7867),
    Airport("DRS", "Dresden", "Germany", 51.1328, 13.7672),
    Airport("FMM", "Memmingen", "Germany", 47.9888, 10.2395),
    Airport("SXF", "Berlin Schönefeld (historic)", "Germany", 52.3800, 13.5225),
    Airport("EIN", "Eindhoven", "Netherlands", 51.4501, 5.3745),
    Airport("RTM", "Rotterdam", "Netherlands", 51.9569, 4.4372),
    Airport("CRL", "Brussels Charleroi", "Belgium", 50.4592, 4.4538),
    Airport("GDN", "Gdańsk", "Poland", 54.3776, 18.4662),
    Airport("WRO", "Wrocław", "Poland", 51.1027, 16.8858),
    Airport("POZ", "Poznań", "Poland", 52.4210, 16.8263),
    Airport("RZE", "Rzeszów", "Poland", 50.1099, 22.0190),
    Airport("SZZ", "Szczecin", "Poland", 53.5847, 14.9022),
    Airport("LUZ", "Lublin", "Poland", 51.2403, 22.7136),
    Airport("KSC", "Košice", "Slovakia", 48.6631, 21.2411),
    Airport("TAT", "Poprad-Tatry", "Slovakia", 49.0736, 20.2411),
    Airport("PED", "Pardubice", "Czechia", 50.0134, 15.7386),
    Airport("VOD", "České Budějovice", "Czechia", 48.9464, 14.4275),
    Airport("INN", "Innsbruck", "Austria", 47.2602, 11.3439),
    Airport("SZG", "Salzburg", "Austria", 47.7933, 13.0043),
    Airport("GRZ", "Graz", "Austria", 46.9911, 15.4396),
    Airport("LNZ", "Linz", "Austria", 48.2332, 14.1875),
    Airport("BVA", "Paris Beauvais", "France", 49.4544, 2.1128),
    Airport("ORY", "Paris Orly", "France", 48.7262, 2.3652),
    Airport("CDG", "Paris Charles de Gaulle", "France", 49.0097, 2.5479),
    Airport("MRS", "Marseille", "France", 43.4393, 5.2214),
    Airport("LYS", "Lyon", "France", 45.7256, 5.0811),
    Airport("TLS", "Toulouse", "France", 43.6293, 1.3638),
    Airport("BOD", "Bordeaux", "France", 44.8283, -0.7156),
    Airport("NTE", "Nantes", "France", 47.1532, -1.6107),
    Airport("MPL", "Montpellier", "France", 43.5762, 3.9630),
    Airport("ALC", "Alicante", "Spain", 38.2822, -0.5582),
    Airport("AGP", "Málaga", "Spain", 36.6749, -4.4991),
    Airport("VLC", "Valencia", "Spain", 39.4893, -0.4816),
    Airport("SVQ", "Seville", "Spain", 37.4180, -5.8931),
    Airport("BIO", "Bilbao", "Spain", 43.3011, -2.9106),
    Airport("IBZ", "Ibiza", "Spain", 38.8729, 1.3731),
    Airport("TFS", "Tenerife South", "Spain", 28.0445, -16.5725),
    Airport("LPA", "Gran Canaria", "Spain", 27.9319, -15.3866),
    Airport("ACE", "Lanzarote", "Spain", 28.9455, -13.6052),
    Airport("FUE", "Fuerteventura", "Spain", 28.4527, -13.8638),
    Airport("OPO", "Porto", "Portugal", 41.2481, -8.6814),
    Airport("FNC", "Madeira", "Portugal", 32.6979, -16.7745),
    Airport("LTN", "London Luton", "United Kingdom", 51.8747, -0.3683),
    Airport("SEN", "London Southend", "United Kingdom", 51.5714, 0.6956),
    Airport("BHX", "Birmingham", "United Kingdom", 52.4539, -1.7480),
    Airport("BRS", "Bristol", "United Kingdom", 51.3827, -2.7191),
    Airport("LPL", "Liverpool", "United Kingdom", 53.3336, -2.8497),
    Airport("GLA", "Glasgow", "United Kingdom", 55.8719, -4.4331),
    Airport("NCL", "Newcastle", "United Kingdom", 55.0375, -1.6917),
    Airport("BFS", "Belfast International", "United Kingdom", 54.6575, -6.2158),
    Airport("ORK", "Cork", "Ireland", 51.8413, -8.4911),
    Airport("SNN", "Shannon", "Ireland", 52.7020, -8.9248),
    Airport("BLL", "Billund", "Denmark", 55.7403, 9.1518),
    Airport("AAL", "Aalborg", "Denmark", 57.0928, 9.8492),
    Airport("GOT", "Gothenburg", "Sweden", 57.6628, 12.2798),
    Airport("ARN", "Stockholm Arlanda", "Sweden", 59.6519, 17.9186),
    Airport("NYO", "Stockholm Skavsta", "Sweden", 58.7886, 16.9122),
    Airport("MMX", "Malmö", "Sweden", 55.5363, 13.3762),
    Airport("BGO", "Bergen", "Norway", 60.2934, 5.2181),
    Airport("TRD", "Trondheim", "Norway", 63.4578, 10.9240),
    Airport("SVG", "Stavanger", "Norway", 58.8768, 5.6378),
    Airport("TOS", "Tromsø", "Norway", 69.6833, 18.9189),
    Airport("TKU", "Turku", "Finland", 60.5141, 22.2628),
    Airport("TMP", "Tampere", "Finland", 61.4141, 23.6044),
    Airport("RVN", "Rovaniemi", "Finland", 66.5648, 25.8304),
    Airport("KUN", "Kaunas", "Lithuania", 54.9639, 24.0848),
    Airport("PLQ", "Palanga", "Lithuania", 55.9732, 21.0939),
    Airport("KUT", "Kutaisi", "Georgia", 42.1767, 42.4826),
    Airport("TBS", "Tbilisi", "Georgia", 41.6692, 44.9547),
    Airport("EVN", "Yerevan", "Armenia", 40.1473, 44.3959),

    // Asia – major international airports
    Airport("DXB", "Dubai", "United Arab Emirates", 25.2532, 55.3657),
    Airport("AUH", "Abu Dhabi", "United Arab Emirates", 24.4330, 54.6511),
    Airport("DOH", "Doha", "Qatar", 25.2731, 51.6081),
    Airport("JED", "Jeddah", "Saudi Arabia", 21.6796, 39.1565),
    Airport("RUH", "Riyadh", "Saudi Arabia", 24.9576, 46.6988),
    Airport("TLV", "Tel Aviv", "Israel", 32.0005, 34.8708),
    Airport("AMM", "Amman", "Jordan", 31.7226, 35.9932),
    Airport("KWI", "Kuwait City", "Kuwait", 29.2266, 47.9689),
    Airport("BAH", "Manama", "Bahrain", 26.2708, 50.6336),
    Airport("MCT", "Muscat", "Oman", 23.5933, 58.2844),
    Airport("DEL", "Delhi", "India", 28.5562, 77.1000),
    Airport("BOM", "Mumbai", "India", 19.0896, 72.8656),
    Airport("BLR", "Bengaluru", "India", 13.1986, 77.7066),
    Airport("SIN", "Singapore", "Singapore", 1.3644, 103.9915),
    Airport("BKK", "Bangkok Suvarnabhumi", "Thailand", 13.6900, 100.7501),
    Airport("HKT", "Phuket", "Thailand", 8.1132, 98.3169),
    Airport("KUL", "Kuala Lumpur", "Malaysia", 2.7456, 101.7072),
    Airport("CGK", "Jakarta", "Indonesia", -6.1256, 106.6559),
    Airport("DPS", "Bali Denpasar", "Indonesia", -8.7482, 115.1672),
    Airport("HND", "Tokyo Haneda", "Japan", 35.5494, 139.7798),
    Airport("NRT", "Tokyo Narita", "Japan", 35.7720, 140.3929),
    Airport("KIX", "Osaka Kansai", "Japan", 34.4347, 135.2440),
    Airport("ICN", "Seoul Incheon", "South Korea", 37.4602, 126.4407),
    Airport("PEK", "Beijing Capital", "China", 40.0799, 116.6031),
    Airport("PVG", "Shanghai Pudong", "China", 31.1443, 121.8083),
    Airport("CAN", "Guangzhou", "China", 23.3924, 113.2988),
    Airport("HKG", "Hong Kong", "Hong Kong", 22.3080, 113.9185),
    Airport("TPE", "Taipei Taoyuan", "Taiwan", 25.0777, 121.2328),
    Airport("MNL", "Manila", "Philippines", 14.5086, 121.0198),
    Airport("SGN", "Ho Chi Minh City", "Vietnam", 10.8188, 106.6519),
    Airport("HAN", "Hanoi", "Vietnam", 21.2212, 105.8072),
    Airport("CMB", "Colombo", "Sri Lanka", 7.1808, 79.8841),
    Airport("KTM", "Kathmandu", "Nepal", 27.6966, 85.3591),
    Airport("KHI", "Karachi", "Pakistan", 24.9065, 67.1608),
    Airport("ISB", "Islamabad", "Pakistan", 33.5490, 72.8257),
    Airport("DAC", "Dhaka", "Bangladesh", 23.8433, 90.3978),
    Airport("ALA", "Almaty", "Kazakhstan", 43.3521, 77.0405),
    Airport("NQZ", "Astana", "Kazakhstan", 51.0222, 71.4669),
    Airport("TAS", "Tashkent", "Uzbekistan", 41.2579, 69.2812),

    // Africa – major international airports
    Airport("CAI", "Cairo", "Egypt", 30.1219, 31.4056),
    Airport("HRG", "Hurghada", "Egypt", 27.1783, 33.7994),
    Airport("SSH", "Sharm El Sheikh", "Egypt", 27.9773, 34.3950),
    Airport("CMN", "Casablanca", "Morocco", 33.3675, -7.58997),
    Airport("RAK", "Marrakesh", "Morocco", 31.6069, -8.0363),
    Airport("ALG", "Algiers", "Algeria", 36.6910, 3.2154),
    Airport("TUN", "Tunis", "Tunisia", 36.8510, 10.2272),
    Airport("DJE", "Djerba", "Tunisia", 33.8750, 10.7755),
    Airport("ADD", "Addis Ababa", "Ethiopia", 8.9779, 38.7993),
    Airport("NBO", "Nairobi", "Kenya", -1.3192, 36.9278),
    Airport("JNB", "Johannesburg", "South Africa", -26.1337, 28.2420),
    Airport("CPT", "Cape Town", "South Africa", -33.9697, 18.5972),
    Airport("DUR", "Durban", "South Africa", -29.6144, 31.1197),
    Airport("LOS", "Lagos", "Nigeria", 6.5774, 3.3212),
    Airport("ACC", "Accra", "Ghana", 5.6052, -0.1668),
    Airport("DAR", "Dar es Salaam", "Tanzania", -6.8781, 39.2026),
    Airport("ZNZ", "Zanzibar", "Tanzania", -6.2220, 39.2249),
    Airport("MRU", "Mauritius", "Mauritius", -20.4302, 57.6836),
    Airport("SEZ", "Mahé", "Seychelles", -4.6743, 55.5218),
    Airport("DSS", "Dakar", "Senegal", 14.6700, -17.0733)
).sortedBy { it.code }

private val plTranslations = mapOf(
    "Position" to "Pozycja", "Sky" to "Niebo", "Map" to "Mapa", "Settings" to "Ustawienia",
    "Current position" to "Aktualna pozycja", "Live data from the phone GNSS receiver" to "Dane na żywo z odbiornika GNSS telefonu",
    "SPEED" to "PRĘDKOŚĆ", "ALTITUDE" to "WYSOKOŚĆ", "SATELLITES" to "SATELITY", "ACCURACY/DIAGNOSTICS" to "DOKŁADNOŚĆ/DIAGNOSTYKA",
    "Latitude" to "Szerokość geograficzna", "Longitude" to "Długość geograficzna", "Share location" to "Udostępnij pozycję",
    "Satellites" to "Satelity", "Accuracy / diagnostics" to "Dokładność / diagnostyka", "Language" to "Język",
    "Appearance" to "Wygląd", "Light" to "Jasny", "Dark" to "Ciemny", "Feedback" to "Opinia", "About" to "O aplikacji",
    "Tap a section to expand it" to "Dotknij sekcji, aby ją rozwinąć", "Diagnostics" to "Diagnostyka",
    "Distance" to "Odległość", "3D globe" to "Globus 3D", "Visible" to "Widoczne", "Used" to "Użyte",
    "Precise time" to "Dokładny czas", "Local" to "Lokalny", "Nautical" to "Nautyczny", "Compass" to "Kompas", "Fixed view" to "Widok stały"
)
private val deTranslations = mapOf(
    "Position" to "Position", "Sky" to "Himmel", "Map" to "Karte", "Settings" to "Einstellungen",
    "Current position" to "Aktuelle Position", "Live data from the phone GNSS receiver" to "Live-Daten vom GNSS-Empfänger des Telefons",
    "SPEED" to "GESCHWINDIGKEIT", "ALTITUDE" to "HÖHE", "SATELLITES" to "SATELLITEN", "ACCURACY/DIAGNOSTICS" to "GENAUIGKEIT/DIAGNOSE",
    "Latitude" to "Breitengrad", "Longitude" to "Längengrad", "Share location" to "Position teilen",
    "Satellites" to "Satelliten", "Accuracy / diagnostics" to "Genauigkeit / Diagnose", "Language" to "Sprache",
    "Appearance" to "Darstellung", "Light" to "Hell", "Dark" to "Dunkel", "Feedback" to "Feedback", "About" to "Über die App",
    "Tap a section to expand it" to "Tippen Sie auf einen Abschnitt zum Öffnen", "Diagnostics" to "Diagnose",
    "Distance" to "Entfernung", "3D globe" to "3D-Globus", "Visible" to "Sichtbar", "Used" to "Verwendet",
    "Precise time" to "Genaue Zeit", "Local" to "Lokal", "Nautical" to "Nautisch", "Compass" to "Kompass", "Fixed view" to "Feste Ansicht"
)
private val frTranslations = mapOf(
    "Position" to "Position", "Sky" to "Ciel", "Map" to "Carte", "Settings" to "Réglages",
    "Current position" to "Position actuelle", "Live data from the phone GNSS receiver" to "Données en direct du récepteur GNSS du téléphone",
    "SPEED" to "VITESSE", "ALTITUDE" to "ALTITUDE", "SATELLITES" to "SATELLITES", "ACCURACY/DIAGNOSTICS" to "PRÉCISION/DIAGNOSTIC",
    "Latitude" to "Latitude", "Longitude" to "Longitude", "Share location" to "Partager la position",
    "Satellites" to "Satellites", "Accuracy / diagnostics" to "Précision / diagnostic", "Language" to "Langue",
    "Appearance" to "Apparence", "Light" to "Clair", "Dark" to "Sombre", "Feedback" to "Avis", "About" to "À propos",
    "Tap a section to expand it" to "Touchez une section pour la développer", "Diagnostics" to "Diagnostic",
    "Distance" to "Distance", "3D globe" to "Globe 3D", "Visible" to "Visibles", "Used" to "Utilisés",
    "Precise time" to "Heure précise", "Local" to "Locale", "Nautical" to "Nautique", "Compass" to "Boussole", "Fixed view" to "Vue fixe"
)
private val esTranslations = mapOf(
    "Position" to "Posición", "Sky" to "Cielo", "Map" to "Mapa", "Settings" to "Ajustes",
    "Current position" to "Posición actual", "Live data from the phone GNSS receiver" to "Datos en vivo del receptor GNSS del teléfono",
    "SPEED" to "VELOCIDAD", "ALTITUDE" to "ALTITUD", "SATELLITES" to "SATÉLITES", "ACCURACY/DIAGNOSTICS" to "PRECISIÓN/DIAGNÓSTICO",
    "Latitude" to "Latitud", "Longitude" to "Longitud", "Share location" to "Compartir posición",
    "Satellites" to "Satélites", "Accuracy / diagnostics" to "Precisión / diagnóstico", "Language" to "Idioma",
    "Appearance" to "Apariencia", "Light" to "Claro", "Dark" to "Oscuro", "Feedback" to "Comentarios", "About" to "Acerca de",
    "Tap a section to expand it" to "Toca una sección para desplegarla", "Diagnostics" to "Diagnóstico",
    "Distance" to "Distancia", "3D globe" to "Globo 3D", "Visible" to "Visibles", "Used" to "Usados",
    "Precise time" to "Hora precisa", "Local" to "Local", "Nautical" to "Náutica", "Compass" to "Brújula", "Fixed view" to "Vista fija"
)

private val skTranslations = mapOf(
    "Position" to "Poloha", "Sky" to "Obloha", "Map" to "Mapa", "Settings" to "Nastavenia",
    "Current position" to "Aktuálna poloha", "Live data from the phone GNSS receiver" to "Živé údaje z GNSS prijímača telefónu",
    "SPEED" to "RÝCHLOSŤ", "ALTITUDE" to "VÝŠKA", "SATELLITES" to "SATELITY", "ACCURACY/DIAGNOSTICS" to "PRESNOSŤ/DIAGNOSTIKA",
    "Latitude" to "Zemepisná šírka", "Longitude" to "Zemepisná dĺžka", "Share location" to "Zdieľať polohu",
    "Satellites" to "Satelity", "Accuracy / diagnostics" to "Presnosť / diagnostika", "Language" to "Jazyk",
    "Appearance" to "Vzhľad", "Light" to "Svetlý", "Dark" to "Tmavý", "Feedback" to "Spätná väzba", "About" to "O aplikácii",
    "Tap a section to expand it" to "Ťuknutím rozbaľte požadovanú sekciu", "Diagnostics" to "Diagnostika",
    "Distance" to "Vzdialenosť", "3D globe" to "3D zemeguľa", "Visible" to "Viditeľné", "Used" to "Použité",
    "Precise time" to "Presný čas", "Local" to "Miestny", "Nautical" to "Námorný", "Compass" to "Kompas", "Fixed view" to "Pevný pohľad",
    "Units & format" to "Jednotky a formát", "Unit system" to "Systém jednotiek", "Coordinate format" to "Formát súradníc",
    "Metric" to "Metrické", "Imperial" to "Imperiálne", "Nautical units" to "Námorné", "Decimal degrees" to "Desatinné stupne",
    "Degrees, minutes, seconds" to "Stupne, minúty, sekundy", "Degrees and decimal minutes" to "Stupne a desatinné minúty",
    "Support development" to "Podporte vývoj",
    "If GNSS Monitor is useful to you, you can support further development, database expansion and app maintenance with a voluntary contribution." to "Ak je pre vás GNSS Monitor užitočný, môžete dobrovoľným príspevkom podporiť ďalší vývoj, rozširovanie databáz a údržbu aplikácie."
)
private val itTranslations = mapOf(
    "Position" to "Posizione", "Sky" to "Cielo", "Map" to "Mappa", "Settings" to "Impostazioni",
    "Current position" to "Posizione attuale", "Live data from the phone GNSS receiver" to "Dati in tempo reale dal ricevitore GNSS del telefono",
    "SPEED" to "VELOCITÀ", "ALTITUDE" to "ALTITUDINE", "SATELLITES" to "SATELLITI", "ACCURACY/DIAGNOSTICS" to "PRECISIONE/DIAGNOSTICA",
    "Latitude" to "Latitudine", "Longitude" to "Longitudine", "Share location" to "Condividi posizione",
    "Satellites" to "Satelliti", "Accuracy / diagnostics" to "Precisione / diagnostica", "Language" to "Lingua",
    "Appearance" to "Aspetto", "Light" to "Chiaro", "Dark" to "Scuro", "Feedback" to "Feedback", "About" to "Informazioni",
    "Tap a section to expand it" to "Tocca una sezione per espanderla", "Diagnostics" to "Diagnostica",
    "Distance" to "Distanza", "3D globe" to "Globo 3D", "Visible" to "Visibili", "Used" to "Usati",
    "Precise time" to "Ora precisa", "Local" to "Locale", "Nautical" to "Nautica", "Compass" to "Bussola", "Fixed view" to "Vista fissa",
    "Units & format" to "Unità e formato", "Unit system" to "Sistema di unità", "Coordinate format" to "Formato coordinate",
    "Metric" to "Metrico", "Imperial" to "Imperiale", "Nautical units" to "Nautico", "Decimal degrees" to "Gradi decimali",
    "Degrees, minutes, seconds" to "Gradi, minuti, secondi", "Degrees and decimal minutes" to "Gradi e minuti decimali",
    "Support development" to "Sostieni lo sviluppo",
    "If GNSS Monitor is useful to you, you can support further development, database expansion and app maintenance with a voluntary contribution." to "Se GNSS Monitor ti è utile, puoi sostenere con un contributo volontario lo sviluppo futuro, l'ampliamento dei database e la manutenzione dell'app."
)

private val supplementalTranslations: Map<AppLanguage, Map<String, String>> = mapOf(
    AppLanguage.PL to mapOf(
        "Units & format" to "Jednostki i format", "Unit system" to "System jednostek", "Coordinate format" to "Format współrzędnych",
        "Metric" to "Metryczne", "Imperial" to "Imperialne", "Nautical units" to "Morskie", "Decimal degrees" to "Stopnie dziesiętne",
        "Degrees, minutes, seconds" to "Stopnie, minuty, sekundy", "Degrees and decimal minutes" to "Stopnie i minuty dziesiętne",
        "Support development" to "Wesprzyj rozwój",
        "If GNSS Monitor is useful to you, you can support further development, database expansion and app maintenance with a voluntary contribution." to "Jeśli GNSS Monitor jest dla Ciebie przydatny, możesz dobrowolnym datkiem wesprzeć dalszy rozwój, rozbudowę baz danych i utrzymanie aplikacji."
    ),
    AppLanguage.DE to mapOf(
        "Units & format" to "Einheiten & Format", "Unit system" to "Einheitensystem", "Coordinate format" to "Koordinatenformat",
        "Metric" to "Metrisch", "Imperial" to "Imperial", "Nautical units" to "Nautisch", "Decimal degrees" to "Dezimalgrad",
        "Degrees, minutes, seconds" to "Grad, Minuten, Sekunden", "Degrees and decimal minutes" to "Grad und Dezimalminuten",
        "Support development" to "Entwicklung unterstützen",
        "If GNSS Monitor is useful to you, you can support further development, database expansion and app maintenance with a voluntary contribution." to "Wenn GNSS Monitor für Sie nützlich ist, können Sie die Weiterentwicklung, den Ausbau der Datenbanken und die Pflege der App mit einem freiwilligen Beitrag unterstützen."
    ),
    AppLanguage.FR to mapOf(
        "Units & format" to "Unités et format", "Unit system" to "Système d’unités", "Coordinate format" to "Format des coordonnées",
        "Metric" to "Métrique", "Imperial" to "Impérial", "Nautical units" to "Nautique", "Decimal degrees" to "Degrés décimaux",
        "Degrees, minutes, seconds" to "Degrés, minutes, secondes", "Degrees and decimal minutes" to "Degrés et minutes décimales",
        "Support development" to "Soutenir le développement",
        "If GNSS Monitor is useful to you, you can support further development, database expansion and app maintenance with a voluntary contribution." to "Si GNSS Monitor vous est utile, vous pouvez soutenir volontairement son développement, l’extension des bases de données et la maintenance de l’application."
    ),
    AppLanguage.ES to mapOf(
        "Units & format" to "Unidades y formato", "Unit system" to "Sistema de unidades", "Coordinate format" to "Formato de coordenadas",
        "Metric" to "Métrico", "Imperial" to "Imperial", "Nautical units" to "Náutico", "Decimal degrees" to "Grados decimales",
        "Degrees, minutes, seconds" to "Grados, minutos y segundos", "Degrees and decimal minutes" to "Grados y minutos decimales",
        "Support development" to "Apoyar el desarrollo",
        "If GNSS Monitor is useful to you, you can support further development, database expansion and app maintenance with a voluntary contribution." to "Si GNSS Monitor te resulta útil, puedes apoyar voluntariamente su desarrollo, la ampliación de las bases de datos y el mantenimiento de la aplicación."
    ),
    AppLanguage.EN to mapOf(), AppLanguage.CZ to mapOf(), AppLanguage.SK to mapOf(), AppLanguage.IT to mapOf()
)

private fun t(lang: AppLanguage, cz: String, en: String): String {
    supplementalTranslations[lang]?.get(en)?.let { return it }
    return when (lang) {
        AppLanguage.CZ -> cz
        AppLanguage.SK -> skTranslations[en] ?: en
        AppLanguage.EN -> en
        AppLanguage.PL -> plTranslations[en] ?: en
        AppLanguage.DE -> deTranslations[en] ?: en
        AppLanguage.FR -> frTranslations[en] ?: en
        AppLanguage.ES -> esTranslations[en] ?: en
        AppLanguage.IT -> itTranslations[en] ?: en
    }
}

@Composable
fun GnssMonitorApp(vm: GnssViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gnss_monitor_settings", 0) }
    var language by rememberSaveable {
        mutableStateOf(runCatching { AppLanguage.valueOf(prefs.getString("language", "CZ") ?: "CZ") }.getOrDefault(AppLanguage.CZ))
    }
    var theme by rememberSaveable {
        mutableStateOf(runCatching { AppTheme.valueOf(prefs.getString("theme", "DARK") ?: "DARK") }.getOrDefault(AppTheme.LIGHT))
    }
    var unitSystem by rememberSaveable {
        mutableStateOf(runCatching { UnitSystem.valueOf(prefs.getString("unit_system", "METRIC") ?: "METRIC") }.getOrDefault(UnitSystem.METRIC))
    }
    var coordinateFormat by rememberSaveable {
        mutableStateOf(runCatching { CoordinateFormat.valueOf(prefs.getString("coordinate_format", "DECIMAL") ?: "DECIMAL") }.getOrDefault(CoordinateFormat.DECIMAL))
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var positionDetail by rememberSaveable { mutableStateOf(PositionDetail.MAIN) }
    var trackRecording by rememberSaveable { mutableStateOf(false) }
    var trackStartedAt by rememberSaveable { mutableStateOf<Long?>(null) }
    val trackPoints = remember { mutableStateListOf<TrackPoint>() }

    LaunchedEffect(state.position.timestamp, trackRecording) {
        if (!trackRecording) return@LaunchedEffect
        val p = state.position
        val lat = p.latitude ?: return@LaunchedEffect
        val lon = p.longitude ?: return@LaunchedEffect
        val ts = p.timestamp ?: System.currentTimeMillis()
        val last = trackPoints.lastOrNull()
        val shouldAdd = last == null || ts - last.time >= 1000L ||
            distanceMeters(last.latitude, last.longitude, lat, lon) >= 2.0
        if (shouldAdd) {
            trackPoints.add(TrackPoint(lat, lon, p.mslAltitudeMeters ?: p.altitudeMeters, p.speedKmh, ts))
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) vm.start() }

    LaunchedEffect(Unit) {
        if (vm.hasPermission()) vm.start() else permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    val colors = if (theme == AppTheme.DARK) {
        darkColorScheme(
            primary = Color(0xFF18E0DD),
            onPrimary = Color(0xFF001C20),
            primaryContainer = Color(0xFF073D4A),
            onPrimaryContainer = Color(0xFFB7FAF7),
            secondary = Color(0xFF62B7FF),
            secondaryContainer = Color(0xFF0B2D48),
            tertiary = Color(0xFF48E18B),
            background = Color(0xFF02111D),
            surface = Color(0xFF071C2B),
            surfaceVariant = Color(0xFF0B2637),
            surfaceContainer = Color(0xFF081F2E),
            surfaceContainerHigh = Color(0xFF0C2A3C),
            outline = Color(0xFF1E5268),
            outlineVariant = Color(0xFF153F53),
            onSurface = Color(0xFFF1F8FC),
            onSurfaceVariant = Color(0xFFA9C0D0)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF007C83),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD2F7F5),
            onPrimaryContainer = Color(0xFF00363A),
            secondary = Color(0xFF246A9A),
            secondaryContainer = Color(0xFFD8ECFF),
            tertiary = Color(0xFF087B49),
            background = Color(0xFFF3F9FC),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFE8F2F7),
            surfaceContainer = Color(0xFFF5FAFD),
            surfaceContainerHigh = Color(0xFFEAF4F8),
            outline = Color(0xFF8AA8B8),
            outlineVariant = Color(0xFFC6D8E1),
            onSurface = Color(0xFF102630),
            onSurfaceVariant = Color(0xFF536D7B)
        )
    }

    MaterialTheme(
        colorScheme = colors,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(15.dp),
            large = RoundedCornerShape(18.dp),
            extraLarge = RoundedCornerShape(22.dp)
        )
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = { AppHeader(state, language, theme) },
            bottomBar = {
                NavigationBar(
                    containerColor = if (theme == AppTheme.DARK) Color(0xFF031522) else MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    val labels = listOf(
                        t(language, "Poloha", "Position"),
                        t(language, "Obloha", "Sky"),
                        t(language, "Mapa", "Map"),
                        t(language, "Nastavení", "Settings")
                    )
                    val icons = listOf("◎", "✦", "⌖", "⚙")
                    labels.forEachIndexed { index, title ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index; if (index == 0) positionDetail = PositionDetail.MAIN },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            icon = { Text(icons[index], fontSize = 19.sp, fontWeight = FontWeight.Bold) },
                            label = { Text(title, fontSize = 11.sp, maxLines = 1, fontWeight = if (tab == index) FontWeight.Bold else FontWeight.Medium) }
                        )
                    }
                }
            }
        ) { padding ->
            Box(
                Modifier.padding(padding).fillMaxSize().background(MaterialTheme.colorScheme.background)
            ) {
                when (tab) {
                    0 -> when (positionDetail) {
                        PositionDetail.MAIN -> PositionScreen(
                            state = state,
                            lang = language,
                            unitSystem = unitSystem,
                            coordinateFormat = coordinateFormat,
                            trackRecording = trackRecording,
                            trackPoints = trackPoints,
                            trackStartedAt = trackStartedAt,
                            onSatellites = { positionDetail = PositionDetail.SATELLITES },
                            onDiagnostics = { positionDetail = PositionDetail.DIAGNOSTICS },
                            onToggleTrack = {
                                if (!trackRecording) {
                                    trackPoints.clear()
                                    trackStartedAt = System.currentTimeMillis()
                                    trackRecording = true
                                } else {
                                    trackRecording = false
                                }
                            }
                        )
                        PositionDetail.SATELLITES -> PositionSubPage(t(language, "Satelity", "Satellites"), language, { positionDetail = PositionDetail.MAIN }) { SatellitesScreen(state, language) }
                        PositionDetail.DIAGNOSTICS -> PositionSubPage(t(language, "Přesnost / diagnostika", "Accuracy / diagnostics"), language, { positionDetail = PositionDetail.MAIN }) { DiagnosticsScreen(state, language, unitSystem, trackRecording, trackPoints, trackStartedAt) }
                    }
                    1 -> SkyScreen(state, language, unitSystem, theme)
                    2 -> MapScreen(state, language, trackPoints)
                    3 -> SettingsScreen(
                        language = language,
                        theme = theme,
                        unitSystem = unitSystem,
                        coordinateFormat = coordinateFormat,
                        onLanguageChange = {
                            language = it
                            prefs.edit().putString("language", it.name).apply()
                        },
                        onThemeChange = {
                            theme = it
                            prefs.edit().putString("theme", it.name).apply()
                        },
                        onUnitSystemChange = {
                            unitSystem = it
                            prefs.edit().putString("unit_system", it.name).apply()
                        },
                        onCoordinateFormatChange = {
                            coordinateFormat = it
                            prefs.edit().putString("coordinate_format", it.name).apply()
                        }
                    )
                }
                state.error?.let {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppHeader(state: GnssUiState, lang: AppLanguage, theme: AppTheme) {
    val headerFixColor = when {
        state.usedCount < 4 || state.position.latitude == null || state.position.longitude == null -> Color(0xFFFF4D5A)
        (state.position.accuracyMeters ?: Float.MAX_VALUE) > 20f -> Color(0xFFFFB52E)
        else -> Color(0xFF45E58B)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    colors = listOf(Color(0xFF0A8A78), Color(0xFF1688A9), Color(0xFF2379B8))
                )
            )
    ) {
        Row(
            Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.app_icon),
                contentDescription = "GNSS Monitor",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(34.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("GNSS Monitor", fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Color.White)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).background(headerFixColor, CircleShape))
                    Text(
                        "FIX ${state.usedCount} / ${state.visibleCount} SAT",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = if (state.gnssRunning) 0.18f else 0.12f)
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(Modifier.size(7.dp).background(if (state.gnssRunning) Color(0xFF45E58B) else MaterialTheme.colorScheme.onSurfaceVariant, CircleShape))
                    Text("GNSS", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PositionScreen(
    state: GnssUiState,
    lang: AppLanguage,
    unitSystem: UnitSystem,
    coordinateFormat: CoordinateFormat,
    trackRecording: Boolean,
    trackPoints: List<TrackPoint>,
    trackStartedAt: Long?,
    onSatellites: () -> Unit,
    onDiagnostics: () -> Unit,
    onToggleTrack: () -> Unit
) {
    val p = state.position
    val context = LocalContext.current
    val exportGpxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                    writer.write(buildGpx(trackPoints))
                }
            }
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 18.dp)
    ) {
        item {
            Column {
                Text(t(lang, "Aktuální poloha", "Current position"), fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    t(lang, "Živá data z GNSS přijímače telefonu", "Live data from the phone GNSS receiver"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpeedMetricCard(p.speedKmh, t(lang, "RYCHLOST", "SPEED"), unitSystem, Modifier.weight(1f))
                MetricCard(
                    t(lang, "VÝŠKA", "ALTITUDE"),
                    p.mslAltitudeMeters?.let { formatAltitude(it, unitSystem) }
                        ?: p.altitudeMeters?.let { formatAltitude(it, unitSystem) + "*" } ?: "—",
                    Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(t(lang, "SATELITY", "SATELLITES"), "${state.usedCount} / ${state.visibleCount}", Modifier.weight(1f), onClick = onSatellites, highlighted = true)
                MetricCard(t(lang, "PŘESNOST/DIAGNOSTIKA", "ACCURACY/DIAGNOSTICS"), p.accuracyMeters?.let { "± ${formatLengthMeters(it.toDouble(), unitSystem)}" } ?: "—", Modifier.weight(1f), onClick = onDiagnostics, highlighted = true)
            }
        }
        item {
            PrecisionTimeCard(longitude = p.longitude, lang = lang)
        }
        item { InfoCard(t(lang, "Zeměpisná šířka", "Latitude"), p.latitude?.let { formatCoordinate(it, true, coordinateFormat) } ?: "—") }
        item { InfoCard(t(lang, "Zeměpisná délka", "Longitude"), p.longitude?.let { formatCoordinate(it, false, coordinateFormat) } ?: "—") }
        item {
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = p.latitude != null && p.longitude != null,
                onClick = {
                    val lat = p.latitude ?: return@Button
                    val lon = p.longitude ?: return@Button
                    val mapsUrl = "https://maps.google.com/?q=$lat,$lon"
                    val shareText = t(
                        lang,
                        "Moje poloha: $lat, $lon\n$mapsUrl",
                        "My location: $lat, $lon\n$mapsUrl"
                    )
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "GNSS Monitor")
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    context.startActivity(Intent.createChooser(intent, t(lang, "Sdílet polohu", "Share location")))
                }
            ) { Text(t(lang, "Sdílet polohu", "Share location")) }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t(lang, "Záznam trasy", "Track recording"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                if (trackRecording) t(lang, "Probíhá záznam GNSS bodů", "Recording GNSS points")
                                else t(lang, "Offline záznam polohy do GPX", "Offline position log to GPX"),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = if (trackRecording) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                if (trackRecording) "REC" else "GPX",
                                Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                    }
                    val distanceKm = trackDistanceMeters(trackPoints) / 1000.0
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniMetric(t(lang, "Body", "Points"), trackPoints.size.toString(), Modifier.weight(1f))
                        MiniMetric(t(lang, "Vzdálenost", "Distance"), formatDistanceKm(distanceKm, unitSystem, 2), Modifier.weight(1f))
                        MiniMetric(
                            t(lang, "Čas", "Time"),
                            formatDuration((trackPoints.lastOrNull()?.time ?: System.currentTimeMillis()) - (trackStartedAt ?: System.currentTimeMillis())),
                            Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = onToggleTrack,
                        modifier = Modifier.fillMaxWidth(),
                        colors = if (trackRecording) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors()
                    ) {
                        Text(if (trackRecording) t(lang, "Zastavit záznam", "Stop recording") else t(lang, "Spustit záznam trasy", "Start track recording"))
                    }
                    OutlinedButton(
                        onClick = { exportGpxLauncher.launch("GNSS_Monitor_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.gpx") },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = trackPoints.size >= 2
                    ) { Text(t(lang, "Exportovat GPX", "Export GPX")) }
                }
            }
        }
        item { InfoCard(t(lang, "Směr pohybu", "Bearing"), p.bearingDeg?.let { "%.1f°".format(it) } ?: "—") }
        item { InfoCard(t(lang, "První fix", "First fix"), state.firstFixMs?.let { "$it ms" } ?: "—") }
        item {
            Text(
                t(
                    lang,
                    "* Pokud telefon neposkytuje MSL výšku, je zobrazena GNSS výška nad referenčním elipsoidem WGS84.",
                    "* If the phone does not provide MSL altitude, GNSS altitude above the WGS84 reference ellipsoid is shown."
                ),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SpeedMetricCard(speedKmh: Float?, label: String, unitSystem: UnitSystem, modifier: Modifier = Modifier) {
    Card(
        modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)) {
                    Text("↗", Modifier.padding(horizontal = 7.dp, vertical = 3.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Text(speedKmh?.let { formatSpeed(it, unitSystem) } ?: "—", fontSize = 27.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            if (speedKmh != null) {
                Spacer(Modifier.height(3.dp))
                Text(speedSecondary(speedKmh, unitSystem), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    highlighted: Boolean = false
) {
    Card(
        modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            1.dp,
            if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(Modifier.padding(17.dp)) {
            Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, maxLines = 2)
            Spacer(Modifier.height(8.dp))
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = if (highlighted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun InfoCard(label: String, value: String) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontWeight = FontWeight.Bold)
        }
    }
}

private enum class SatelliteSort { TYPE, SIGNAL }

private fun formatClock(timeMillis: Long, timeZone: TimeZone): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).apply { this.timeZone = timeZone }.format(Date(timeMillis))

private fun formatDate(timeMillis: Long, timeZone: TimeZone): String =
    SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).apply { this.timeZone = timeZone }.format(Date(timeMillis))

@Composable
private fun PrecisionTimeCard(longitude: Double?, lang: AppLanguage) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(250)
        }
    }
    val utc = remember { TimeZone.getTimeZone("UTC") }
    val local = TimeZone.getDefault()
    val nauticalOffset = longitude?.takeIf { it.isFinite() }?.let {
        round(it / 15.0).toInt().coerceIn(-12, 12)
    }
    val nautical = nauticalOffset?.let { TimeZone.getTimeZone("GMT${if (it >= 0) "+" else ""}$it") }

    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t(lang, "Přesný čas", "Precise time"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(formatDate(nowMillis, local), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("UTC", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                TimeMetric(
                    t(lang, "Místní", "Local"),
                    formatClock(nowMillis, local),
                    Modifier.weight(1f)
                )
                TimeMetric("UTC", formatClock(nowMillis, utc), Modifier.weight(1f))
                TimeMetric(
                    t(lang, "Námořní", "Nautical"),
                    nautical?.let { formatClock(nowMillis, it) } ?: "—",
                    Modifier.weight(1f),
                    nauticalOffset?.let { "UTC${if (it >= 0) "+" else ""}$it" }
                )
            }
        }
    }
}

@Composable
private fun TimeMetric(label: String, value: String, modifier: Modifier = Modifier, note: String? = null) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f), shape = RoundedCornerShape(10.dp)) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (note != null) Text(note, fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SatellitesScreen(state: GnssUiState, lang: AppLanguage) {
    var sort by rememberSaveable { mutableStateOf(SatelliteSort.TYPE) }
    val sortedSatellites = remember(state.satellites, sort) {
        when (sort) {
            SatelliteSort.TYPE -> state.satellites.sortedWith(
                compareBy<SatelliteInfo> { constellationOrder(it.constellation) }.thenByDescending { it.cn0DbHz }.thenBy { it.svid }
            )
            SatelliteSort.SIGNAL -> state.satellites.sortedWith(
                compareByDescending<SatelliteInfo> { it.cn0DbHz }.thenBy { constellationOrder(it.constellation) }.thenBy { it.svid }
            )
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
            Text(t(lang, "Satelity", "Satellites"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                t(lang, "Síla signálu a družice použité ve FIXu", "Signal strength and satellites used in the FIX"),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = sort == SatelliteSort.TYPE,
                onClick = { sort = SatelliteSort.TYPE },
                label = { Text(t(lang, "Podle druhu", "By type")) },
                leadingIcon = { Text("◫") }
            )
            FilterChip(
                selected = sort == SatelliteSort.SIGNAL,
                onClick = { sort = SatelliteSort.SIGNAL },
                label = { Text(t(lang, "Podle síly", "By signal")) },
                leadingIcon = { Text("▥") }
            )
        }
        if (sort == SatelliteSort.TYPE && sortedSatellites.isNotEmpty()) ConstellationSummary(sortedSatellites)
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            itemsIndexed(sortedSatellites) { index, sat ->
                val showHeader = sort == SatelliteSort.TYPE && (index == 0 || sortedSatellites[index - 1].constellation != sat.constellation)
                if (showHeader) {
                    Text(
                        sat.constellation,
                        color = constellationColor(sat.constellation),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = if (index == 0) 2.dp else 8.dp, bottom = 2.dp)
                    )
                }
                SatelliteCard(sat, lang)
            }
        }
    }
}

@Composable
private fun ConstellationSummary(sats: List<SatelliteInfo>) {
    val groups = sats.groupBy { it.constellation }.toList().sortedBy { constellationOrder(it.first) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        groups.take(4).forEach { (name, list) ->
            Surface(color = constellationColor(name).copy(alpha = 0.10f), shape = RoundedCornerShape(10.dp)) {
                Text("$name ${list.size}", Modifier.padding(horizontal = 8.dp, vertical = 5.dp), fontSize = 11.sp, color = constellationColor(name), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SatelliteCard(sat: SatelliteInfo, lang: AppLanguage) {
    val accent = constellationColor(sat.constellation)
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Surface(color = constellationColor(sat.constellation), shape = RoundedCornerShape(50)) { Box(Modifier.size(9.dp)) }
                    Text("${sat.constellation} ${sat.svid}", fontWeight = FontWeight.Bold)
                }
                Text(
                    if (sat.usedInFix) "FIX" else t(lang, "VIDITELNÁ", "VISIBLE"),
                    color = if (sat.usedInFix) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (if (sat.cn0DbHz.isFinite()) sat.cn0DbHz / 60f else 0f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = accent
            )
            Spacer(Modifier.height(6.dp))
            Text(
                t(
                    lang,
                    "C/N₀ %.1f dB-Hz   •   elevace %.0f°   •   azimut %.0f°",
                    "C/N₀ %.1f dB-Hz   •   elevation %.0f°   •   azimuth %.0f°"
                ).format(sat.cn0DbHz, sat.elevationDeg, sat.azimuthDeg),
                fontSize = 12.sp
            )
        }
    }
}


@Composable
private fun PositionSubPage(title: String, lang: AppLanguage, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(onClick = onBack) { Text("‹  " + t(lang, "Poloha", "Position"), fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

private fun airportDistanceKm(a: Airport, b: Airport): Double {
    val lat1 = Math.toRadians(a.latitude)
    val lat2 = Math.toRadians(b.latitude)
    val dLon = Math.toRadians(b.longitude - a.longitude)
    val central = acos((sin(lat1) * sin(lat2) + cos(lat1) * cos(lat2) * cos(dLon)).coerceIn(-1.0, 1.0))
    return 6371.0088 * central
}

private fun greatCirclePoints(a: Airport, b: Airport, count: Int = 80): List<Pair<Double, Double>> {
    fun vec(lat: Double, lon: Double): DoubleArray {
        val p = Math.toRadians(lat); val l = Math.toRadians(lon)
        return doubleArrayOf(cos(p) * cos(l), cos(p) * sin(l), sin(p))
    }
    val va = vec(a.latitude, a.longitude); val vb = vec(b.latitude, b.longitude)
    val omega = acos((va[0]*vb[0] + va[1]*vb[1] + va[2]*vb[2]).coerceIn(-1.0,1.0))
    if (omega < 1e-8) return listOf(a.latitude to a.longitude, b.latitude to b.longitude)
    val so = sin(omega)
    return (0..count).map { i ->
        val t = i.toDouble()/count
        val w1 = sin((1.0-t)*omega)/so; val w2 = sin(t*omega)/so
        val x = va[0]*w1 + vb[0]*w2; val y = va[1]*w1 + vb[1]*w2; val z = va[2]*w1 + vb[2]*w2
        val lat = Math.toDegrees(kotlin.math.atan2(z, sqrt(x*x+y*y)))
        val lon = Math.toDegrees(kotlin.math.atan2(y,x))
        lat to lon
    }
}

@Composable
private fun CountrySelector(label: String, country: String, countries: List<String>, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Text(country, fontSize = 14.sp, maxLines = 1)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                countries.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(item, fontSize = 13.sp) },
                        onClick = { onSelect(item); open = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun AirportSelector(label: String, airport: Airport, airports: List<Airport>, onSelect: (Airport) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Text("${airport.code} – ${airport.city}", fontSize = 14.sp, maxLines = 1)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                airports.forEach { item ->
                    DropdownMenuItem(
                        text = { Text("${item.code} – ${item.city}", fontSize = 13.sp) },
                        onClick = { onSelect(item); open = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun DistanceScreen(lang: AppLanguage, unitSystem: UnitSystem, embedded: Boolean = false) {
    val countries = remember { worldAirports.map { it.country }.distinct().sorted() }
    var fromCountry by rememberSaveable { mutableStateOf("Czechia") }
    var toCountry by rememberSaveable { mutableStateOf("Türkiye") }
    var fromCode by rememberSaveable { mutableStateOf("OSR") }
    var toCode by rememberSaveable { mutableStateOf("AYT") }

    val fromAirports = remember(fromCountry) { worldAirports.filter { it.country == fromCountry }.sortedBy { it.city } }
    val toAirports = remember(toCountry) { worldAirports.filter { it.country == toCountry }.sortedBy { it.city } }

    val from = worldAirports.firstOrNull { it.code == fromCode && it.country == fromCountry }
        ?: fromAirports.firstOrNull() ?: worldAirports.first()
    val to = worldAirports.firstOrNull { it.code == toCode && it.country == toCountry }
        ?: toAirports.firstOrNull() ?: worldAirports.last()

    LaunchedEffect(fromCountry) {
        if (from.code != fromCode) fromCode = from.code
    }
    LaunchedEffect(toCountry) {
        if (to.code != toCode) toCode = to.code
    }

    val km = remember(from.code, to.code) { airportDistanceKm(from, to) }
    val nm = km / 1.852

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = if (embedded) 0.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = if (embedded) 6.dp else 14.dp, bottom = 20.dp)
    ) {
        item {
            Text(t(lang, "Vzdálenost letišť", "Airport distance"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                t(lang, "Offline databáze letišť – nejdříve vyber stát, potom letiště.", "Offline airport database – select a country first, then an airport."),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(t(lang, "Výchozí letiště", "From"), fontWeight = FontWeight.Bold)
                    CountrySelector(t(lang, "Stát", "Country"), fromCountry, countries) { selected ->
                        fromCountry = selected
                        fromCode = worldAirports.first { it.country == selected }.code
                    }
                    AirportSelector(t(lang, "Letiště", "Airport"), from, fromAirports) { fromCode = it.code }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(t(lang, "Cílové letiště", "To"), fontWeight = FontWeight.Bold)
                    CountrySelector(t(lang, "Stát", "Country"), toCountry, countries) { selected ->
                        toCountry = selected
                        toCode = worldAirports.first { it.country == selected }.code
                    }
                    AirportSelector(t(lang, "Letiště", "Airport"), to, toAirports) { toCode = it.code }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${from.code}  →  ${to.code}", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(formatDistanceKm(km, unitSystem, 0), fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    Text(distanceSecondary(km, unitSystem), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(t(lang, "Vzdálenost po velké kružnici", "Great-circle distance"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Text(t(lang, "Trasa na 3D zeměkouli", "Route on 3D globe"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                t(lang, "1 prst = otáčení • 2 prsty = zoom 1×–20×", "1 finger = rotate • 2 fingers = zoom 1×–20×"),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            AirportRouteGlobe(from, to, lang)
        }
        item {
            Text(
                t(lang, "Databáze obsahuje evropská letiště a hlavní letiště dalších světových regionů.", "The database contains European airports and major airports in other world regions."),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AirportRouteGlobe(from: Airport, to: Airport, lang: AppLanguage = AppLanguage.CZ) {
    val globeDarkMode = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val sun = remember(nowMillis) { solarPosition(nowMillis) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(30_000)
        }
    }
    key(from.code, to.code) {
        AndroidView(
            factory = { ctx ->
                EarthGlobeView(ctx).apply {
                    setDarkMode(globeDarkMode)
                    setMaximumZoom(20f)
                    centerOn((from.latitude + to.latitude) / 2.0, (from.longitude + to.longitude) / 2.0)
                }
            },
            update = { globe ->
                globe.setDarkMode(globeDarkMode)
                globe.setMaximumZoom(20f)
                globe.setLanguageCzech(lang == AppLanguage.CZ)
                globe.setCurrentLocation(null, null)
                globe.setSolarPosition(sun.latitude, sun.longitude)
                globe.setRoute(
                    from.latitude, from.longitude, from.code,
                    to.latitude, to.longitude, to.code
                )
            },
            modifier = Modifier.fillMaxWidth().aspectRatio(1.45f)
        )
    }
}

private enum class SkyMode { SKY, GLOBE, DISTANCE }

@Composable
private fun SkyScreen(state: GnssUiState, lang: AppLanguage, unitSystem: UnitSystem, theme: AppTheme) {
    var mode by rememberSaveable { mutableStateOf(SkyMode.SKY) }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(t(lang, "Obloha a zeměkoule", "Sky and globe"), fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start))
        Text(
            t(lang, "Prostorový pohled na GNSS a vaši polohu", "Spatial view of GNSS and your position"),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.Start)
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = mode == SkyMode.SKY,
                onClick = { mode = SkyMode.SKY },
                label = { Text(t(lang, "Obloha", "Sky"), fontSize = 11.sp) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = mode == SkyMode.GLOBE,
                onClick = { mode = SkyMode.GLOBE },
                label = { Text(t(lang, "3D zeměkoule", "3D globe"), fontSize = 11.sp) },
                modifier = Modifier.weight(1.35f)
            )
            FilterChip(
                selected = mode == SkyMode.DISTANCE,
                onClick = { mode = SkyMode.DISTANCE },
                label = { Text(t(lang, "Vzdálenost", "Distance"), fontSize = 11.sp) },
                modifier = Modifier.weight(1.2f)
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (mode) {
                SkyMode.SKY -> SkyView(state, lang)
                SkyMode.GLOBE -> GlobeView(state, lang)
                SkyMode.DISTANCE -> DistanceScreen(lang, unitSystem, embedded = true)
            }
        }
    }
}

@Composable
private fun rememberCompassHeading(enabled: Boolean): Float {
    val context = LocalContext.current
    var heading by remember { mutableFloatStateOf(0f) }
    DisposableEffect(enabled, context) {
        if (!enabled) {
            onDispose { }
        } else {
            val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            val listener = object : SensorEventListener {
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                override fun onSensorChanged(event: SensorEvent) {
                    if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
                    val rotation = FloatArray(9)
                    val orientation = FloatArray(3)
                    SensorManager.getRotationMatrixFromVector(rotation, event.values)
                    SensorManager.getOrientation(rotation, orientation)
                    heading = ((Math.toDegrees(orientation[0].toDouble()).toFloat() + 360f) % 360f)
                }
            }
            if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            onDispose { manager.unregisterListener(listener) }
        }
    }
    return heading
}

@Composable
private fun SkyView(state: GnssUiState, lang: AppLanguage) {
    var compassMode by rememberSaveable { mutableStateOf(false) }
    val heading = rememberCompassHeading(compassMode)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(t(lang, "Pohled na oblohu", "Sky view"), fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Text(t(lang, "střed = zenit • okraj = horizont", "center = zenith • edge = horizon"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    if (compassMode) "${t(lang, "Kompas", "Compass")} ${heading.toInt()}°" else t(lang, "Pevný pohled", "Fixed view"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Switch(checked = compassMode, onCheckedChange = { compassMode = it })
            }
        }
        Spacer(Modifier.height(8.dp))
        val skyGridColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f).padding(8.dp)) {
            val radius = min(size.width, size.height) / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            val grid = skyGridColor
            drawCircle(grid, radius, center, style = Stroke(2f))
            drawCircle(grid, radius * .66f, center, style = Stroke(1f))
            drawCircle(grid, radius * .33f, center, style = Stroke(1f))
            drawLine(grid, Offset(center.x, center.y - radius), Offset(center.x, center.y + radius), 1f)
            drawLine(grid, Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), 1f)

            val compassOffset = if (compassMode) heading else 0f
            val cardinals = listOf(0f to "N", 90f to "E", 180f to "S", 270f to "W")
            cardinals.forEach { (azimuth, label) ->
                val a = Math.toRadians((azimuth - compassOffset - 90f).toDouble())
                val r = radius * 0.91f
                val px = center.x + cos(a).toFloat() * r
                val py = center.y + sin(a).toFloat() * r
                drawContext.canvas.nativeCanvas.drawText(
                    label, px, py,
                    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (label == "N") android.graphics.Color.RED else android.graphics.Color.rgb(112, 209, 220)
                        textSize = if (label == "N") 32f else 24f
                        textAlign = android.graphics.Paint.Align.CENTER
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                    }
                )
            }

            // Výrazná severka: trojúhelníkový marker leží na skutečném severu
            // a v režimu Kompas se otáčí společně s azimutovou stupnicí.
            val northAngle = Math.toRadians((0f - compassOffset - 90f).toDouble())
            val nx = cos(northAngle).toFloat()
            val ny = sin(northAngle).toFloat()
            val pxn = -ny
            val pyn = nx
            val tip = Offset(center.x + nx * radius * 0.99f, center.y + ny * radius * 0.99f)
            val baseCenter = Offset(center.x + nx * radius * 0.82f, center.y + ny * radius * 0.82f)
            val halfBase = radius * 0.045f
            val northArrow = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(baseCenter.x + pxn * halfBase, baseCenter.y + pyn * halfBase)
                lineTo(baseCenter.x - pxn * halfBase, baseCenter.y - pyn * halfBase)
                close()
            }
            drawPath(northArrow, Color(0xFFD32F2F))

            state.satellites.forEach { sat ->
                val radial = ((90f - sat.elevationDeg.coerceIn(0f, 90f)) / 90f) * radius
                val angle = Math.toRadians((sat.azimuthDeg - compassOffset - 90f).toDouble())
                val point = Offset(center.x + cos(angle).toFloat() * radial, center.y + sin(angle).toFloat() * radial)
                drawCircle(constellationColor(sat.constellation), if (sat.usedInFix) 13f else 9f, point)
                drawContext.canvas.nativeCanvas.drawText(
                    sat.svid.toString(), point.x + 12f, point.y - 12f,
                    android.graphics.Paint().apply { color = android.graphics.Color.rgb(178, 213, 226); textSize = 24f }
                )
            }
        }
        ConstellationLegend(state.satellites)
        Spacer(Modifier.height(16.dp))
    }
}

// Hranice států jsou načteny z offline dat Natural Earth uložených v assets.
private suspend fun loadCountryBorders(context: Context): List<List<Pair<Double, Double>>> = withContext(Dispatchers.Default) {
    runCatching {
        val json = context.assets.open("country_borders.json").bufferedReader().use { it.readText() }
        val root = JSONArray(json)
        buildList {
            for (i in 0 until root.length()) {
                val line = root.getJSONArray(i)
                add(buildList {
                    for (j in 0 until line.length()) {
                        val point = line.getJSONArray(j)
                        add(point.getDouble(0) to point.getDouble(1)) // latitude to longitude
                    }
                })
            }
        }
    }.getOrElse { emptyList() }
}


private data class CountryMeta(
    val code: String,
    val nameCs: String,
    val nameEn: String,
    val capital: String,
    val latitude: Double,
    val longitude: Double
)

private suspend fun loadCountryMeta(context: Context): List<CountryMeta> = withContext(Dispatchers.Default) {
    runCatching {
        val json = context.assets.open("countries_meta.json").bufferedReader().use { it.readText() }
        val root = JSONArray(json)
        buildList {
            for (i in 0 until root.length()) {
                val item = root.getJSONObject(i)
                add(
                    CountryMeta(
                        code = item.getString("code"),
                        nameCs = item.getString("name_cs"),
                        nameEn = item.getString("name_en"),
                        capital = item.getString("capital"),
                        latitude = item.getDouble("lat"),
                        longitude = item.getDouble("lon")
                    )
                )
            }
        }
    }.getOrElse { emptyList() }
}

private data class SurfaceCell(
    val latitude: Double,
    val longitude: Double,
    val color: Color
)

private suspend fun loadWorldSurface(context: Context): List<SurfaceCell> = withContext(Dispatchers.Default) {
    runCatching {
        val json = context.assets.open("world_surface.json").bufferedReader().use { it.readText() }
        val root = JSONArray(json)
        buildList {
            for (i in 0 until root.length()) {
                val item = root.getJSONArray(i)
                add(
                    SurfaceCell(
                        latitude = item.getDouble(0),
                        longitude = item.getDouble(1),
                        color = Color(android.graphics.Color.parseColor(item.getString(2)))
                    )
                )
            }
        }
    }.getOrElse { emptyList() }
}

private data class TerrainRegion(
    val points: List<Pair<Double, Double>>,
    val color: Color
)

// Zjednodušené, ale geograficky tvarované oblasti. Na rozdíl od původních kruhů
// kopírují přibližný půdorys skutečných biomů a při velkém zoomu působí přirozeněji.
private val desertRegions = listOf(
    TerrainRegion(listOf(31.0 to -12.0, 34.0 to 8.0, 31.0 to 30.0, 25.0 to 36.0, 17.0 to 32.0, 12.0 to 18.0, 15.0 to -6.0, 22.0 to -16.0), Color(0xFFD7B56D)), // Sahara
    TerrainRegion(listOf(31.0 to 36.0, 30.0 to 48.0, 23.0 to 58.0, 16.0 to 54.0, 13.0 to 43.0, 20.0 to 38.0), Color(0xFFD2AD63)), // Arabia
    TerrainRegion(listOf(47.0 to 88.0, 48.0 to 108.0, 43.0 to 118.0, 37.0 to 111.0, 36.0 to 96.0, 41.0 to 88.0), Color(0xFFCDA967)), // Gobi
    TerrainRegion(listOf(-18.0 to 115.0, -20.0 to 137.0, -27.0 to 145.0, -35.0 to 135.0, -33.0 to 119.0, -25.0 to 112.0), Color(0xFFC99056)), // Australia interior
    TerrainRegion(listOf(-17.0 to 13.0, -19.0 to 28.0, -29.0 to 30.0, -33.0 to 20.0, -27.0 to 13.0), Color(0xFFD0A865)), // Namib/Kalahari
    TerrainRegion(listOf(42.0 to -121.0, 41.0 to -106.0, 32.0 to -103.0, 25.0 to -111.0, 30.0 to -120.0), Color(0xFFCDAA6A)), // SW North America
    TerrainRegion(listOf(-15.0 to -76.0, -18.0 to -69.0, -30.0 to -68.0, -30.0 to -72.0, -20.0 to -75.0), Color(0xFFC89B5E)), // Atacama
    TerrainRegion(listOf(48.0 to 50.0, 48.0 to 75.0, 41.0 to 83.0, 35.0 to 72.0, 37.0 to 54.0), Color(0xFFD0B170)) // Central Asia
)

private val forestRegions = listOf(
    TerrainRegion(listOf(8.0 to -78.0, 7.0 to -53.0, 1.0 to -46.0, -12.0 to -48.0, -18.0 to -62.0, -10.0 to -74.0), Color(0xFF246B3A)), // Amazon
    TerrainRegion(listOf(6.0 to 10.0, 7.0 to 29.0, -4.0 to 32.0, -10.0 to 24.0, -5.0 to 12.0), Color(0xFF2E7241)), // Congo
    TerrainRegion(listOf(70.0 to 30.0, 72.0 to 130.0, 60.0 to 160.0, 50.0 to 145.0, 50.0 to 70.0, 58.0 to 35.0), Color(0xFF315F39)), // Siberian taiga
    TerrainRegion(listOf(68.0 to -140.0, 70.0 to -60.0, 55.0 to -52.0, 45.0 to -72.0, 49.0 to -125.0), Color(0xFF356B3D)), // Canada
    TerrainRegion(listOf(12.0 to 94.0, 16.0 to 108.0, 7.0 to 122.0, -8.0 to 120.0, -10.0 to 103.0, 2.0 to 96.0), Color(0xFF2D7040)) // SE Asia
)

private val inlandWaterRegions = listOf(
    TerrainRegion(listOf(48.8 to -92.0, 49.0 to -84.0, 46.0 to -82.0, 43.0 to -83.0, 41.5 to -87.0, 44.0 to -91.0), Color(0xFF2D7393)), // Great Lakes
    TerrainRegion(listOf(47.0 to 47.0, 46.0 to 54.0, 40.0 to 54.0, 36.5 to 50.0, 39.0 to 47.0), Color(0xFF2F7695)), // Caspian
    TerrainRegion(listOf(-1.0 to 31.0, -1.5 to 34.5, -4.0 to 34.0, -3.0 to 31.5), Color(0xFF347A98)), // Victoria
    TerrainRegion(listOf(55.5 to 106.0, 54.0 to 110.0, 51.5 to 108.0, 52.0 to 104.0), Color(0xFF397D99)) // Baikal
)

private val grasslandRegions = listOf(
    TerrainRegion(listOf(55.0 to 20.0, 56.0 to 60.0, 50.0 to 90.0, 43.0 to 105.0, 40.0 to 70.0, 45.0 to 35.0), Color(0xFF7E8F45)), // Eurasian steppe
    TerrainRegion(listOf(52.0 to -115.0, 50.0 to -95.0, 36.0 to -96.0, 31.0 to -104.0, 40.0 to -112.0), Color(0xFF80934C)), // Great Plains
    TerrainRegion(listOf(15.0 to -16.0, 16.0 to 35.0, 8.0 to 42.0, 5.0 to 10.0), Color(0xFF89954B)), // Sahel
    TerrainRegion(listOf(-10.0 to 18.0, -8.0 to 37.0, -23.0 to 35.0, -25.0 to 18.0), Color(0xFF768948)), // Southern African savanna
    TerrainRegion(listOf(-20.0 to -63.0, -23.0 to -47.0, -35.0 to -52.0, -36.0 to -66.0), Color(0xFF7B9250)) // Pampas
)

private val snowIceRegions = listOf(
    TerrainRegion(listOf(83.0 to -73.0, 82.0 to -18.0, 71.0 to -18.0, 60.0 to -44.0, 66.0 to -58.0, 75.0 to -70.0), Color(0xFFDCE8E7)), // Greenland
    TerrainRegion(listOf(80.0 to 10.0, 81.0 to 70.0, 72.0 to 120.0, 68.0 to 70.0, 70.0 to 20.0), Color(0xFFBFD4D0)) // Arctic Eurasia
)

private val dryHighlandRegions = listOf(
    TerrainRegion(listOf(39.0 to 72.0, 38.0 to 96.0, 31.0 to 104.0, 27.0 to 91.0, 29.0 to 75.0), Color(0xFFA88A62)), // Tibet
    TerrainRegion(listOf(-14.0 to -72.0, -18.0 to -64.0, -31.0 to -66.0, -30.0 to -72.0), Color(0xFF9A7A59)), // Altiplano
    TerrainRegion(listOf(36.0 to 44.0, 40.0 to 64.0, 31.0 to 70.0, 27.0 to 54.0), Color(0xFFA49165)) // Iranian plateau
)

private val mountainChains = listOf(
    listOf(60.0 to -138.0, 54.0 to -128.0, 48.0 to -121.0, 41.0 to -113.0, 35.0 to -107.0, 30.0 to -105.0), // Rockies
    listOf(10.0 to -78.0, 2.0 to -78.0, -8.0 to -75.0, -18.0 to -70.0, -30.0 to -70.0, -42.0 to -72.0, -52.0 to -73.0), // Andes
    listOf(45.5 to 5.0, 46.5 to 8.0, 47.0 to 12.0, 46.5 to 16.0), // Alps
    listOf(36.0 to 66.0, 34.0 to 73.0, 31.0 to 79.0, 29.0 to 86.0, 29.0 to 94.0, 32.0 to 101.0), // Himalaya/Tibet
    listOf(43.5 to 39.0, 43.0 to 44.0, 42.0 to 49.0), // Caucasus
    listOf(31.0 to -10.0, 32.0 to -6.0, 34.0 to -2.0, 35.0 to 2.0), // Atlas
    listOf(-29.0 to 17.0, -29.0 to 23.0, -30.0 to 29.0), // Southern Africa
    listOf(-46.0 to 166.0, -43.0 to 170.0, -41.0 to 173.0) // New Zealand Alps
)

private data class SolarPosition(val latitude: Double, val longitude: Double)
private data class SunTimes(val sunrise: String?, val sunset: String?)

private fun normalizeDegrees(value: Double): Double {
    var v = value % 360.0
    if (v < 0.0) v += 360.0
    return v
}

private fun normalizeLongitude(value: Double): Double {
    var v = (value + 180.0) % 360.0
    if (v < 0.0) v += 360.0
    return v - 180.0
}

// NOAA-style solar approximation. Sufficient for a live day/night terminator and sunrise/sunset display.
private fun solarPosition(timeMillis: Long): SolarPosition {
    val jd = timeMillis / 86400000.0 + 2440587.5
    val t = (jd - 2451545.0) / 36525.0
    val geomMeanLong = normalizeDegrees(280.46646 + t * (36000.76983 + t * 0.0003032))
    val geomMeanAnom = 357.52911 + t * (35999.05029 - 0.0001537 * t)
    val ecc = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)
    val m = Math.toRadians(geomMeanAnom)
    val eqCenter = sin(m) * (1.914602 - t * (0.004817 + 0.000014 * t)) +
        sin(2 * m) * (0.019993 - 0.000101 * t) + sin(3 * m) * 0.000289
    val trueLong = geomMeanLong + eqCenter
    val omega = 125.04 - 1934.136 * t
    val appLong = trueLong - 0.00569 - 0.00478 * sin(Math.toRadians(omega))
    val meanObliq = 23.0 + (26.0 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60.0) / 60.0
    val obliqCorr = meanObliq + 0.00256 * cos(Math.toRadians(omega))
    val decl = Math.toDegrees(asin(sin(Math.toRadians(obliqCorr)) * sin(Math.toRadians(appLong))))

    val y = tan(Math.toRadians(obliqCorr / 2.0)).let { it * it }
    val l0 = Math.toRadians(geomMeanLong)
    val eqTime = 4.0 * Math.toDegrees(
        y * sin(2.0 * l0) - 2.0 * ecc * sin(m) + 4.0 * ecc * y * sin(m) * cos(2.0 * l0) -
            0.5 * y * y * sin(4.0 * l0) - 1.25 * ecc * ecc * sin(2.0 * m)
    )

    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = timeMillis }
    val utcMinutes = utc.get(Calendar.HOUR_OF_DAY) * 60.0 + utc.get(Calendar.MINUTE) +
        utc.get(Calendar.SECOND) / 60.0 + utc.get(Calendar.MILLISECOND) / 60000.0
    val subSolarLon = normalizeLongitude(180.0 - utcMinutes / 4.0 - eqTime / 4.0)
    return SolarPosition(decl, subSolarLon)
}

private fun calculateSunTimes(timeMillis: Long, latitude: Double, longitude: Double): SunTimes {
    val local = Calendar.getInstance().apply { timeInMillis = timeMillis }
    val dayOfYear = local.get(Calendar.DAY_OF_YEAR)
    val year = local.get(Calendar.YEAR)
    val month = local.get(Calendar.MONTH)
    val day = local.get(Calendar.DAY_OF_MONTH)
    val lngHour = longitude / 15.0

    fun event(rise: Boolean): Double? {
        val approx = dayOfYear + (((if (rise) 6.0 else 18.0) - lngHour) / 24.0)
        val m = 0.9856 * approx - 3.289
        var l = m + 1.916 * sin(Math.toRadians(m)) + 0.020 * sin(Math.toRadians(2 * m)) + 282.634
        l = normalizeDegrees(l)
        var ra = Math.toDegrees(atan(0.91764 * tan(Math.toRadians(l))))
        ra = normalizeDegrees(ra)
        val lQuadrant = kotlin.math.floor(l / 90.0) * 90.0
        val raQuadrant = kotlin.math.floor(ra / 90.0) * 90.0
        ra = (ra + lQuadrant - raQuadrant) / 15.0
        val sinDec = 0.39782 * sin(Math.toRadians(l))
        val cosDec = cos(asin(sinDec))
        val cosH = (cos(Math.toRadians(90.833)) - sinDec * sin(Math.toRadians(latitude))) /
            (cosDec * cos(Math.toRadians(latitude)))
        if (cosH > 1.0 || cosH < -1.0) return null
        var h = Math.toDegrees(acos(cosH))
        if (rise) h = 360.0 - h
        h /= 15.0
        val localMean = h + ra - 0.06571 * approx - 6.622
        var utcHour = localMean - lngHour
        utcHour %= 24.0
        if (utcHour < 0.0) utcHour += 24.0
        return utcHour
    }

    fun format(utcHour: Double?): String? {
        if (utcHour == null) return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month, day, 0, 0, 0)
            add(Calendar.MINUTE, kotlin.math.round(utcHour * 60.0).toInt())
        }
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(cal.timeInMillis))
    }

    return SunTimes(format(event(true)), format(event(false)))
}

private fun solarAltitude(latitude: Double, longitude: Double, sun: SolarPosition): Double {
    val lat = Math.toRadians(latitude)
    val dec = Math.toRadians(sun.latitude)
    val hour = Math.toRadians(normalizeLongitude(longitude - sun.longitude))
    val solarCos = (sin(lat) * sin(dec) + cos(lat) * cos(dec) * cos(hour)).coerceIn(-1.0, 1.0)
    return Math.toDegrees(asin(solarCos))
}

private fun nightShadeAlpha(latitude: Double, longitude: Double, sun: SolarPosition): Float {
    val altitude = solarAltitude(latitude, longitude, sun)
    // Plynulý přechod od plného dne (+6°) přes soumrak až do hluboké noci (-18°).
    val t = ((6.0 - altitude) / 24.0).coerceIn(0.0, 1.0)
    val smooth = t * t * (3.0 - 2.0 * t)
    return (0.68 * smooth).toFloat()
}

@Composable
private fun GlobeView(state: GnssUiState, lang: AppLanguage) {
    val globeDarkMode = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val context = LocalContext.current
    var countryBorders by remember { mutableStateOf<List<List<Pair<Double, Double>>>>(emptyList()) }
    var countryMeta by remember { mutableStateOf<List<CountryMeta>>(emptyList()) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lat = state.position.latitude
    val lon = state.position.longitude
    val sun = remember(nowMillis) { solarPosition(nowMillis) }
    val sunTimes = remember(nowMillis / 60000L, lat, lon) {
        if (lat != null && lon != null) calculateSunTimes(nowMillis, lat, lon) else null
    }

    LaunchedEffect(Unit) {
        countryBorders = loadCountryBorders(context)
        countryMeta = loadCountryMeta(context)
    }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(30_000)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(t(lang, "3D zeměkoule", "3D globe"), fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Text(
            t(
                lang,
                "1 prst = otáčení všemi směry • 2 prsty = zoom 1×–100×",
                "1 finger = rotate in all directions • 2 fingers = zoom 1×–100×"
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(8.dp))
        Spacer(Modifier.height(6.dp))

        AndroidView(
            factory = { ctx -> EarthGlobeView(ctx).apply { setDarkMode(globeDarkMode) } },
            update = { globe ->
                globe.setDarkMode(globeDarkMode)
                globe.setLanguageCzech(lang == AppLanguage.CZ)
                globe.setMaximumZoom(100f)
                globe.setCurrentLocation(lat, lon)
                globe.setSolarPosition(sun.latitude, sun.longitude)
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.08f)
                .padding(10.dp)
        )


        Spacer(Modifier.height(8.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text(t(lang, "Slunce a aktuální poloha", "Sun and current position"), fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SunInfoBox(
                        modifier = Modifier.weight(1f),
                        label = t(lang, "Východ", "Sunrise"),
                        value = sunTimes?.sunrise ?: "—"
                    )
                    SunInfoBox(
                        modifier = Modifier.weight(1f),
                        label = t(lang, "Západ", "Sunset"),
                        value = sunTimes?.sunset ?: "—"
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "${t(lang, "Slunce nad", "Sun over")}: %.1f°, %.1f°".format(sun.latitude, sun.longitude),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val antiSunLon = normalizeLongitude(sun.longitude + 180.0)
                Text(
                    "${t(lang, "Střed noční strany", "Night-side center")}: %.1f°, %.1f°".format(-sun.latitude, antiSunLon),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    t(lang, "Žlutý bod = Slunce • tmavý bod = střed noci • noční strana je ztmavená", "Yellow dot = Sun • dark dot = night-side center • night side is shaded"),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    if (lat != null && lon != null) "%.6f°, %.6f°".format(lat, lon) else t(lang, "Čekám na GNSS fix…", "Waiting for GNSS fix…"),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SunInfoBox(modifier: Modifier, label: String, value: String) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.70f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ConstellationLegend(sats: List<SatelliteInfo>) {
    val groups = sats.groupBy { it.constellation }.toList().sortedBy { constellationOrder(it.first) }
    Column(Modifier.fillMaxWidth()) {
        groups.forEach { (name, list) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(name, color = constellationColor(name), fontWeight = FontWeight.Bold)
                Text("${list.count { it.usedInFix }} / ${list.size}")
            }
        }
    }
}

@Composable
private fun DiagnosticsScreen(
    state: GnssUiState,
    lang: AppLanguage,
    unitSystem: UnitSystem,
    trackRecording: Boolean,
    trackPoints: List<TrackPoint>,
    trackStartedAt: Long?
) {
    val used = state.satellites.filter { it.usedInFix }
    val avgCn0 = used.map { it.cn0DbHz }.takeIf { it.isNotEmpty() }?.average()
    val strong = state.satellites.count { it.cn0DbHz >= 30f }
    val ageMs = state.position.timestamp?.let { (System.currentTimeMillis() - it).coerceAtLeast(0L) }
    val accuracy = state.position.accuracyMeters
    val fixLabel = when {
        state.usedCount < 4 -> t(lang, "Bez spolehlivého fixu", "No reliable fix")
        accuracy == null -> t(lang, "Fix aktivní", "Fix active")
        accuracy <= 5f -> t(lang, "Výborná", "Excellent")
        accuracy <= 10f -> t(lang, "Velmi dobrá", "Very good")
        accuracy <= 25f -> t(lang, "Dobrá", "Good")
        else -> t(lang, "Slabší", "Weak")
    }
    val dopQuality = dopQuality(state.hdop ?: state.pdop, lang)

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 20.dp)
    ) {
        item {
            Column {
                Text(t(lang, "Diagnostika GNSS", "GNSS diagnostics"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    t(lang, "Kvalita fixu, signálu a geometrie satelitů", "Fix, signal and satellite geometry quality"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(t(lang, "Kvalita polohy", "Position quality"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(fixLabel, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    LinearProgressIndicator(
                        progress = { accuracyScore(accuracy) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        accuracy?.let { "${t(lang, "Odhad přesnosti", "Estimated accuracy")} ± ${formatLengthMeters(it.toDouble(), unitSystem)}" }
                            ?: t(lang, "Přesnost zatím není k dispozici", "Accuracy is not available yet"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(t(lang, "POUŽITO", "USED"), "${state.usedCount} / ${state.visibleCount}", Modifier.weight(1f))
                MetricCard(t(lang, "SILNÝ SIGNÁL", "STRONG"), strong.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("C/N₀ AVG", avgCn0?.let { "%.1f dB-Hz".format(it) } ?: "—", Modifier.weight(1f))
                MetricCard(t(lang, "STÁŘÍ FIXU", "FIX AGE"), ageMs?.let { "%.1f s".format(it / 1000.0) } ?: "—", Modifier.weight(1f))
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("DOP", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniMetric("PDOP", state.pdop?.let { "%.2f".format(it) } ?: "—", Modifier.weight(1f))
                        MiniMetric("HDOP", state.hdop?.let { "%.2f".format(it) } ?: "—", Modifier.weight(1f))
                        MiniMetric("VDOP", state.vdop?.let { "%.2f".format(it) } ?: "—", Modifier.weight(1f))
                    }
                    Text(dopQuality, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    Text(
                        t(lang, "DOP se načítá z NMEA dat, pokud jej telefon poskytuje.", "DOP is read from NMEA data when provided by the phone."),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t(lang, "Systémy ve fixu", "Constellations in fix"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    val order = listOf("GPS", "Galileo", "GLONASS", "BeiDou", "QZSS", "NavIC", "SBAS", "Jiné")
                    order.forEach { name ->
                        val all = state.satellites.count { it.constellation == name }
                        if (all > 0) {
                            val inFix = state.satellites.count { it.constellation == name && it.usedInFix }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(name, color = constellationColor(name), fontWeight = FontWeight.SemiBold)
                                Text("$inFix / $all")
                            }
                        }
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t(lang, "Záznam trasy", "Track recorder"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniMetric(t(lang, "Stav", "State"), if (trackRecording) "REC" else t(lang, "STOP", "STOP"), Modifier.weight(1f))
                        MiniMetric(t(lang, "Body", "Points"), trackPoints.size.toString(), Modifier.weight(1f))
                        MiniMetric(t(lang, "Délka", "Distance"), formatDistanceKm(trackDistanceMeters(trackPoints) / 1000.0, unitSystem, 2), Modifier.weight(1f))
                    }
                    if (trackStartedAt != null) {
                        Text(
                            t(lang, "Doba záznamu: %s", "Recording time: %s").format(
                                formatDuration((trackPoints.lastOrNull()?.time ?: System.currentTimeMillis()) - trackStartedAt)
                            ),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun accuracyScore(accuracy: Float?): Float = when {
    accuracy == null -> 0f
    accuracy <= 3f -> 1f
    accuracy <= 5f -> 0.9f
    accuracy <= 10f -> 0.75f
    accuracy <= 20f -> 0.55f
    accuracy <= 50f -> 0.3f
    else -> 0.12f
}

private fun dopQuality(dop: Float?, lang: AppLanguage): String = when {
    dop == null -> t(lang, "DOP není dostupné", "DOP not available")
    dop < 1f -> t(lang, "Geometrie satelitů: ideální", "Satellite geometry: ideal")
    dop < 2f -> t(lang, "Geometrie satelitů: výborná", "Satellite geometry: excellent")
    dop < 5f -> t(lang, "Geometrie satelitů: dobrá", "Satellite geometry: good")
    dop < 10f -> t(lang, "Geometrie satelitů: použitelná", "Satellite geometry: moderate")
    else -> t(lang, "Geometrie satelitů: slabá", "Satellite geometry: poor")
}

@Composable
private fun MapScreen(state: GnssUiState, lang: AppLanguage, trackPoints: List<TrackPoint>) {
    val context = LocalContext.current
    val p = state.position
    val lat = p.latitude
    val lon = p.longitude

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 14.dp)) {
        Text(t(lang, "Mapa", "Map"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(
            t(lang, "Aktuální GNSS bod je vložen přímo do mapy.", "Current GNSS point is shown directly on the map."),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        Card(
            Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        ) {
            if (lat != null && lon != null) {
                EmbeddedMap(lat, lon, trackPoints, Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(t(lang, "Čekám na GNSS fix…", "Waiting for GNSS fix…"))
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(lat?.let { "%.6f".format(it) } ?: "—", fontWeight = FontWeight.SemiBold)
            Text(lon?.let { "%.6f".format(it) } ?: "—", fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            enabled = lat != null && lon != null,
            onClick = {
                val la = lat ?: return@OutlinedButton
                val lo = lon ?: return@OutlinedButton
                val geo = Uri.parse("geo:$la,$lo?q=$la,$lo(GNSS%20Monitor)")
                val intent = Intent(Intent.ACTION_VIEW, geo).apply { setPackage("com.google.android.apps.maps") }
                runCatching { context.startActivity(intent) }.getOrElse {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=$la,$lo")))
                }
            }
        ) { Text(t(lang, "Otevřít také v Google Maps", "Also open in Google Maps")) }
        Text(
            t(lang, "Vestavěná mapa používá OpenStreetMap a vyžaduje připojení k internetu.", "The embedded map uses OpenStreetMap and requires an internet connection."),
            Modifier.padding(top = 5.dp),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmbeddedMap(lat: Double, lon: Double, trackPoints: List<TrackPoint>, modifier: Modifier = Modifier) {
    // Nativní OpenStreetMap. Nepoužívá WebView ani JavaScript, takže odpadá
    // problém se šedým panelem při blokovaném/nenačteném webovém embedu.
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            Configuration.getInstance().apply {
                userAgentValue = "GNSSMonitor/1.9.5 (${ctx.packageName})"
                osmdroidBasePath = File(ctx.cacheDir, "osmdroid")
                osmdroidTileCache = File(osmdroidBasePath, "tiles")
            }
            MapView(ctx).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                controller.setZoom(16.0)
                controller.setCenter(GeoPoint(lat, lon))

                val marker = Marker(this).apply {
                    position = GeoPoint(lat, lon)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    title = "GNSS Monitor"
                }
                overlays.add(marker)
                val trackLine = Polyline().apply {
                    outlinePaint.strokeWidth = 7f
                    setPoints(trackPoints.map { GeoPoint(it.latitude, it.longitude) })
                }
                overlays.add(trackLine)
                tag = Pair(marker, trackLine)
            }
        },
        update = { map ->
            val point = GeoPoint(lat, lon)
            val tagged = map.tag as? Pair<*, *>
            val marker = tagged?.first as? Marker
            val trackLine = tagged?.second as? Polyline
            if (marker != null) {
                marker.position = point
            }
            if (trackLine != null) {
                trackLine.setPoints(trackPoints.map { GeoPoint(it.latitude, it.longitude) })
            }
            map.invalidate()
        }
    )
}

@Composable
private fun LanguageChoice(flag: String, label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(flag, fontSize = 23.sp)
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            modifier = Modifier.weight(1f),
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
        if (selected) {
            Text("✓", color = MaterialTheme.colorScheme.primary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SettingsScreen(
    language: AppLanguage,
    theme: AppTheme,
    unitSystem: UnitSystem,
    coordinateFormat: CoordinateFormat,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (AppTheme) -> Unit,
    onUnitSystemChange: (UnitSystem) -> Unit,
    onCoordinateFormatChange: (CoordinateFormat) -> Unit
) {
    val context = LocalContext.current
    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "—"
        }.getOrDefault("—")
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 20.dp)
    ) {
        item {
            Column {
                Text(t(language, "Nastavení", "Settings"), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(
                    t(language, "Klepnutím rozbalte požadovanou sekci", "Tap a section to expand it"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            AccordionSettingsCard(
                icon = "文",
                title = t(language, "Jazyk", "Language"),
                subtitle = when (language) {
                    AppLanguage.CZ -> "Čeština"
                    AppLanguage.SK -> "Slovenčina"
                    AppLanguage.EN -> "English"
                    AppLanguage.PL -> "Polski"
                    AppLanguage.DE -> "Deutsch"
                    AppLanguage.FR -> "Français"
                    AppLanguage.ES -> "Español"
                    AppLanguage.IT -> "Italiano"
                }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LanguageChoice("🇨🇿", "Čeština", language == AppLanguage.CZ) { onLanguageChange(AppLanguage.CZ) }
                    LanguageChoice("🇸🇰", "Slovenčina", language == AppLanguage.SK) { onLanguageChange(AppLanguage.SK) }
                    LanguageChoice("🇬🇧", "English", language == AppLanguage.EN) { onLanguageChange(AppLanguage.EN) }
                    LanguageChoice("🇵🇱", "Polski", language == AppLanguage.PL) { onLanguageChange(AppLanguage.PL) }
                    LanguageChoice("🇩🇪", "Deutsch", language == AppLanguage.DE) { onLanguageChange(AppLanguage.DE) }
                    LanguageChoice("🇫🇷", "Français", language == AppLanguage.FR) { onLanguageChange(AppLanguage.FR) }
                    LanguageChoice("🇪🇸", "Español", language == AppLanguage.ES) { onLanguageChange(AppLanguage.ES) }
                    LanguageChoice("🇮🇹", "Italiano", language == AppLanguage.IT) { onLanguageChange(AppLanguage.IT) }
                }
            }
        }
        item {
            AccordionSettingsCard(
                icon = "↔",
                title = t(language, "Jednotky a formát", "Units & format"),
                subtitle = when (unitSystem) {
                    UnitSystem.METRIC -> t(language, "Metrické", "Metric")
                    UnitSystem.IMPERIAL -> t(language, "Imperiální", "Imperial")
                    UnitSystem.NAUTICAL -> t(language, "Námořní", "Nautical units")
                }
            ) {
                Text(t(language, "Systém jednotek", "Unit system"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = unitSystem == UnitSystem.METRIC, onClick = { onUnitSystemChange(UnitSystem.METRIC) }, label = { Text(t(language, "Metrické", "Metric"), fontSize = 11.sp) })
                    FilterChip(selected = unitSystem == UnitSystem.IMPERIAL, onClick = { onUnitSystemChange(UnitSystem.IMPERIAL) }, label = { Text(t(language, "Imperiální", "Imperial"), fontSize = 11.sp) })
                    FilterChip(selected = unitSystem == UnitSystem.NAUTICAL, onClick = { onUnitSystemChange(UnitSystem.NAUTICAL) }, label = { Text(t(language, "Námořní", "Nautical units"), fontSize = 11.sp) })
                }
                Spacer(Modifier.height(8.dp))
                Text(t(language, "Formát souřadnic", "Coordinate format"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SettingsRadioRow(t(language, "Desetinné stupně", "Decimal degrees"), "49.82000° N", coordinateFormat == CoordinateFormat.DECIMAL) { onCoordinateFormatChange(CoordinateFormat.DECIMAL) }
                    SettingsRadioRow(t(language, "Stupně, minuty, sekundy", "Degrees, minutes, seconds"), "49°49′12.0″ N", coordinateFormat == CoordinateFormat.DMS) { onCoordinateFormatChange(CoordinateFormat.DMS) }
                    SettingsRadioRow(t(language, "Stupně a desetinné minuty", "Degrees and decimal minutes"), "49°49.200′ N", coordinateFormat == CoordinateFormat.DDM) { onCoordinateFormatChange(CoordinateFormat.DDM) }
                }
            }
        }
        item {
            AccordionSettingsCard(
                icon = if (theme == AppTheme.DARK) "☾" else "☀",
                title = t(language, "Vzhled", "Appearance"),
                subtitle = if (theme == AppTheme.DARK) t(language, "Tmavý", "Dark") else t(language, "Světlý", "Light")
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = theme == AppTheme.LIGHT,
                        onClick = { onThemeChange(AppTheme.LIGHT) },
                        label = { Text(t(language, "Světlý", "Light")) }
                    )
                    FilterChip(
                        selected = theme == AppTheme.DARK,
                        onClick = { onThemeChange(AppTheme.DARK) },
                        label = { Text(t(language, "Tmavý", "Dark")) }
                    )
                }
            }
        }
        item {
            AccordionSettingsCard(
                icon = "✉",
                title = t(language, "Zpětná vazba", "Feedback"),
                subtitle = "carbik@gmail.com"
            ) {
                Button(
                    onClick = {
                        val subject = Uri.encode("GNSS Monitor $appVersion - ${t(language, "zpětná vazba", "feedback")}")
                        val body = Uri.encode(
                            t(
                                language,
                                "Dobrý den,\n\nmoje zpětná vazba k aplikaci GNSS Monitor:\n\n",
                                "Hello,\n\nmy feedback for GNSS Monitor:\n\n"
                            )
                        )
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:carbik@gmail.com?subject=$subject&body=$body")
                        }
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(t(language, "Napsat zpětnou vazbu", "Send feedback"), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item {
            AccordionSettingsCard(
                icon = "◎",
                title = t(language, "O aplikaci", "About"),
                subtitle = "GNSS Monitor $appVersion"
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.app_icon),
                            contentDescription = null,
                            modifier = Modifier.size(46.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("GNSS Monitor", fontWeight = FontWeight.SemiBold)
                            Text(t(language, "Verze aplikace", "App version"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(50)) {
                        Text(appVersion, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    t(
                        language,
                        "Aplikace vznikla s cílem zobrazit polohu a základní GNSS údaje i tam, kde není k dispozici internetové připojení – typicky v letadle, vlaku, na lodi nebo mimo pokrytí mobilní sítí.",
                        "The app was created to provide position and essential GNSS information even when no internet connection is available – typically on an aircraft, train, boat, or outside mobile coverage."
                    ),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                Text(t(language, "Vývoj a bezpečnost", "Development and security"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(5.dp))
                Text(
                    t(
                        language,
                        "Zdrojový kód aplikace je veřejně dostupný na GitHubu. Nové verze jsou automaticky sestavovány a digitálně podepisovány pomocí GitHub Actions. Používané knihovny a komponenty jsou pravidelně kontrolovány nástrojem Dependabot a podle potřeby aktualizovány s ohledem na bezpečnost a kompatibilitu. Aplikace instalovaná mimo Google Play při spuštění kontroluje dostupnost nové verze a nabízí přímé stažení APK. Aktualizace instalací z Google Play zajišťuje Google Play.",
                        "The app's source code is publicly available on GitHub. New releases are automatically built and digitally signed using GitHub Actions. Libraries and components are regularly checked by Dependabot and updated as needed for security and compatibility. Apps installed outside Google Play check for new versions at startup and offer direct APK downloads. Google Play manages updates for its own installations."
                    ),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/carbik007/GNSS-Monitor"))) }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(t(language, "Zdrojový kód na GitHubu", "Source code on GitHub"))
                }
                OutlinedButton(onClick = { UpdateChecker.check(context, true) }, modifier = Modifier.fillMaxWidth()) {
                    Text(t(language, "Zkontrolovat aktualizace", "Check for updates"))
                }
                Text(t(language, "Podpořte vývoj", "Support development"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(5.dp))
                Text(
                    t(
                        language,
                        "Pokud je pro vás GNSS Monitor užitečný, můžete dobrovolným příspěvkem podpořit jeho další vývoj, rozšiřování databází a údržbu aplikace.",
                        "If GNSS Monitor is useful to you, you can support further development, database expansion and app maintenance with a voluntary contribution."
                    ),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        val donateUrl = Uri.parse("https://www.paypal.com/donate?hosted_button_id=JNVXC647V7PP8")
                        val intent = Intent(Intent.ACTION_VIEW, donateUrl)
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF003087), contentColor = Color.White)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Surface(shape = CircleShape, color = Color(0xFFFFC439)) {
                            Text("P", Modifier.padding(horizontal = 8.dp, vertical = 3.dp), color = Color(0xFF003087), fontWeight = FontWeight.ExtraBold)
                        }
                        Spacer(Modifier.width(9.dp))
                        Text("Pay", fontWeight = FontWeight.Bold)
                        Text("Pal", color = Color(0xFF7AB7E9), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text("Donate", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsRadioRow(title: String, example: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(example, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatSpeed(kmh: Float, system: UnitSystem): String = when (system) {
    UnitSystem.METRIC -> "%.1f km/h".format(kmh)
    UnitSystem.IMPERIAL -> "%.1f mph".format(kmh * 0.6213712f)
    UnitSystem.NAUTICAL -> "%.1f kn".format(kmh / 1.852f)
}

private fun speedSecondary(kmh: Float, system: UnitSystem): String = when (system) {
    UnitSystem.METRIC -> "%.1f mph  •  %.1f kn".format(kmh * 0.6213712f, kmh / 1.852f)
    UnitSystem.IMPERIAL -> "%.1f km/h  •  %.1f kn".format(kmh, kmh / 1.852f)
    UnitSystem.NAUTICAL -> "%.1f km/h  •  %.1f mph".format(kmh, kmh * 0.6213712f)
}

private fun formatAltitude(meters: Double, system: UnitSystem): String = when (system) {
    UnitSystem.METRIC -> "%.1f m".format(meters)
    UnitSystem.IMPERIAL, UnitSystem.NAUTICAL -> "%.0f ft".format(meters * 3.280839895)
}

private fun formatLengthMeters(meters: Double, system: UnitSystem): String = when (system) {
    UnitSystem.METRIC -> "%.1f m".format(meters)
    UnitSystem.IMPERIAL, UnitSystem.NAUTICAL -> "%.1f ft".format(meters * 3.280839895)
}

private fun formatDistanceKm(km: Double, system: UnitSystem, decimals: Int = 1): String {
    val pattern = "%.$decimals" + "f"
    return when (system) {
        UnitSystem.METRIC -> pattern.format(km) + " km"
        UnitSystem.IMPERIAL -> pattern.format(km * 0.621371192) + " mi"
        UnitSystem.NAUTICAL -> pattern.format(km / 1.852) + " NM"
    }
}

private fun distanceSecondary(km: Double, system: UnitSystem): String = when (system) {
    UnitSystem.METRIC -> "%.0f NM  •  %.0f mi".format(km / 1.852, km * 0.621371192)
    UnitSystem.IMPERIAL -> "%.0f km  •  %.0f NM".format(km, km / 1.852)
    UnitSystem.NAUTICAL -> "%.0f km  •  %.0f mi".format(km, km * 0.621371192)
}

private fun formatCoordinate(value: Double, latitude: Boolean, format: CoordinateFormat): String {
    val hemi = if (latitude) { if (value >= 0) "N" else "S" } else { if (value >= 0) "E" else "W" }
    val a = kotlin.math.abs(value)
    val deg = a.toInt()
    val minutesFull = (a - deg) * 60.0
    val minInt = minutesFull.toInt()
    val seconds = (minutesFull - minInt) * 60.0
    return when (format) {
        CoordinateFormat.DECIMAL -> "%.7f° %s".format(a, hemi)
        CoordinateFormat.DMS -> "%d° %02d′ %05.2f″ %s".format(deg, minInt, seconds, hemi)
        CoordinateFormat.DDM -> "%d° %07.4f′ %s".format(deg, minutesFull, hemi)
    }
}

@Composable
private fun AccordionSettingsCard(
    icon: String,
    title: String,
    subtitle: String,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(icon, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                Text(if (expanded) "⌃" else "⌄", fontSize = 20.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f))
                Column(Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) { content() }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    icon: String,
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(icon, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

private fun constellationOrder(name: String): Int = when (name) {
    "GPS" -> 0
    "Galileo" -> 1
    "GLONASS" -> 2
    "BeiDou" -> 3
    "QZSS" -> 4
    "NavIC" -> 5
    "SBAS" -> 6
    else -> 7
}

private fun constellationColor(name: String): Color = when (name) {
    "GPS" -> Color(0xFF2E7D32)
    "Galileo" -> Color(0xFF1565C0)
    "GLONASS" -> Color(0xFFEF6C00)
    "BeiDou" -> Color(0xFFC62828)
    "QZSS" -> Color(0xFF6A1B9A)
    "NavIC" -> Color(0xFF00838F)
    "SBAS" -> Color(0xFF616161)
    else -> Color.Gray
}

@Composable
private fun MiniMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371000.0
    val p1 = Math.toRadians(lat1)
    val p2 = Math.toRadians(lat2)
    val dp = Math.toRadians(lat2 - lat1)
    val dl = Math.toRadians(lon2 - lon1)
    val a = sin(dp / 2.0) * sin(dp / 2.0) + cos(p1) * cos(p2) * sin(dl / 2.0) * sin(dl / 2.0)
    return 2.0 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
}

private fun trackDistanceMeters(points: List<TrackPoint>): Double {
    if (points.size < 2) return 0.0
    var total = 0.0
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        total += distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude)
    }
    return total
}

private fun formatDuration(ms: Long): String {
    val total = (ms.coerceAtLeast(0L) / 1000L)
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private fun buildGpx(points: List<TrackPoint>): String {
    val utc = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"GNSS Monitor 1.9.5\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        append("  <trk><name>GNSS Monitor track</name><trkseg>\n")
        points.forEach { p ->
            append("    <trkpt lat=\"").append(p.latitude).append("\" lon=\"").append(p.longitude).append("\">\n")
            p.altitude?.let { append("      <ele>").append("%.2f".format(Locale.US, it)).append("</ele>\n") }
            append("      <time>").append(utc.format(Date(p.time))).append("</time>\n")
            p.speedKmh?.let { append("      <extensions><speedKmh>").append("%.2f".format(Locale.US, it)).append("</speedKmh></extensions>\n") }
            append("    </trkpt>\n")
        }
        append("  </trkseg></trk>\n</gpx>\n")
    }
}

private fun satelliteLandTone(latitude: Double, longitude: Double): Color {
    val a = abs(latitude)
    val variation = sin(Math.toRadians(latitude * 11.0 + longitude * 7.0))
    return when {
        a > 72.0 -> if (variation > 0) Color(0xFFB8C8BC) else Color(0xFFA7BBB2)
        a > 58.0 -> if (variation > 0) Color(0xFF526F51) else Color(0xFF49634B)
        a < 12.0 -> if (variation > 0) Color(0xFF3C7545) else Color(0xFF32663B)
        a < 28.0 -> if (variation > 0.15) Color(0xFF77834A) else Color(0xFF587846)
        a < 45.0 -> if (variation > 0.2) Color(0xFF708052) else Color(0xFF5E784B)
        else -> if (variation > 0) Color(0xFF647957) else Color(0xFF566D51)
    }
}
