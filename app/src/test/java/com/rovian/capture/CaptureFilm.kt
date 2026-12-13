package com.rovian.capture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rovian.capture.data.LocalPictures
import com.rovian.capture.data.MediaLibrary
import com.rovian.capture.data.Photo
import com.rovian.capture.data.PictureSource
import com.rovian.capture.data.YearWrap
import com.rovian.capture.ui.AlbumFilter
import com.rovian.capture.ui.AlbumScreen
import com.rovian.capture.ui.AlbumsScreen
import com.rovian.capture.ui.EditorScreen
import com.rovian.capture.ui.Onboarding
import com.rovian.capture.wrap.WrapIntro
import com.rovian.capture.wrap.WrapStory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Records Capture from the real screens, frame by frame at 30 fps, on a phone-sized stage: onboarding, My Albums,
 * an album, the editor's dial (driven by a real drag), Frozen in Time from its intro to the share card, and Vale backup.
 * The library is invented for the film: pictures drawn in code (no real photos), spread over a year.
 * Only runs with -Pfilm.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h866dp-xhdpi")
class CaptureFilm {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val fps = 30
    private var frame = 0
    private lateinit var out: File
    private var scene by mutableStateOf(0)
    private var clock by mutableFloatStateOf(0f)
    private var caption by mutableStateOf("")
    private var pager: PagerState? = null
    private var wrapPager: PagerState? = null
    private var scope: CoroutineScope? = null
    private var cloudView by mutableStateOf<com.rovian.capture.ui.CloudView?>(null)
    private var badge by mutableStateOf(com.rovian.capture.ui.CloudBadge.OFF)
    private var withVale by mutableStateOf(false)

    private val year = 2026
    private val library: List<Photo> = sampleLibrary()
    private val pictures = HashMap<Int, android.graphics.Bitmap>()

    @Test
    fun film() {
        assumeTrue(System.getProperty("capture.film") == "1")
        out = File(System.getProperty("capture.filmDir") ?: "build/film").apply { mkdirs() }
        val source = PictureSource { p, _ -> picture((p.id % 24).toInt()).asImageBitmap() }
        val albums = MediaLibrary.albums(library)
        val wrap = runBlocking { YearWrap.build(null, library, year, withPlaces = false) }
            .copy(places = listOf("Cape Town" to 412, "Stellenbosch" to 96, "Hermanus" to 41))
        rule.mainClock.autoAdvance = false
        rule.setContent {
            scope = rememberCoroutineScope()
            CompositionLocalProvider(LocalPictures provides source) {
                Box(Modifier.fillMaxSize()) {
                    when (scene) {
                        0 -> Onboarding(false, clock) {}
                        1 -> AlbumsScreen(if (withVale) albums + valeAlbum else albums, library.take(3), setOf(albums[1].id), AlbumFilter.ALL, year, {}, {}, {}, {}, {}, {},
                            appear = (clock * 1.2f).coerceAtMost(1f), cloud = badge)
                        2 -> { val p = rememberPagerState { albums[0].items.size.coerceAtMost(400) }; pager = p; AlbumScreen(albums[0], {}, {}, {}, pager = p) }
                        3 -> EditorScreen(library.first { !it.video }, {}, {})
                        4 -> { val p = rememberPagerState { 3 }; wrapPager = p; WrapIntro(year, wrap.highlights, wrap, {}, {}, clock, pager = p) }
                        5 -> WrapStory(wrap, {}, {})
                        6 -> cloudView?.let { com.rovian.capture.ui.CloudScreen(it, {}, {}, {}, {}, {}, {}) }
                    }
                    if (caption.isNotEmpty()) Column(Modifier.align(Alignment.TopCenter).padding(top = 64.dp)) {
                        Text(caption, color = Color.White, style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                            modifier = Modifier.background(Color(0xB3111111), androidx.compose.foundation.shape.CircleShape).padding(horizontal = 14.dp, vertical = 7.dp))
                    }
                }
            }
        }
        try { script() } finally { finish() }
    }

