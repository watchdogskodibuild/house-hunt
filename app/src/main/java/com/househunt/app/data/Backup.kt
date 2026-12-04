package com.househunt.app.data

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Spreadsheet export and full backups (zip of everything in the app's private storage). */
object Backup {
    private val dateTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US)
    private val date = SimpleDateFormat("dd/MM/yyyy", Locale.US)

    fun csv(houses: List<House>, places: List<Place>, custom: List<CustomFeature> = emptyList()): String {
        val head = listOf(
            "שם", "כתובת", "עיר / שכונה", "מחיר", "מחיר למ״ר", "חדרים", "מ״ר בנוי", "מגרש מ״ר", "קומה", "סטטוס", "דירוג", "מועדף",
            "יש", "אין", "ביקור", "בעלים", "טלפון", "קישור", "הערות", "נוסף על ידי", "נוסף בתאריך",
        ) + places.map { "מרחק מ${it.name} (ק״מ)" }
        val rows = houses.sortedByDescending { it.createdAt }.map { h ->
            val size = h.sizeSqm.toDoubleOrNull()
            listOf(
                h.displayName, h.address, h.city, h.price?.toString().orEmpty(),
                if (h.price != null && size != null && size > 0) (h.price / size).toLong().toString() else "",
                h.rooms, h.sizeSqm, h.landSqm, h.floor, h.status.label, if (h.rating > 0) h.rating.toString() else "",
                if (h.favorite) "כן" else "",
                h.features.filterValues { it == "yes" }.keys.joinToString(", ") { Features.label(it, custom) },
                h.features.filterValues { it == "no" }.keys.joinToString(", ") { Features.label(it, custom) },
                h.visitAt?.let { dateTime.format(Date(it)) }.orEmpty(),
                h.ownerName, h.ownerPhone, h.links.firstOrNull().orEmpty(), h.notes, h.addedBy, date.format(Date(h.createdAt)),
            ) + places.map { p ->
                if (h.lat != null && h.lng != null) String.format(Locale.US, "%.1f", Costs.distanceKm(h.lat, h.lng, p.lat, p.lng)) else ""
            }
        }
        return (listOf(head) + rows).joinToString("\r\n") { row -> row.joinToString(",") { cell -> "\"" + cell.replace("\"", "\"\"") + "\"" } }
    }

    private val topFiles = listOf("houses.json", "comments.json", "meta.json")
    private val folders = listOf("photos", "docs")

    fun write(filesDir: File, out: File) {
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            for (name in topFiles) {
                val f = File(filesDir, name)
                if (f.exists()) add(zip, name, f)
            }
            for (folder in folders) {
                File(filesDir, folder).listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }?.forEach { add(zip, "$folder/${it.name}", it) }
            }
        }
    }

    private fun add(zip: ZipOutputStream, name: String, f: File) {
        zip.putNextEntry(ZipEntry(name))
        f.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
    }

    /** Unpacks a backup into [into]: top-level JSON files go to "restore-*.json", photos/docs go straight to their folders. */
    fun unpack(input: java.io.InputStream, filesDir: File) {
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name
                // Only the files a backup can contain; nothing outside the app's folders.
                val target = when {
                    name in topFiles -> File(filesDir, "restore-$name")
                    folders.any { name.startsWith("$it/") } && !name.contains("..") && name.count { it == '/' } == 1 -> {
                        val f = File(filesDir, name)
                        if (f.exists()) null else f
                    }
                    else -> null
                }
                if (target != null) {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zip.copyTo(it) }
                }
                zip.closeEntry()
            }
        }
    }
}
