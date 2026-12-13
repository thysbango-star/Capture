package com.rovian.capture.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rovian.capture.R
import com.rovian.capture.data.Photo
import com.rovian.capture.data.rememberPicture
import com.rovian.capture.design.BlackPill
import com.rovian.capture.design.CircleButton
import com.rovian.capture.design.FlowerShape
import com.rovian.capture.design.Grow
import com.rovian.capture.design.Rovian
import com.rovian.capture.design.TwoTone
import com.rovian.capture.design.press
import java.time.Instant
import java.time.ZoneId
import kotlin.math.sin

/** First run: what Capture is, and the one permission it needs. */
@Composable
fun Onboarding(partial: Boolean, clock: Float, onAllow: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Rovian.canvasBrush)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Image(painterResource(R.drawable.capture_wordmark), "Capture", modifier = Modifier.height(30.dp))
            Spacer(Modifier.weight(0.6f))
            // Prints fanned on a warm table, the aperture on top: no photos needed before you allow access.
            Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                val tones = listOf(listOf(Color(0xFFEFA25F), Color(0xFFD06F28)), listOf(Color(0xFFF3C9B1), Color(0xFFE59A7B)), listOf(Color(0xFF9CC1E8), Color(0xFF5E86C9)))
                tones.forEachIndexed { i, c ->
                    val a = (-14f + i * 14f) + 2f * sin(clock * 1.2f + i)
                    Box(Modifier.size(170.dp, 220.dp).graphicsLayer { rotationZ = a; translationX = (i - 1) * 70f; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1.2f) }
                        .clip(RoundedCornerShape(30.dp)).background(Brush.verticalGradient(c)))
                }
                Box(Modifier.size(96.dp).graphicsLayer { rotationZ = clock * 12f }.clip(FlowerShape(8, 0.06f)).background(Color.White), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_capture_aperture), null, modifier = Modifier.size(120.dp))
                }
            }
            Spacer(Modifier.weight(0.5f))
            TwoTone("Life's moments,", "one click at a time.")
            Spacer(Modifier.height(14.dp))
            Text("Capture shows, edits and remembers the photos on your phone. They stay on your phone: nothing is uploaded.",
                style = Rovian.body.copy(color = Rovian.Muted))
            Spacer(Modifier.height(24.dp))
            BlackPill(if (partial) "Choose more photos" else "Allow access to photos", Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Rounded.ArrowForward, onClick = onAllow)
        }
    }
}

/** One photo, full screen: pinch to zoom; edit, share. A video opens in your video player. */
@Composable
fun Viewer(photo: Photo, onBack: () -> Unit, onEdit: () -> Unit, onSave: (() -> Unit)? = null) {
    val inVale = photo.uri.scheme == "vale"
    val ctx = LocalContext.current
    val img = rememberPicture(photo, 1600)
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val state = rememberTransformableState { z, p, _ -> scale = (scale * z).coerceIn(1f, 5f); pan = if (scale <= 1.01f) Offset.Zero else pan + p }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (img != null) Image(img, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().transformable(state)
            .graphicsLayer { scaleX = scale; scaleY = scale; translationX = pan.x; translationY = pan.y })
        if (photo.video && !inVale) Box(Modifier.align(Alignment.Center).size(76.dp).press {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, photo.uri).setDataAndType(photo.uri, "video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
        }.clip(CircleShape).background(Color(0x66FFFFFF)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(40.dp))
        }
        Row(Modifier.statusBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onColour = true, size = 52.dp, onClick = onBack)
            Spacer(Modifier.width(12.dp))
            val z = Instant.ofEpochMilli(photo.taken).atZone(ZoneId.systemDefault())
            Column {
                Text("${z.dayOfMonth} ${z.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${z.year}", style = Rovian.label.copy(color = Color.White))
                Text(photo.bucket, style = Rovian.small.copy(color = Color.White.copy(alpha = 0.7f)))
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (inVale) BlackPill("Save to this phone", white = true, icon = Icons.Rounded.Download) { onSave?.invoke() }
            else {
                if (!photo.video) BlackPill("Edit", white = true, icon = Icons.Rounded.Edit, onClick = onEdit)
                CircleButton(Icons.Rounded.Share, "Share", onColour = true, size = 54.dp) { share(ctx, photo) }
            }
        }
    }
}

fun share(ctx: android.content.Context, p: Photo) {
    runCatching {
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(if (p.video) "video/*" else "image/*").putExtra(Intent.EXTRA_STREAM, p.uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Search by album name, month or year ("June", "2025", "Screenshots"). */
@Composable
fun SearchScreen(all: List<Photo>, onOpen: (Photo) -> Unit) {
    var q by remember { mutableStateOf("") }
    val zone = ZoneId.systemDefault()
    val hits = remember(q, all) {
        val s = q.trim().lowercase()
        if (s.isEmpty()) emptyList() else all.filter { p ->
            val z = Instant.ofEpochMilli(p.taken).atZone(zone)
            p.bucket.lowercase().contains(s) || z.month.name.lowercase().startsWith(s) || "${z.year}" == s || p.name.lowercase().contains(s)
        }.take(300)
    }
    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize().background(Rovian.canvasBrush), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(span = { GridItemSpan(3) }) {
            Column(Modifier.statusBarsPadding().padding(top = 18.dp, bottom = 14.dp, start = 4.dp, end = 4.dp)) {
                Text("Search", style = Rovian.title.copy(color = Rovian.Ink))
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().height(54.dp).clip(CircleShape).background(Color.White).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search, null, tint = Rovian.Muted)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (q.isEmpty()) Text("Albums, months, years", style = Rovian.body.copy(color = Rovian.Faint))
                        BasicTextField(q, { q = it }, singleLine = true, textStyle = Rovian.body.copy(color = Rovian.Ink), cursorBrush = SolidColor(Rovian.Orange), modifier = Modifier.fillMaxWidth())
                    }
                }
                if (q.isNotBlank()) Text("${hits.size} found", style = Rovian.small.copy(color = Rovian.Muted), modifier = Modifier.padding(top = 12.dp))
            }
        }
        items(hits, key = { it.id }) { p -> Thumb(p, 400.dp, Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).press { onOpen(p) }) }
    }
}

/** Your favourites (the phone's own favourite flag). */
@Composable
fun FavouritesScreen(all: List<Photo>, onOpen: (Photo) -> Unit) {
    val favs = remember(all) { all.filter { it.favorite } }
    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize().background(Rovian.canvasBrush), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(span = { GridItemSpan(3) }) {
            Column(Modifier.statusBarsPadding().padding(top = 18.dp, bottom = 14.dp, start = 4.dp)) {
                TwoTone("Your", "favourites", style = Rovian.title)
                Text(if (favs.isEmpty()) "Photos you mark as a favourite in your gallery show up here." else "${favs.size} photos", style = Rovian.small.copy(color = Rovian.Muted), modifier = Modifier.padding(top = 6.dp))
            }
        }
        items(favs, key = { it.id }) { p -> Thumb(p, 400.dp, Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).press { onOpen(p) }) }
    }
}
