package app.slothlobster.sync

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import app.slothlobster.mailbox.Mailbox
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Where SlothLlama's sealed snapshots travel between your devices. */
enum class Route { OFF, DRIVE, FOLDER }

/** What the Settings section shows. */
data class CarrierState(
    val route: Route = Route.OFF,
    val folderName: String? = null,
    val lastCarried: Long = 0,
    val devices: Int = 0,
    val problem: String? = null
)

/**
 * (1.16) Carries SlothLlama's devices-in-step snapshots: this device's from the mailbox's
 * sync/out to the route, and every other device's from the route to sync/in. The snapshots are
 * sealed by SlothLlama with a key the Lobster never has, so it moves files it can't read.
 *
 * Routes: [Route.DRIVE] uses a hidden app folder in your Google Drive (the drive.appdata scope:
 * this app's own folder, nothing else in your Drive), through Google's sign-in on the device;
 * [Route.FOLDER] uses a folder you choose, kept in step by an app such as Syncthing, for devices
 * without Google's services. Only files named like a snapshot are moved, at most 16 MB each.
 */
class Carrier(private val context: Context, private val mailbox: Mailbox) {

    private val prefs = context.getSharedPreferences("carrier", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    @Volatile private var lastTry = 0L

    private val _state = MutableStateFlow(CarrierState())
    val state: StateFlow<CarrierState> = _state.asStateFlow()

    init {
        _state.value = CarrierState(route = route(), folderName = folder()?.name, lastCarried = prefs.getLong(KEY_LAST, 0), devices = prefs.getInt(KEY_DEVICES, 0))
    }

    fun route(): Route = runCatching { Route.valueOf(prefs.getString(KEY_ROUTE, null) ?: "OFF") }.getOrDefault(Route.OFF)

    fun setRoute(route: Route) {
        prefs.edit().putString(KEY_ROUTE, route.name).remove(KEY_SENT).remove(KEY_GOT).apply()
        _state.value = _state.value.copy(route = route, problem = null)
    }

    /** The folder for [Route.FOLDER], picked with the system picker. */
    fun setFolder(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        prefs.getString(KEY_FOLDER, null)?.let { old ->
            if (old != uri.toString()) runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(old), flags) }
        }
        context.contentResolver.takePersistableUriPermission(uri, flags)
        prefs.edit().putString(KEY_FOLDER, uri.toString()).apply()
        setRoute(Route.FOLDER)
        _state.value = _state.value.copy(folderName = folder()?.name)
    }

    // --- Google's permission for the Drive folder ---

    private val request: AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DRIVE_APPDATA))).build()

    /**
     * Asks for the Drive folder from Settings. Null when it's already allowed (Drive is now the
     * route); else the screen Google shows to ask, to launch and then pass to [allowed].
     */
    suspend fun ask(): PendingIntent? {
        val result = Identity.getAuthorizationClient(context).authorize(request).await()
        if (result.hasResolution()) return result.pendingIntent
        setRoute(Route.DRIVE)
        return null
    }

    /** Google's answer to [ask]'s screen; when it's no, [CarrierState.problem] says why, in Google's words and code. */
    fun allowed(resultCode: Int, data: Intent?): Boolean {
        val result = try {
            data?.let { Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(it) }
        } catch (e: Exception) {
            _state.value = _state.value.copy(problem = reason(e))
            return false
        }
        if (result?.accessToken != null) {
            setRoute(Route.DRIVE)
            return true
        }
        val why = if (resultCode != android.app.Activity.RESULT_OK) "Google's screen was closed before Drive was allowed." else "Google didn't give the Lobster access to Drive."
        _state.value = _state.value.copy(problem = why)
        return false
    }

    /**
     * (1.16.1) Why Google said no, in plain words with its code. Code 10 is by far the most likely
     * at first: Google doesn't know this app yet, until the Google Cloud setup is done.
     */
    fun reason(e: Throwable): String {
        val code = (e as? com.google.android.gms.common.api.ApiException)?.statusCode
        return when (code) {
            10 -> "Google doesn't recognise this Lobster yet (code 10). In Google Cloud: an Android client with the package and SHA-1 below, the Drive API on, and your account as a test user."
            12501, 16 -> "Google's screen was cancelled (code $code)."
            7 -> "Couldn't reach Google (code 7). Check the connection."
            17 -> "Google's sign-in isn't available on this device (code 17): use a folder instead."
            null -> "Google said no: ${e.message?.take(120) ?: e.javaClass.simpleName}"
            else -> "Google said no (code $code): ${e.message?.take(100).orEmpty()}"
        }
    }

    /** A token for the Drive folder without asking; null if Google needs to ask again. */
    private suspend fun token(): String? {
        val result: AuthorizationResult = try {
            Identity.getAuthorizationClient(context).authorize(request).await()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error(reason(e))
        }
        return if (result.hasResolution()) null else result.accessToken
    }

    // --- carrying ---

    /** One round: this device's snapshots out, the others' in. Quietly nothing when off. */
    suspend fun carry() {
        val route = route()
        if (route == Route.OFF || !mailbox.isReady()) return
        try {
            // (1.18) Names and versions only: a file is read when it's new or changed, not every pass.
            val outgoing = mailbox.syncOutListing()
            // The awake service passes every half minute: Drive is asked at most every few minutes,
            // sooner when this device has something new to send.
            val now = System.currentTimeMillis()
            val sent = sentHashes()
            val fresh = outgoing.any { (name, version) -> sent[name] != version }
            if (!fresh && now - lastTry < MIN_GAP_MS) return
            lastTry = now
            val mine = outgoing.map { it.first }.toSet()
            val got = when (route) {
                Route.DRIVE -> drive(outgoing, mine)
                Route.FOLDER -> viaFolder(outgoing, mine)
                Route.OFF -> 0
            }
            prefs.edit().putLong(KEY_LAST, System.currentTimeMillis()).putInt(KEY_DEVICES, got).apply()
            _state.value = _state.value.copy(lastCarried = System.currentTimeMillis(), devices = got, problem = null)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            _state.value = _state.value.copy(problem = e.message?.take(120) ?: e.javaClass.simpleName)
            throw e
        }
    }

    /** Returns how many other devices have files there. */
    private suspend fun drive(outgoing: List<Pair<String, String>>, mine: Set<String>): Int {
        var token = token() ?: error("Google needs you to allow the Drive folder again: Lobster → Settings → Devices in step.")
        return try {
            driveRound(token, outgoing, mine)
        } catch (e: Unauthorized) {
            // A token Google has since let go: clear it and try once with a fresh one.
            runCatching { GoogleAuthUtil.clearToken(context, token) }
            token = token() ?: error("Google needs you to allow the Drive folder again.")
            driveRound(token, outgoing, mine)
        }
    }

    private fun driveRound(token: String, outgoing: List<Pair<String, String>>, mine: Set<String>): Int {
        val files = list(token)
        val sent = sentHashes().toMutableMap()
        for ((name, version) in outgoing) {
            if (sent[name] == version) continue
            val bytes = mailbox.readSyncOut(name) ?: continue
            val existing = files.firstOrNull { it.name == name }
            upload(token, existing?.id, name, bytes)
            sent[name] = version
        }
        prefs.edit().putString(KEY_SENT, json.encodeToString(MAP, sent)).apply()

        val got = gotVersions().toMutableMap()
        val others = HashSet<String>()
        for (f in files) {
            if (!Mailbox.isSyncName(f.name) || f.name in mine) continue
            others += Mailbox.deviceOf(f.name)
            val version = f.modifiedTime + ":" + f.size
            if (got[f.name] == version) continue
            if ((f.size.toLongOrNull() ?: 0) > Mailbox.MAX_SYNC_BYTES) continue
            mailbox.putSyncIn(f.name, download(token, f.id))
            got[f.name] = version
        }
        prefs.edit().putString(KEY_GOT, json.encodeToString(MAP, got)).apply()
        return others.size
    }

    @Serializable
    private data class DriveFile(val id: String = "", val name: String = "", val modifiedTime: String = "", val size: String = "0")

    @Serializable
    private data class DriveList(val files: List<DriveFile> = emptyList(), val nextPageToken: String? = null)

    private fun list(token: String): List<DriveFile> {
        val url = "$API/files?spaces=appDataFolder&pageSize=100&fields=files(id,name,modifiedTime,size),nextPageToken"
        val body = call(Request.Builder().url(url).header("Authorization", "Bearer $token").get().build())
        return json.decodeFromString(DriveList.serializer(), body.toString(Charsets.UTF_8)).files.take(MAX_FILES)
    }

    private fun download(token: String, id: String): ByteArray {
        require(id.matches(ID)) { "An odd file id from Drive." }
        return call(Request.Builder().url("$API/files/$id?alt=media").header("Authorization", "Bearer $token").get().build(), Mailbox.MAX_SYNC_BYTES)
    }

    private fun upload(token: String, id: String?, name: String, bytes: ByteArray) {
        val octets = "application/octet-stream".toMediaType()
        val request = if (id != null) {
            require(id.matches(ID)) { "An odd file id from Drive." }
            Request.Builder().url("$UPLOAD/files/$id?uploadType=media").header("Authorization", "Bearer $token")
                .patch(bytes.toRequestBody(octets)).build()
        } else {
            val meta = """{"name":"$name","parents":["appDataFolder"]}"""
            val body = MultipartBody.Builder().setType("multipart/related".toMediaType())
                .addPart(meta.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .addPart(bytes.toRequestBody(octets))
                .build()
            Request.Builder().url("$UPLOAD/files?uploadType=multipart").header("Authorization", "Bearer $token").post(body).build()
        }
        call(request)
    }

    private class Unauthorized : Exception("Drive said no")

    private fun call(request: Request, most: Long = 1L * 1024 * 1024): ByteArray {
        require(request.url.host == HOST && request.url.isHttps)
        http.newCall(request).execute().use { r: Response ->
            if (r.code == 401) throw Unauthorized()
            if (!r.isSuccessful) error("Drive answered ${r.code}")
            val body = r.body ?: return ByteArray(0)
            val length = body.contentLength()
            if (length > most) error("A file in Drive is too large.")
            val bytes = body.byteStream().use { it.readNBytesCapped(most) }
            return bytes
        }
    }

    // --- a folder you choose ---

    private fun folder(): DocumentFile? {
        val uri = prefs.getString(KEY_FOLDER, null)?.let(Uri::parse) ?: return null
        return runCatching { DocumentFile.fromTreeUri(context, uri) }.getOrNull()?.takeIf { it.exists() && it.canWrite() }
    }

    private fun viaFolder(outgoing: List<Pair<String, String>>, mine: Set<String>): Int {
        val root = folder() ?: error("The folder for devices in step can't be opened: choose it again.")
        val sent = sentHashes().toMutableMap()
        for ((name, version) in outgoing) {
            if (sent[name] == version) continue
            val bytes = mailbox.readSyncOut(name) ?: continue
            root.findFile("$name.tmp")?.delete()
            val tmp = root.createFile("application/octet-stream", "$name.tmp") ?: error("Can't write to that folder.")
            context.contentResolver.openOutputStream(tmp.uri, "w")?.use { it.write(bytes) } ?: error("Can't write to that folder.")
            root.findFile(name)?.delete()
            if (!tmp.renameTo(name)) error("Can't write to that folder.")
            sent[name] = version
        }
        prefs.edit().putString(KEY_SENT, json.encodeToString(MAP, sent)).apply()
        val got = gotVersions().toMutableMap()
        val others = HashSet<String>()
        for (f in root.listFiles().take(MAX_FILES)) {
            val name = f.name.orEmpty()
            if (!f.isFile || !Mailbox.isSyncName(name) || name in mine) continue
            others += Mailbox.deviceOf(name)
            val version = "${f.lastModified()}:${f.length()}"
            if (got[name] == version || f.length() > Mailbox.MAX_SYNC_BYTES) continue
            val bytes = context.contentResolver.openInputStream(f.uri)?.use { it.readNBytesCapped(Mailbox.MAX_SYNC_BYTES) } ?: continue
            mailbox.putSyncIn(name, bytes)
            got[name] = version
        }
        prefs.edit().putString(KEY_GOT, json.encodeToString(MAP, got)).apply()
        return others.size
    }

    /** What was last sent of each file: (1.18) its version, "time:size" (before, a hash of its bytes). */
    private fun sentHashes(): Map<String, String> = runCatching { json.decodeFromString(MAP, prefs.getString(KEY_SENT, "{}")!!) }.getOrDefault(emptyMap())
    private fun gotVersions(): Map<String, String> = runCatching { json.decodeFromString(MAP, prefs.getString(KEY_GOT, "{}")!!) }.getOrDefault(emptyMap())

    private companion object {
        const val DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
        const val HOST = "www.googleapis.com"
        const val API = "https://www.googleapis.com/drive/v3"
        const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
        val ID = Regex("^[A-Za-z0-9_-]{1,200}$")
        const val MAX_FILES = 50
        const val MIN_GAP_MS = 3 * 60 * 1000L
        const val KEY_ROUTE = "route"
        const val KEY_FOLDER = "folder"
        const val KEY_SENT = "sent"
        const val KEY_GOT = "got"
        const val KEY_LAST = "last"
        const val KEY_DEVICES = "devices"
        val MAP = MapSerializer(String.serializer(), String.serializer())
    }
}

/** Reads at most [max] bytes; more than that is an error rather than a cut-off file. */
private fun java.io.InputStream.readNBytesCapped(max: Long): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        total += n
        if (total > max) error("A file is too large.")
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
