package com.rovian.capture.account

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import com.rovian.capture.data.Photo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/** What the backup is doing right now. */
sealed interface Backup {
    data object Idle : Backup
    data class Working(val done: Int, val total: Int, val part: Float) : Backup
    data class Finished(val sent: Int, val failed: Int) : Backup
    data class Stopped(val message: String) : Backup
}

/**
 * Capture's side of Vale: backs up the photos on this phone into your "capture" space, and shows the photos you backed
 * up from other devices as an "In Vale" album. A photo's place in Vale is its album and file name ("Camera/IMG_2041.jpg"),
 * so the same photo backed up twice is recognised and not sent again.
 *
 * Backup runs while Capture is open (it stops if Android closes the app) and picks up where it left off next time.
 */
class CaptureCloud private constructor(private val app: Context) {
    val id = RovianId(app, CLIENT_ID, REDIRECT)
    private val vale = Vale(id)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private val _backup = MutableStateFlow<Backup>(Backup.Idle)
    val backup: StateFlow<Backup> = _backup.asStateFlow()
    private val _files = MutableStateFlow<List<ValeFile>?>(null)
    /** Everything in your Capture space, or null until it has been read (or when signed out). */
    val files: StateFlow<List<ValeFile>?> = _files.asStateFlow()
    private val _me = MutableStateFlow<ValeMe?>(null)
    val me: StateFlow<ValeMe?> = _me.asStateFlow()
    private val _problem = MutableStateFlow<String?>(null)
    val problem: StateFlow<String?> = _problem.asStateFlow()

    private val prefs = app.getSharedPreferences("capture-cloud", Context.MODE_PRIVATE)
    private val _auto = MutableStateFlow(prefs.getBoolean("auto", true))
    /** Back up new photos by itself (on by default once you sign in). */
    val auto: StateFlow<Boolean> = _auto.asStateFlow()
    private val _mobileData = MutableStateFlow(prefs.getBoolean("mobileData", false))
    /** Also back up on mobile data, not only on Wi-Fi. */
    val mobileData: StateFlow<Boolean> = _mobileData.asStateFlow()

    fun setAuto(on: Boolean) { prefs.edit().putBoolean("auto", on).apply(); _auto.value = on; AutoBackup.sync(app) }
    fun setMobileData(on: Boolean) { prefs.edit().putBoolean("mobileData", on).apply(); _mobileData.value = on; AutoBackup.sync(app) }

    /** Starts Rovian ID sign-in in the browser. Returns a message to show if it couldn't start. */
    suspend fun signIn(ctx: Context): String? = try {
        val url = id.begin()
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        null
    } catch (e: RovianIdError) { e.userMessage } catch (e: Exception) { "Couldn't open the sign-in page." }

    fun signOut() {
        job?.cancel()
        AutoBackup.cancel(app)
        id.signOut()
        _files.value = null; _me.value = null; _backup.value = Backup.Idle; _problem.value = null
    }

    fun refresh() {
        if (id.user.value == null) { _files.value = null; _me.value = null; return }
        scope.launch {
            try {
                _me.value = vale.me()
                _files.value = vale.allFiles(SPACE)
                _problem.value = null
            } catch (e: ValeError) { _problem.value = e.userMessage }
        }
    }

    /** How many of [photos] are already in Vale. */
    fun countBackedUp(photos: List<Photo>, files: List<ValeFile>?): Int {
        val have = files?.mapTo(HashSet()) { it.path } ?: return 0
        return photos.count { pathOf(it) in have }
    }

    /** Photos in Vale that aren't on this phone, as photos Capture can show. */
    fun elsewhere(photos: List<Photo>, files: List<ValeFile>?): List<Photo> {
        if (files.isNullOrEmpty()) return emptyList()
        val here = photos.mapTo(HashSet()) { pathOf(it) }
        return files.filter { it.path !in here && (it.mime.startsWith("image/") || it.mime.startsWith("video/")) }.map { f ->
            Photo(
                id = -(f.id.hashCode().toLong() and 0x7fffffffL) - 1, uri = Uri.parse("vale://file/${f.id}"),
                taken = runCatching { Instant.parse(f.updatedAt.replace(" ", "T")).toEpochMilli() }.getOrDefault(0L),
                width = 0, height = 0, video = f.mime.startsWith("video/"), durationMs = 0, favorite = false,
                bucketId = VALE_BUCKET, bucket = "In Vale", name = f.name,
            )
        }.sortedByDescending { it.taken }
    }

    /** Starts a backup now, in the background (it carries on if you leave Capture). */
    fun backUp(@Suppress("UNUSED_PARAMETER") photos: List<Photo> = emptyList()) {
        if (id.user.value == null) return
        AutoBackup.now(app)
    }

