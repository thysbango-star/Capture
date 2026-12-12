package com.rovian.capture.wrap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rovian.capture.data.Photo
import com.rovian.capture.data.YearWrap
import com.rovian.capture.design.FlowerShape
import com.rovian.capture.design.Rovian
import com.rovian.capture.design.press
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import kotlin.math.cos
import kotlin.math.sin

/**
 * The way into Frozen in Time (from the design you sent): three pages over a dark, ember-lit ground, each with a
 * frosted sheet at the bottom: your year in photos, the promise, and your photo story with its first numbers.
 * [wrap] is null while the year is still being counted.
 */
@Composable
fun WrapIntro(year: Int, photos: List<Photo>, wrap: YearWrap?, onClose: () -> Unit, onCreate: () -> Unit, clock: Float, pager: PagerState = rememberPagerState { 3 }) {
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().background(WrapColors.Night)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.radialGradient(listOf(Color(0xFF7A2618), Color.Transparent), Offset(size.width / 2, -size.height * 0.05f), size.width * 1.25f),
                size.width * 1.25f, Offset(size.width / 2, -size.height * 0.05f))
        }
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            val off = (pager.currentPage - page + pager.currentPageOffsetFraction)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - off.absoluteValue * 0.6f; translationX = off * size.width * 0.25f }) {
                when (page) {
                    0 -> Collage(photos, clock)
                    1 -> Promise(clock)
                    else -> Story(wrap, clock)
                }
            }
        }
        Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(14.dp).size(38.dp).press(onClose).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(20.dp))
        }
        // The frosted sheet.
        val page = pager.currentPage
        val titles = listOf("YOUR YEAR, IN PHOTOS", "FROM SELFIES TO SUNSETS", "YOUR PHOTO STORY")
        val subs = listOf("A story of your memories, highlights and numbers", "Relive the moments that made your $year yours", "Your habits, your favourites and your photo personality")
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp).navigationBarsPadding()
                .clip(RoundedCornerShape(36.dp)).background(Color(0xD9242222)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(36.dp))
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { i -> Box(Modifier.size(6.dp).clip(CircleShape).background(if (i == page) WrapColors.Lime else Color.White.copy(alpha = 0.25f))) }
            }
            Spacer(Modifier.height(14.dp))
            Text(titles[page], style = TextStyle(fontFamily = Rovian.Display, fontWeight = FontWeight.Black, fontSize = 30.sp, lineHeight = 32.sp, letterSpacing = (-0.5).sp, color = Color.White), textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(subs[page], style = TextStyle(fontFamily = Rovian.Text, fontSize = 15.sp, lineHeight = 20.sp, color = Color.White.copy(alpha = 0.85f)), textAlign = TextAlign.Center)
            Spacer(Modifier.height(18.dp))
            val last = page == 2
            val ready = !last || wrap != null
            Box(
                Modifier.fillMaxWidth().height(54.dp).press { if (!last) scope.launch { pager.animateScrollToPage(page + 1) } else if (ready) onCreate() }
                    .clip(CircleShape).background(if (ready) WrapColors.Lime else WrapColors.Lime.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (!last) "CONTINUE" else if (ready) "CREATE MY WRAP" else "COUNTING YOUR YEAR…",
                    style = TextStyle(fontFamily = Rovian.Text, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 0.4.sp, color = WrapColors.Ink))
            }
        }
    }
}

@Composable
private fun Collage(photos: List<Photo>, clock: Float) {
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 12.dp)) {
        val W = maxWidth
        val colW = (W - 10.dp) / 2
        // Two columns of your photos, drifting gently, the left a little faster than the right.
        val heights = listOf(1.25f, 0.9f, 1.1f, 1.35f, 0.95f, 1.2f, 1f, 1.3f)
        for (c in 0..1) {
            var y = (if (c == 0) 0.dp else 40.dp) - (clock * (if (c == 0) 9f else 6f)).dp
            for (i in 0 until 4) {
                val p = photos.getOrNull(i * 2 + c) ?: continue
                val h = colW * heights[(i * 2 + c) % heights.size]
                Snap(p, Modifier.offset(x = (colW + 10.dp) * c, y = y).size(colW, h), corner = 26.dp)
                y += h + 10.dp
            }
        }
    }
}

@Composable
private fun Promise(clock: Float) {
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 60.dp, bottom = 250.dp)) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(34.dp)).background(Brush.verticalGradient(listOf(Color(0xFFF26B3A), Color(0xFFE85A2A)))), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(26.dp)) {
                // A four-point spark that turns and breathes.
                Canvas(Modifier.size(90.dp).graphicsLayer { rotationZ = clock * 20f; val k = 0.9f + 0.1f * sin(clock * 2f); scaleX = k; scaleY = k }) {
                    val c = center; val r = size.minDimension / 2
                    for (i in 0 until 4) rotate(i * 90f + 45f * (i % 2)) {
                        drawLine(Color.White, Offset(c.x, c.y - r * (if (i % 2 == 0) 1f else 0.55f)), c, 3f)
                    }
                    drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), c, r * 0.35f), r * 0.35f, c)
                }
                Spacer(Modifier.height(20.dp))
                val gold = Color(0xFFFFD27A)
                Text(buildAnnotatedString {
                    append("FROM ")
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Light)) { append("SELFIES") }
                    append(" TO SUNSETS. RELIVE THE MOMENTS THAT MADE YOUR YEAR UNIQUE.")
                }, style = TextStyle(fontFamily = Rovian.Display, fontWeight = FontWeight.Black, fontSize = 32.sp, lineHeight = 34.sp, color = gold), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Story(wrap: YearWrap?, clock: Float) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(250.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                rotate(clock * 10f) {
                    val c = center; val n = 72
                    for (i in 0 until n) {
                        val a = (i * 360f / n) * (Math.PI / 180).toFloat()
                        val r0 = size.minDimension * 0.3f; val r1 = size.minDimension * (0.46f + 0.03f * ((i * 7) % 3))
                        drawLine(WrapColors.Lime, Offset(c.x + cos(a) * r0, c.y + sin(a) * r0), Offset(c.x + cos(a) * r1, c.y + sin(a) * r1), 2f)
                    }
                }
            }
            Box(Modifier.size(196.dp).graphicsLayer { rotationZ = clock * -4f }.clip(FlowerShape(4, 0.07f)).background(Color(0xFF9B5CF6)))
            Snap(wrap?.highlights?.firstOrNull(), Modifier.size(128.dp), corner = 28.dp)
        }
        Spacer(Modifier.height(26.dp))
        if (wrap != null) {
            val stats = listOf("BUSIEST MONTH" to YearWrap.monthName(wrap.busiestMonth), "PHOTOS THIS YEAR" to "%,d".format(wrap.photos),
                "PERSONALITY" to wrap.personality.name, "LONGEST RUN" to "${wrap.longestStreak} days")
            stats.chunked(2).forEach { row ->
                Row(Modifier.width(320.dp).padding(vertical = 8.dp)) {
                    row.forEach { (k, v) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(k, style = TextStyle(fontFamily = Rovian.Text, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = Color.White.copy(alpha = 0.75f)))
                            Text(v, style = TextStyle(fontFamily = Rovian.Text, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, color = WrapColors.Lime), textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        } else {
            Text("Counting your year on this phone…", style = TextStyle(fontFamily = Rovian.Text, fontSize = 15.sp, color = Color.White.copy(alpha = 0.75f)))
        }
    }
}
