package com.ganday.app

import android.content.Context
import android.location.Geocoder
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.cos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

data class ResolvedPlace(
    val name: String,
    val address: String,
    val lat: Double,
    val lon: Double,
    val sourceUrl: String = "",
)

sealed interface ResolveResult {
    data class Direct(val place: ResolvedPlace) : ResolveResult
    data class Candidates(val places: List<ResolvedPlace>) : ResolveResult
    data class Failure(val messageVi: String) : ResolveResult
}

class PlaceResolver(private val context: Context) {

    suspend fun resolve(inputRaw: String, near: LatLng? = null): ResolveResult = withContext(Dispatchers.IO) {
        runCatching {
            val input = inputRaw.trim()
            if (input.isEmpty()) return@runCatching ResolveResult.Failure("Chưa nhập gì — dán link Maps hoặc gõ tên quán")

            val looksLikeUrl = input.startsWith("http://") || input.startsWith("https://") ||
                input.contains("google.com/maps") || input.contains("maps.app.goo.gl") || input.contains("goo.gl/maps")

            if (looksLikeUrl) {
                val url = extractUrl(input) ?: input
                return@runCatching resolveUrl(url, near)
            }
            geocodeByName(input, null, near)
        }.getOrElse {
            ResolveResult.Failure("Lỗi mạng — kiểm tra kết nối rồi thử lại")
        }
    }

    private fun extractUrl(text: String): String? =
        Regex("""https?://\S+""").find(text)?.value

    private suspend fun resolveUrl(urlString: String, near: LatLng?): ResolveResult {
        var url = urlString
        if (url.contains("maps.app.goo.gl") || url.contains("goo.gl")) {
            url = followRedirects(url)
                ?: return ResolveResult.Failure("Không mở được link rút gọn này")
        }

        parseLatLonFromUrl(url)?.let { (lat, lon) ->
            val name = extractNameHint(url)
                ?: reverseGeocodeName(lat, lon)
                ?: ""
            return ResolveResult.Direct(
                ResolvedPlace(name = name, address = "", lat = lat, lon = lon, sourceUrl = urlString),
            )
        }

        // No coords in URL — maybe ?q=<name> or place name path: geocode it
        extractQueryHint(url)?.let { hint ->
            return geocodeByName(hint, urlString, near)
        }
        extractNameHint(url)?.let { hint ->
            return geocodeByName(hint, urlString, near)
        }
        return ResolveResult.Failure("Link này không có vị trí — thử link khác hoặc gõ tên quán")
    }

    private suspend fun geocodeByName(query: String, sourceUrl: String?, near: LatLng?): ResolveResult {
        if (near != null) {
            // 1) Tìm sát vị trí hiện tại (±50 km), ưu tiên Google Geocoder rồi OSM.
            val nearBox = searchBox(near, NEAR_RADIUS_KM)
            geocodeWithAndroid(query, sourceUrl, nearBox, countryFilter = null)
                ?.takeIf { it.isNotEmpty() }
                ?.let { return toResult(query, it, near) }
            geocodeWithNominatim(query, sourceUrl, nearBox, bounded = true, countryCode = null)
                .takeIf { it.isNotEmpty() }
                ?.let { return toResult(query, it, near) }

            // 2) Mở rộng cùng vùng (±300 km) trước khi tìm toàn quốc.
            val wideBox = searchBox(near, WIDE_RADIUS_KM)
            geocodeWithAndroid(query, sourceUrl, wideBox, countryFilter = null)
                ?.takeIf { it.isNotEmpty() }
                ?.let { return toResult(query, it, near) }
            geocodeWithNominatim(query, sourceUrl, wideBox, bounded = true, countryCode = null)
                .takeIf { it.isNotEmpty() }
                ?.let { return toResult(query, it, near) }

            // 3) Không có gần đó: chỉ tìm trong cùng quốc gia với vị trí hiện tại.
            //    Tránh chọn nhầm địa danh trùng tên ở quốc gia khác (VD "Chè" ở Thụy Sĩ).
            val country = nearCountryAndroid(near) ?: nearCountryNominatim(near)
            if (!country.isNullOrBlank()) {
                geocodeWithAndroid(query, sourceUrl, null, countryFilter = country)
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { return toResult(query, it, near) }
                val countrywide = geocodeWithNominatim(query, sourceUrl, nearBox, bounded = false, countryCode = country)
                if (countrywide.isNotEmpty()) return toResult(query, countrywide, near)
            }
            return ResolveResult.Failure(
                "Không tìm thấy \"$query\" gần vị trí của bạn — thử tên cụ thể hơn, dán link Google Maps hoặc nhập toạ độ tay",
            )
        }

        // No GPS fix: global lookup (old behavior), with Android Geocoder first then OSM.
        geocodeWithAndroid(query, sourceUrl, box = null, countryFilter = null)
            ?.takeIf { it.isNotEmpty() }
            ?.let { return toResult(query, it, null) }
        val places = geocodeWithNominatim(query, sourceUrl, box = null, bounded = false, countryCode = null)
        if (places.isNotEmpty()) return toResult(query, places, null)
        return ResolveResult.Failure("Không tìm thấy \"$query\" — thử tên khác hoặc nhập tay toạ độ")
    }

