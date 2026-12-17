package com.ganday.app

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidationTest {
    @Test
    fun `valid coords accepted`() {
        assertTrue(Place.isValidLatLon(10.7769, 106.7009))
        assertTrue(Place.isValidLatLon(-90.0, -180.0))
        assertTrue(Place.isValidLatLon(90.0, 180.0))
    }

    @Test
    fun `out of range rejected`() {
        assertFalse(Place.isValidLatLon(90.1, 0.0))
        assertFalse(Place.isValidLatLon(0.0, 180.1))
        assertFalse(Place.isValidLatLon(-90.1, 0.0))
    }

    @Test
    fun `NaN rejected`() {
        assertFalse(Place.isValidLatLon(Double.NaN, 106.0))
        assertFalse(Place.isValidLatLon(10.0, Double.NaN))
    }
}

class NormalizeDedupeTest {
    private fun place(name: String, lat: Double, lon: Double, url: String = "", placeId: String? = null) =
        Place(id = "x", name = name, lat = lat, lon = lon, sourceUrl = url, placeId = placeId)

    @Test
    fun `normalize strips vietnamese diacritics`() {
        assertEquals("pho hoa pasteur", Place.normalizeName("Phở Hòa Pasteur"))
        assertEquals("banh mi  dau".replace("  ", " "), Place.normalizeName("Bánh Mì  Đậu"))
        assertEquals("da lat", Place.normalizeName("Đà Lạt"))
    }

    @Test
    fun `same normalized name within 50m is duplicate`() {
        // ~30m apart, names differ only by diacritics/case
        val a = place("Phở Hòa", 10.78340, 106.69570)
        val b = place("pho hoa", 10.78360, 106.69590)
        assertTrue(Place.isDuplicate(a, b))
    }

    @Test
    fun `same normalized name beyond 50m is not duplicate`() {
        // ~500m apart
        val a = place("Phở Hòa", 10.7834, 106.6957)
        val b = place("Phở Hòa", 10.7880, 106.6957)
        assertFalse(Place.isDuplicate(a, b))
    }

    @Test
    fun `different names within 50m but beyond 5m not duplicate`() {
        // ~30m apart but different names
        val a = place("Quán A", 10.78340, 106.69570)
        val b = place("Quán B", 10.78360, 106.69590)
        assertFalse(Place.isDuplicate(a, b))
    }

    @Test
    fun `within 5m always duplicate regardless of name`() {
        val a = place("X", 10.776000, 106.700000)
        val b = place("Y", 10.776009, 106.700000)
        assertTrue(Place.isDuplicate(a, b))
    }

    @Test
    fun `same placeId is duplicate`() {
        val a = place("A", 10.0, 106.0, placeId = "abc")
        val b = place("B", 20.0, 107.0, placeId = "abc")
        assertTrue(Place.isDuplicate(a, b))
    }

    @Test
    fun `same sourceUrl is duplicate`() {
        val url = "https://maps.google.com/?q=10,106"
        assertTrue(Place.isDuplicate(place("A", 10.0, 106.0, url), place("B", 30.0, 108.0, url)))
    }
}

class ExportImportRoundtripTest {
    @Test
    fun `export import roundtrip preserves visited note category`() {
        val original = listOf(
            Place(
                id = "p1", name = "Phở Hòa", address = "260C Pasteur",
                lat = 10.7834, lon = 106.6957, source = PlaceSource.LINK,
                sourceUrl = "https://x", category = PlaceCategory.FOOD,
                city = "HCM", note = "ngon", visited = true, visitedAt = 123L,
                fetchedAt = 100L, createdAt = 99L,
            ),
            Place(
                id = "p2", name = "Cà Phê Vợt", lat = 10.7628, lon = 106.6820,
                category = PlaceCategory.DRINK, visited = false,
            ),
        )
        val json = PlaceStore.exportJson(original)
        val back = PlaceStore.parseImport(json)
        assertEquals(2, back.size)
        val p1 = back.first { it.id == "p1" }
        assertEquals(true, p1.visited)
        assertEquals(123L, p1.visitedAt)
        assertEquals("ngon", p1.note)
        assertEquals(PlaceCategory.FOOD, p1.category)
        assertEquals("HCM", p1.city)
        assertEquals(PlaceSource.LINK, p1.source)
        assertEquals(10.7834, p1.lat, 0.00001)
    }

