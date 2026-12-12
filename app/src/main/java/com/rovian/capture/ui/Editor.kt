package com.rovian.capture.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rovian.capture.data.Photo
import com.rovian.capture.data.rememberPicture
import com.rovian.capture.design.CircleButton
import com.rovian.capture.design.Grow
import com.rovian.capture.design.Rovian
import com.rovian.capture.design.press
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

enum class Tool(val label: String) { BRIGHTNESS("Brightness"), CONTRAST("Contrast"), SATURATION("Saturation"), WARMTH("Warmth") }

data class Adjust(val brightness: Float = 0f, val contrast: Float = 0f, val saturation: Float = 0f, val warmth: Float = 0f) {
    operator fun get(t: Tool) = when (t) { Tool.BRIGHTNESS -> brightness; Tool.CONTRAST -> contrast; Tool.SATURATION -> saturation; Tool.WARMTH -> warmth }
    fun with(t: Tool, v: Float) = when (t) { Tool.BRIGHTNESS -> copy(brightness = v); Tool.CONTRAST -> copy(contrast = v); Tool.SATURATION -> copy(saturation = v); Tool.WARMTH -> copy(warmth = v) }

    /** One colour matrix for all four (values −100…100). Used for the live preview and for saving. */
    fun matrix(): FloatArray {
        val m = android.graphics.ColorMatrix()
        val sat = android.graphics.ColorMatrix().apply { setSaturation(1f + saturation / 100f) }
        val c = 1f + contrast / 100f * 0.6f
        val t = 128f * (1f - c) + brightness * 0.9f
        val con = android.graphics.ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f))
        val w = warmth / 100f
        val warm = android.graphics.ColorMatrix(floatArrayOf(1f + 0.12f * w, 0f, 0f, 0f, 10f * w, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f - 0.12f * w, 0f, -10f * w, 0f, 0f, 0f, 1f, 0f))
        m.postConcat(sat); m.postConcat(con); m.postConcat(warm)
        return m.array
    }
}

/**
 * The editor, from the Capture design: the photo fills the screen; a ruler dial at the bottom sets the value
 * ("23 Brightness"); tools along the bottom bar, the chosen one black. Auto works out a starting point from the
 * photo's own histogram. Lift subject cuts the subject out on the phone (the Space's first tool). Saving writes a
 * new copy to Pictures/Capture; your original isn't touched.
 */
