package com.househunt.app.sync

import android.content.Context
import android.util.Log
import android.webkit.WebSettings
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.househunt.app.BuildConfig
import com.househunt.app.data.Comment
import com.househunt.app.data.CostSettings
import com.househunt.app.data.CustomFeature
import com.househunt.app.data.House
import com.househunt.app.data.HouseFile
import com.househunt.app.data.Place
import com.househunt.app.notify.Notify
import com.househunt.app.data.HouseRepository
import com.househunt.app.data.LocalChange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

enum class SyncStatus { NOT_CONFIGURED, OFF, CONNECTING, SYNCED, OFFLINE, ERROR }

data class SyncState(
    val status: SyncStatus,
    val code: String? = null,
    val members: List<String> = emptyList(),
    val message: String? = null,
    val pendingPhotos: Int = 0,
)

/**
 * Keeps this phone's houses in step with a shared "hunt" in Firestore.
 *
 * Layout in Firestore:
 *   hunts/{CODE}                  { createdAt, members: { uid: name } }
 *   hunts/{CODE}/houses/{houseId} { ...house fields, deleted }
 *   hunts/{CODE}/photos/{file}    { house, data: <jpeg bytes> }
 *
 * The join code is the hunt's document id, so only people who have the code can reach it.
 * Conflicts are settled by "latest edit wins".
 */
