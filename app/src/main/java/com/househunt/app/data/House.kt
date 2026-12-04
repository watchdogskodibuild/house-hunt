package com.househunt.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class HouseStatus(val label: String) {
    INTERESTED("מעניין"),
    VISIT_PLANNED("נקבע ביקור"),
    VISITED("ביקרנו"),
    OFFER_MADE("הגשנו הצעה"),
    NOT_FOR_ME("לא בשבילנו");

    companion object {
        fun parse(value: String?): HouseStatus =
            entries.firstOrNull { it.name == value } ?: INTERESTED
    }
}

data class House(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val address: String = "",
    val city: String = "",
    val price: Long? = null,
    val rooms: String = "",
    val sizeSqm: String = "",
    val landSqm: String = "",
    val floor: String = "",
    val status: HouseStatus = HouseStatus.INTERESTED,
    val rating: Int = 0,
    val favorite: Boolean = false,
    val ownerName: String = "",
    val ownerPhone: String = "",
    val links: List<String> = emptyList(),
    val notes: String = "",
    val photos: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val addedBy: String = "",
    val updatedBy: String = "",
    /** Map position found from the address; geoKey is the address it was found for. */
    val lat: Double? = null,
    val lng: Double? = null,
    val geoKey: String = "",
    /** How the position was found: listing, manual, exact, street or approx. */
    val geoSource: String = "",
) {
    /** Name to show in lists: the title, else the address, else a placeholder. */
    val displayName: String
        get() = title.ifBlank { address.ifBlank { "בית ללא שם" } }

    val fullAddress: String
        get() = listOf(address, city).filter { it.isNotBlank() }.joinToString(", ")

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("address", address)
        put("city", city)
        if (price != null) put("price", price)
        put("rooms", rooms)
        put("sizeSqm", sizeSqm)
        put("landSqm", landSqm)
        put("floor", floor)
        put("status", status.name)
        put("rating", rating)
        put("favorite", favorite)
        put("ownerName", ownerName)
        put("ownerPhone", ownerPhone)
        put("links", JSONArray(links))
        put("notes", notes)
        put("photos", JSONArray(photos))
        put("createdAt", createdAt)
        put("updatedAt", updatedAt)
        put("addedBy", addedBy)
        put("updatedBy", updatedBy)
        if (lat != null && lng != null) {
            put("lat", lat)
            put("lng", lng)
        }
        put("geoKey", geoKey)
        put("geoSource", geoSource)
    }

    /** Shape stored in the shared (synced) hunt. */
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "title" to title,
        "address" to address,
        "city" to city,
        "price" to price,
        "rooms" to rooms,
        "sizeSqm" to sizeSqm,
        "landSqm" to landSqm,
        "floor" to floor,
        "status" to status.name,
        "rating" to rating,
        "favorite" to favorite,
        "ownerName" to ownerName,
        "ownerPhone" to ownerPhone,
        "links" to links,
        "notes" to notes,
        "photos" to photos,
        "createdAt" to createdAt,
        "updatedAt" to updatedAt,
        "addedBy" to addedBy,
        "updatedBy" to updatedBy,
        "lat" to lat,
        "lng" to lng,
        "geoKey" to geoKey,
        "geoSource" to geoSource,
        "deleted" to false,
    )

    companion object {
        fun fromJson(o: JSONObject): House = House(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            title = o.optString("title"),
            address = o.optString("address"),
            city = o.optString("city"),
            price = if (o.has("price") && !o.isNull("price")) o.optLong("price") else null,
            rooms = o.optString("rooms"),
            sizeSqm = o.optString("sizeSqm"),
            landSqm = o.optString("landSqm"),
            floor = o.optString("floor"),
            status = HouseStatus.parse(o.optString("status")),
            rating = o.optInt("rating", 0).coerceIn(0, 5),
            favorite = o.optBoolean("favorite", false),
            ownerName = o.optString("ownerName"),
            ownerPhone = o.optString("ownerPhone"),
            links = o.optJSONArray("links").toStringList(),
            notes = o.optString("notes"),
            photos = o.optJSONArray("photos").toStringList(),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            addedBy = o.optString("addedBy"),
            updatedBy = o.optString("updatedBy"),
            lat = if (o.has("lat") && !o.isNull("lat")) o.optDouble("lat") else null,
            lng = if (o.has("lng") && !o.isNull("lng")) o.optDouble("lng") else null,
            geoKey = o.optString("geoKey"),
            geoSource = o.optString("geoSource"),
        )

        fun fromMap(id: String, m: Map<String, Any?>): House {
            fun str(k: String) = (m[k] as? String).orEmpty()
            fun long(k: String) = (m[k] as? Number)?.toLong()
            fun strings(k: String) = (m[k] as? List<*>)?.mapNotNull { it as? String }?.filter { it.isNotBlank() } ?: emptyList()
            return House(
                id = id,
                title = str("title"),
                address = str("address"),
                city = str("city"),
                price = long("price"),
                rooms = str("rooms"),
                sizeSqm = str("sizeSqm"),
                landSqm = str("landSqm"),
                floor = str("floor"),
                status = HouseStatus.parse(m["status"] as? String),
                rating = (long("rating") ?: 0L).toInt().coerceIn(0, 5),
                favorite = m["favorite"] as? Boolean ?: false,
                ownerName = str("ownerName"),
                ownerPhone = str("ownerPhone"),
                links = strings("links"),
                notes = str("notes"),
                photos = strings("photos"),
                createdAt = long("createdAt") ?: System.currentTimeMillis(),
                updatedAt = long("updatedAt") ?: 0L,
                addedBy = str("addedBy"),
                updatedBy = str("updatedBy"),
                lat = (m["lat"] as? Number)?.toDouble(),
                lng = (m["lng"] as? Number)?.toDouble(),
                geoKey = str("geoKey"),
                geoSource = str("geoSource"),
            )
        }

        private fun JSONArray?.toStringList(): List<String> {
            if (this == null) return emptyList()
            return (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
        }
    }
}
