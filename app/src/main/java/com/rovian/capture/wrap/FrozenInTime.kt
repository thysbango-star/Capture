package com.rovian.capture.wrap

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rovian.capture.data.Photo
import com.rovian.capture.data.YearWrap
import com.rovian.capture.data.rememberPicture
import com.rovian.capture.design.FlowerShape
import com.rovian.capture.design.Rovian
import com.rovian.capture.design.press
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle as DateStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Frozen in Time: your year in photos, told like Spotify Wrapped.
 *
 * How Wrapped does it, and what this copies: full-screen story cards you tap through (or swipe, or hold to pause),
 * each one a loud colour pair with huge type; the numbers are drawn live from your data (counted up, grown as bars,
 * laid out as a year of dots), not baked into a video; a new card arrives as a shape wipe from where you tapped;
 * the year ends on a receipt of how it was counted, and a card made to share.
 */

enum class Kind { INTRO, COUNT, MONTHS, DAY, STREAK, PLACES, PERSONALITY, MOMENTS, RECEIPT, FINALE }

data class Card(val kind: Kind, val seconds: Float)

fun cardsFor(w: YearWrap): List<Card> = buildList {
    add(Card(Kind.INTRO, 5.2f))
    add(Card(Kind.COUNT, 6.2f))
    if (w.total > 0) add(Card(Kind.MONTHS, 6.4f))
    if (w.busiestDayCount > 1) add(Card(Kind.DAY, 6.0f))
    if (w.activeDays > 1) add(Card(Kind.STREAK, 6.4f))
    if (w.places.isNotEmpty()) add(Card(Kind.PLACES, 6.0f))
    add(Card(Kind.PERSONALITY, 6.2f))
    if (w.highlights.size >= 3) add(Card(Kind.MOMENTS, 7.0f))
    add(Card(Kind.RECEIPT, 7.4f))
    add(Card(Kind.FINALE, Float.MAX_VALUE))
}

private val Heavy = TextStyle(fontFamily = Rovian.Display, fontWeight = FontWeight.Black, letterSpacing = (-1).sp)
private fun heavy(size: TextUnit, color: Color) = Heavy.copy(fontSize = size, lineHeight = size * 0.92f, color = color)
private fun soft(size: TextUnit, color: Color, weight: FontWeight = FontWeight.Medium) =
    TextStyle(fontFamily = Rovian.Text, fontWeight = weight, fontSize = size, lineHeight = size * 1.3f, color = color)

/**
 * The story. [startAt] and [paused] are for the film; on the phone it plays itself, and you tap, swipe and hold.
 */
