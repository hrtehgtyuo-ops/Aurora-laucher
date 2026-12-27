package app.aurora.launcher.data

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import java.io.File
import kotlin.math.max

private fun liveFile(context: Context) = File(context.filesDir, "live_wallpaper")

/** Copies the picked GIF or video and opens the system preview, where the user confirms it. */
fun setLiveWallpaper(context: Context, uri: Uri) {
    val temp = File(context.cacheDir, "live_tmp")
    context.contentResolver.openInputStream(uri)!!.use { input -> temp.outputStream().use { input.copyTo(it) } }
    require(temp.length() in 1..(150L * 1024 * 1024)) { "File is too large" }
    temp.copyTo(liveFile(context), overwrite = true)
    temp.delete()
    context.startActivity(
        Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, LiveWallpaper::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

/** Plays only while visible, and always muted. */
class LiveWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = MediaEngine()

    private inner class MediaEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private var player: MediaPlayer? = null
        private var gif: AnimatedImageDrawable? = null
        private var stamp = 0L
        private val callback = object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) = draw()
            override fun scheduleDrawable(who: Drawable, what: Runnable, time: Long) {
                handler.postAtTime(what, time)
            }
            override fun unscheduleDrawable(who: Drawable, what: Runnable) = handler.removeCallbacks(what)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible && liveFile(this@LiveWallpaper).lastModified() != stamp) load()
            if (visible) {
                runCatching { player?.start() }
                gif?.start()
                draw()
            } else {
                runCatching { player?.pause() }
                gif?.stop()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = load()

        override fun onSurfaceDestroyed(holder: SurfaceHolder) = release()

        private fun release() {
            player?.release()
            player = null
            gif?.stop()
            gif?.callback = null
            gif = null
            handler.removeCallbacksAndMessages(null)
        }

        private fun load() {
            release()
            val file = liveFile(this@LiveWallpaper)
            if (!file.exists()) return
            stamp = file.lastModified()
            val header = ByteArray(3)
            file.inputStream().use { it.read(header) }
            runCatching {
                if (String(header) == "GIF") {
                    val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))
                    gif = (drawable as? AnimatedImageDrawable)?.also {
                        it.callback = callback
                        it.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        if (isVisible) it.start()
                    }
                    draw()
                } else {
                    player = MediaPlayer().apply {
                        setDataSource(file.path)
                        setSurface(surfaceHolder.surface)
                        isLooping = true
                        setVolume(0f, 0f)
                        setOnPreparedListener {
                            it.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
                            if (isVisible) it.start()
                        }
                        prepareAsync()
                    }
                }
            }
        }

        private fun draw() {
            val drawable = gif ?: return
            val canvas = runCatching { surfaceHolder.lockHardwareCanvas() }.getOrNull() ?: return
            try {
                val w = drawable.intrinsicWidth.coerceAtLeast(1)
                val h = drawable.intrinsicHeight.coerceAtLeast(1)
                val scale = max(canvas.width.toFloat() / w, canvas.height.toFloat() / h)
                canvas.translate((canvas.width - w * scale) / 2, (canvas.height - h * scale) / 2)
                canvas.scale(scale, scale)
                drawable.setBounds(0, 0, w, h)
                drawable.draw(canvas)
            } finally {
                surfaceHolder.unlockCanvasAndPost(canvas)
            }
        }
    }
}