    private fun script() {
        go(0, "Capture: your photos, on your phone"); hold(3.2)
        go(1, "My Albums, in the Rovian design"); hold(4.0)
        go(2, "An album: the photo you're on becomes the room")
        hold(1.2)
        for (i in 1..4) { scope?.launch { pager?.animateScrollToPage(i) }; hold(1.0) }
        hold(0.6)
        go(3, "The editor: drag the dial"); hold(1.0)
        drag(-6f, 36); hold(0.8); drag(5f, 18); hold(1.2)
        go(4, "Frozen in Time"); hold(2.4)
        scope?.launch { wrapPager?.animateScrollToPage(1) }; hold(2.4)
        scope?.launch { wrapPager?.animateScrollToPage(2) }; hold(2.8)
        go(5, ""); caption = ""
        // Each card plays for a while, then a tap moves on (the new card wipes in from the tap).
        repeat(9) { hold(3.6); tap(0.8f, 0.55f) }
        hold(4.0)
        vale()
    }

    /** Vale with Rovian ID, as the screens show it. The account and numbers are invented for the film. */
    private fun vale() {
        val catherine = com.rovian.capture.account.RovianUser("film", "Catherine", "", null)
        val me = com.rovian.capture.account.ValeMe("film", "", "Catherine", 18_400_000_000L, 1L shl 40)
        val total = 642
        go(1, "The cloud button opens Vale, Rovian's cloud storage"); badge = com.rovian.capture.ui.CloudBadge.OFF; hold(2.6)
        cloudView = com.rovian.capture.ui.CloudView(null, null, total, 0, 0, com.rovian.capture.account.Backup.Idle, false, null)
        go(6, "Sign in once, with your Rovian ID"); hold(3.0)
        cloudView = cloudView!!.copy(user = catherine); caption = "Signed in: Vale checks what's already there"; hold(1.4)
        cloudView = cloudView!!.copy(me = me, listed = true, backedUp = 220); hold(2.2)
        caption = "Back up: straight into your own private storage"
        val frames = (4.5 * fps).toInt()
        for (f in 0 until frames) {
            val k = f.toFloat() / frames
            val done = (k * (total - 220)).toInt()
            cloudView = cloudView!!.copy(backedUp = 220 + done, me = me.copy(usedBytes = me.usedBytes + done * 3_100_000L),
                backup = com.rovian.capture.account.Backup.Working(done, total - 220, (k * (total - 220)) % 1f))
            hold(1.0 / fps)
        }
        cloudView = cloudView!!.copy(backedUp = total, elsewhere = 36, backup = com.rovian.capture.account.Backup.Finished(total - 220, 0))
        caption = "All backed up, and 36 from your other devices"; hold(3.2)
        withVale = true; badge = com.rovian.capture.ui.CloudBadge.DONE
        go(1, "They show here as an album, on every phone you sign in on"); hold(4.0)
    }

    private val valeAlbum by lazy {
        com.rovian.capture.data.Album(com.rovian.capture.account.CaptureCloud.VALE_BUCKET, "In Vale",
            library.filter { !it.video }.drop(40).take(36).map { it.copy(bucket = "In Vale", bucketId = com.rovian.capture.account.CaptureCloud.VALE_BUCKET) })
    }

    private fun go(s: Int, c: String) { scene = s; caption = c; clock = 0f }

    private fun hold(sec: Double) {
        repeat((sec * fps).toInt().coerceAtLeast(1)) {
            rule.mainClock.advanceTimeBy(1000L / fps, ignoreFrameDuration = true)
            clock += 1f / fps
            capture()
        }
    }

    private fun tap(fx: Float, fy: Float) {
        rule.onRoot().performTouchInput { down(Offset(width * fx, height * fy)) }
        hold(1.0 / fps)
        rule.onRoot().performTouchInput { up() }
    }

    /** Drags across the editor's dial a few pixels a frame, so the film shows the real gesture. */
    private fun drag(stepDp: Float, frames: Int) {
        val d = rule.activity.resources.displayMetrics.density
        rule.onRoot().performTouchInput { down(Offset(width * 0.5f, height - 200 * d)) }
        repeat(frames) { rule.onRoot().performTouchInput { moveBy(Offset(stepDp * d, 0f)) }; hold(1.0 / fps) }
        rule.onRoot().performTouchInput { up() }
    }

    // ------------------------------------------------------------------ the invented library