@Composable
fun WrapStory(wrap: YearWrap, onClose: () -> Unit, onShare: () -> Unit, startAt: Int = 0) {
    val cards = remember(wrap) { cardsFor(wrap) }
    var index by remember { mutableIntStateOf(startAt.coerceIn(0, cards.lastIndex)) }
    var previous by remember { mutableIntStateOf(-1) }
    var elapsed by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    val wipe = remember { Animatable(1f) }
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    fun go(to: Int, from: Offset = Offset.Unspecified) {
        val target = to.coerceIn(0, cards.lastIndex)
        if (target == index) { elapsed = 0f; return }
        previous = index; index = target; elapsed = 0f; origin = from
        scope.launch { wipe.snapTo(0f); wipe.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 260f)) }
    }

    // The clock: only runs while you're not holding the screen.
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { n ->
            if (last != 0L && !held) {
                elapsed += ((n - last) / 1e9f).coerceAtMost(0.05f)
                if (elapsed >= cards[index].seconds) go(index + 1)
            }
            last = n
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(cards) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    held = true
                    var dx = 0f
                    var dragging = false
                    var upAt = down.uptimeMillis
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        upAt = ch.uptimeMillis
                        if (!ch.pressed) break
                        dx = ch.position.x - down.position.x
                        if (!dragging && abs(dx) > viewConfiguration.touchSlop) dragging = true
                        if (dragging) { ch.consume(); scope.launch { drag.snapTo(dx) } }
                    }
                    held = false
                    val w = size.width.toFloat()
                    if (dragging) {
                        // Swipe: the card follows your finger; let go past a sixth of the screen to move on.
                        if (dx < -w * 0.16f) go(index + 1) else if (dx > w * 0.16f) go(index - 1)
                        scope.launch { drag.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 380f)) }
                    } else if (upAt - down.uptimeMillis < 260) {
                        // Tap: left third goes back, the rest goes on. Holding longer only paused.
                        if (down.position.x < w * 0.3f) go(index - 1, down.position) else if (index < cards.lastIndex) go(index + 1, down.position)
                    }
                }
            },
    ) {
        val wPx = constraints.maxWidth.toFloat(); val hPx = constraints.maxHeight.toFloat()
        val radius = hypot(wPx, hPx)
        // The card you came from stays underneath while the new one wipes in over it.
        if (previous >= 0 && wipe.value < 1f) Box(Modifier.fillMaxSize().graphicsLayer {
            val k = wipe.value; scaleX = 1f - 0.06f * k; scaleY = 1f - 0.06f * k; alpha = 1f - 0.5f * k
        }) { CardView(cards[previous].kind, wrap, cards[previous].seconds, onShare) { go(0) } }
        val o = if (origin.isSpecified()) origin else Offset(wPx * 0.7f, hPx * 0.5f)
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = drag.value * 0.85f
                    rotationZ = drag.value / wPx * 5f
                    val k = 1f - abs(drag.value) / wPx * 0.08f; scaleX = k; scaleY = k
                }
                .drawWithContent {
                    val r = radius * wipe.value
                    if (wipe.value >= 1f) drawContent()
                    else clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(o, r)) }) { this@drawWithContent.drawContent() }
                },
        ) { CardView(cards[index].kind, wrap, elapsed, onShare) { go(0) } }

        // Progress, the name of the story, and the way out.
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                cards.forEachIndexed { i, c ->
                    val fill = when {
                        i < index -> 1f
                        i > index -> 0f
                        c.kind == Kind.FINALE -> 1f
                        else -> (elapsed / c.seconds).coerceIn(0f, 1f)
                    }
                    Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f))) {
                        Box(Modifier.fillMaxWidth(fill).height(3.dp).background(Color.White))
                    }
                }
            }
            Row(Modifier.padding(top = 10.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("FROZEN IN TIME · ${wrap.year}", style = soft(11.sp, Color.White.copy(alpha = 0.85f), FontWeight.SemiBold).copy(letterSpacing = 1.4.sp))
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(36.dp).press(onClose).clip(CircleShape).background(Color.Black.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

private fun Offset.isSpecified() = this != Offset.Unspecified

@Composable
private fun CardView(kind: Kind, w: YearWrap, t: Float, onShare: () -> Unit, onAgain: () -> Unit) {
    when (kind) {
        Kind.INTRO -> IntroCard(w, t)
        Kind.COUNT -> CountCard(w, t)
        Kind.MONTHS -> MonthsCard(w, t)
        Kind.DAY -> DayCard(w, t)
        Kind.STREAK -> StreakCard(w, t)
        Kind.PLACES -> PlacesCard(w, t)
        Kind.PERSONALITY -> PersonalityCard(w, t)
        Kind.MOMENTS -> MomentsCard(w, t)
        Kind.RECEIPT -> ReceiptCard(w, t)
        Kind.FINALE -> FinaleCard(w, t, onShare, onAgain)
    }
}

// ------------------------------------------------------------------------------------------------ pieces

/** A photo in a rounded card. */
@Composable
fun Snap(photo: Photo?, modifier: Modifier, corner: Dp = 18.dp, px: Int = 480) {
    val img = rememberPicture(photo, px)
    Box(modifier.clip(RoundedCornerShape(corner)).background(Color(0x33FFFFFF))) {
        if (img != null) Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/** A line of text that rises into place on a spring, starting at [at] seconds. */
@Composable
private fun Rise(t: Float, at: Float, modifier: Modifier = Modifier, distance: Dp = 28.dp, content: @Composable () -> Unit) {
    val d = with(LocalDensity.current) { distance.toPx() }
    val s = spring01(t, at, 0.6f, 0.7f)
    Box(modifier.graphicsLayer { alpha = ease(t, at, 0.25f); translationY = (1f - s) * d; rotationZ = (1f - s) * -2.5f }) { content() }
}

/** Big words that land: they start large and settle with a little overshoot. */
@Composable
private fun Land(t: Float, at: Float, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val s = spring01(t, at, 0.5f, 0.55f)
    Box(modifier.graphicsLayer { alpha = ease(t, at, 0.15f); val k = lerpF(1.35f, 1f, s); scaleX = k; scaleY = k }) { content() }
}

/** Fits a big word to the width it has. */
@Composable
private fun FitHeavy(text: String, color: Color, max: TextUnit, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) {
    BoxWithConstraints(modifier) {
        val px = with(LocalDensity.current) { maxWidth.toPx() }
        val longest = text.lines().maxOf { it.length }.coerceAtLeast(1)
        // Inter Black capitals run about 0.72 em wide; size so the longest line fits without breaking a word.
        val fit = with(LocalDensity.current) { (px / (longest * 0.72f)).toSp() }
        Text(text, style = heavy(if (fit < max) fit else max, color), textAlign = align, maxLines = text.lines().size, softWrap = false, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Ground(color: Color, content: @Composable BoxScope.() -> Unit) =
    Box(Modifier.fillMaxSize().background(color), content = content)

// ------------------------------------------------------------------------------------------------ the cards

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
@Composable
private fun IntroCard(w: YearWrap, t: Float) = Ground(WrapColors.Night) {
    Canvas(Modifier.fillMaxSize()) {
        val pulse = 0.92f + 0.08f * sin(t * 1.6f)
        drawCircle(Brush.radialGradient(listOf(WrapColors.Ember, Color.Transparent), Offset(size.width * 0.5f, size.height * 0.12f), size.width * 1.1f * pulse),
            size.width * 1.1f * pulse, Offset(size.width * 0.5f, size.height * 0.12f))
    }
    // Your photos fly in and settle, tilted, like prints on a table.
    val spots = listOf(
        Triple(0.06f, 0.15f, -9f), Triple(0.56f, 0.11f, 8f), Triple(0.66f, 0.40f, -6f),
        Triple(0.02f, 0.47f, 7f), Triple(0.30f, 0.70f, -4f), Triple(0.64f, 0.70f, 6f),
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = maxWidth; val H = maxHeight
        w.highlights.take(6).forEachIndexed { i, p ->
            val (x, y, rot) = spots[i]
            val s = spring01(t, 0.15f + i * 0.13f, 0.7f, 0.68f)
            Snap(p, Modifier.offset(W * x, H * y).size(W * 0.34f, W * 0.42f).graphicsLayer {
                translationY = (1f - s) * H.toPx() * 0.5f; rotationZ = lerpF(rot * 4f, rot, s); alpha = ease(t, 0.15f + i * 0.13f, 0.2f) * 0.92f
            }, corner = 16.dp)
        }
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, WrapColors.Night.copy(alpha = 0.55f), Color.Transparent))))
    Column(Modifier.align(Alignment.Center).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Rise(t, 0.9f) { Text("YOUR YEAR, IN PHOTOS", style = soft(13.sp, WrapColors.Lime, FontWeight.Bold).copy(letterSpacing = 2.sp)) }
        Spacer(Modifier.height(10.dp))
        Land(t, 1.1f) { Text("FROZEN", style = heavy(76.sp, Color.White), textAlign = TextAlign.Center) }
        Land(t, 1.3f) { Text("IN TIME", style = heavy(76.sp, Color.White), textAlign = TextAlign.Center) }
        Spacer(Modifier.height(8.dp))
        Rise(t, 1.8f) { Text("${w.year}", style = heavy(96.sp, Color.Transparent).copy(drawStyle = Stroke(width = 3f), color = WrapColors.Lime)) }
    }
}

@Composable
private fun CountCard(w: YearWrap, t: Float) = Ground(WrapColors.Lime) {
    // Photos drift up the back, slowly, like a roll of film winding on.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = maxWidth; val H = maxHeight
        w.highlights.drop(1).take(5).forEachIndexed { i, p ->
            val x = listOf(0.04f, 0.62f, 0.10f, 0.58f, 0.30f)[i]
            val drift = (t - 1.0f - i * 0.25f).coerceAtLeast(0f)
            Snap(p, Modifier.offset(W * x, H * (0.98f + i * 0.08f)).size(W * 0.36f, W * 0.46f).graphicsLayer {
                translationY = -drift * H.toPx() * 0.12f; rotationZ = if (i % 2 == 0) -7f else 6f; alpha = 0.95f
            }, corner = 16.dp)
        }
    }
    Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 26.dp).offset(y = (-40).dp)) {
        Rise(t, 0.15f) { Text("This year you froze", style = soft(24.sp, WrapColors.Ink)) }
        val n = (w.total * ease(t, 0.4f, 1.8f)).roundToInt()
        val pop = 1f + 0.06f * bump(t, 2.2f, 0.35f)
        Box(Modifier.graphicsLayer { scaleX = pop; scaleY = pop; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }) {
            FitHeavy("%,d".format(n), WrapColors.Ink, 132.sp)
        }
        Rise(t, 0.6f) { Text("MOMENTS", style = heavy(44.sp, WrapColors.Ink)) }
        Spacer(Modifier.height(18.dp))
        Rise(t, 2.5f) {
            Text("That's ${"%,d".format(w.rolls)} rolls of film", style = soft(15.sp, WrapColors.Lime, FontWeight.SemiBold),
                modifier = Modifier.clip(CircleShape).background(WrapColors.Ink).padding(horizontal = 16.dp, vertical = 9.dp))
        }
        Spacer(Modifier.height(10.dp))
        Rise(t, 2.8f) {
            val vids = if (w.videos > 0) " · ${"%,d".format(w.videos)} videos" + (if (w.videoMinutes > 0) " (${w.videoMinutes} min)" else "") else ""
            Text("${"%,d".format(w.photos)} photos$vids", style = soft(14.sp, WrapColors.Ink.copy(alpha = 0.7f)))
        }
    }
}

@Composable
private fun MonthsCard(w: YearWrap, t: Float) = Ground(WrapColors.Orange) {
    val best = w.busiestMonth
    val max = (w.months.maxOrNull() ?: 1).coerceAtLeast(1)
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 80.dp, start = 24.dp, end = 24.dp)) {
        Rise(t, 0.15f) { Text("Your busiest month was", style = soft(22.sp, WrapColors.Cream)) }
        Land(t, 0.45f) { FitHeavy(YearWrap.monthName(best).uppercase(), WrapColors.Ink, 96.sp) }
        Rise(t, 2.3f) { Text("${"%,d".format(w.months[best])} photos and videos in ${YearWrap.monthName(best)}", style = soft(15.sp, WrapColors.Cream, FontWeight.SemiBold)) }
        Spacer(Modifier.weight(1f))
        // Twelve bars grow in one after another; your month is the black one, with a photo from it on top.
        BoxWithConstraints(Modifier.fillMaxWidth().height(300.dp).navigationBarsPadding()) {
            val colW = maxWidth / 12
            val barMax = maxHeight - 48.dp
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
                for (m in 0 until 12) {
                    val k = spring01(t, 0.7f + m * 0.07f, 0.6f, 0.6f)
                    Column(Modifier.width(colW), horizontalAlignment = Alignment.CenterHorizontally) {
                        val h = barMax * (w.months[m] / max.toFloat()).coerceAtLeast(0.03f)
                        Box(Modifier.width(colW - 6.dp).height(h * k.coerceAtLeast(0f)).clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                            .background(if (m == best) WrapColors.Ink else WrapColors.Cream.copy(alpha = 0.5f)))
                        Text(YearWrap.monthName(m).take(1), style = soft(13.sp, if (m == best) WrapColors.Ink else WrapColors.Cream, FontWeight.Bold), modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
                    }
                }
            }
            val pick = w.highlights.firstOrNull { java.time.Instant.ofEpochMilli(it.taken).atZone(java.time.ZoneId.systemDefault()).monthValue - 1 == best } ?: w.highlights.firstOrNull()
            if (pick != null) {
                val s = spring01(t, 1.8f, 0.5f, 0.5f)
                val barTop = barMax * (w.months[best] / max.toFloat())
                Snap(pick, Modifier.offset(x = colW * best + colW / 2 - 34.dp, y = maxHeight - 48.dp - barTop - 84.dp).size(68.dp, 76.dp)
                    .graphicsLayer { scaleX = s; scaleY = s; rotationZ = (1f - s) * 20f - 4f }, corner = 14.dp)
            }
        }
    }
}

