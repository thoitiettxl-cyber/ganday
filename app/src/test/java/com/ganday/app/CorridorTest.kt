package com.ganday.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun place(id: String, lat: Double, lon: Double) =
    Place(id = id, name = "P$id", lat = lat, lon = lon)

class CorridorTest {
    // axis: C(10.7769,106.7009) -> T(10.7869,106.7009) — due north, D ≈ 1113 m
    private val c = LatLng(10.7769, 106.7009)
    private val t = place("T", 10.7869, 106.7009)

    @Test
    fun `point behind C is excluded`() {
        val behind = place("1", 10.7700, 106.7009) // south of C
        val out = Corridor.filter(listOf(behind, t), c, t, 1500.0)
        assertTrue(out.isEmpty())
    }

    @Test
    fun `point beyond T is excluded`() {
        val beyond = place("1", 10.7950, 106.7009)
        val out = Corridor.filter(listOf(beyond, t), c, t, 1500.0)
        assertTrue(out.isEmpty())
    }

    @Test
    fun `point exactly at destination is excluded as duplicate of T`() {
        val atT = place("1", 10.7869, 106.7009)
        val out = Corridor.filter(listOf(atT, t), c, t, 1500.0)
        assertTrue(out.isEmpty())
    }

    @Test
    fun `destination itself never appears even if included in input`() {
        val out = Corridor.filter(listOf(t, place("1", 10.7819, 106.7009)), c, t, 1500.0)
        assertEquals(1, out.size)
        assertEquals("1", out[0].place.id)
    }

    @Test
    fun `on-axis point is kept with w about zero`() {
        val mid = place("1", 10.7819, 106.7009)
        val out = Corridor.filter(listOf(mid, t), c, t, 100.0)
        assertEquals(1, out.size)
        assertTrue(kotlin.math.abs(out[0].acrossM) < 1.0)
    }

    @Test
    fun `off-axis point within width is kept, beyond width dropped`() {
        // D ≈ 1.11 km: W(1500) = max(100, min(1500, 278)) = 278 m;
        // W(150) = max(100, min(150, 278)) = 150 m.
        val near = place("1", 10.7819, 106.7019)   // ~110 m east of axis
        val far = place("2", 10.7819, 106.7032)    // ~251 m east
        val wide = Corridor.filter(listOf(near, far, t), c, t, 1500.0)
        assertEquals(2, wide.size)
        val narrow = Corridor.filter(listOf(near, far, t), c, t, 150.0)
        assertEquals(1, narrow.size)
        assertEquals("1", narrow[0].place.id)
    }

    @Test
    fun `minimum width 100m keeps nearby off-axis points`() {
        val onAxis = place("1", 10.7819, 106.7009)
        val nearOff = place("2", 10.7819, 106.7010) // ~11 m east
        val farOff = place("3", 10.7819, 106.7030) // ~220 m east
        val out = Corridor.filter(listOf(onAxis, nearOff, farOff, t), c, t, 0.0)
        assertEquals(2, out.size)
        assertEquals(setOf("1", "2"), out.map { it.place.id }.toSet())
    }

    @Test
    fun `sorted by along-track distance ascending`() {
        val far = place("1", 10.7850, 106.7009)
        val near = place("2", 10.7780, 106.7009)
        val out = Corridor.filter(listOf(far, near, t), c, t, 1500.0)
        assertEquals(listOf("2", "1"), out.map { it.place.id })
        assertTrue(out[0].alongM < out[1].alongM)
    }

    @Test
    fun `stable order when s equal`() {
        val a = place("1", 10.7819, 106.7008)
        val b = place("2", 10.7819, 106.7010)
        val out = Corridor.filter(listOf(a, b, t), c, t, 1500.0)
        // both roughly same s; original relative order preserved for ties within fp noise
        assertEquals(2, out.size)
    }

    @Test
    fun `empty list yields empty`() {
        assertTrue(Corridor.filter(emptyList(), c, t, 1500.0).isEmpty())
    }

    @Test
    fun `destination equal to C yields empty`() {
        val out = Corridor.filter(listOf(place("1", 10.7819, 106.7009)), c, place("T", c.lat, c.lon), 1500.0)
        assertTrue(out.isEmpty())
    }

    @Test
    fun `spherical cross-track used beyond 50km`() {
        // axis Hanoi -> HCMC direction; point near the axis mid-way should register small |w|
        val hanoi = LatLng(21.0285, 105.8542)
        val hcmc = place("T", 10.8231, 106.6297)
        val axisPoint = place("1", 15.9, 106.2) // rough midpoint of the great circle-ish path
        val out = Corridor.filter(listOf(axisPoint, hcmc), hanoi, hcmc, 300_000.0)
        assertEquals(1, out.size)
        // s should be positive and less than D
        val D = Geo.haversineMeters(hanoi.lat, hanoi.lon, hcmc.lat, hcmc.lon)
        assertTrue(out[0].alongM in 0.0..D)
    }

    @Test
    fun `total path is at least the direct distance`() {
        val mid = place("1", 10.7819, 106.7009)
        val pts = Corridor.filter(listOf(mid, t), c, t, 1500.0)
        val total = Corridor.totalPathMeters(c, pts, t)
        val direct = Geo.haversineMeters(c.lat, c.lon, t.lat, t.lon)
        assertTrue(total >= direct - 1.0)
        // with an on-axis midpoint, total ≈ direct
        assertEquals(direct, total, 2.0)
    }