class HuntSync(
    private val appContext: Context,
    private val repo: HouseRepository,
    private val scope: CoroutineScope,
) {
    private val prefs = appContext.getSharedPreferences("hunt", Context.MODE_PRIVATE)
    private val app: FirebaseApp? = initFirebase(appContext)
    private val db: FirebaseFirestore? = app?.let { FirebaseFirestore.getInstance(it) }
    private val auth: FirebaseAuth? = app?.let { FirebaseAuth.getInstance(it) }

    private val _state = MutableStateFlow(
        SyncState(if (app == null) SyncStatus.NOT_CONFIGURED else SyncStatus.OFF, code = savedCode()),
    )
    val state: StateFlow<SyncState> = _state.asStateFlow()

    val isConfigured: Boolean get() = app != null

    var userName: String
        get() = prefs.getString("name", "").orEmpty()
        set(value) {
            prefs.edit().putString("name", value.trim()).apply()
            repo.userName = value.trim()
            val code = savedCode()
            val uid = auth?.currentUser?.uid
            if (code != null && uid != null && value.isNotBlank()) {
                db?.collection("hunts")?.document(code)?.update("members.$uid", value.trim())
            }
        }

    private var houseListener: ListenerRegistration? = null
    private var huntListener: ListenerRegistration? = null
    private var commentListener: ListenerRegistration? = null
    private val snapshots = Channel<QuerySnapshot>(Channel.UNLIMITED)
    private var worker: Job? = null
    private val photoMutex = Mutex()
    private val missingPhotos = mutableSetOf<String>()
    @Volatile private var retryScheduled = false

    init {
        repo.userName = userName
        repo.onLocalChange = { change -> scope.launch { pushLocal(change) } }
    }

    private fun savedCode(): String? = prefs.getString("code", null)

    /** Call once at start-up (after local data is loaded). */
    fun start() {
        val code = savedCode() ?: return
        if (db == null) return
        scope.launch { connect(code) }
    }

    suspend fun createHunt(): Result<String> = runCatching {
        val db = db ?: error("הסנכרון עוד לא מוגדר בגרסה הזאת.")
        val uid = signIn()
        val code = newCode()
        db.collection("hunts").document(code).set(
            mapOf("createdAt" to System.currentTimeMillis(), "members" to mapOf(uid to userName)),
        ).await()
        prefs.edit().putString("code", code).putStringSet("uploaded", emptySet()).apply()
        connect(code)
        code
    }

    suspend fun joinHunt(input: String): Result<String> = runCatching {
        val db = db ?: error("הסנכרון עוד לא מוגדר בגרסה הזאת.")
        val code = normalizeCode(input) ?: error("הקוד לא נראה תקין. יש בו 12 אותיות ומספרים.")
        val uid = signIn()
        val doc = db.collection("hunts").document(code).get().await()
        if (!doc.exists()) error("לא נמצא חיפוש עם הקוד הזה. בדקו אותו ונסו שוב.")
        db.collection("hunts").document(code).update("members.$uid", userName).await()
        prefs.edit().putString("code", code).putStringSet("uploaded", emptySet()).apply()
        connect(code)
        code
    }

    /** Stops syncing. Houses already on this phone stay here. */
    fun leaveHunt() {
        val code = savedCode()
        val uid = auth?.currentUser?.uid
        if (code != null && uid != null) {
            db?.collection("hunts")?.document(code)?.update("members.$uid", FieldValue.delete())
        }
        disconnect()
        prefs.edit().remove("code").remove("uploaded").apply()
        _state.value = SyncState(SyncStatus.OFF)
    }

    private fun disconnect() {
        houseListener?.remove()
        huntListener?.remove()
        commentListener?.remove()
        houseListener = null
        huntListener = null
        commentListener = null
        worker?.cancel()
        worker = null
    }

    private suspend fun signIn(): String {
        val auth = auth ?: error("הסנכרון עוד לא מוגדר בגרסה הזאת.")
        auth.currentUser?.let { return it.uid }
        return auth.signInAnonymously().await().user?.uid ?: error("ההתחברות נכשלה")
    }

    private suspend fun connect(code: String) {
        val db = db ?: return
        disconnect()
        _state.value = _state.value.copy(status = SyncStatus.CONNECTING, code = code, message = null)
        try {
            val uid = signIn()
            if (userName.isNotBlank()) {
                db.collection("hunts").document(code).set(mapOf("members" to mapOf(uid to userName)), SetOptions.merge())
            }
        } catch (e: Exception) {
            Log.w(TAG, "sign-in failed", e)
            _state.value = _state.value.copy(status = SyncStatus.OFFLINE, message = "מחכים לחיבור לאינטרנט…")
            // Try again shortly; Firestore itself works offline, but we need an account first.
            scope.launch {
                delay(15_000)
                if (savedCode() == code && houseListener == null) connect(code)
            }
            return
        }

        val hunt = db.collection("hunts").document(code)
        huntListener = hunt.addSnapshotListener { snap, err ->
            if (err != null) {
                _state.value = _state.value.copy(status = SyncStatus.ERROR, message = err.localizedMessage)
                return@addSnapshotListener
            }
            @Suppress("UNCHECKED_CAST")
            val members = (snap?.get("members") as? Map<String, Any?>).orEmpty().values.mapNotNull { (it as? String)?.takeIf(String::isNotBlank) }
            _state.value = _state.value.copy(members = members.distinct())
            // Shared places and cost assumptions: newest side wins.
            val remoteAt = snap?.getLong("metaAt") ?: 0L
            if (remoteAt > repo.metaAt) {
                val places = (snap?.get("places") as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(Place::fromMap) }.orEmpty()
                val cost = CostSettings.fromMap(snap?.get("cost") as? Map<*, *>)
                val custom = (snap?.get("customFeatures") as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(CustomFeature::fromMap) }.orEmpty()
                scope.launch { repo.applyRemoteMeta(places, cost, custom, remoteAt) }
            } else if (repo.metaAt > remoteAt && snap != null && !snap.metadata.hasPendingWrites()) {
                pushMeta(code, repo.places.value, repo.cost.value, repo.custom.value, repo.metaAt)
            }
        }

        var firstComments = true
        commentListener = hunt.collection("comments").addSnapshotListener { snap, err ->
            if (err != null || snap == null) return@addSnapshotListener
            val upserts = mutableListOf<Comment>()
            val removed = mutableSetOf<String>()
            for (ch in snap.documentChanges) {
                if (ch.type == DocumentChange.Type.REMOVED) {
                    removed += ch.document.id
                } else {
                    val c = Comment.fromMap(ch.document.id, ch.document.data)
                    upserts += c
                    val isNew = repo.comments.value.none { it.id == c.id }
                    if (!firstComments && isNew && c.by != userName && !snap.metadata.hasPendingWrites()) {
                        val title = repo.find(c.house)?.displayName ?: "בית"
                        Notify.newComment(appContext, c.id, c.house, c.by, title, c.text)
                    }
                }
            }
            val wasFirst = firstComments
            firstComments = false
            scope.launch {
                repo.applyRemoteComments(upserts, removed)
                if (wasFirst) {
                    // Comments written here before joining go up now.
                    val remoteIds = snap.documents.map { it.id }.toSet()
                    repo.comments.value.filter { it.id !in remoteIds }.forEach { c ->
                        hunt.collection("comments").document(c.id).set(c.toMap())
                    }
                }
            }
        }

        var first = true
        worker = scope.launch {
            for (snap in snapshots) {
                process(code, snap, first)
                first = false
            }
        }
        houseListener = hunt.collection("houses").addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
            if (err != null) {
                Log.w(TAG, "listen failed", err)
                _state.value = _state.value.copy(status = SyncStatus.ERROR, message = err.localizedMessage)
                return@addSnapshotListener
            }
            if (snap != null) {
                _state.value = _state.value.copy(
                    status = if (snap.metadata.isFromCache) SyncStatus.OFFLINE else SyncStatus.SYNCED,
                    message = null,
                )
                snapshots.trySend(snap)
            }
        }
    }

    // ---------- Incoming ----------

    private suspend fun process(code: String, snap: QuerySnapshot, first: Boolean) {
        for (change in snap.documentChanges) {
            if (change.type == DocumentChange.Type.REMOVED) continue
            val doc = change.document
            val deleted = doc.getBoolean("deleted") == true
            val remoteUpdated = doc.getLong("updatedAt") ?: 0L
            val local = repo.find(doc.id)
            if (deleted) {
                if (local != null && local.updatedAt <= remoteUpdated) repo.delete(doc.id, fromRemote = true)
                continue
            }
            val remote = House.fromMap(doc.id, doc.data)
            if (!first && local == null && remote.addedBy != userName && !doc.metadata.hasPendingWrites()) {
                Notify.newHouse(appContext, remote.id, remote.addedBy, remote.displayName)
            }
            when {
                local == null || remote.updatedAt > local.updatedAt -> repo.applyRemote(remote)
                local.updatedAt > remote.updatedAt -> scope.launch { pushHouse(code, local, emptyList()) }
                // Same edit, but the other side found the map position: take it.
                remote.geoKey.isNotBlank() && (remote.geoKey != local.geoKey || remote.lat != local.lat || remote.lng != local.lng || remote.geoSource != local.geoSource) ->
                    repo.applyRemote(local.copy(lat = remote.lat, lng = remote.lng, geoKey = remote.geoKey, geoSource = remote.geoSource))
            }
            // Houses added from the PC dashboard carry photo links; one phone downloads them.
            val pending = (doc.get("photoUrls") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
            if (pending.isNotEmpty()) scope.launch { claimPhotoUrls(code, doc.id, doc.getString("pageUrl")) }
        }
        if (first) {
            // Houses that only exist on this phone (added before joining, or while offline) go up now.
            val remoteIds = snap.documents.map { it.id }.toSet()
            val onlyHere = repo.houses.value.filter { it.id !in remoteIds }
            if (onlyHere.isNotEmpty()) scope.launch { onlyHere.forEach { pushHouse(code, it, emptyList()) } }
        }
        if (snap.documentChanges.isNotEmpty() || first) scope.launch { fetchMissingPhotos(code) }
    }

    private suspend fun fetchMissingPhotos(code: String) {
        val db = db ?: return
        photoMutex.withLock {
            val wanted = repo.houses.value.flatMap { it.photos }.filterNot { repo.hasPhoto(it) }
            missingPhotos.clear()
            for (name in wanted) {
                try {
                    val doc = db.collection("hunts").document(code).collection("photos").document(name).get().await()
                    val bytes = doc.getBlob("data")?.toBytes()
                    if (bytes != null) {
                        repo.savePhotoBytes(name, bytes)
                        markUploaded(name)
                    } else {
                        missingPhotos += name
                    }
                } catch (e: Exception) {
                    missingPhotos += name
                }
            }
            _state.value = _state.value.copy(pendingPhotos = missingPhotos.size)
        }
        // The other phone may still be uploading: look again in a little while.
        if (missingPhotos.isNotEmpty() && !retryScheduled) {
            retryScheduled = true
            scope.launch {
                delay(20_000)
                retryScheduled = false
                if (savedCode() == code) fetchMissingPhotos(code)
            }
        }
    }

    private suspend fun claimPhotoUrls(code: String, houseId: String, pageUrl: String?) {
        val db = db ?: return
        val ref = db.collection("hunts").document(code).collection("houses").document(houseId)
        val urls: List<String> = try {
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                val list = (snap.get("photoUrls") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                if (list.isNotEmpty()) tx.update(ref, "photoUrls", emptyList<String>())
                list
            }.await()
        } catch (e: Exception) {
            Log.w(TAG, "claim failed", e)
            emptyList()
        }
        if (urls.isEmpty()) return
        val ua = runCatching { WebSettings.getDefaultUserAgent(appContext) }.getOrDefault("Mozilla/5.0 (Linux; Android) Mobile")
        val names = urls.mapNotNull { repo.importPhotoFromUrl(it, ua, pageUrl, null) }
        val house = repo.find(houseId) ?: return
        if (names.isNotEmpty()) repo.upsert(house.copy(photos = house.photos + names))
    }

    // ---------- Outgoing ----------

    private suspend fun pushLocal(change: LocalChange) {
        val code = savedCode() ?: return
        val db = db ?: return
        when (change) {
            is LocalChange.Saved -> pushHouse(code, change.house, change.removedPhotos, change.removedFiles)
            is LocalChange.Deleted -> pushDelete(code, change.house)
            is LocalChange.CommentAdded ->
                runCatching { db.collection("hunts").document(code).collection("comments").document(change.comment.id).set(change.comment.toMap()).await() }
            is LocalChange.CommentDeleted ->
                runCatching { db.collection("hunts").document(code).collection("comments").document(change.comment.id).delete().await() }
            is LocalChange.MetaChanged -> pushMeta(code, change.places, change.cost, change.custom, change.at)
        }
    }

    private fun pushMeta(code: String, places: List<Place>, cost: CostSettings, custom: List<CustomFeature>, at: Long) {
        db?.collection("hunts")?.document(code)?.set(
            mapOf("places" to places.map { it.toMap() }, "cost" to cost.toMap(), "customFeatures" to custom.map { it.toMap() }, "metaAt" to at),
            SetOptions.merge(),
        )
    }

    /** Documents are stored in pieces of ~700 KB (a shared record holds at most 1 MB). */
    private suspend fun uploadDoc(code: String, houseId: String, f: HouseFile) {
        val db = db ?: return
        val key = "doc:${f.id}"
        if (isUploaded(key)) return
        val file = repo.docFile(f)
        if (!file.exists()) return
        val bytes = file.readBytes()
        val ref = db.collection("hunts").document(code).collection("files").document(f.id)
        val pieces = (bytes.indices step CHUNK).map { bytes.copyOfRange(it, minOf(it + CHUNK, bytes.size)) }.ifEmpty { listOf(ByteArray(0)) }
        pieces.forEachIndexed { i, piece ->
            ref.collection("chunks").document(i.toString()).set(mapOf("data" to Blob.fromBytes(piece))).await()
        }
        ref.set(mapOf("house" to houseId, "name" to f.name, "mime" to f.mime, "size" to f.size, "chunks" to pieces.size)).await()
        markUploaded(key)
    }

    private fun deleteRemoteDoc(code: String, f: HouseFile) {
        val db = db ?: return
        val ref = db.collection("hunts").document(code).collection("files").document(f.id)
        scope.launch {
            runCatching {
                val n = ref.get().await().getLong("chunks") ?: 0L
                for (i in 0 until n) ref.collection("chunks").document(i.toString()).delete()
                ref.delete()
            }
        }
    }

    /** Downloads a document someone else attached. Returns true when it's on this phone. */
    suspend fun downloadDoc(f: HouseFile): Boolean {
        if (repo.docFile(f).exists()) return true
        val code = savedCode() ?: return false
        val db = db ?: return false
        return runCatching {
            val ref = db.collection("hunts").document(code).collection("files").document(f.id)
            val n = ref.get().await().getLong("chunks") ?: return@runCatching false
            val out = java.io.ByteArrayOutputStream()
            for (i in 0 until n) {
                val piece = ref.collection("chunks").document(i.toString()).get().await().getBlob("data")?.toBytes() ?: return@runCatching false
                out.write(piece)
            }
            repo.saveDocBytes(f, out.toByteArray())
            markUploaded("doc:${f.id}")
            true
        }.getOrDefault(false)
    }

    private suspend fun pushHouse(code: String, house: House, removedPhotos: List<String>, removedFiles: List<HouseFile> = emptyList()) {
        val db = db ?: return
        val hunt = db.collection("hunts").document(code)
        try {
            // Photos first, so the other phone can fetch them as soon as it sees the house.
            for (name in house.photos) {
                if (isUploaded(name)) continue
                val bytes = repo.photoBytesForSync(name) ?: continue
                hunt.collection("photos").document(name)
                    .set(mapOf("house" to house.id, "data" to Blob.fromBytes(bytes)))
                    .await()
                markUploaded(name)
            }
            for (f in house.files) uploadDoc(code, house.id, f)
            removedFiles.forEach { deleteRemoteDoc(code, it) }
            // Merge so fields written by the PC dashboard (like photo links) aren't wiped.
            hunt.collection("houses").document(house.id).set(house.toMap(), SetOptions.merge()).await()
            removedPhotos.forEach { hunt.collection("photos").document(it).delete() }
        } catch (e: Exception) {
            Log.w(TAG, "push failed", e)
            _state.value = _state.value.copy(status = SyncStatus.ERROR, message = e.localizedMessage)
        }
    }

    private suspend fun pushDelete(code: String, house: House) {
        val db = db ?: return
        val hunt = db.collection("hunts").document(code)
        try {
            hunt.collection("houses").document(house.id).set(
                mapOf(
                    "id" to house.id,
                    "deleted" to true,
                    "updatedAt" to System.currentTimeMillis(),
                    "updatedBy" to userName,
                ),
            ).await()
            house.photos.forEach { hunt.collection("photos").document(it).delete() }
            house.files.forEach { deleteRemoteDoc(code, it) }
        } catch (e: Exception) {
            Log.w(TAG, "delete failed", e)
        }
    }

    /** Shares a found map position without counting it as an edit. */
    fun pushLocation(house: House) {
        val code = savedCode() ?: return
        val db = db ?: return
        db.collection("hunts").document(code).collection("houses").document(house.id)
            .set(mapOf("lat" to house.lat, "lng" to house.lng, "geoKey" to house.geoKey, "geoSource" to house.geoSource), SetOptions.merge())
    }

    private fun isUploaded(name: String) = prefs.getStringSet("uploaded", emptySet())!!.contains(name)

    private fun markUploaded(name: String) {
        val set = prefs.getStringSet("uploaded", emptySet())!!.toMutableSet()
        set += name
        prefs.edit().putStringSet("uploaded", set).apply()
    }

    companion object {
        private const val TAG = "HuntSync"
        private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

        private fun newCode(): String {
            val rnd = SecureRandom()
            return (1..12).map { ALPHABET[rnd.nextInt(ALPHABET.length)] }.joinToString("")
        }

        /** Accepts "abcd-efgh-jkmn", spaces, etc. */
        fun normalizeCode(input: String): String? {
            val c = input.uppercase().filter { it.isLetterOrDigit() }
            return c.takeIf { it.length == 12 && it.all { ch -> ch in ALPHABET } }
        }

        fun prettyCode(code: String): String = code.chunked(4).joinToString("-")

        private const val CHUNK = 700_000

        /** The Firebase connection used for the shared hunt (also by the background check). */
        fun firebaseApp(context: Context): FirebaseApp? = initFirebase(context)

        private fun initFirebase(context: Context): FirebaseApp? {
            if (BuildConfig.FB_APP_ID.isBlank()) return null
            return runCatching {
                FirebaseApp.getApps(context).firstOrNull { it.name == "househunt" }
                    ?: FirebaseApp.initializeApp(
                        context,
                        FirebaseOptions.Builder()
                            .setApplicationId(BuildConfig.FB_APP_ID)
                            .setApiKey(BuildConfig.FB_API_KEY)
                            .setProjectId(BuildConfig.FB_PROJECT_ID)
                            .build(),
                        "househunt",
                    )
            }.getOrNull()
        }
    }
}