@Composable
private fun DayCard(w: YearWrap, t: Float) = Ground(WrapColors.Violet) {
    val d = w.busiestDay ?: LocalDate.of(w.year, 1, 1)
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 84.dp, start = 26.dp, end = 26.dp)) {
        Rise(t, 0.15f) { Text("Your biggest day", style = soft(22.sp, Color.White)) }
        Land(t, 0.4f) { Text("${d.dayOfMonth}", style = heavy(150.sp, WrapColors.Lime)) }
        Land(t, 0.6f) { Text(YearWrap.monthName(d.monthValue - 1).uppercase(), style = heavy(54.sp, WrapColors.Lime)) }
        Rise(t, 1.1f) { Text("${d.dayOfWeek.getDisplayName(DateStyle.FULL, Locale.getDefault())} · ${w.busiestDayCount} photos in one day", style = soft(16.sp, Color.White, FontWeight.SemiBold)) }
    }
    // That day's photos, dealt into a fan.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = maxWidth; val H = maxHeight
        val list = w.busiestDayPhotos.take(5)
        list.forEachIndexed { i, p ->
            val n = list.size
            val ang = if (n == 1) 0f else -20f + 40f * i / (n - 1)
            val s = spring01(t, 1.3f + i * 0.13f, 0.62f, 0.62f)
            Snap(p, Modifier.offset(W / 2 - W * 0.19f, H * 0.62f).size(W * 0.38f, W * 0.5f).graphicsLayer {
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1.6f)
                rotationZ = ang * s
                translationY = (1f - s) * H.toPx() * 0.4f
                alpha = ease(t, 1.3f + i * 0.13f, 0.15f)
            }, corner = 18.dp)
        }
    }
}