    @Test
    fun `parse invalid json yields empty not crash`() {
        assertTrue(PlaceStore.parseImport("not json").isEmpty())
        assertTrue(PlaceStore.parseImport("{}").isEmpty())
    }

    @Test
    fun `legacy schema without new fields still parses`() {
        // fixture: pre-Room export format (no source/category/visited fields)
        val legacy = """[{"id":"a1","name":"Bánh Mì 37","address":"37 Nguyễn Trãi","lat":10.77,"lon":106.69,"sourceUrl":"https://maps.app.goo.gl/x","createdAt":1700000000000}]"""
        val parsed = PlaceStore.parseImport(legacy)
        assertEquals(1, parsed.size)
        val p = parsed[0]
        assertEquals("Bánh Mì 37", p.name)
        assertEquals(PlaceSource.MANUAL, p.source)
        assertEquals(PlaceCategory.OTHER, p.category)
        assertFalse(p.visited)
    }

    @Test
    fun `roundtrip through JSONArray preserves ids`() {
        val p = Place(name = "X", lat = 1.0, lon = 2.0)
        val arr = JSONArray()
        arr.put(p.toJson())
        val restored = Place.fromJson(arr.getJSONObject(0))
        assertEquals(p.id, restored.id)
        assertNotEquals("", restored.id)
    }
}

class CoordinateInputTest {
    @Test
    fun `accepts comma and dot decimals`() {
        assertEquals(10.77, Place.parseCoordinateText("10,77")!!, 1e-9)
        assertEquals(10.77, Place.parseCoordinateText("10.77")!!, 1e-9)
        assertEquals(106.70, Place.parseCoordinateText(" 106,70 ")!!, 1e-9)
        assertEquals(-33.868, Place.parseCoordinateText("-33,868")!!, 1e-9)
    }

    @Test
    fun `rejects non numeric coordinates`() {
        assertNull(Place.parseCoordinateText(""))
        assertNull(Place.parseCoordinateText("abc"))
        assertNull(Place.parseCoordinateText("10,7,7"))
    }

    @Test
    fun `source labels are Vietnamese not enum names`() {
        assertEquals("Nhập tay", PlaceSource.MANUAL.labelVi)
        assertEquals("Từ link", PlaceSource.LINK.labelVi)
        assertEquals("Tìm theo tên", PlaceSource.GEOCODER.labelVi)
        assertEquals("Vị trí hiện tại", PlaceSource.CURRENT.labelVi)
        assertTrue(PlaceSource.entries.none { it.labelVi == it.name })
    }

    @Test
    fun `current location source survives json roundtrip`() {
        val place = Place(
            name = "Vị trí hiện tại",
            lat = 10.7769,
            lon = 106.7009,
            source = PlaceSource.CURRENT,
        )
        val back = Place.fromJson(place.toJson())
        assertEquals(PlaceSource.CURRENT, back.source)
        assertEquals(place.lat, back.lat, 0.0)
        assertEquals(place.lon, back.lon, 0.0)
    }
}

class NavigationIntentTest {
    @Test
    fun `motorbike mode string is correct`() {
        val place = Place(name = "X", lat = 10.78, lon = 106.70)
        val uri = "google.navigation:q=${place.lat},${place.lon}&mode=${TravelMode.MOTORBIKE.apiCode}"
        assertEquals("google.navigation:q=10.78,106.7&mode=l", uri)
    }

    @Test
    fun `modes map to correct api codes`() {
        assertEquals("l", TravelMode.MOTORBIKE.apiCode)
        assertEquals("d", TravelMode.CAR.apiCode)
        assertEquals("w", TravelMode.WALK.apiCode)
    }
}
