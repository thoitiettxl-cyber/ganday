package com.ganday.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoTest {
    @Test
    fun `haversine hanoi to hcmc is about 1136km`() {
        val d = Geo.haversineMeters(21.0285, 105.8542, 10.8231, 106.6297)
        assertEquals(1_137_000.0, d, 60_000.0)
    }

    @Test
    fun `haversine zero distance for same point`() {
        assertEquals(0.0, Geo.haversineMeters(10.0, 106.0, 10.0, 106.0), 0.001)
    }

    @Test
    fun `haversine small distance is accurate`() {
        // 0.001 deg lat ≈ 111.195 m with R = 6371008.8
        val d = Geo.haversineMeters(10.0, 106.0, 10.001, 106.0)
        assertEquals(111.19, d, 0.5)
    }

    @Test
    fun `bearing due east is about 90`() {
        val b = Geo.bearingDegrees(10.0, 106.0, 10.0, 107.0)
        assertEquals(90.0, b, 2.0)
    }

    @Test
    fun `bearing due north is about 0`() {
        val b = Geo.bearingDegrees(10.0, 106.0, 11.0, 106.0)
        assertTrue(b < 2.0 || b > 358.0)
    }

    @Test
    fun `bearing normalized to 0-360`() {
        val b = Geo.bearingDegrees(10.0, 106.0, 10.0, 105.0)
        assertTrue(b in 0.0..360.0)
        assertEquals(270.0, b, 2.0)
    }

    @Test
    fun `format distance uses meters below 1km`() {
        assertEquals("850 m", Geo.formatDistance(850.0))
    }

    @Test
    fun `format distance uses km above 1km`() {
        assertTrue(Geo.formatDistance(1500.0).endsWith("km"))
    }
}

class Direction8Test {
    @Test
    fun `north sector contains bearing 0`() {
        assertTrue(Direction8.N.contains(0.0))
    }

    @Test
    fun `north sector contains bearing 22`() {
        assertTrue(Direction8.N.contains(22.0))
    }

    @Test
    fun `north sector contains bearing 350`() {
        assertTrue(Direction8.N.contains(350.0))
    }

    @Test
    fun `north sector excludes bearing 23 - exact 45 degree sectors`() {
        assertFalse(Direction8.N.contains(23.0))
    }

    @Test
    fun `sectors do not overlap`() {
        // bearing 30 must belong to exactly one sector (NE: 22.5..67.5)
        val count = Direction8.entries.count { it.contains(30.0) }
        assertEquals(1, count)
    }

    @Test
    fun `sector of bearing 90 is east`() {
        assertEquals(Direction8.E, Direction8.of(90.0))
    }

    @Test
    fun `sector of bearing 210 is south west`() {
        assertEquals(Direction8.SW, Direction8.of(210.0))
    }

    @Test
    fun `angular diff wraps around`() {
        assertEquals(20.0, Direction8.angularDiff(350.0, 10.0), 0.001)
    }
}

class FilterSortTest {
    private fun item(lat: Double, lon: Double, name: String) = PlaceWithDistance(
        place = Place(id = name, name = name, lat = lat, lon = lon),
        distanceM = Geo.haversineMeters(10.0, 106.0, lat, lon),
        bearingDeg = Geo.bearingDegrees(10.0, 106.0, lat, lon),
    )

    @Test
    fun `sorts near to far`() {
        val items = listOf(
            item(11.0, 106.0, "far-north"),
            item(10.001, 106.0, "near"),
            item(10.01, 106.0, "mid"),
        )
        val sorted = filterAndSort(items, null)
        assertEquals(listOf("near", "mid", "far-north"), sorted.map { it.place.name })
    }

    @Test
    fun `direction filter keeps only cone and sorts within`() {
        val items = listOf(
            item(11.0, 106.0, "north-far"),
            item(10.001, 106.0, "north-near"),
            item(10.0, 107.0, "east"),
        )
        val filtered = filterAndSort(items, Direction8.N)
        assertEquals(listOf("north-near", "north-far"), filtered.map { it.place.name })
    }

    @Test
    fun `null direction keeps everything`() {
        val items = listOf(
            item(11.0, 106.0, "north"),
            item(9.0, 105.0, "southwest"),
        )
        assertEquals(2, filterAndSort(items, null).size)
    }

