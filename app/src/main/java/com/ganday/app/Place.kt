package com.ganday.app

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import java.text.Normalizer
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

enum class PlaceSource(val labelVi: String) {
    LINK("Từ link"),
    GEOCODER("Tìm theo tên"),
    NOMINATIM("Tìm theo tên"),
    MANUAL("Nhập tay"),
    CURRENT("Vị trí hiện tại"),
}

enum class PlaceCategory(val labelVi: String) {
    FOOD("Ăn"),
    DRINK("Uống"),
    FUN("Chơi"),
    OTHER("Khác"),
}

@Entity(tableName = "places")
data class Place(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val address: String = "",
    val lat: Double,
    val lon: Double,
    val source: PlaceSource = PlaceSource.MANUAL,
    val sourceUrl: String = "",
    val placeId: String? = null,
    val fetchedAt: Long = System.currentTimeMillis(),
    val category: PlaceCategory = PlaceCategory.OTHER,
    val city: String? = null,
    val note: String? = null,
    val visited: Boolean = false,
    val visitedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("address", address)
        put("lat", lat)
        put("lon", lon)
        put("source", source.name)
        put("sourceUrl", sourceUrl)
        if (placeId != null) put("placeId", placeId)
        put("fetchedAt", fetchedAt)
        put("category", category.name)
        if (city != null) put("city", city)
        if (note != null) put("note", note)
        put("visited", visited)
        if (visitedAt != null) put("visitedAt", visitedAt)
        put("createdAt", createdAt)
    }

    companion object {
        fun fromJson(obj: JSONObject): Place = Place(
            id = obj.optString("id", UUID.randomUUID().toString()),
            name = obj.getString("name"),
            address = obj.optString("address", ""),
            lat = obj.getDouble("lat"),
            lon = obj.getDouble("lon"),
            source = runCatching {
                PlaceSource.valueOf(obj.optString("source", "MANUAL"))
            }.getOrDefault(PlaceSource.MANUAL),
            sourceUrl = obj.optString("sourceUrl", ""),
            placeId = if (obj.has("placeId")) obj.optString("placeId", null) else null,
            fetchedAt = obj.optLong("fetchedAt", 0L),
            category = runCatching {
                PlaceCategory.valueOf(obj.optString("category", "OTHER"))
            }.getOrDefault(PlaceCategory.OTHER),
            city = if (obj.has("city")) obj.optString("city", null) else null,
            note = if (obj.has("note")) obj.optString("note", null) else null,
            visited = obj.optBoolean("visited", false),
            visitedAt = if (obj.has("visitedAt")) obj.optLong("visitedAt") else null,
            createdAt = obj.optLong("createdAt", 0L),
        )

        fun isValidLatLon(lat: Double, lon: Double): Boolean =
            !lat.isNaN() && !lon.isNaN() && lat in -90.0..90.0 && lon in -180.0..180.0

        /**
         * Parse a hand-typed coordinate, accepting both "10,77" and "10.77".
         * Returns null when the text is not a finite number.
         */
        fun parseCoordinateText(raw: String): Double? {
            val normalized = raw.trim().replace(',', '.')
            if (normalized.isEmpty()) return null
            return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
        }

        /** lowercase, strip Vietnamese diacritics, collapse whitespace. */
        fun normalizeName(name: String): String {
            val stripped = Normalizer.normalize(name.lowercase().trim(), Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .replace('đ', 'd')
            return stripped.replace(Regex("\\s+"), " ").trim()
        }

        /**
         * Duplicate when same non-empty sourceUrl or placeId, or same normalized name
         * within 50 m (Haversine). Bare proximity dedupe uses 5 m.
         */
        fun isDuplicate(a: Place, b: Place): Boolean {
            if (a.sourceUrl.isNotEmpty() && a.sourceUrl == b.sourceUrl) return true
            if (!a.placeId.isNullOrEmpty() && a.placeId == b.placeId) return true
            val dist = Geo.haversineMeters(a.lat, a.lon, b.lat, b.lon)
            if (dist <= 5.0) return true
            return dist < 50.0 && normalizeName(a.name) == normalizeName(b.name)
        }

        fun findDuplicateOf(candidate: Place, existing: List<Place>): Place? =
            existing.firstOrNull { isDuplicate(it, candidate) }
    }
}

@Dao
interface PlaceDao {
    @Query("SELECT * FROM places ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Place>>

    @Query("SELECT * FROM places ORDER BY createdAt DESC")
    suspend fun getAll(): List<Place>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: Place)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(place: Place): Long

    @Update
    suspend fun update(place: Place)

    @Delete
    suspend fun delete(place: Place)

    @Query("DELETE FROM places WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM places")
    suspend fun count(): Int
}

@Database(entities = [Place::class], version = 1, exportSchema = false)
abstract class GanDayDatabase : RoomDatabase() {
    abstract fun placeDao(): PlaceDao

    companion object {
        @Volatile private var instance: GanDayDatabase? = null

        fun get(context: Context): GanDayDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                GanDayDatabase::class.java,
                "ganday.db",
            ).build().also { instance = it }
        }
    }
}

/**
 * Room-backed store. On first access it migrates the legacy SharedPreferences
 * JSON (file "ganday_places") into Room. The legacy file is left untouched in
 * shared_prefs/ganday_places.xml; Room (ganday.db) is the source of truth after
 * migration. Do not delete ganday.db — it removes saved places.
 */
class PlaceStore(private val context: Context) {
    private val dao: PlaceDao get() = GanDayDatabase.get(context).placeDao()

    fun observeAll(): Flow<List<Place>> = dao.observeAll()

    suspend fun getAll(): List<Place> {
        migrateLegacyIfNeeded()
        return dao.getAll()
    }

    suspend fun upsert(place: Place) = dao.upsert(place)

    suspend fun update(place: Place) = dao.update(place)

    suspend fun deleteById(id: String) = dao.deleteById(id)

    suspend fun insertAllIgnore(places: List<Place>): Int {
        var added = 0
        places.forEach { if (dao.insertIgnore(it) != -1L) added++ }
        return added
    }

    private var migrationChecked = false

    private suspend fun migrateLegacyIfNeeded() {
        if (migrationChecked) return
        migrationChecked = true
        if (dao.count() > 0) return
        val legacy = loadLegacyPrefs(context)
        if (legacy.isNotEmpty()) {
            legacy.forEach { dao.insertIgnore(it) }
        }
    }

    companion object {
        private const val LEGACY_KEY = "places_json"

        /** Reads the legacy SharedPreferences JSON format (pre-Room schema). */
        fun loadLegacyPrefs(context: Context): List<Place> {
            val prefs = context.applicationContext
                .getSharedPreferences("ganday_places", Context.MODE_PRIVATE)
            return runCatching {
                val arr = JSONArray(prefs.getString(LEGACY_KEY, "[]") ?: "[]")
                (0 until arr.length()).map { Place.fromJson(arr.getJSONObject(it)) }
            }.getOrElse { emptyList() }
        }

        fun exportJson(places: List<Place>): String {
            val arr = JSONArray()
            places.forEach { arr.put(it.toJson()) }
            return arr.toString(2)
        }

        fun parseImport(text: String): List<Place> = runCatching {
            val arr = JSONArray(text)
            (0 until arr.length()).map { Place.fromJson(arr.getJSONObject(it)) }
        }.getOrElse { emptyList() }
    }
}