@Composable
fun EditorScreen(photo: Photo, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val ctx = LocalContext.current
    val preview = rememberPicture(photo, 1600)
    var adjust by remember { mutableStateOf(Adjust()) }
    val history = remember { mutableStateListOf(Adjust()) }
    var at by remember { mutableStateOf(0) }
    var tool by remember { mutableStateOf(Tool.BRIGHTNESS) }
    var lifted by remember { mutableStateOf<ImageBitmap?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun commit(a: Adjust) {
        while (history.size > at + 1) history.removeAt(history.lastIndex)
        history.add(a); at = history.lastIndex; adjust = a
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val lift by animateFloatAsState(if (lifted != null) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 260f), label = "lift")
        if (preview != null) Image(preview, null, contentScale = ContentScale.Crop, colorFilter = ColorFilter.colorMatrix(ColorMatrix(adjust.matrix())),
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 1f - 0.55f * lift })
        // Lift subject: the cut-out rises off the photo with a soft white edge glow.
        lifted?.let { cut ->
            Image(cut, "Lifted subject", contentScale = ContentScale.Crop, colorFilter = ColorFilter.colorMatrix(ColorMatrix(adjust.matrix())),
                modifier = Modifier.fillMaxSize().graphicsLayer { val k = 1f + 0.04f * lift; scaleX = k; scaleY = k; shadowElevation = 30f * lift })
        }
        Box(Modifier.fillMaxWidth().height(160.dp).background(Brush.verticalGradient(listOf(Color(0x66000000), Color.Transparent))))

        Row(Modifier.statusBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onColour = true, size = 52.dp, onClick = onBack)
            Grow()
            CircleButton(Icons.AutoMirrored.Rounded.Undo, "Undo", onColour = true, size = 52.dp) { if (at > 0) { at--; adjust = history[at] } }
            Spacer(Modifier.width(8.dp))
            CircleButton(Icons.AutoMirrored.Rounded.Redo, "Redo", onColour = true, size = 52.dp) { if (at < history.lastIndex) { at++; adjust = history[at] } }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))).navigationBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp)) {
            busy?.let { Text(it, style = Rovian.small.copy(color = Color.White), modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)) }
            Dial(adjust[tool], onChange = { adjust = adjust.with(tool, it) }, onEnd = { commit(adjust) })
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleButton(Icons.Rounded.Close, "Reset ${tool.label}", onColour = true, size = 56.dp) { commit(adjust.with(tool, 0f)) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${adjust[tool].roundToInt()}", style = Rovian.number.copy(color = Color.White, fontSize = 34.sp, lineHeight = 36.sp))
                    Text(tool.label, style = Rovian.label.copy(color = Color.White.copy(alpha = 0.85f)))
                }
                Box(Modifier.size(56.dp).press {
                    if (busy != null || preview == null) return@press
                    busy = "Saving a copy…"
                    scope.launch {
                        val name = runCatching { saveCopy(ctx, photo, adjust, lifted) }.getOrElse { null }
                        busy = null
                        onSaved(if (name != null) "Saved to Pictures/Capture" else "Couldn't save the copy")
                    }
                }.clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, "Save a copy", tint = Rovian.Ink, modifier = Modifier.size(26.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().clip(CircleShape).background(Color(0x40FFFFFF)).padding(6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                ToolDot(Icons.Rounded.AutoFixHigh, "Auto", false) {
                    val p = preview ?: return@ToolDot
                    scope.launch { commit(withContext(Dispatchers.Default) { auto(p.asAndroidBitmap()) }) }
                }
                ToolDot(Icons.Rounded.Wallpaper, if (lifted != null) "Put back" else "Lift subject", lifted != null) {
                    if (lifted != null) { lifted = null; return@ToolDot }
                    val p = preview ?: return@ToolDot
                    busy = "Finding the subject on your phone…"
                    scope.launch { lifted = runCatching { liftSubject(p.asAndroidBitmap()) }.getOrNull()?.asImageBitmap(); busy = if (lifted == null) "Couldn't find a subject in this photo" else null }
                }
                ToolDot(Icons.Rounded.LightMode, "Brightness", tool == Tool.BRIGHTNESS) { tool = Tool.BRIGHTNESS }
                ToolDot(Icons.Rounded.Contrast, "Contrast", tool == Tool.CONTRAST) { tool = Tool.CONTRAST }
                ToolDot(Icons.Rounded.Palette, "Saturation", tool == Tool.SATURATION) { tool = Tool.SATURATION }
                ToolDot(Icons.Rounded.Thermostat, "Warmth", tool == Tool.WARMTH) { tool = Tool.WARMTH }
            }
        }
    }
}

@Composable
private fun ToolDot(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(50.dp).press(onClick).clip(CircleShape).background(if (on) Rovian.Ink else Color.Transparent), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/** The ruler dial: drag sideways; a tick under your finger every 5, a firmer one at zero. */
@Composable
fun Dial(value: Float, onChange: (Float) -> Unit, onEnd: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var last by remember { mutableStateOf(value.roundToInt()) }
    val cur by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val end by rememberUpdatedState(onEnd)
    Canvas(Modifier.fillMaxWidth().height(64.dp).pointerInput(Unit) {
        var v = 0f
        detectHorizontalDragGestures(onDragStart = { v = cur }, onDragEnd = { end() }) { ch, dx ->
            ch.consume()
            v = (v - dx / 6f).coerceIn(-100f, 100f)
            val r = v.roundToInt()
            if (r != last && (r % 5 == 0)) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); last = r }
            change(v)
        }
    }) {
        val mid = size.width / 2; val step = 6.dp.toPx()
        // An arc of ticks, like a lens ring: taller every 5, fading towards the ends.
        for (i in -60..60) {
            val v = value + i
            val x = mid + i * step - (value - value.toInt()) * step
            if (x < 0 || x > size.width) continue
            val n = (value.toInt() + i)
            val big = n % 5 == 0
            val fade = 1f - abs(x - mid) / mid
            val h = if (n == 0) 26.dp.toPx() else if (big) 18.dp.toPx() else 10.dp.toPx()
            val y = size.height - 8.dp.toPx() - (1f - fade) * 10.dp.toPx()
            if (v in -100f..100f) drawLine(Color.White.copy(alpha = 0.25f + 0.6f * fade), Offset(x, y), Offset(x, y - h), if (big) 2.2f else 1.4f)
        }
        // The marker.
        val tri = Path().apply { moveTo(mid, size.height - 30.dp.toPx()); lineTo(mid - 7.dp.toPx(), size.height - 18.dp.toPx()); lineTo(mid + 7.dp.toPx(), size.height - 18.dp.toPx()); close() }
        drawCircle(Color.White, 3.dp.toPx(), Offset(mid, 6.dp.toPx()))
        drawPath(tri, Color.White)
    }
}