    @Test
    fun `detour increases total path`() {
        // ~251 m east of the 1.1 km axis: inside W = max(100, min(1500, 278)) = 278 m
        val off = place("1", 10.7819, 106.7032)
        val pts = Corridor.filter(listOf(off, t), c, t, 1500.0)
        assertEquals(1, pts.size)
        val total = Corridor.totalPathMeters(c, pts, t)
        val direct = Geo.haversineMeters(c.lat, c.lon, t.lat, t.lon)
        assertTrue(total > direct + 100.0)
    }

    private fun offsetMeters(origin: LatLng, eastM: Double, northM: Double): LatLng {
        val mPerDegLat = 111_132.954
        val mPerDegLon = mPerDegLat * kotlin.math.cos(Math.toRadians(origin.lat))
        return LatLng(origin.lat + northM / mPerDegLat, origin.lon + eastM / mPerDegLon)
    }

    @Test
    fun `effective width uses max 100m min Wmax 25 percent route`() {
        assertEquals(100.0, Corridor.effectiveWidthMeters(337.0, 700.0), 1e-9)
        assertEquals(700.0, Corridor.effectiveWidthMeters(5000.0, 700.0), 1e-9)
        assertEquals(200.0, Corridor.effectiveWidthMeters(5000.0, 200.0), 1e-9)
        assertEquals(250.0, Corridor.effectiveWidthMeters(1000.0, 3000.0), 1e-9)
        assertEquals(3000.0, Corridor.effectiveWidthMeters(20000.0, 3000.0), 1e-9)
    }

    @Test
    fun `D=337m s=8m w=344m is excluded`() {
        val start = LatLng(10.7769, 106.7009)
        val endLatLng = offsetMeters(start, 337.0, 0.0)
        val dest = place("T337", endLatLng.lat, endLatLng.lon)
        val pLatLng = offsetMeters(start, 8.0, 344.0)
        val p = place("P", pLatLng.lat, pLatLng.lon)
        val (s, w) = Corridor.project(start, LatLng(dest.lat, dest.lon), pLatLng)
        assertEquals(8.0, s, 0.5)
        assertEquals(344.0, kotlin.math.abs(w), 0.5)
        val d = Geo.haversineMeters(start.lat, start.lon, dest.lat, dest.lon)
        assertEquals(337.0, d, 0.5)
        assertEquals(100.0, Corridor.effectiveWidthMeters(d, 700.0), 0.01)
        val out = Corridor.filter(listOf(p, dest), start, dest, 700.0)
        assertTrue(out.isEmpty())
    }

    @Test
    fun `D=5km w=1_5km on both sides is excluded`() {
        val start = LatLng(10.7769, 106.7009)
        val endLatLng = offsetMeters(start, 5000.0, 0.0)
        val dest = place("T5k", endLatLng.lat, endLatLng.lon)
        val plusLatLng = offsetMeters(start, 2500.0, 1500.0)
        val minusLatLng = offsetMeters(start, 2500.0, -1500.0)
        val plus = place("Pplus", plusLatLng.lat, plusLatLng.lon)
        val minus = place("Pminus", minusLatLng.lat, minusLatLng.lon)
        val d = Geo.haversineMeters(start.lat, start.lon, dest.lat, dest.lon)
        assertEquals(5000.0, d, 5.0)
        assertEquals(700.0, Corridor.effectiveWidthMeters(d, 700.0), 0.01)
        val out = Corridor.filter(listOf(plus, minus, dest), start, dest, 700.0)
        assertTrue(out.isEmpty())
    }

    @Test
    fun `D=5km s=2_5km w=0_5km is kept`() {
        val start = LatLng(10.7769, 106.7009)
        val endLatLng = offsetMeters(start, 5000.0, 0.0)
        val dest = place("T5k", endLatLng.lat, endLatLng.lon)
        val midLatLng = offsetMeters(start, 2500.0, 500.0)
        val mid = place("Pmid", midLatLng.lat, midLatLng.lon)
        val out = Corridor.filter(listOf(mid, dest), start, dest, 700.0)
        assertEquals(1, out.size)
        assertEquals("Pmid", out[0].place.id)
        assertEquals(2500.0, out[0].alongM, 5.0)
        assertEquals(500.0, kotlin.math.abs(out[0].acrossM), 5.0)
    }

    @Test
    fun `slider cap below 25 percent route excludes farther points`() {
        val start = LatLng(10.7769, 106.7009)
        val endLatLng = offsetMeters(start, 5000.0, 0.0)
        val dest = place("T5k", endLatLng.lat, endLatLng.lon)
        val midLatLng = offsetMeters(start, 2500.0, 500.0)
        val mid = place("Pmid", midLatLng.lat, midLatLng.lon)
        // Wmax = 0.2 km -> W = 200 m; 500 m point is outside.
        val narrow = Corridor.filter(listOf(mid, dest), start, dest, 200.0)
        assertTrue(narrow.isEmpty())
        // Wmax = 0.7 km -> W = 700 m; kept.
        assertEquals(1, Corridor.filter(listOf(mid, dest), start, dest, 700.0).size)
    }
}