@Composable
private fun StreakCard(w: YearWrap, t: Float) = Ground(WrapColors.Night) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 84.dp, start = 24.dp, end = 24.dp)) {
        Rise(t, 0.15f) { Text("You kept going", style = soft(22.sp, Color.White)) }
        Land(t, 0.4f) { FitHeavy("${w.longestStreak} DAYS\nIN A ROW", WrapColors.Lime, 84.sp) }
        w.streakStart?.let { s ->
            val e = s.plusDays((w.longestStreak - 1).toLong())
            Rise(t, 1.0f) { Text("From ${s.dayOfMonth} ${YearWrap.monthName(s.monthValue - 1)} to ${e.dayOfMonth} ${YearWrap.monthName(e.monthValue - 1)}. Photos on ${w.activeDays} days in all.", style = soft(15.sp, Color.White.copy(alpha = 0.8f))) }
        }
        Spacer(Modifier.weight(1f))
        // The whole year as dots, a column per week: lit where you took photos, brightest along your streak.
        val days = w.activeByDay
        val start = w.streakStart?.dayOfYear?.minus(1) ?: -1
        Canvas(Modifier.fillMaxWidth().height(150.dp).navigationBarsPadding()) {
            if (days.isEmpty()) return@Canvas
            val cols = (days.size + 6) / 7
            val cell = min(size.width / cols, size.height / 7)
            val r = cell * 0.36f
            for (i in days.indices) {
                val c = i / 7; val row = i % 7
                val k = spring01(t, 0.9f + c * 0.022f, 0.5f, 0.6f).coerceAtLeast(0f)
                if (k <= 0f) continue
                val inStreak = start >= 0 && i >= start && i < start + w.longestStreak
                val glow = if (inStreak) 0.75f + 0.25f * bump(t, 2.6f + (i - start) * 0.02f, 0.4f) else 1f
                val col = when {
                    inStreak -> WrapColors.Lime.copy(alpha = glow)
                    days[i] -> WrapColors.Lime.copy(alpha = 0.42f)
                    else -> Color.White.copy(alpha = 0.1f)
                }
                drawCircle(col, r * k, Offset(c * cell + cell / 2, row * cell + cell / 2))
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun PlacesCard(w: YearWrap, t: Float) = Ground(WrapColors.Cream) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 90.dp, start = 26.dp, end = 26.dp)) {
        Rise(t, 0.15f) { Text("Where your year happened", style = soft(22.sp, WrapColors.Ink)) }
        Spacer(Modifier.height(28.dp))
        w.places.forEachIndexed { i, (name, n) ->
            val s = spring01(t, 0.6f + i * 0.28f, 0.6f, 0.66f)
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).graphicsLayer { translationX = (1f - s) * 500f; alpha = ease(t, 0.6f + i * 0.28f, 0.2f) }, verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", style = heavy(56.sp, WrapColors.Orange), modifier = Modifier.width(54.dp))
                Column(Modifier.weight(1f)) {
                    FitHeavy(name.uppercase(), WrapColors.Ink, 40.sp)
                    Text("about ${"%,d".format(n)} photos", style = soft(14.sp, WrapColors.Ink.copy(alpha = 0.6f)))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Rise(t, 2.2f) { Text("From the location your camera saved in your photos.", style = soft(13.sp, WrapColors.Ink.copy(alpha = 0.55f)), modifier = Modifier.navigationBarsPadding().padding(bottom = 30.dp)) }
    }
}

@Composable
private fun PersonalityCard(w: YearWrap, t: Float) = Ground(WrapColors.Pink) {
    // A sunflower of a shape that blooms and keeps turning behind the words.
    val bloom = spring01(t, 0.2f, 0.9f, 0.6f)
    Box(Modifier.align(Alignment.Center).size(420.dp).graphicsLayer { scaleX = bloom; scaleY = bloom; rotationZ = t * 14f }
        .clip(FlowerShape(10, 0.07f)).background(WrapColors.Sun))
    Box(Modifier.align(Alignment.Center).offset(x = 110.dp, y = (-170).dp).size(120.dp).graphicsLayer {
        val k = spring01(t, 0.6f, 0.7f, 0.5f); scaleX = k; scaleY = k; rotationZ = -t * 30f
    }.clip(FlowerShape(6, 0.12f)).background(WrapColors.Lime))
    Column(Modifier.align(Alignment.Center).padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Rise(t, 0.7f) { Text("Your photo personality", style = soft(18.sp, WrapColors.Ink, FontWeight.SemiBold)) }
        Spacer(Modifier.height(8.dp))
        Land(t, 1.0f) { FitHeavy(w.personality.name.uppercase().replace(" ", "\n"), WrapColors.Ink, 78.sp, align = TextAlign.Center) }
        Spacer(Modifier.height(14.dp))
        Rise(t, 1.7f) { Text(w.personality.why, style = soft(16.sp, WrapColors.Ink), textAlign = TextAlign.Center) }
    }
}

@Composable
private fun MomentsCard(w: YearWrap, t: Float) = Ground(WrapColors.Night) {
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(Brush.radialGradient(listOf(WrapColors.Violet.copy(alpha = 0.55f), Color.Transparent), Offset(size.width * 0.5f, size.height * 0.95f), size.width),
            size.width, Offset(size.width * 0.5f, size.height * 0.95f))
    }
    Column(Modifier.statusBarsPadding().padding(top = 84.dp, start = 24.dp)) {
        Rise(t, 0.15f) { Text("Your top moments", style = soft(22.sp, Color.White)) }
        Rise(t, 0.35f) { Text(if (w.favorites > 0) "The ones you marked as favourites" else "One from the busiest day of each month", style = soft(14.sp, Color.White.copy(alpha = 0.65f))) }
    }
    // A pack of cards: dealt out from the bottom, each flipping over to show its photo.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = maxWidth; val H = maxHeight
        val slots = listOf(
            Triple(0.06f, 0.26f, -6f), Triple(0.52f, 0.24f, 5f), Triple(0.28f, 0.44f, -2f),
            Triple(0.02f, 0.60f, 7f), Triple(0.55f, 0.58f, -5f),
        )
        w.highlights.take(5).forEachIndexed { i, p ->
            val (x, y, rot) = slots[i]
            val deal = spring01(t, 0.7f + i * 0.22f, 0.65f, 0.72f)
            val flip = spring01(t, 1.1f + i * 0.22f, 0.55f, 0.7f)
            val angle = lerpF(180f, 0f, flip.coerceIn(0f, 1.2f))
            Box(Modifier.offset(W * x, H * y).size(W * 0.42f, W * 0.54f).graphicsLayer {
                translationX = (1f - deal) * (W.toPx() * (0.5f - x) - W.toPx() * 0.21f)
                translationY = (1f - deal) * H.toPx() * (0.95f - y)
                rotationZ = rot * deal; rotationY = angle; cameraDistance = 14f * density
                alpha = ease(t, 0.7f + i * 0.22f, 0.12f)
            }) {
                // The back of the card: drawn mirrored so it reads the right way round while it faces you.
                if (angle > 90f) Box(Modifier.fillMaxSize().graphicsLayer { scaleX = -1f }.clip(RoundedCornerShape(18.dp)).background(WrapColors.Lime), contentAlignment = Alignment.Center) {
                    Text("FROZEN\nIN TIME", style = heavy(22.sp, WrapColors.Ink), textAlign = TextAlign.Center)
                } else {
                    Snap(p, Modifier.fillMaxSize(), corner = 18.dp)
                    val z = java.time.Instant.ofEpochMilli(p.taken).atZone(java.time.ZoneId.systemDefault())
                    Text("${z.dayOfMonth} ${YearWrap.monthName(z.monthValue - 1).take(3)}", style = soft(11.sp, Color.White, FontWeight.Bold),
                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
        }
    }
}

@Composable
private fun ReceiptCard(w: YearWrap, t: Float) = Ground(WrapColors.Orange) {
    val lines = w.receipt()
    val up = spring01(t, 0.2f, 0.75f, 0.78f)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val H = maxHeight
        Column(
            Modifier
                .align(Alignment.Center)
                .padding(horizontal = 28.dp)
                .graphicsLayer { translationY = (1f - up) * H.toPx() }
                .drawWithContent {
                    // Paper with torn, zig-zag ends.
                    val zig = 9.dp.toPx(); val n = (size.width / zig).toInt().coerceAtLeast(2)
                    val path = Path().apply {
                        moveTo(0f, zig)
                        for (i in 0..n) lineTo(i * size.width / n, if (i % 2 == 0) zig else 0f)
                        lineTo(size.width, size.height - zig)
                        for (i in n downTo 0) lineTo(i * size.width / n, if (i % 2 == 0) size.height - zig else size.height)
                        close()
                    }
                    drawPath(path, WrapColors.Cream)
                    drawContent()
                }
                .padding(horizontal = 22.dp, vertical = 30.dp),
        ) {
            Text("HOW WE COUNTED", style = heavy(26.sp, WrapColors.Ink))
            Text("Frozen in Time · ${w.year}", style = soft(13.sp, WrapColors.Ink.copy(alpha = 0.6f)))
            Spacer(Modifier.height(16.dp))
            lines.forEachIndexed { i, (k, v) ->
                val on = ease(t, 0.9f + i * 0.26f, 0.18f)
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).graphicsLayer { alpha = on; translationX = (1f - on) * -24f }, verticalAlignment = Alignment.Bottom) {
                    Text(k, style = soft(13.sp, WrapColors.Ink), modifier = Modifier.weight(1f))
                    Text(v, style = soft(13.sp, WrapColors.Ink, FontWeight.Bold).copy(fontFeatureSettings = "tnum"))
                }
                Canvas(Modifier.fillMaxWidth().height(1.dp).graphicsLayer { alpha = on }) {
                    drawLine(WrapColors.Ink.copy(alpha = 0.25f), Offset.Zero, Offset(size.width, 0f), 1f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f, 5f)))
                }
            }
            Spacer(Modifier.height(18.dp))
            val endOn = ease(t, 0.9f + lines.size * 0.26f, 0.3f)
            Column(Modifier.graphicsLayer { alpha = endOn }) {
                Text("Worked out on this phone. Nothing left it.", style = soft(13.sp, WrapColors.Ink, FontWeight.SemiBold))
                Spacer(Modifier.height(12.dp))
                Canvas(Modifier.fillMaxWidth().height(34.dp)) {
                    val seed = w.total * 31 + w.activeDays * 7 + w.year
                    var x = 0f; var i = 0
                    while (x < size.width) {
                        val bw = (1 + ((seed shr (i % 16)) and 3)).toFloat() * 1.6f
                        if (i % 2 == 0) drawRect(WrapColors.Ink, Offset(x, 0f), Size(bw, size.height))
                        x += bw + 1.8f; i++
                    }
                }
            }
        }
    }
}