    private fun sampleLibrary(): List<Photo> {
        val r = Random(7)
        val zone = ZoneId.systemDefault()
        val buckets = listOf(1L to "Camera", 2L to "Summer Memories", 3L to "Weekend Getaway", 4L to "Screenshots", 5L to "Family Time")
        val list = ArrayList<Photo>()
        var id = 1L
        // More photos in the summer months, and a run of days in a row in July.
        for (m in 1..12) {
            val n = when (m) { 7 -> 70; 6, 8 -> 46; 12 -> 40; else -> 18 + r.nextInt(14) }
            repeat(n) {
                val day = if (m == 7) 3 + (it % 22) else 1 + r.nextInt(27)
                val t = LocalDateTime.of(year, m, day, 8 + r.nextInt(14), r.nextInt(60)).atZone(zone).toInstant().toEpochMilli()
                val b = when { m == 7 -> buckets[1]; m == 4 -> buckets[2]; it % 9 == 0 -> buckets[3]; it % 7 == 0 -> buckets[4]; else -> buckets[0] }
                list += Photo(id, Uri.parse("film://$id"), t, 3000, 4000, video = it % 13 == 0, durationMs = if (it % 13 == 0) 18_000 else 0,
                    favorite = it % 17 == 3, bucketId = b.first, bucket = b.second, name = "IMG_$id.jpg")
                id++
            }
        }
        // One very busy day.
        repeat(38) {
            val t = LocalDateTime.of(year, 6, 14, 10 + it / 6, it % 60).atZone(zone).toInstant().toEpochMilli()
            list += Photo(id, Uri.parse("film://$id"), t, 3000, 4000, false, 0, false, 1L, "Camera", "IMG_$id.jpg"); id++
        }
        return list.sortedByDescending { it.taken }
    }

