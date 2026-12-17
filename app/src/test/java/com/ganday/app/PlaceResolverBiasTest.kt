package com.ganday.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceResolverBiasTest {

    private val hcmc = LatLng(10.7769, 106.7009)

    @Test
    fun `search box is centered on current location`() {
        val box = PlaceResolver.searchBox(hcmc, 50.0)
        assertEquals(hcmc.lat, (box.south + box.north) / 2.0, 1e-9)
        assertEquals(hcmc.lon, (box.west + box.east) / 2.0, 1e-9)
        assertTrue(box.south < hcmc.lat && box.north > hcmc.lat)
        assertTrue(box.west < hcmc.lon && box.east > hcmc.lon)
        // 50 km is ~0.45 degree latitude; at latitude 10.8 longitude degrees are slightly wider.
        assertEquals(0.898, box.north - box.south, 0.01)
        assertTrue(box.east - box.west > box.north - box.south)
    }

    @Test
    fun `search box stays inside valid coordinates at high latitude`() {
        val box = PlaceResolver.searchBox(LatLng(89.9, 179.9), 50.0)
        assertTrue(box.north <= 90.0)
        assertTrue(box.south >= -90.0)
        assertTrue(box.west >= -180.0)
        assertTrue(box.east <= 180.0)
    }

    @Test
    fun `nominatim url carries viewbox and bounded flag`() {
        val box = PlaceResolver.searchBox(hcmc, 50.0)
        val url = PlaceResolver.nominatimSearchUrl("Chè", box, bounded = true, countryCode = null)
        assertTrue(url.contains("q=Ch%C3%A8"))
        assertTrue(url.contains("viewbox=${box.west},${box.north},${box.east},${box.south}"))
        assertTrue(url.contains("bounded=1"))
        assertTrue(url.contains("accept-language=vi"))
        assertFalse(url.contains("countrycodes="))
    }

    @Test
    fun `nominatim country fallback restricts to the current country`() {
        val box = PlaceResolver.searchBox(hcmc, 50.0)
        val url = PlaceResolver.nominatimSearchUrl("Chè", box, bounded = false, countryCode = "vn")
        assertTrue(url.contains("bounded=0"))
        assertTrue(url.contains("countrycodes=vn"))
    }

    @Test
    fun `results are sorted nearest first so foreign duplicate does not win`() {
        val benThanh = ResolvedPlace("Chợ Bến Thành", "Quận 1", 10.7725, 106.6980)
        val vietnam = ResolvedPlace("Chè", "Quảng Ninh, Việt Nam", 21.0636, 106.5256)
        val swiss = ResolvedPlace("Chè", "Valais, Thụy Sĩ", 46.9797, 5.3163)

        val sorted = PlaceResolver.sortByDistance(listOf(swiss, vietnam, benThanh), hcmc)

        assertEquals(listOf("Chợ Bến Thành", "Chè", "Chè"), sorted.map { it.name })
        assertEquals("Quảng Ninh, Việt Nam", sorted[1].address)
        assertEquals("Valais, Thụy Sĩ", sorted[2].address)
    }

    @Test
    fun `distance sorting uses real geographic distance`() {
        val near = ResolvedPlace("Gần", "", 10.78, 106.70)
        val far = ResolvedPlace("Xa", "", 46.98, 5.32)
        val sorted = PlaceResolver.sortByDistance(listOf(far, near), hcmc)
        assertEquals("Gần", sorted.first().name)
    }
}
