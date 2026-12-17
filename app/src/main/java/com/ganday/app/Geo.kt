package com.ganday.app

import java.util.Locale
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Geo {
    private const val EARTH_RADIUS_M = 6_371_008.8
    val EARTH_RADIUS_M_PUBLIC = EARTH_RADIUS_M

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_M * asin(sqrt(a))
    }

    /** Bearing in degrees, 0 = North, clockwise, normalized to 0..360. */
    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(Math.toRadians(lat2))
        val x = cos(Math.toRadians(lat1)) * sin(Math.toRadians(lat2)) -
            sin(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun formatDistance(meters: Double): String = when {
        meters < 1000 -> "${meters.toInt()} m"
        meters < 10000 -> String.format(Locale.forLanguageTag("vi"), "%.1f km", meters / 1000)
        else -> String.format(Locale.forLanguageTag("vi"), "%.0f km", meters / 1000)
    }
}

enum class Direction8(val labelVi: String, val centerDeg: Double) {
    N("Bắc", 0.0),
    NE("Đông Bắc", 45.0),
    E("Đông", 90.0),
    SE("Đông Nam", 135.0),
    S("Nam", 180.0),
    SW("Tây Nam", 225.0),
    W("Tây", 270.0),
    NW("Tây Bắc", 315.0);

    /** Each sector spans exactly 45°: center ±22.5°. */
    fun contains(bearing: Double, halfAngleDeg: Double = 22.5): Boolean =
        angularDiff(bearing, centerDeg) <= halfAngleDeg

    companion object {
        fun angularDiff(a: Double, b: Double): Double {
            val d = kotlin.math.abs((a - b) % 360.0)
            return if (d > 180.0) 360.0 - d else d
        }

        fun of(bearing: Double): Direction8 {
            val idx = (((bearing + 22.5) % 360.0) / 45.0).toInt()
            return entries[idx % 8]
        }
    }
}

data class PlaceWithDistance(
    val place: Place,
    val distanceM: Double?,
    val bearingDeg: Double?,
)

fun computeDistances(places: List<Place>, here: LatLng?): List<PlaceWithDistance> =
    places.map { place ->
        if (here == null) {
            PlaceWithDistance(place = place, distanceM = null, bearingDeg = null)
        } else {
            PlaceWithDistance(
                place = place,
                distanceM = Geo.haversineMeters(here.lat, here.lon, place.lat, place.lon),
                bearingDeg = Geo.bearingDegrees(here.lat, here.lon, place.lat, place.lon),
            )
        }
    }

/**
 * Sort near→far; when [direction] is selected, filter to that 45° cone and sort
 * by distance within the group (for the "đi một lèo cùng trục" use case).
 * Items without a location fix keep original order and sink to the end.
 */
fun filterAndSort(
    items: List<PlaceWithDistance>,
    direction: Direction8?,
): List<PlaceWithDistance> {
    val withFix = items.filter { it.distanceM != null && it.bearingDeg != null }
    val withoutFix = items.filter { it.distanceM == null }
    val filtered = withFix.filter { direction == null || direction.contains(it.bearingDeg!!) }
    return filtered.sortedBy { it.distanceM!! } + withoutFix
}

// ---------- corridor ("Cùng tuyến") ----------

data class CorridorPoint(
    val place: Place,
    val alongM: Double,   // s: distance along the C->T axis from C
    val acrossM: Double,  // w: signed perpendicular offset from the axis
    val distFromHereM: Double, // dCP
)

object Corridor {
    const val PLANAR_MAX_D_M = 50_000.0
    const val MIN_WIDTH_M = 100.0
    const val DEFAULT_WIDTH_KM = 0.7f
    const val MIN_SLIDER_KM = 0.2f
    const val MAX_SLIDER_KM = 3.0f
    const val WIDTH_FRACTION = 0.25

    /**
     * Effective corridor half-width for an axis of length [dMeters] and slider
     * cap [widthMaxMeters]: W = max(100 m, min(Wmax, 0.25 * D)).
     */
    fun effectiveWidthMeters(dMeters: Double, widthMaxMeters: Double): Double =
        maxOf(MIN_WIDTH_M, minOf(widthMaxMeters, WIDTH_FRACTION * dMeters))

    /** Same formula with the slider value expressed in km. */
    fun effectiveWidthMetersForKm(dMeters: Double, widthMaxKm: Float): Double =
        effectiveWidthMeters(dMeters, widthMaxKm * 1000.0)

