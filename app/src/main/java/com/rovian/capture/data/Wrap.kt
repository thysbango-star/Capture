package com.rovian.capture.data

import android.content.Context
import android.location.Geocoder
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Frozen in Time: a year of your photos, worked out on the phone from the library itself.
 * Every number here is counted from your own photos; nothing is estimated, ranked against other people or sent
 * anywhere. [receipt] lists how each one was counted.
 */
data class YearWrap(
    val year: Int,
    val photos: Int,
    val videos: Int,
    val videoMinutes: Int,
    val months: IntArray,
    val busiestMonth: Int,
    val busiestDay: LocalDate?,
    val busiestDayCount: Int,
    val busiestDayPhotos: List<Photo>,
    val activeDays: Int,
    val longestStreak: Int,
    val streakStart: LocalDate?,
    val topAlbum: String?,
    val topAlbumCount: Int,
    val screenshots: Int,
    val favorites: Int,
    val hours: IntArray,
    val weekendShare: Float,
    val highlights: List<Photo>,
    val places: List<Pair<String, Int>>,
    val personality: Personality,
    /** One entry per day of the year: true if you took at least one photo that day. */
    val activeByDay: BooleanArray = BooleanArray(0),
) {
    val total get() = photos + videos
    /** A roll of film holds 36 pictures. */
    val rolls get() = (photos / 36f).roundToInt()

    fun receipt(): List<Pair<String, String>> = buildList {
        add("Photos taken in $year" to "%,d".format(photos))
        add("Videos" to "%,d".format(videos))
        if (videoMinutes > 0) add("Minutes of video" to "%,d".format(videoMinutes))
        add("Days with at least one photo" to "$activeDays")
        add("Longest run of days in a row" to "$longestStreak")
        add("Busiest month" to monthName(busiestMonth))
        busiestDay?.let { add("Busiest day" to "${it.dayOfMonth} ${monthName(it.monthValue - 1)} · $busiestDayCount") }
        if (screenshots > 0) add("Screenshots" to "%,d".format(screenshots))
        if (favorites > 0) add("Favourites" to "%,d".format(favorites))
        if (places.isNotEmpty()) add("Places, from photos that saved one" to "${places.size}")
        add("Rolls of film it would take (36 a roll)" to "%,d".format(rolls))
    }

    data class Personality(val name: String, val why: String)

    companion object {
        val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
        fun monthName(i: Int) = MONTHS[i.coerceIn(0, 11)]

        /** Counts the year from the library. [withPlaces] uses the location a photo saved, if any (needs the media-location permission). */
        suspend fun build(context: Context?, all: List<Photo>, year: Int, zone: ZoneId = ZoneId.systemDefault(), withPlaces: Boolean = true): YearWrap = withContext(Dispatchers.Default) {
            val items = all.filter { Instant.ofEpochMilli(it.taken).atZone(zone).year == year }
            val photos = items.filter { !it.video }
            val videos = items.filter { it.video }
            val months = IntArray(12); val hours = IntArray(24)
            val perDay = HashMap<LocalDate, MutableList<Photo>>()
            var weekend = 0
            for (p in items) {
                val z = Instant.ofEpochMilli(p.taken).atZone(zone)
                months[z.monthValue - 1]++
                hours[z.hour]++
                if (z.dayOfWeek == DayOfWeek.SATURDAY || z.dayOfWeek == DayOfWeek.SUNDAY) weekend++
                perDay.getOrPut(z.toLocalDate()) { mutableListOf() }.add(p)
            }
            val busiest = perDay.maxByOrNull { it.value.size }
            val days = perDay.keys.sorted()
            var best = 0; var bestStart: LocalDate? = null; var run = 0; var runStart: LocalDate? = null; var prev: LocalDate? = null
            for (d in days) {
                if (prev != null && prev.plusDays(1) == d) run++ else { run = 1; runStart = d }
                if (run > best) { best = run; bestStart = runStart }
                prev = d
            }
            val camera = photos.filter { !it.screenshot }
            val topAlbum = camera.groupBy { it.bucket }.maxByOrNull { it.value.size }
            val shots = photos.count { it.screenshot }
            val favs = items.filter { it.favorite }

            // Highlights: your favourites first; otherwise one from the busiest day of each month you were out taking photos.
            val highlights = (favs.filter { !it.video && !it.screenshot }.take(12)).ifEmpty {
                (0 until 12).mapNotNull { m ->
                    val inMonth = camera.filter { Instant.ofEpochMilli(it.taken).atZone(zone).monthValue - 1 == m }
                    if (inMonth.isEmpty()) null else inMonth.groupBy { Instant.ofEpochMilli(it.taken).atZone(zone).toLocalDate() }.maxByOrNull { it.value.size }!!.value.let { it[it.size / 2] }
                }
            }

            val total = items.size.coerceAtLeast(1)
            val late = (20..23).sumOf { hours[it] } + (0..3).sumOf { hours[it] }
            val early = (5..8).sumOf { hours[it] }
            val personality = when {
                items.isEmpty() -> Personality("Just getting started", "There are no photos from $year on this phone yet.")
                shots >= photos.size * 0.35f && photos.size > 20 -> Personality("Screenshot collector", "${pct(shots, photos.size)} of your pictures were screenshots.")
                late >= total * 0.3f -> Personality("Night owl", "${pct(late, total)} of your photos were taken after 8 pm.")
                early >= total * 0.25f -> Personality("Early bird", "${pct(early, total)} of your photos were taken before 9 am.")
                videos.size >= total * 0.2f -> Personality("Storyteller", "${pct(videos.size, total)} of what you captured was video.")
                weekend >= total * 0.45f -> Personality("Weekend explorer", "${pct(weekend, total)} of your photos were taken on a Saturday or Sunday.")
                perDay.size >= 200 -> Personality("Everyday documenter", "You took photos on ${perDay.size} different days.")
                else -> Personality("Moment collector", "You took photos on ${perDay.size} different days, ${best} of them in a row.")
            }

            YearWrap(
                year = year, photos = photos.size, videos = videos.size, videoMinutes = (videos.sumOf { it.durationMs } / 60_000).toInt(),
                months = months, busiestMonth = months.indices.maxByOrNull { months[it] } ?: 0,
                busiestDay = busiest?.key, busiestDayCount = busiest?.value?.size ?: 0,
                busiestDayPhotos = busiest?.value?.filter { !it.video }?.take(6).orEmpty(),
                activeDays = perDay.size, longestStreak = best, streakStart = bestStart,
                topAlbum = topAlbum?.key, topAlbumCount = topAlbum?.value?.size ?: 0,
                screenshots = shots, favorites = favs.size, hours = hours,
                weekendShare = weekend / total.toFloat(), highlights = highlights,
                places = if (withPlaces && context != null) findPlaces(context, camera) else emptyList(),
                personality = personality,
                activeByDay = BooleanArray(LocalDate.of(year, 12, 31).dayOfYear) { i -> LocalDate.ofYearDay(year, i + 1) in perDay },
            )
        }

        private fun pct(a: Int, b: Int) = "${(a * 100f / b.coerceAtLeast(1)).roundToInt()}%"

        /** Up to three places, from the location saved in a sample of your photos, named by the phone's geocoder. */
        @Suppress("DEPRECATION")
        private suspend fun findPlaces(context: Context, photos: List<Photo>): List<Pair<String, Int>> = withContext(Dispatchers.IO) {
            if (photos.isEmpty() || !Geocoder.isPresent()) return@withContext emptyList()
            val step = (photos.size / 240).coerceAtLeast(1)
            val cells = HashMap<Pair<Int, Int>, Int>()
            for (i in photos.indices step step) {
                val p = photos[i]
                val ll = runCatching {
                    context.contentResolver.openInputStream(MediaStore.setRequireOriginal(p.uri))?.use { ExifInterface(it).latLong }
                }.getOrNull() ?: continue
                val cell = (ll[0] * 20).roundToInt() to (ll[1] * 20).roundToInt() // about 5 km squares
                cells[cell] = (cells[cell] ?: 0) + step
            }
            val geocoder = Geocoder(context, Locale.getDefault())
            val named = HashMap<String, Int>()
            for ((cell, n) in cells.entries.sortedByDescending { it.value }.take(8)) {
                val name = runCatching {
                    geocoder.getFromLocation(cell.first / 20.0, cell.second / 20.0, 1)?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
                }.getOrNull() ?: continue
                named[name] = (named[name] ?: 0) + n
            }
            named.entries.sortedByDescending { it.value }.take(3).map { it.key to it.value }
        }
    }
}
