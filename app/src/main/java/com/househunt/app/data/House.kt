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

/** One price the listing had, and when we saw it. */
data class PricePoint(val price: Long, val at: Long)

/** A document attached to a house (PDF, image…). Stored locally and, when shared, in pieces in the hunt. */
data class HouseFile(val id: String, val name: String, val mime: String, val size: Long)

/** Yes/no facts about a house. "features" describe the property, "checks" are what we saw on a visit. */
object Features {
    val property = listOf(
        "mamad" to "ממ״ד",
        "parking" to "חניה",
        "elevator" to "מעלית",
        "storage" to "מחסן",
        "balcony" to "מרפסת",
        "garden" to "גינה",
        "renovated" to "משופץ",
        "accessible" to "נגיש",
        "ac" to "מיזוג",
        "solar" to "דוד שמש",
        "bars" to "סורגים",
        "furniture" to "ריהוט",
    )
    val checks = listOf(
        "light" to "תאורה טבעית טובה",
        "aspect" to "כיווני אוויר טובים",
        "quiet" to "שקט",
        "noDamp" to "בלי רטיבות או עובש",
        "noCracks" to "בלי סדקים",
        "water" to "לחץ מים טוב",
        "condition" to "מצב כללי טוב",
        "neighbors" to "שכנים נעימים",
        "streetParking" to "קל לחנות ברחוב",
        "shops" to "קרוב לחנויות",
        "schools" to "קרוב לבתי ספר וגנים",
        "transit" to "תחבורה ציבורית קרובה",
    )
    val all = property + checks
    fun label(key: String, custom: List<CustomFeature> = emptyList()) =
        all.firstOrNull { it.first == key }?.second ?: custom.firstOrNull { it.key == key }?.label ?: key

    /** Built-in items plus the ones we added ourselves, for one group. */
    fun property(custom: List<CustomFeature>) = property + custom.filter { it.group == CustomFeature.PROPERTY }.map { it.key to it.label }
    fun checks(custom: List<CustomFeature>) = checks + custom.filter { it.group == CustomFeature.CHECKS }.map { it.key to it.label }
}

/** A feature or visit check the hunt added itself (shared, shows on every house). */
data class CustomFeature(val key: String, val label: String, val group: String) {
    fun toJson(): JSONObject = JSONObject().put("key", key).put("label", label).put("group", group)
    fun toMap(): Map<String, Any?> = mapOf("key" to key, "label" to label, "group" to group)

    companion object {
        const val PROPERTY = "property"
        const val CHECKS = "checks"
        fun fromJson(o: JSONObject) = CustomFeature(o.optString("key"), o.optString("label"), o.optString("group", PROPERTY))
        fun fromMap(m: Map<*, *>): CustomFeature? {
            val key = m["key"] as? String ?: return null
            return CustomFeature(key, m["label"] as? String ?: key, m["group"] as? String ?: PROPERTY)
        }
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
    /** Feature/check key -> "yes" or "no". Missing means unknown. */
    val features: Map<String, String> = emptyMap(),
    /** When we're going to see it (epoch millis). */
    val visitAt: Long? = null,
    /** Every price this house has had, oldest first. */
    val priceHistory: List<PricePoint> = emptyList(),
    /** Expected renovation cost, for the cost calculator. */
    val renovation: Long? = null,
    val files: List<HouseFile> = emptyList(),
) {
    /** Name to show in lists: the title, else the address, else a placeholder. */
    val displayName: String
        get() = title.ifBlank { address.ifBlank { "בית ללא שם" } }

    val fullAddress: String
        get() = listOf(address, city).filter { it.isNotBlank() }.joinToString(", ")

    fun has(feature: String) = features[feature] == "yes"

    /** How much the price changed at the last change (negative = dropped), or null. */
    val lastPriceChange: Long?
        get() = if (priceHistory.size >= 2) priceHistory.last().price - priceHistory[priceHistory.size - 2].price else null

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
        put("features", JSONObject(features as Map<*, *>))
        if (visitAt != null) put("visitAt", visitAt)
        put("priceHistory", JSONArray(priceHistory.map { JSONObject().put("price", it.price).put("at", it.at) }))
        if (renovation != null) put("renovation", renovation)
        put("files", JSONArray(files.map { JSONObject().put("id", it.id).put("name", it.name).put("mime", it.mime).put("size", it.size) }))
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
        "features" to features,
        "visitAt" to visitAt,
        "priceHistory" to priceHistory.map { mapOf("price" to it.price, "at" to it.at) },
        "renovation" to renovation,
        "files" to files.map { mapOf("id" to it.id, "name" to it.name, "mime" to it.mime, "size" to it.size) },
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
            features = o.optJSONObject("features")?.let { f -> f.keys().asSequence().associateWith { f.optString(it) } }.orEmpty(),
            visitAt = if (o.has("visitAt") && !o.isNull("visitAt")) o.optLong("visitAt") else null,
            priceHistory = o.optJSONArray("priceHistory")?.let { a ->
                (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { PricePoint(it.optLong("price"), it.optLong("at")) } }
            }.orEmpty(),
            renovation = if (o.has("renovation") && !o.isNull("renovation")) o.optLong("renovation") else null,
            files = o.optJSONArray("files")?.let { a ->
                (0 until a.length()).mapNotNull { i ->
                    a.optJSONObject(i)?.let { HouseFile(it.optString("id"), it.optString("name"), it.optString("mime"), it.optLong("size")) }
                }
            }.orEmpty(),
        )