    /**
     * Signed along-track (s) and cross-track (w) of P relative to axis C->T.
     * Uses a local planar projection when D = dCT <= 50 km; spherical
     * cross-track/along-track for longer distances.
     */
    fun project(c: LatLng, t: LatLng, p: LatLng): Pair<Double, Double> {
        val dCT = Geo.haversineMeters(c.lat, c.lon, t.lat, t.lon)
        val dCP = Geo.haversineMeters(c.lat, c.lon, p.lat, p.lon)
        if (dCP == 0.0) return 0.0 to 0.0
        return if (dCT <= PLANAR_MAX_D_M) {
            // local planar projection, meters per degree
            val lat0 = Math.toRadians(c.lat)
            val mPerDegLat = 111_132.954
            val mPerDegLon = mPerDegLat * kotlin.math.cos(lat0)
            val tx = (t.lon - c.lon) * mPerDegLon
            val ty = (t.lat - c.lat) * mPerDegLat
            val px = (p.lon - c.lon) * mPerDegLon
            val py = (p.lat - c.lat) * mPerDegLat
            val len = kotlin.math.hypot(tx, ty)
            if (len == 0.0) return 0.0 to 0.0
            val ux = tx / len
            val uy = ty / len
            val s = px * ux + py * uy
            val w = px * uy - py * ux // positive = right of axis
            s to w
        } else {
            val r = Geo.EARTH_RADIUS_M_PUBLIC
            val brgCT = Math.toRadians(Geo.bearingDegrees(c.lat, c.lon, t.lat, t.lon))
            val brgCP = Math.toRadians(Geo.bearingDegrees(c.lat, c.lon, p.lat, p.lon))
            val xtd = kotlin.math.asin(
                kotlin.math.sin(dCP / r) * kotlin.math.sin(brgCP - brgCT),
            ) * r
            val cosPart = kotlin.math.cos(dCP / r) / kotlin.math.cos(xtd / r)
            val atd = kotlin.math.acos(cosPart.coerceIn(-1.0, 1.0)) * r
            // acos loses the behind/ahead sign: bearing difference > 90° means behind C
            val angleDiff = kotlin.math.abs(
                ((brgCP - brgCT + Math.PI * 3) % (Math.PI * 2)) - Math.PI,
            )
            val s = if (angleDiff > Math.PI / 2) -atd else atd
            s to xtd
        }
    }

    /**
     * Keep P when 0 <= s <= D and |w| <= W, where
     * W = max(0.1 km, min(Wmax, 0.25 * D)).
     * Points behind C, past T, outside the corridor, or co-located with T are
     * excluded. Sorted stably by along-track distance s.
     */
    fun filter(
        places: List<Place>,
        c: LatLng,
        t: Place,
        widthMaxMeters: Double,
    ): List<CorridorPoint> {
        val D = Geo.haversineMeters(c.lat, c.lon, t.lat, t.lon)
        if (D == 0.0) return emptyList()
        val W = effectiveWidthMeters(D, widthMaxMeters)
        val out = ArrayList<CorridorPoint>()
        for (p in places) {
            if (p.id == t.id) continue
            val (s, w) = project(c, LatLng(t.lat, t.lon), LatLng(p.lat, p.lon))
            val dcp = Geo.haversineMeters(c.lat, c.lon, p.lat, p.lon)
            val atDestination = kotlin.math.abs(s - D) <= 1.0 && kotlin.math.abs(w) <= 1.0
            if (s < 0.0 || s > D || kotlin.math.abs(w) > W || atDestination) continue
            out.add(CorridorPoint(p, s, w, dcp))
        }
        // stable sort by s: equal s keeps original order (sortedBy is stable in Kotlin)
        return out.sortedBy { it.alongM }
    }

    /** Total real distance C -> each selected point in s-order -> T. */
    fun totalPathMeters(c: LatLng, points: List<CorridorPoint>, t: Place): Double {
        var total = 0.0
        var prev = c
        for (pt in points) {
            total += Geo.haversineMeters(prev.lat, prev.lon, pt.place.lat, pt.place.lon)
            prev = LatLng(pt.place.lat, pt.place.lon)
        }
        total += Geo.haversineMeters(prev.lat, prev.lon, t.lat, t.lon)
        return total
    }
}