    @Test
    fun `items without fix sink to end`() {
        val noFix = PlaceWithDistance(
            place = Place(id = "nofix", name = "nofix", lat = 0.0, lon = 0.0),
            distanceM = null,
            bearingDeg = null,
        )
        val withFix = item(10.001, 106.0, "near")
        val sorted = filterAndSort(listOf(noFix, withFix), null)
        assertEquals("near", sorted.first().place.name)
        assertEquals("nofix", sorted.last().place.name)
    }

    @Test
    fun `computeDistances without location yields nulls`() {
        val items = computeDistances(
            listOf(Place(id = "a", name = "a", lat = 10.0, lon = 106.0)),
            null,
        )
        assertNull(items.first().distanceM)
        assertNull(items.first().bearingDeg)
    }
}

class UrlParseTest {
    @Test
    fun `parses at-coords url`() {
        val url = "https://www.google.com/maps/place/Phở+Hòa/@10.7719,106.6983,17z/data=!3m1!4b1"
        val ll = PlaceResolver.parseLatLonFromUrl(url)
        assertNotNull(ll)
        assertEquals(10.7719, ll!!.first, 0.0001)
        assertEquals(106.6983, ll.second, 0.0001)
    }

    @Test
    fun `parses bare at-coords url`() {
        val ll = PlaceResolver.parseLatLonFromUrl("https://www.google.com/maps/@10.7797,106.6920,17z")
        assertNotNull(ll)
        assertEquals(10.7797, ll!!.first, 0.0001)
    }

    @Test
    fun `parses 3d4d data url`() {
        val url = "https://www.google.com/maps/place/X/data=!3m1!4b1!4m6!3m5!1s0x0:0x0!8m2!3d10.7769!4d106.7009"
        val ll = PlaceResolver.parseLatLonFromUrl(url)
        assertNotNull(ll)
        assertEquals(10.7769, ll!!.first, 0.0001)
        assertEquals(106.7009, ll.second, 0.0001)
    }

    @Test
    fun `parses q param coords`() {
        val ll = PlaceResolver.parseLatLonFromUrl("https://www.google.com/maps/search/?api=1&query=10.762622,106.660172")
        assertNotNull(ll)
        assertEquals(10.762622, ll!!.first, 0.0001)
    }

    @Test
    fun `parses ll param coords`() {
        val ll = PlaceResolver.parseLatLonFromUrl("https://maps.google.com/?ll=10.762622,106.660172&z=15")
        assertNotNull(ll)
    }

    @Test
    fun `returns null for name-only url`() {
        assertNull(PlaceResolver.parseLatLonFromUrl("https://www.google.com/maps/place/Some+Name/"))
    }

    @Test
    fun `returns null for q name url`() {
        assertNull(PlaceResolver.parseLatLonFromUrl("https://www.google.com/maps/search/?api=1&query=Pho+Hoa"))
    }
}

class DedupeTest {
    private fun place(lat: Double, lon: Double, url: String = "") =
        Place(id = "x", name = "x", lat = lat, lon = lon, sourceUrl = url)

    @Test
    fun `within 5m is duplicate`() {
        // ~1m apart
        val a = place(10.776000, 106.700000)
        val b = place(10.776009, 106.700000)
        assertTrue(Place.isDuplicate(a, b))
    }

    @Test
    fun `beyond 5m with different names is not duplicate`() {
        // ~11m apart, different names — proximity alone (5m rule) does not trigger
        val a = Place(id = "a", name = "Quán A", lat = 10.776000, lon = 106.700000)
        val b = Place(id = "b", name = "Quán B", lat = 10.776100, lon = 106.700000)
        assertFalse(Place.isDuplicate(a, b))
    }

    @Test
    fun `same source url is duplicate regardless of distance`() {
        val a = place(10.0, 106.0, "https://maps.app.goo.gl/abc")
        val b = place(20.0, 105.0, "https://maps.app.goo.gl/abc")
        assertTrue(Place.isDuplicate(a, b))
    }

    @Test
    fun `findDuplicateOf locates existing entry`() {
        val existing = listOf(place(10.776, 106.7))
        val candidate = place(10.776001, 106.700001)
        assertNotNull(Place.findDuplicateOf(candidate, existing))
        assertNull(Place.findDuplicateOf(place(11.0, 107.0), existing))
    }
}

class PlaceJsonTest {
    @Test
    fun `place json roundtrips all fields`() {
        val place = Place(
            id = "a",
            name = "Phở Hòa",
            address = "260C Pasteur",
            lat = 10.77,
            lon = 106.69,
            sourceUrl = "https://maps.app.goo.gl/x",
            createdAt = 12345L,
        )
        assertEquals(place, Place.fromJson(place.toJson()))
    }
}
