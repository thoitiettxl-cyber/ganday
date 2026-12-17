package com.ganday.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fixture-driven parser test: 24 Google-Maps-style links covering every shape
 * the app accepts. Each entry: url -> expected (lat, lon) or null when the link
 * carries no coordinates (must fall through to geocoding, never crash).
 */
class ParserFixtureTest {

    private data class Fixture(val url: String, val lat: Double?, val lon: Double?)

    private val fixtures = listOf(
        // !3d!4d embed data
        Fixture("https://www.google.com/maps/place/B%C3%A1nh+M%C3%AC+Hu%E1%BB%B3nh+Hoa/@10.7706,106.6931,17z/data=!3m1!4b1!4m6!3m5!1s0x31752f1c3b7a1e0f:0x0!8m2!3d10.7706!4d106.6931", 10.7706, 106.6931),
        Fixture("https://www.google.com/maps/place/X/data=!4m6!3m5!1s0x0:0x0!8m2!3d10.7769!4d106.7009", 10.7769, 106.7009),
        Fixture("https://www.google.com/maps/place/Y/data=!8m2!3d21.0285!4d105.8542?hl=vi", 21.0285, 105.8542),
        // /maps/place/<name>/@lat,lng
        Fixture("https://www.google.com/maps/place/Phở+Hòa+Pasteur/@10.7834,106.6957,19z", 10.7834, 106.6957),
        Fixture("https://www.google.com/maps/place/C%C3%A0+Ph%C3%AA+V%E1%BB%A3t/@10.7628,106.6820,17z/data=!3m1!4b1", 10.7628, 106.6820),
        Fixture("https://www.google.com/maps/place/Highlands+Coffee/@10.7762,106.7039,18.5z/", 10.7762, 106.7039),
        // bare /maps/@lat,lng
        Fixture("https://www.google.com/maps/@10.7797,106.6920,17z", 10.7797, 106.6920),
        Fixture("https://maps.google.com/maps/@10.7615,106.7025,15z?hl=vi", 10.7615, 106.7025),
        // ?q=lat,lng
        Fixture("https://www.google.com/maps/search/?api=1&query=10.762622,106.660172", 10.762622, 106.660172),
        Fixture("https://maps.google.com/?q=10.7829,106.7006", 10.7829, 106.7006),
        Fixture("https://www.google.com/maps?q=10.7672,106.6950&z=17", 10.7672, 106.6950),
        // ?ll=
        Fixture("https://maps.google.com/?ll=10.7873,106.6922&z=15", 10.7873, 106.6922),
        Fixture("https://maps.google.com/maps?ll=21.0278,105.8342", 21.0278, 105.8342),
        // ?query= numeric
        Fixture("https://www.google.com/maps/search/?api=1&query=10.7762%2C106.7039", 10.7762, 106.7039),
        // /dir/?destination=
        Fixture("https://www.google.com/maps/dir/?api=1&destination=10.7799,106.7017&travelmode=driving", 10.7799, 106.7017),
        Fixture("https://www.google.com/maps/dir/?api=1&origin=Bến+Thành&destination=10.7615,106.7025", 10.7615, 106.7025),
        // negative / southern hemisphere coords
        Fixture("https://www.google.com/maps/@-33.8688,151.2093,15z", -33.8688, 151.2093),
        Fixture("https://www.google.com/maps/place/Rio/data=!8m2!3d-22.9068!4d-43.1729", -22.9068, -43.1729),
        // vietnamese percent-encoded name in place path (coords still parse)
        Fixture("https://www.google.com/maps/place/B%C3%BAn+Ch%E1%BA%A3+145/@10.7672,106.6950,17z", 10.7672, 106.6950),
        // name-only links: no coords -> null (geocode path, never crash)
        Fixture("https://www.google.com/maps/place/Pho+Hoa+Pasteur/", null, null),
        Fixture("https://www.google.com/maps/search/?api=1&query=Phở+Hòa+Pasteur", null, null),
        Fixture("https://www.google.com/maps/place/Some+Place/data=!4m2!3m1!1s0x31752abc:0x0", null, null),
        // short link (redirect resolved at runtime, parser itself yields null)
        Fixture("https://maps.app.goo.gl/AbCdEfGh12345", null, null),
        Fixture("https://goo.gl/maps/xYz123", null, null),
    )

    @Test
    fun `fixture pass rate`() {
        var pass = 0
        val failures = mutableListOf<String>()
        fixtures.forEach { f ->
            val parsed = PlaceResolver.parseLatLonFromUrl(f.url)
            val ok = if (f.lat == null) {
                parsed == null
            } else {
                parsed != null &&
                    kotlin.math.abs(parsed.first - f.lat) < 0.0005 &&
                    kotlin.math.abs(parsed.second - f.lon!!) < 0.0005
            }
            if (ok) pass++ else failures.add("${f.url} -> $parsed (expected ${f.lat},${f.lon})")
        }
        println("PARSER FIXTURES: $pass/${fixtures.size} passed")
        failures.forEach { println("  FAIL: $it") }
        assertTrue("parser failures: $failures", failures.isEmpty())
    }

    @Test
    fun `fixture count is at least 20`() {
        assertTrue(fixtures.size >= 20)
    }
}