    private fun toResult(query: String, raw: List<ResolvedPlace>, near: LatLng?): ResolveResult {
        val sorted = if (near != null) sortByDistance(raw, near) else raw
        val distinct = sorted.distinctBy { "${it.lat},${it.lon}" }.take(5)
        if (distinct.isEmpty()) {
            return ResolveResult.Failure("Không tìm thấy \"$query\" — thử tên khác hoặc nhập tay toạ độ")
        }
        val only = distinct.first()
        val closeEnough = near == null ||
            Geo.haversineMeters(near.lat, near.lon, only.lat, only.lon) <= DIRECT_MAX_METERS
        return if (distinct.size == 1 && closeEnough) {
            ResolveResult.Direct(only)
        } else {
            ResolveResult.Candidates(distinct)
        }
    }

    private suspend fun geocodeWithAndroid(
        query: String,
        sourceUrl: String?,
        box: SearchBox?,
        countryFilter: String?,
    ): List<ResolvedPlace>? {
        if (!Geocoder.isPresent()) return null
        val results = withTimeoutOrNull(GEOCODER_TIMEOUT_MS) {
            suspendCancellableCoroutine<List<android.location.Address>?> { cont ->
            try {
                val listener = object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: List<android.location.Address>) {
                        if (cont.isActive) cont.resume(addresses)
                    }

                    override fun onError(errorMessage: String?) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
                val geocoder = Geocoder(context)
                if (box != null) {
                    geocoder.getFromLocationName(
                        query,
                        8,
                        box.south,
                        box.west,
                        box.north,
                        box.east,
                        listener,
                    )
                } else {
                    geocoder.getFromLocationName(query, 8, listener)
                }
            } catch (t: Throwable) {
                if (cont.isActive) cont.resume(null)
            }
            }
        } ?: return null
        val filtered = if (countryFilter.isNullOrBlank()) {
            results
        } else {
            results.filter { it.countryCode?.equals(countryFilter, ignoreCase = true) == true }
        }
        return filtered.map { addr ->
            ResolvedPlace(
                name = addr.featureName?.takeIf { it.isNotBlank() && !it.matches(Regex("""[\d.,\s-]+""")) }
                    ?: query.trim(),
                address = (0..addr.maxAddressLineIndex.coerceAtLeast(0))
                    .mapNotNull { addr.getAddressLine(it) }
                    .firstOrNull().orEmpty(),
                lat = addr.latitude,
                lon = addr.longitude,
                sourceUrl = sourceUrl.orEmpty(),
            )
        }.distinctBy { "${it.lat},${it.lon}" }
    }

    private suspend fun nearCountryAndroid(near: LatLng): String? {
        if (!Geocoder.isPresent()) return null
        val addresses = withTimeoutOrNull(GEOCODER_TIMEOUT_MS) {
            suspendCancellableCoroutine<List<android.location.Address>?> { cont ->
                try {
                    Geocoder(context).getFromLocation(
                        near.lat,
                        near.lon,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: List<android.location.Address>) {
                                if (cont.isActive) cont.resume(addresses)
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        },
                    )
                } catch (t: Throwable) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        return addresses?.firstOrNull()?.countryCode?.takeIf { it.isNotBlank() }?.lowercase()
    }

    private suspend fun nearCountryNominatim(near: LatLng): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "https://nominatim.openstreetmap.org/reverse?lat=${near.lat}&lon=${near.lon}" +
                    "&format=jsonv2&addressdetails=1&accept-language=vi"
                val obj = JSONObject(httpGet(url))
                obj.optJSONObject("address")
                    ?.optString("country_code")
                    ?.takeIf { it.isNotBlank() }
                    ?.lowercase()
            }.getOrNull()
        }

    private suspend fun geocodeWithNominatim(
        query: String,
        sourceUrl: String?,
        box: SearchBox?,
        bounded: Boolean,
        countryCode: String?,
    ): List<ResolvedPlace> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = nominatimSearchUrl(query, box, bounded, countryCode)
                val body = httpGet(url)
                val arr = JSONArray(body)
                (0 until arr.length()).map { i ->
                    val obj = arr.getJSONObject(i)
                    ResolvedPlace(
                        name = obj.optString("name").ifBlank {
                            obj.optString("display_name").substringBefore(",")
                        },
                        address = obj.optString("display_name"),
                        lat = obj.getString("lat").toDouble(),
                        lon = obj.getString("lon").toDouble(),
                        sourceUrl = sourceUrl.orEmpty(),
                    )
                }
            }.getOrElse { emptyList() }
        }

    /** Reverse geocode to (name, address); name may be blank if OSM has no named feature. */
    suspend fun reverseGeocode(lat: Double, lon: Double): Pair<String, String>? =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "https://nominatim.openstreetmap.org/reverse?lat=$lat&lon=$lon" +
                    "&format=jsonv2&addressdetails=1&zoom=18&accept-language=vi"
                val obj = JSONObject(httpGet(url))
                val display = obj.optString("display_name").takeIf { it.isNotBlank() }
                    ?: return@runCatching null
                val name = obj.optString("name").takeIf { it.isNotBlank() }.orEmpty()
                name to display
            }.getOrNull()
        }

    private suspend fun reverseGeocodeName(lat: Double, lon: Double): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "https://nominatim.openstreetmap.org/reverse?lat=$lat&lon=$lon&format=json&accept-language=vi"
                val obj = JSONObject(httpGet(url))
                obj.optString("name").ifBlank {
                    obj.optString("display_name").substringBefore(",")
                }.takeIf { it.isNotBlank() }
            }.getOrNull()
        }

    private fun httpGet(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("User-Agent", "GanDay/1.3.1 (personal app)")
        }
        return try {
            conn.inputStream.bufferedReader().readText()
        } finally {
            conn.disconnect()
        }
    }

    private fun followRedirects(urlString: String, maxHops: Int = 5): String? {
        var current = urlString
        repeat(maxHops) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("User-Agent", "GanDay/1.3.1")
            }
            try {
                if (conn.responseCode in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: return null
                    current = URL(URL(current), loc).toString()
                } else {
                    return current
                }
            } finally {
                conn.disconnect()
            }
        }
        return current
    }

    private fun extractNameHint(url: String): String? =
        PLACE_NAME_PATTERN.find(url)?.groupValues?.get(1)
            ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
            ?.replace('+', ' ')
            ?.takeIf { it.isNotBlank() }

    private fun extractQueryHint(url: String): String? =
        QUERY_TEXT_PATTERN.find(url)?.groupValues?.get(1)
            ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
            ?.replace('+', ' ')
            ?.takeIf { it.isNotBlank() && !it.matches(COORDS_TEXT) }

    data class SearchBox(
        val south: Double,
        val west: Double,
        val north: Double,
        val east: Double,
    )

    companion object {
        private const val NEAR_RADIUS_KM = 50.0
        private const val WIDE_RADIUS_KM = 300.0
        private const val DIRECT_MAX_METERS = 50_000.0
        private const val KM_PER_LAT_DEGREE = 111.32
        private const val GEOCODER_TIMEOUT_MS = 4_000L

        private val COORD_AT_PATTERN = Regex("""@(-?\d+\.\d+),(-?\d+\.\d+)""")
        private val DATA_3D4D_PATTERN = Regex("""!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)""")
        private val QUERY_COORDS_PATTERN = Regex("""[?&](?:q|query|ll|center|destination)=(-?\d+\.\d+)(?:,|%2C|%2c)(-?\d+\.\d+)""")
        private val PLACE_NAME_PATTERN = Regex("""/maps/place/([^/@]+)""")
        private val QUERY_TEXT_PATTERN = Regex("""[?&](?:q|query)=([^&@]+)""")
        private val COORDS_TEXT = Regex("""-?\d+\.\d+[,\s]-?\d+\.\d+""")

        fun searchBox(center: LatLng, radiusKm: Double): SearchBox {
            val latDelta = radiusKm / KM_PER_LAT_DEGREE
            val cosLat = cos(Math.toRadians(center.lat)).coerceAtLeast(0.01)
            val lonDelta = radiusKm / (KM_PER_LAT_DEGREE * cosLat)
            return SearchBox(
                south = (center.lat - latDelta).coerceIn(-90.0, 90.0),
                west = (center.lon - lonDelta).coerceIn(-180.0, 180.0),
                north = (center.lat + latDelta).coerceIn(-90.0, 90.0),
                east = (center.lon + lonDelta).coerceIn(-180.0, 180.0),
            )
        }

        fun nominatimSearchUrl(
            query: String,
            box: SearchBox?,
            bounded: Boolean,
            countryCode: String?,
        ): String {
            val params = mutableListOf(
                "q=${URLEncoder.encode(query, "UTF-8")}",
                "format=json",
                "limit=5",
                "accept-language=vi",
            )
            if (box != null) {
                params += "viewbox=${box.west},${box.north},${box.east},${box.south}"
                params += if (bounded) "bounded=1" else "bounded=0"
            }
            if (!countryCode.isNullOrBlank()) {
                params += "countrycodes=${URLEncoder.encode(countryCode, "UTF-8")}"
            }
            return "https://nominatim.openstreetmap.org/search?${params.joinToString("&")}"
        }

        fun sortByDistance(places: List<ResolvedPlace>, near: LatLng): List<ResolvedPlace> =
            places.sortedBy { Geo.haversineMeters(near.lat, near.lon, it.lat, it.lon) }

        fun parseLatLonFromUrl(url: String): Pair<Double, Double>? {
            DATA_3D4D_PATTERN.find(url)?.let { m ->
                return m.groupValues[1].toDouble() to m.groupValues[2].toDouble()
            }
            COORD_AT_PATTERN.find(url)?.let { m ->
                return m.groupValues[1].toDouble() to m.groupValues[2].toDouble()
            }
            QUERY_COORDS_PATTERN.find(url)?.let { m ->
                return m.groupValues[1].toDouble() to m.groupValues[2].toDouble()
            }
            return null
        }
    }
}
