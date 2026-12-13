package com.rovian.capture.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rovian.capture.data.Album
import com.rovian.capture.data.Photo
import com.rovian.capture.data.rememberPicture
import com.rovian.capture.design.Chip
import com.rovian.capture.design.CircleButton
import com.rovian.capture.design.Grow
import com.rovian.capture.design.Rovian
import com.rovian.capture.design.press

enum class CloudBadge { OFF, WORKING, DONE, WAITING }

enum class AlbumFilter(val label: String) { ALL("All"), RECENT("Recent"), VIDEOS("Videos"), PINNED("Pinned") }

/** "My Albums", from the Capture design: memories along the top, round actions, filter chips, a grid of album cards. */
@Composable
fun AlbumsScreen(
    albums: List<Album>,
    recent: List<Photo>,
    pinned: Set<Long>,
    filter: AlbumFilter,
    year: Int,
    onFilter: (AlbumFilter) -> Unit,
    onPin: (Album) -> Unit,
    onOpen: (Album) -> Unit,
    onWrap: () -> Unit,
    onCamera: () -> Unit,
    onSearch: () -> Unit,
    appear: Float = 1f,
    cloud: CloudBadge = CloudBadge.OFF,
    onCloud: () -> Unit = {},
) {
    val now = System.currentTimeMillis()
    val shown = when (filter) {
        AlbumFilter.ALL -> albums
        AlbumFilter.RECENT -> albums.filter { now - it.latest < 30L * 86_400_000 }
        AlbumFilter.VIDEOS -> albums.filter { it.videos > 0 }
        AlbumFilter.PINNED -> albums.filter { it.id in pinned }
    }.sortedByDescending { it.id in pinned }
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().background(Rovian.canvasBrush),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalItemSpacing = 12.dp,
    ) {
        item(span = StaggeredGridItemSpan.FullLine) {
            Column(Modifier.statusBarsPadding().padding(top = 10.dp)) {
                // Frozen in Time, then your latest moments, as circles.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(58.dp).press(onWrap).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF3D7BFF), Color(0xFF8E6BFF)))),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.AutoAwesome, "Frozen in Time $year", tint = Color.White, modifier = Modifier.size(26.dp)) }
                    Row(Modifier.padding(start = 6.dp)) {
                        recent.take(3).forEachIndexed { i, p ->
                            Thumb(p, 58.dp, Modifier.offset(x = (-8 * i).dp).border(3.dp, Color.White, CircleShape).clip(CircleShape))
                        }
                    }
                    Grow()
                    // Vale: your Rovian cloud. The icon says whether this phone is backed up.
                    CircleButton(
                        when (cloud) { CloudBadge.OFF -> Icons.Rounded.CloudQueue; CloudBadge.WORKING -> Icons.Rounded.CloudUpload; CloudBadge.DONE -> Icons.Rounded.CloudDone; CloudBadge.WAITING -> Icons.Rounded.Cloud },
                        when (cloud) { CloudBadge.OFF -> "Vale: sign in to back up"; CloudBadge.WORKING -> "Vale: backing up"; CloudBadge.DONE -> "Vale: all backed up"; CloudBadge.WAITING -> "Vale" },
                        dark = cloud == CloudBadge.WORKING, onClick = onCloud,
                    )
                }
                Spacer(Modifier.height(22.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("My Albums", style = Rovian.title.copy(color = Rovian.Ink))
                    Grow()
                    CircleButton(Icons.Rounded.Search, "Search", onClick = onSearch)
                    Spacer(Modifier.width(10.dp))
                    CircleButton(Icons.Rounded.Add, "Take a photo", dark = true, onClick = onCamera)
                }
                Spacer(Modifier.height(18.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { CircleButton(Icons.Rounded.Tune, "Filters", badge = if (filter == AlbumFilter.ALL) null else 1, size = 44.dp) { onFilter(AlbumFilter.ALL) } }
                    items(AlbumFilter.entries.toList()) { f -> Chip(f.label, selected = f == filter) { onFilter(f) } }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        if (shown.isEmpty()) item(span = StaggeredGridItemSpan.FullLine) {
            Text(
                when (filter) {
                    AlbumFilter.PINNED -> "Tap the heart on an album to pin it here."
                    AlbumFilter.RECENT -> "No albums changed in the last 30 days."
                    AlbumFilter.VIDEOS -> "No albums with videos yet."
                    AlbumFilter.ALL -> "No photos on this phone yet."
                }, style = Rovian.body.copy(color = Rovian.Muted), modifier = Modifier.padding(vertical = 30.dp),
            )
        }
        itemsIndexed(shown, key = { _, a -> a.id }) { i, a ->
            AlbumCard(a, tall = i % 3 == 0, pinned = a.id in pinned, onPin = { onPin(a) }, onOpen = { onOpen(a) },
                modifier = Modifier.graphicsLayer { val k = ((appear * 1.6f) - i * 0.08f).coerceIn(0f, 1f); alpha = k; translationY = (1f - k) * 40f })
        }
    }
}

@Composable
private fun AlbumCard(a: Album, tall: Boolean, pinned: Boolean, onPin: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.press(onOpen).clip(Rovian.TileShape).background(Rovian.Card)) {
        Box(Modifier.fillMaxWidth().aspectRatio(if (tall) 0.78f else 1.05f)) {
            val img = rememberPicture(a.cover, 480)
            Box(Modifier.fillMaxSize().clip(Rovian.TileShape).background(Rovian.Blush)) {
                if (img != null) Image(img, a.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(40.dp).press(onPin).clip(CircleShape).background(Color(0x59FFFFFF)), contentAlignment = Alignment.Center) {
                Icon(if (pinned) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (pinned) "Unpin" else "Pin", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        Column(Modifier.padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)) {
            Text(a.name, style = Rovian.label.copy(color = Rovian.Ink, fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${a.count} files", style = Rovian.small.copy(color = Rovian.Ink))
                Text("  ${ago(a.latest)}", style = Rovian.small.copy(color = Rovian.Muted))
                Grow()
                Row {
                    a.items.drop(1).take(2).forEachIndexed { i, p ->
                        Thumb(p, 22.dp, Modifier.offset(x = (-6 * i).dp).border(1.5.dp, Color.White, CircleShape).clip(CircleShape))
                    }
                }
            }
        }
    }
}

@Composable
fun Thumb(p: Photo?, size: Dp, modifier: Modifier = Modifier) {
    val img = rememberPicture(p, 160)
    Box(modifier.size(size).background(Rovian.Blush)) {
        if (img != null) Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

fun ago(ms: Long, now: Long = System.currentTimeMillis()): String {
    val d = ((now - ms) / 86_400_000L).coerceAtLeast(0)
    return when {
        d == 0L -> "today"
        d == 1L -> "1 day"
        d < 31 -> "$d days"
        d < 365 -> "${d / 30} mo"
        else -> "${d / 365} yr"
    }
}