    /** Pictures drawn in code: sunsets, mountains, city lights, flowers, dunes, forests, beaches. */
    private fun picture(i: Int): Bitmap = pictures.getOrPut(i) {
        val w = 600; val h = 800
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG); val r = Random(i * 31 + 5)
        fun grad(y0: Float, y1: Float, a: Int, z: Int) { p.shader = LinearGradient(0f, y0, 0f, y1, a, z, Shader.TileMode.CLAMP); c.drawRect(0f, y0, w.toFloat(), y1, p); p.shader = null }
        fun ridge(base: Float, amp: Float, color: Int) {
            val path = Path().apply { moveTo(0f, h.toFloat()); lineTo(0f, base)
                var x = 0f; while (x <= w) { lineTo(x, base - amp * (0.5f + 0.5f * sin(x / 70f + r.nextFloat() * 2)) - r.nextFloat() * amp * 0.3f); x += 30f }
                lineTo(w.toFloat(), h.toFloat()); close() }
            p.color = color; c.drawPath(path, p)
        }
        when (i % 8) {
            0 -> { grad(0f, h * 0.6f, 0xFFFF9A5A.toInt(), 0xFFB45AA0.toInt()); p.color = 0xFFFFE2A8.toInt(); c.drawCircle(w * 0.6f, h * 0.5f, 70f, p); grad(h * 0.6f, h.toFloat(), 0xFF6A4C93.toInt(), 0xFF1F2A55.toInt())
                p.color = 0x66FFE2A8; repeat(30) { c.drawRect(w * 0.6f - 80 + r.nextFloat() * 160, h * 0.62f + it * 9f, w * 0.6f - 60 + r.nextFloat() * 160, h * 0.62f + it * 9f + 3, p) } }
            1 -> { grad(0f, h * 0.7f, 0xFF8EC5FF.toInt(), 0xFFE6F2FF.toInt()); ridge(h * 0.55f, 160f, 0xFF7C8DB0.toInt()); ridge(h * 0.68f, 120f, 0xFF4E6A8A.toInt()); ridge(h * 0.82f, 70f, 0xFF2F4A3A.toInt()) }
            2 -> { grad(0f, h.toFloat(), 0xFF0F1630.toInt(), 0xFF2A1840.toInt()); repeat(40) {
                    val col = listOf(0xFFFFB45A, 0xFFFF6B6B, 0xFFFFE08A, 0xFF8AC6FF)[r.nextInt(4)].toInt()
                    p.shader = RadialGradient(0f, 0f, 1f, col, col and 0x00FFFFFF, Shader.TileMode.CLAMP)
                    val x = r.nextFloat() * w; val y = r.nextFloat() * h; val rad = 20f + r.nextFloat() * 60f
                    c.save(); c.translate(x, y); c.scale(rad, rad); p.alpha = 150; c.drawCircle(0f, 0f, 1f, p); c.restore() }; p.shader = null; p.alpha = 255 }
            3 -> { grad(0f, h.toFloat(), 0xFF9BD17A.toInt(), 0xFF3E7D3A.toInt()); repeat(90) {
                    p.color = listOf(0xFFFFFFFF, 0xFFFFD84D, 0xFFFF7FA8, 0xFFE8E0FF)[r.nextInt(4)].toInt()
                    val x = r.nextFloat() * w; val y = h * 0.3f + r.nextFloat() * h * 0.7f; val s = 6f + y / h * 16f
                    repeat(5) { k -> c.drawCircle(x + cos(k * 1.256f) * s, y + sin(k * 1.256f) * s, s * 0.7f, p) } } }
            4 -> { grad(0f, h * 0.4f, 0xFFFFD6A0.toInt(), 0xFFFFB878.toInt()); ridge(h * 0.5f, 90f, 0xFFE9A15A.toInt()); ridge(h * 0.68f, 80f, 0xFFD98B43.toInt()); ridge(h * 0.86f, 60f, 0xFFC0702E.toInt()) }
            5 -> { grad(0f, h.toFloat(), 0xFF1E3B2C.toInt(), 0xFF0F2018.toInt()); p.color = 0x22FFF4C2; repeat(6) { k -> val path = Path().apply { moveTo(w * 0.2f + k * 40, 0f); lineTo(w * 0.1f + k * 90, h.toFloat()); lineTo(w * 0.2f + k * 90, h.toFloat()); close() }; c.drawPath(path, p) }
                repeat(14) { p.color = 0xFF0A1710.toInt(); val x = r.nextFloat() * w; c.drawRect(x, 0f, x + 10f + r.nextFloat() * 16f, h.toFloat(), p) } }
            6 -> { grad(0f, h * 0.45f, 0xFF7FD3FF.toInt(), 0xFFCDEFFF.toInt()); grad(h * 0.45f, h * 0.62f, 0xFF2BA3C9.toInt(), 0xFF7FD6E8.toInt()); grad(h * 0.62f, h.toFloat(), 0xFFF6DDB0.toInt(), 0xFFE9C58A.toInt())
                p.color = 0xFFFF5A5A.toInt(); c.drawArc(w * 0.55f, h * 0.55f, w * 0.85f, h * 0.7f, 180f, 180f, true, p); p.color = 0xFF5A4030.toInt(); c.drawRect(w * 0.695f, h * 0.62f, w * 0.705f, h * 0.82f, p) }
            else -> { grad(0f, h.toFloat(), 0xFFF3E1D2.toInt(), 0xFFE2C2AA.toInt()); listOf(Triple(0.35f, 0.4f, 0xFFFFFFFF), Triple(0.68f, 0.6f, 0xFFFFFFFF), Triple(0.3f, 0.75f, 0xFFFFFFFF)).forEach { (x, y, col) ->
                    p.color = col.toInt(); c.drawCircle(w * x, h * y, 110f, p); p.color = listOf(0xFFE06A3B, 0xFF8BBF5A, 0xFFF2C14E)[r.nextInt(3)].toInt(); c.drawCircle(w * x, h * y, 70f, p) } }
        }
        // a touch of film grain and a warm/cool cast per picture
        p.color = if (i % 2 == 0) 0x14FF8A3D else 0x143D7BFF; c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        b
    }

    // ------------------------------------------------------------------ recording

    private var ffmpeg: Process? = null
    private var raw: java.io.OutputStream? = null

    private fun capture() {
        val v = (rule.activity.findViewById<android.view.ViewGroup>(android.R.id.content)).getChildAt(0)
        val w = v.width and 1.inv(); val h = v.height and 1.inv()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val tool = System.getProperty("capture.ffmpeg").orEmpty()
        if (raw == null && tool.isNotEmpty() && File(tool).canExecute()) {
            ffmpeg = ProcessBuilder(tool, "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "bgra", "-s", "${w}x$h", "-r", "$fps", "-i", "-",
                "-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-pix_fmt", "yuv420p", "-movflags", "+faststart", File(out, "capture-film.mp4").absolutePath)
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.INHERIT).start()
            raw = java.io.BufferedOutputStream(ffmpeg!!.outputStream, 1 shl 22)
        }
        if (frame % 90 == 60) File(out, "still-%05d.png".format(frame)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        raw?.let { val buf = java.nio.ByteBuffer.allocate(w * h * 4); bmp.copyPixelsToBuffer(buf); it.write(buf.array()) }
        frame++
        bmp.recycle()
    }

    private fun finish() {
        raw?.close(); ffmpeg?.waitFor(); raw = null
        println("Capture film: $frame frames")
    }
}
