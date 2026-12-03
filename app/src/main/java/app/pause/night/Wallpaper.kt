package app.pause.night

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.Display
import androidx.core.content.res.ResourcesCompat
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The night wallpaper: your focus and note, big, on the lock screen and home screen while a night
 * is on. Android doesn't let apps read the current wallpaper, so to put it back afterwards Pause
 * keeps a copy of a photo you pick. Without one it puts back the system default.
 *
 * All wallpaper work runs in order on one background thread. Receivers call [afterQueued] so their
 * process stays alive until it finishes.
 */
object NightWallpaper {
    private const val USUAL = "usual_wallpaper.jpg"
    private const val FLAGS = WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK

    private val worker = Executors.newSingleThreadExecutor()

    private fun usualFile(ctx: Context) = File(ctx.filesDir, USUAL)

    fun hasUsual(ctx: Context) = usualFile(ctx).exists()

    /**
     * Brings the wallpaper in line with the night: the night wallpaper while one is on and the
     * setting is on, your usual one otherwise. [force] redraws it even if it's already set, for a
     * new night or a new photo.
     */
    fun sync(ctx: Context, force: Boolean = false) {
        val app = ctx.applicationContext
        worker.execute {
            runCatching {
                val store = Store(app)
                val s = store.session
                if (store.wallpaperOn && s != null) {
                    if (force || !store.wallpaperApplied) {
                        val bmp = render(app, s.focus, s.note)
                        WallpaperManager.getInstance(app).setBitmap(bmp, null, true, FLAGS)
                        bmp.recycle()
                        store.wallpaperApplied = true
                    }
                } else if (store.wallpaperApplied) {
                    putBack(app)
                    store.wallpaperApplied = false
                }
            }
        }
    }

    /** Runs [done] once the wallpaper work queued so far has finished. */
    fun afterQueued(done: () -> Unit) = worker.execute(done)

    private fun putBack(ctx: Context) {
        val wm = WallpaperManager.getInstance(ctx)
        val file = usualFile(ctx)
        val usual = if (file.exists()) BitmapFactory.decodeFile(file.path) else null
        if (usual != null) {
            wm.setBitmap(usual, null, true, FLAGS)
            usual.recycle()
        } else {
            wm.clear(FLAGS)
        }
    }

    /** Copies the picked photo, upright and no bigger than it needs to be. Call off the main thread. */
    fun importUsual(ctx: Context, uri: Uri): Boolean = runCatching {
        val (sw, sh) = screenSize(ctx)
        val limit = max(sw, sh) * 3 / 2
        val src = android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)
        // ImageDecoder applies the photo's EXIF rotation.
        val bmp = android.graphics.ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            val big = max(info.size.width, info.size.height)
            if (big > limit) {
                val k = limit.toFloat() / big
                decoder.setTargetSize((info.size.width * k).roundToInt(), (info.size.height * k).roundToInt())
            }
        }
        usualFile(ctx).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bmp.recycle()
        true
    }.getOrDefault(false)

    fun forgetUsual(ctx: Context) {
        usualFile(ctx).delete()
    }

    @Suppress("DEPRECATION")
    private fun screenSize(ctx: Context): Pair<Int, Int> {
        val p = Point()
        ctx.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.getRealSize(p)
        if (p.x <= 0 || p.y <= 0) {
            val m = ctx.resources.displayMetrics
            p.set(m.widthPixels, m.heightPixels)
        }
        // Always portrait.
        return minOf(p.x, p.y) to maxOf(p.x, p.y)
    }

    /**
     * Draws the night wallpaper. The text sits in the lower middle, clear of the lock screen clock
     * at the top and the shortcuts at the bottom. [width] scales it down for a preview.
     */
    fun render(ctx: Context, focus: Focus, note: String, width: Int? = null): Bitmap {
        val (sw, sh) = screenSize(ctx)
        val w = width ?: sw
        val h = (sh.toLong() * w / sw).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val ink = 0xFF0F1013.toInt()
        val text = 0xFFECEBE6.toInt()
        val moon = 0xFFC8C2F5.toInt()

        // Background: your usual photo, darkened towards the bottom so the text reads on anything.
        c.drawColor(ink)
        val usual = usualFile(ctx).takeIf { it.exists() }?.let { decodeAtLeast(it, w, h) }
        if (usual != null) {
            val k = max(w.toFloat() / usual.width, h.toFloat() / usual.height)
            val dw = usual.width * k
            val dh = usual.height * k
            c.drawBitmap(usual, null, RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
            usual.recycle()
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, h.toFloat(),
                    intArrayOf(0x66000000, 0xB30F1013.toInt(), 0xF20F1013.toInt()),
                    floatArrayOf(0f, 0.45f, 0.8f), Shader.TileMode.CLAMP)
            })
        } else {
            // No photo: a faint moonlit glow behind the text.
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, h.toFloat(),
                    intArrayOf(ink, 0xFF1D1B33.toInt(), ink), floatArrayOf(0.25f, 0.62f, 1f), Shader.TileMode.CLAMP)
            })
        }

        val font = runCatching { ResourcesCompat.getFont(ctx, R.font.instrument_sans) }.getOrNull() ?: Typeface.DEFAULT
        fun paint(size: Float, weight: Int, color: Int, spacing: Float = 0f) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font
            textSize = size
            this.color = color
            letterSpacing = spacing
            fontVariationSettings = "'wght' $weight"
        }
        val pad = w * 0.09f
        val col = (w - pad * 2).toInt()
        fun layout(s: String, p: TextPaint, maxLines: Int, spacingMult: Float = 1f) =
            StaticLayout.Builder.obtain(s, 0, s.length, p, col)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, spacingMult)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setIncludePad(false)
                .build()

        val over = layout("TONIGHT", paint(w * 0.032f, 600, moon, 0.14f), 1)
        val head = layout(focus.label, paint(w * 0.11f, 600, text, -0.025f), 3, 0.95f)
        val body = note.trim().takeIf { it.isNotEmpty() }?.let { layout(it, paint(w * 0.05f, 400, (text and 0x00FFFFFF) or (0xD9 shl 24)), 5, 1.15f) }

        val glyph = w * 0.045f
        val gap1 = w * 0.035f
        val gap2 = w * 0.03f
        val gap3 = w * 0.04f
        val total = glyph + gap1 + over.height + gap2 + head.height + (body?.let { gap3 + it.height } ?: 0f)
        var y = h * 0.74f - total

        // The pause mark: two bars.
        val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = moon }
        val bw = glyph * 0.3f
        c.drawRoundRect(RectF(pad, y, pad + bw, y + glyph), bw / 2, bw / 2, bar)
        c.drawRoundRect(RectF(pad + bw * 2, y, pad + bw * 3, y + glyph), bw / 2, bw / 2, bar.apply { alpha = 0x80 })
        y += glyph + gap1

        fun draw(l: StaticLayout) { c.save(); c.translate(pad, y); l.draw(c); c.restore(); y += l.height }
        draw(over)
        y += gap2
        draw(head)
        if (body != null) { y += gap3; draw(body) }
        return bmp
    }

    private fun decodeAtLeast(file: File, w: Int, h: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