        fun fromMap(id: String, m: Map<String, Any?>): House {
            fun str(k: String) = (m[k] as? String).orEmpty()
            fun long(k: String) = (m[k] as? Number)?.toLong()
            fun strings(k: String) = (m[k] as? List<*>)?.mapNotNull { it as? String }?.filter { it.isNotBlank() } ?: emptyList()
            fun maps(k: String) = (m[k] as? List<*>)?.mapNotNull { it as? Map<*, *> }.orEmpty()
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
                features = (m["features"] as? Map<*, *>)?.entries
                    ?.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }?.toMap().orEmpty(),
                visitAt = long("visitAt"),
                priceHistory = maps("priceHistory").mapNotNull { p ->
                    val price = (p["price"] as? Number)?.toLong() ?: return@mapNotNull null
                    PricePoint(price, (p["at"] as? Number)?.toLong() ?: 0L)
                },
                renovation = long("renovation"),
                files = maps("files").mapNotNull { f ->
                    val fid = f["id"] as? String ?: return@mapNotNull null
                    HouseFile(fid, f["name"] as? String ?: "file", f["mime"] as? String ?: "application/octet-stream", (f["size"] as? Number)?.toLong() ?: 0L)
                },
            )
        }

        private fun JSONArray?.toStringList(): List<String> {
            if (this == null) return emptyList()
            return (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
        }
    }
}

/** A comment someone in the hunt wrote on a house. */
data class Comment(val id: String, val house: String, val by: String, val at: Long, val text: String) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("house", house).put("by", by).put("at", at).put("text", text)
    fun toMap(): Map<String, Any?> = mapOf("house" to house, "by" to by, "at" to at, "text" to text)

    companion object {
        fun fromJson(o: JSONObject) = Comment(o.optString("id"), o.optString("house"), o.optString("by"), o.optLong("at"), o.optString("text"))
        fun fromMap(id: String, m: Map<String, Any?>) = Comment(
            id,
            m["house"] as? String ?: "",
            m["by"] as? String ?: "",
            (m["at"] as? Number)?.toLong() ?: 0L,
            m["text"] as? String ?: "",
        )
    }
}

/** A place that matters to us (work, parents…), for distances. */
data class Place(val id: String, val name: String, val lat: Double, val lng: Double) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("lat", lat).put("lng", lng)
    fun toMap(): Map<String, Any?> = mapOf("id" to id, "name" to name, "lat" to lat, "lng" to lng)

    companion object {
        fun fromJson(o: JSONObject) = Place(o.optString("id"), o.optString("name"), o.optDouble("lat"), o.optDouble("lng"))
        fun fromMap(m: Map<*, *>): Place? {
            val lat = (m["lat"] as? Number)?.toDouble() ?: return null
            val lng = (m["lng"] as? Number)?.toDouble() ?: return null
            return Place(m["id"] as? String ?: UUID.randomUUID().toString(), m["name"] as? String ?: "", lat, lng)
        }
    }
}

/** Assumptions for the cost and mortgage calculator, shared by the hunt. */
data class CostSettings(
    val equity: Long = 0,
    val rate: Double = 4.8,
    val years: Int = 25,
    val singleHome: Boolean = true,
    val lawyerPct: Double = 0.5,
    val brokerPct: Double = 2.0,
) {
    fun toJson(): JSONObject = JSONObject().put("equity", equity).put("rate", rate).put("years", years)
        .put("singleHome", singleHome).put("lawyerPct", lawyerPct).put("brokerPct", brokerPct)
    fun toMap(): Map<String, Any?> = mapOf(
        "equity" to equity, "rate" to rate, "years" to years, "singleHome" to singleHome, "lawyerPct" to lawyerPct, "brokerPct" to brokerPct,
    )

    companion object {
        fun fromJson(o: JSONObject?) = if (o == null) CostSettings() else CostSettings(
            o.optLong("equity"), o.optDouble("rate", 4.8), o.optInt("years", 25), o.optBoolean("singleHome", true),
            o.optDouble("lawyerPct", 0.5), o.optDouble("brokerPct", 2.0),
        )
        fun fromMap(m: Map<*, *>?) = if (m == null) CostSettings() else CostSettings(
            (m["equity"] as? Number)?.toLong() ?: 0,
            (m["rate"] as? Number)?.toDouble() ?: 4.8,
            (m["years"] as? Number)?.toInt() ?: 25,
            m["singleHome"] as? Boolean ?: true,
            (m["lawyerPct"] as? Number)?.toDouble() ?: 0.5,
            (m["brokerPct"] as? Number)?.toDouble() ?: 2.0,
        )
    }
}
