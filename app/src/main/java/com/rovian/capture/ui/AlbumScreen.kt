package com.rovian.capture.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rovian.capture.data.Album
import com.rovian.capture.data.Photo
import com.rovian.capture.data.rememberPicture
import com.rovian.capture.design.CircleButton
import com.rovian.capture.design.Grow
import com.rovian.capture.design.Rovian
import com.rovian.capture.design.press
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/**
 * One album, from the Capture design ("Summer Memories"): the photo you're on, blurred, becomes the room; the
 * photos sit in a carousel, the one in front upright and the neighbours tipped back; the days of the album sit
 * underneath like people; slide the pill to share.
 */
@Composable
fun AlbumScreen(album: Album, onBack: () -> Unit, onOpen: (Photo) -> Unit, onShare: (Photo) -> Unit, pager: PagerState = rememberPagerState { album.items.size.coerceAtMost(400) }) {
    var grid by remember { mutableStateOf(false) }
    val items = album.items.take(400)
    val current = items.getOrNull(pager.currentPage)
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().background(Rovian.Peach)) {
        // The room: the current photo, very blurred, with a warm wash.
        val room = rememberPicture(current, 160)
        if (room != null) Image(room, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().blur(48.dp).graphicsLayer { alpha = 0.9f })
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x14FFFFFF), Color(0x4DFFFFFF)))))

        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onColour = true, size = 52.dp, onClick = onBack)
                Grow()
                Row(Modifier.clip(CircleShape).background(Rovian.MilkOnColour).padding(4.dp)) {
                    listOf(Icons.Rounded.GridView to true, Icons.Rounded.ViewCarousel to false).forEach { (icon, isGrid) ->
                        val on = grid == isGrid
                        Box(Modifier.size(52.dp).press { grid = isGrid }.clip(CircleShape).background(if (on) Color.White else Color.Transparent), contentAlignment = Alignment.Center) {
                            Icon(icon, if (isGrid) "Grid" else "Carousel", tint = if (on) Rovian.Ink else Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
            Row(Modifier.padding(start = 24.dp, end = 18.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(album.name, style = Rovian.title.copy(color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row {
                        Text("${album.count} files", style = Rovian.small.copy(color = Color.White))
                        Text("  ${spanDays(album)} days", style = Rovian.small.copy(color = Color.White.copy(alpha = 0.65f)))
                    }
                }
                CircleButton(Icons.Rounded.MoreHoriz, "More", onColour = true, size = 52.dp) {}
            }
            Spacer(Modifier.height(18.dp))
            if (grid) {
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f).padding(horizontal = 14.dp), contentPadding = PaddingValues(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(items, key = { it.id }) { p ->
                        Thumb(p, 400.dp, Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).press { onOpen(p) })
                    }
                }
            } else {
                HorizontalPager(pager, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 54.dp), pageSpacing = 8.dp) { page ->
                    val off = (pager.currentPage - page) + pager.currentPageOffsetFraction
                    val p = items[page]
                    val img = rememberPicture(p, 1080)
                    Box(
                        Modifier.fillMaxSize().padding(vertical = 8.dp).graphicsLayer {
                            val a = abs(off).coerceAtMost(1f)
                            rotationZ = off * -5f; val k = 1f - 0.12f * a; scaleX = k; scaleY = k
                            rotationY = off * 10f; cameraDistance = 16f * density
                        }.clip(RoundedCornerShape(30.dp)).background(Color(0x40FFFFFF)).press { onOpen(p) },
                    ) {
                        if (img != null) Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
                // Where you are in the album.
                BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 70.dp, vertical = 14.dp).height(4.dp).clip(CircleShape).background(Color(0x4DFFFFFF))) {
                    val n = items.size.coerceAtLeast(1)
                    val w = maxWidth / n.coerceAtMost(12)
                    val x = (maxWidth - w) * (pager.currentPage / (n - 1).coerceAtLeast(1).toFloat())
                    Box(Modifier.offset(x = x).width(w).fillMaxHeight().clip(CircleShape).background(Color.White))
                }
            }
            // The days in this album, where the design has people.
            val days = items.groupBy { Instant.ofEpochMilli(it.taken).atZone(ZoneId.systemDefault()).toLocalDate() }.entries.take(12).toList()
            LazyRow(Modifier.padding(top = 4.dp), contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(days) { i, (d, ps) ->
                    val at = items.indexOf(ps.first())
                    val on = current != null && ps.contains(current)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.press { scope.launch { if (!grid) pager.animateScrollToPage(at) } }) {
                        Box {
                            Thumb(ps.first(), 62.dp, Modifier.clip(CircleShape).border(if (on) 3.dp else 0.dp, Color.White, CircleShape))
                            if (on) Box(Modifier.align(Alignment.TopEnd).size(22.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Check, null, tint = Rovian.Ink, modifier = Modifier.size(14.dp))
                            }
                        }
                        Text("${d.dayOfMonth} ${d.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}", style = Rovian.small.copy(color = if (on) Color.White else Color.White.copy(alpha = 0.7f)), modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            current?.let { SlideToShare(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) { onShare(it) } }
        }
    }
}

private fun spanDays(a: Album): Long {
    val min = a.items.minOf { it.taken }; val max = a.items.maxOf { it.taken }
    return ((max - min) / 86_400_000L + 1).coerceAtLeast(1)
}

/** "Share Now": slide the blue knob across. A tap on the pill nudges the knob to show you how. */
@Composable
fun SlideToShare(modifier: Modifier = Modifier, onShare: () -> Unit) {
    val knob = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var width by remember { mutableFloatStateOf(1f) }
    val d = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth().height(68.dp).clip(CircleShape).background(Color(0x40FFFFFF))) {
        val travel = with(d) { (maxWidth - 68.dp).toPx() }
        width = travel
        Text("Share now", style = Rovian.label.copy(color = Color.White.copy(alpha = 0.92f - 0.6f * knob.value), fontSize = 17.sp), modifier = Modifier.align(Alignment.Center))
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 18.dp)) { Icon(Icons.Rounded.Check, null, tint = Color.White.copy(alpha = 0.5f)) }
        Box(
            Modifier.padding(4.dp).size(60.dp).graphicsLayer { translationX = knob.value * travel }.clip(CircleShape).background(Rovian.Blue)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (knob.value > 0.82f) { knob.animateTo(1f); onShare(); knob.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 300f)) }
                                else knob.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 400f))
                            }
                        },
                    ) { _, dx -> scope.launch { knob.snapTo((knob.value + dx / width).coerceIn(0f, 1f)) } }
                },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Check, "Share", tint = Color.White, modifier = Modifier.size(26.dp)) }
    }
}