@Composable
private fun FinaleCard(w: YearWrap, t: Float, onShare: () -> Unit, onAgain: () -> Unit) = Ground(WrapColors.Night) {
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(Brush.radialGradient(listOf(WrapColors.Ember.copy(alpha = 0.85f), Color.Transparent), Offset(size.width * 0.5f, size.height * 0.3f), size.width * 0.9f),
            size.width * 0.9f, Offset(size.width * 0.5f, size.height * 0.3f))
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(top = 70.dp, start = 24.dp, end = 24.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // Your best photo in a flower frame, with light bursting out behind it.
        Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            val s = spring01(t, 0.1f, 0.7f, 0.6f)
            Canvas(Modifier.fillMaxSize().graphicsLayer { scaleX = s; scaleY = s }) {
                rotate(t * 8f) {
                    val c = center; val n = 64
                    for (i in 0 until n) {
                        val a = (i * 360f / n) * (Math.PI / 180).toFloat()
                        val r0 = size.minDimension * 0.33f; val r1 = size.minDimension * (0.47f + 0.03f * (i % 3))
                        drawLine(WrapColors.Lime.copy(alpha = 0.85f), Offset(c.x + cos(a) * r0, c.y + sin(a) * r0), Offset(c.x + cos(a) * r1, c.y + sin(a) * r1), 2.2f)
                    }
                }
            }
            Box(Modifier.size(200.dp).graphicsLayer { scaleX = s; scaleY = s; rotationZ = (1f - s) * -30f }.clip(FlowerShape(4, 0.06f)).background(WrapColors.Violet))
            Snap(w.highlights.firstOrNull(), Modifier.size(132.dp).graphicsLayer { val k = spring01(t, 0.35f, 0.6f, 0.6f); scaleX = k; scaleY = k }, corner = 30.dp)
        }
        Spacer(Modifier.height(18.dp))
        Rise(t, 0.6f) { Text("YOUR ${w.year}, FROZEN", style = heavy(34.sp, Color.White), textAlign = TextAlign.Center) }
        Spacer(Modifier.height(22.dp))
        val stats = listOf(
            "TOP MONTH" to YearWrap.monthName(w.busiestMonth), "PHOTOS" to "%,d".format(w.photos),
            "PERSONALITY" to w.personality.name, "LONGEST RUN" to "${w.longestStreak} days",
        )
        stats.chunked(2).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                row.forEachIndexed { c, (k, v) ->
                    Rise(t, 0.9f + (r * 2 + c) * 0.12f, Modifier.weight(1f)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(k, style = soft(11.sp, Color.White.copy(alpha = 0.7f), FontWeight.SemiBold).copy(letterSpacing = 1.sp))
                            Text(v, style = soft(20.sp, WrapColors.Lime, FontWeight.SemiBold), textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Rise(t, 1.5f) {
            Box(Modifier.fillMaxWidth().height(56.dp).press(onShare).clip(CircleShape).background(WrapColors.Lime), contentAlignment = Alignment.Center) {
                Text("SHARE MY WRAP", style = soft(15.sp, WrapColors.Ink, FontWeight.Bold).copy(letterSpacing = 0.6.sp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Rise(t, 1.65f) {
            Row(Modifier.press(onAgain).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Replay, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Watch again", style = soft(14.sp, Color.White, FontWeight.SemiBold))
            }
        }
    }
}
