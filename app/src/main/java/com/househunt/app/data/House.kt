package com.househunt.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class HouseStatus(val label: String) {
    INTERESTED("Interested"),
    VISIT_PLANNED("Visit planned"),
    VISITED("Visited"),
    OFFER_MADE("Offer made"),
    NOT_FOR_ME("Not for me");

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
) {
    /** Name to show in lists: the title, else the address, else a placeholder. */
    val displayName: String
        get() = title.ifBlank { address.ifBlank { "Untitled house" } }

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
    }

    companion object {
        fun fromJson(o: JSONObject): House = House(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            title = o.optString("title"),
            address = o.optString("address"),
            city = o.optString("city"),
            price = if (o.has("price") && !o.isNull("price")) o.optLong("price") else null,
            rooms = o.optString("rooms"),
            sizeSqm = o.optString("sizeSqm"),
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
        )

        private fun JSONArray?.toStringList(): List<String> {
            if (this == null) return emptyList()
            return (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
        }
    }
}