    /**
     * Sends every photo and video on this phone that isn't in Vale yet, newest first, with when it was taken, its
     * album and its size, so Vale can sort it by month and search it. Used by [BackupWorker].
     * [onStep] hears (done, total) after each file. Returns how it ended.
     */
    suspend fun runBackup(onStep: suspend (Int, Int) -> Unit = { _, _ -> }): Backup = withContext(Dispatchers.IO) {
        if (id.user.value == null) return@withContext Backup.Idle
        val photos = runCatching { com.rovian.capture.data.MediaLibrary(app).load() }.getOrDefault(emptyList()).sortedByDescending { it.taken }
        val have = try { vale.allFiles(SPACE).also { _files.value = it }.mapTo(HashSet()) { it.path } }
        catch (e: ValeError) { return@withContext Backup.Stopped(e.userMessage).also { _backup.value = it } }
        val todo = photos.filter { pathOf(it) !in have }
        var sent = 0; var failed = 0
        for ((i, p) in todo.withIndex()) {
            if (!isActive) break
            _backup.value = Backup.Working(i, todo.size, 0f)
            try {
                val size = sizeOf(p.uri)
                if (size == null || size > MAX_FILE) { failed++; continue }
                val mime = app.contentResolver.getType(p.uri) ?: if (p.video) "video/mp4" else "image/jpeg"
                val details = org.json.JSONObject().put("album", p.bucket.take(200))
                    .put("width", p.width.coerceIn(0, 100_000)).put("height", p.height.coerceIn(0, 100_000))
                if (p.taken > 0) details.put("taken_at", Instant.ofEpochMilli(p.taken).toString())
                if (p.video && p.durationMs > 0) details.put("duration_ms", p.durationMs)
                val f = vale.upload(SPACE, pathOf(p), mime, size, { app.contentResolver.openInputStream(p.uri)!! }, { k ->
                    _backup.value = Backup.Working(i, todo.size, k)
                }, details)
                _files.value = (_files.value ?: emptyList()) + f
                sent++
            } catch (e: ValeError) {
                when (e.status) {
                    409 -> {}                                   // already there
                    401, 413, 0 -> { refresh(); return@withContext Backup.Stopped(e.userMessage).also { _backup.value = it } }
                    else -> failed++
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) { failed++ }
            onStep(i + 1, todo.size)
        }
        refresh()
        Backup.Finished(sent, failed).also { _backup.value = it }
    }

    fun stop() { AutoBackup.stopNow(app); job?.cancel(); _backup.value = Backup.Idle }

    /** A picture of a Vale photo, about [px] on its long side. The original is fetched once and kept in the cache. */
    suspend fun picture(fileId: String, px: Int): Bitmap? = withContext(Dispatchers.IO) {
        val f = _files.value?.firstOrNull { it.id == fileId } ?: return@withContext null
        if (!f.mime.startsWith("image/")) return@withContext null
        val file = cached(f) ?: return@withContext null
        runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { d, info, _ ->
                val k = px.toFloat() / maxOf(info.size.width, info.size.height)
                if (k < 1f) d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull()
    }

    /** Copies a Vale photo into this phone's Pictures/Capture folder. */
    suspend fun saveToPhone(fileId: String): Boolean = withContext(Dispatchers.IO) {
        val f = _files.value?.firstOrNull { it.id == fileId } ?: return@withContext false
        val src = cached(f) ?: return@withContext false
        val video = f.mime.startsWith("video/")
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
            put(MediaStore.MediaColumns.MIME_TYPE, f.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, if (video) "Movies/Capture" else "Pictures/Capture")
        }
        val into = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = app.contentResolver.insert(into, values) ?: return@withContext false
        runCatching { app.contentResolver.openOutputStream(uri)!!.use { out -> src.inputStream().use { it.copyTo(out) } } }
            .onFailure { app.contentResolver.delete(uri, null, null) }.isSuccess
    }

    private suspend fun cached(f: ValeFile): File? {
        val dir = File(app.cacheDir, "vale").apply { mkdirs() }
        val file = File(dir, f.id)
        if (file.exists() && file.length() == f.size) return file
        return runCatching {
            val c = URL(vale.downloadUrl(f.id)).openConnection() as HttpURLConnection
            c.connectTimeout = 15_000; c.readTimeout = 60_000
            val tmp = File(dir, f.id + ".part")
            c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.renameTo(file); file
        }.getOrNull()
    }

    private fun sizeOf(uri: Uri): Long? = runCatching {
        app.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length.takeIf { n -> n >= 0 } }
    }.getOrNull()

    companion object {
        const val CLIENT_ID = "ab45f383-52de-4473-b3fb-42aeccbd2d15"
        const val REDIRECT = "capture://auth/callback"
        const val SPACE = "capture"
        const val VALE_BUCKET = -0x7a1eL
        private const val MAX_FILE = 2L * 1024 * 1024 * 1024

        /** "Camera/IMG_2041.jpg": the album and the file name, cleaned so Vale accepts it. */
        fun pathOf(p: Photo): String {
            fun clean(s: String) = s.replace(Regex("[\\\\/\\u0000]"), "_").replace("..", "_").trim().ifBlank { "_" }.take(200)
            return clean(p.bucket) + "/" + clean(p.name.ifBlank { "${p.id}" + if (p.video) ".mp4" else ".jpg" })
        }

        fun fileIdOf(p: Photo): String? = p.uri.takeIf { it.scheme == "vale" }?.lastPathSegment

        @Volatile private var one: CaptureCloud? = null
        fun get(ctx: Context): CaptureCloud = one ?: synchronized(this) { one ?: CaptureCloud(ctx.applicationContext).also { one = it } }
    }
}