/** A starting point from the photo itself: brightness to centre its tones, contrast to use the full range. */
private fun auto(b: Bitmap): Adjust {
    val small = Bitmap.createScaledBitmap(b, 96, (96f * b.height / b.width).toInt().coerceAtLeast(1), true)
    val hist = IntArray(256); var sum = 0L; var n = 0
    val px = IntArray(small.width * small.height); small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
    var satSum = 0f
    for (c in px) {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val bl = c and 255
        val y = (0.299f * r + 0.587f * g + 0.114f * bl).toInt().coerceIn(0, 255)
        hist[y]++; sum += y; n++
        val mx = maxOf(r, g, bl); val mn = minOf(r, g, bl); satSum += if (mx == 0) 0f else (mx - mn) / mx.toFloat()
    }
    fun pct(p: Float): Int { var acc = 0; val target = (n * p).toInt(); for (i in 0..255) { acc += hist[i]; if (acc >= target) return i }; return 255 }
    val lo = pct(0.02f); val hi = pct(0.98f); val mean = sum / n.coerceAtLeast(1).toFloat()
    val contrast = ((255f / (hi - lo).coerceAtLeast(40) - 1f) / 0.6f * 100f).coerceIn(0f, 45f)
    val brightness = ((128f - mean) / 0.9f * 0.6f).coerceIn(-40f, 40f)
    val saturation = if (satSum / n < 0.22f) 18f else 6f
    return Adjust(brightness = brightness, contrast = contrast, saturation = saturation)
}

/** Lift subject, on the phone, with ML Kit's subject segmentation. Returns the subject on a clear background. */
private suspend fun liftSubject(b: Bitmap): Bitmap? = suspendCancellableCoroutine { cont ->
    val options = com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
    val client = com.google.mlkit.vision.segmentation.subject.SubjectSegmentation.getClient(options)
    client.process(com.google.mlkit.vision.common.InputImage.fromBitmap(b, 0))
        .addOnSuccessListener { r -> cont.resume(r.foregroundBitmap); client.close() }
        .addOnFailureListener { cont.resume(null); client.close() }
}

/** Writes the edited copy to Pictures/Capture (JPEG; PNG for a lifted subject, so it keeps its clear background). */
private suspend fun saveCopy(ctx: Context, photo: Photo, a: Adjust, lifted: ImageBitmap?): String = withContext(Dispatchers.IO) {
    val src = lifted?.asAndroidBitmap() ?: com.rovian.capture.data.LibraryPictures(ctx).decode(photo.uri, 4096)
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(a.matrix()) })
    val png = lifted != null
    val name = photo.name.substringBeforeLast('.').ifBlank { "Capture" } + (if (png) "-subject.png" else "-edit.jpg")
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, if (png) "image/png" else "image/jpeg")
        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Capture")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("no uri")
    ctx.contentResolver.openOutputStream(uri)?.use { out.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 94, it) }
    values.clear(); values.put(MediaStore.MediaColumns.IS_PENDING, 0)
    ctx.contentResolver.update(uri, values, null, null)
    name
}
