package com.rovian.capture.wrap

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.rovian.capture.R
import com.rovian.capture.data.YearWrap
import java.io.File

/** The card you share at the end: drawn straight to a 1080 × 1920 picture, then handed to the share sheet. */
object WrapShare {
    fun render(context: Context, w: YearWrap, photo: Bitmap?): Bitmap {
        val W = 1080; val H = 1920
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(0xFF0E0B0B.toInt())
        p.shader = RadialGradient(W / 2f, H * 0.22f, W * 1.0f, 0xFF8E2A1C.toInt(), 0x008E2A1C, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p); p.shader = null

        val black = ResourcesCompat.getFont(context, R.font.inter_display_black) ?: Typeface.DEFAULT_BOLD
        val semi = ResourcesCompat.getFont(context, R.font.inter_text_semibold) ?: Typeface.DEFAULT_BOLD
        val reg = ResourcesCompat.getFont(context, R.font.inter_text_regular) ?: Typeface.DEFAULT

        // The photo, in a rounded frame over a lime starburst.
        val cx = W / 2f; val cy = 560f
        p.color = 0xFFC8F56A.toInt(); p.strokeWidth = 5f
        for (i in 0 until 72) {
            val a = Math.toRadians(i * 5.0)
            val r0 = 250f; val r1 = 330f + (i % 3) * 18f
            c.drawLine(cx + (Math.cos(a) * r0).toFloat(), cy + (Math.sin(a) * r0).toFloat(), cx + (Math.cos(a) * r1).toFloat(), cy + (Math.sin(a) * r1).toFloat(), p)
        }
        p.color = 0xFF7B5CFF.toInt(); c.drawCircle(cx, cy, 250f, p)
        if (photo != null) {
            val box = RectF(cx - 180f, cy - 180f, cx + 180f, cy + 180f)
            c.save()
            val clip = android.graphics.Path().apply { addRoundRect(box, 70f, 70f, android.graphics.Path.Direction.CW) }
            c.clipPath(clip)
            val s = maxOf(box.width() / photo.width, box.height() / photo.height)
            val dw = photo.width * s; val dh = photo.height * s
            c.drawBitmap(photo, null, RectF(cx - dw / 2, cy - dh / 2, cx + dw / 2, cy + dh / 2), Paint(Paint.FILTER_BITMAP_FLAG))
            c.restore()
        }

        p.typeface = black; p.color = 0xFFFFFFFF.toInt(); p.textAlign = Paint.Align.CENTER
        p.textSize = 110f; c.drawText("FROZEN IN TIME", cx, 1050f, p)
        p.color = 0xFFC8F56A.toInt(); p.textSize = 150f; c.drawText("${w.year}", cx, 1210f, p)

        val stats = listOf("TOP MONTH" to YearWrap.monthName(w.busiestMonth), "PHOTOS" to "%,d".format(w.photos),
            "PERSONALITY" to w.personality.name, "LONGEST RUN" to "${w.longestStreak} days")
        stats.forEachIndexed { i, (k, v) ->
            val x = if (i % 2 == 0) W * 0.28f else W * 0.72f
            val y = 1400f + (i / 2) * 190f
            p.typeface = semi; p.textSize = 34f; p.color = 0xB3FFFFFF.toInt(); c.drawText(k, x, y, p)
            p.textSize = 54f; p.color = 0xFFC8F56A.toInt(); c.drawText(v, x, y + 70f, p)
        }
        p.typeface = reg; p.textSize = 32f; p.color = 0x99FFFFFF.toInt()
        c.drawText("Made with Capture · counted on my phone", cx, H - 90f, p)
        p.shader = LinearGradient(0f, 0f, W.toFloat(), 0f, 0x00FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        return bmp
    }

    fun share(context: Context, w: YearWrap, photo: Bitmap?) {
        val dir = File(context.cacheDir, "wrap").apply { mkdirs() }
        val f = File(dir, "frozen-in-time-${w.year}.png")
        f.outputStream().use { render(context, w, photo).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", f)
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share your Frozen in Time").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
