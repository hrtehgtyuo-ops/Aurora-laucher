package app.aurora.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class IconStyle(
    val px: Int, val shape: IconShape, val themed: Boolean, val fg: Int, val bg: Int,
    val pack: String = "", val theme: Long = 0, val gray: Boolean = false,
)

class IconLoader(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val cache = object : LruCache<String, ImageBitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    val packs = IconPacks(context)

    private fun key(app: AppEntry, style: IconStyle) = "${app.key}|$style"

    fun cached(app: AppEntry, style: IconStyle): ImageBitmap? = cache.get(key(app, style))

    fun clear() = cache.evictAll()

    suspend fun load(app: AppEntry, style: IconStyle): ImageBitmap? = withContext(Dispatchers.IO) {
        cached(app, style) ?: runCatching {
            val ready = themed(app, style) ?: style.pack.takeIf { it.isNotEmpty() }?.let { packs.icon(it, app.component) }
            val bitmap = if (ready != null) {
                // Theme and pack icons keep their own shape.
                Bitmap.createBitmap(style.px, style.px, Bitmap.Config.ARGB_8888).also {
                    ready.setBounds(0, 0, style.px, style.px)
                    ready.draw(Canvas(it))
                }
            } else {
                val info = launcherApps.resolveActivity(Intent().setComponent(app.component), app.user)
                render(info!!.getIcon(context.resources.displayMetrics.densityDpi), style)
            }
            (if (style.gray) gray(bitmap) else bitmap).asImageBitmap().also { cache.put(key(app, style), it) }
        }.getOrNull()
    }

    private fun themed(app: AppEntry, style: IconStyle): Drawable? {
        if (style.theme == 0L) return null
        val file = File(themeIconDir(context), "${app.component.packageName}.png")
        return if (file.exists()) Drawable.createFromPath(file.path) else null
    }

    private fun gray(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) }
        Canvas(result).drawBitmap(source, 0f, 0f, paint)
        return result
    }

    private fun render(drawable: Drawable, style: IconStyle): Bitmap {
        val size = style.px
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = size * style.shape.corner
        canvas.clipPath(Path().apply { addRoundRect(0f, 0f, size.toFloat(), size.toFloat(), radius, radius, Path.Direction.CW) })
        // Adaptive layers are 108 units with a 72 unit visible area, hence the overscan.
        val inset = size / 4
        fun Drawable.paint(c: Canvas) { setBounds(-inset, -inset, size + inset, size + inset); draw(c) }
        val adaptive = drawable as? AdaptiveIconDrawable
        val mono = if (style.themed && Build.VERSION.SDK_INT >= 33) adaptive?.monochrome else null
        when {
            mono != null -> {
                canvas.drawColor(style.bg)
                mono.mutate().apply { setTint(style.fg) }.paint(canvas)
            }
            adaptive != null -> {
                adaptive.background?.paint(canvas)
                adaptive.foreground?.paint(canvas)
            }
            else -> { drawable.setBounds(0, 0, size, size); drawable.draw(canvas) }
        }
        return bitmap
    }
}
