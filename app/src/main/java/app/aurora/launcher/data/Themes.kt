package app.aurora.launcher.data

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.net.Uri
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

private val PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")
private const val MAX_ICON = 4 * 1024 * 1024
private const val MAX_WALLPAPER = 30 * 1024 * 1024

fun themeIconDir(context: Context) = File(context.filesDir, "theme_icons")

private fun InputStream.readCapped(max: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val read = read(buffer)
        if (read < 0) return out.toByteArray()
        if (out.size() + read > max) return null
        out.write(buffer, 0, read)
    }
}

/**
 * Takes icons and the wallpaper out of a zip based theme (MIUI .mtz and similar, including .zth
 * when it is a zip). Fonts, lock screen and system UI parts need system rights and are ignored.
 */
fun importTheme(context: Context, uri: Uri): Int {
    val staging = File(context.cacheDir, "theme_staging").apply { deleteRecursively(); mkdirs() }
    var wallpaper: ByteArray? = null
    var icons = 0
    var total = 0L

    fun saveIcon(path: String, stream: InputStream) {
        val name = path.substringAfterLast('/')
        if (!name.endsWith(".png")) return
        // Entry names are never used as paths: only a validated package name is.
        val pkg = name.removeSuffix(".png")
        if (!PACKAGE_NAME.matches(pkg) || icons >= 5000) return
        val bytes = stream.readCapped(MAX_ICON) ?: return
        total += bytes.size
        require(total < 200L * 1024 * 1024) { "Theme is too large" }
        val file = File(staging, "$pkg.png")
        if (!file.exists()) icons++
        if (bytes.size > file.length()) file.writeBytes(bytes)
    }

    context.contentResolver.openInputStream(uri)!!.use { input ->
        val zip = ZipInputStream(input)
        while (true) {
            val entry = zip.nextEntry ?: break
            val path = entry.name.lowercase()
            val image = path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".png")
            when {
                entry.isDirectory -> Unit
                path == "icons" || path == "icons.zip" -> {
                    val inner = ZipInputStream(zip)
                    while (true) {
                        val icon = inner.nextEntry ?: break
                        saveIcon(icon.name, inner)
                    }
                }
                "wallpaper" in path && image && "lock" !in path && wallpaper == null ->
                    wallpaper = zip.readCapped(MAX_WALLPAPER)
                else -> saveIcon(entry.name, zip)
            }
        }
    }
    require(icons > 0 || wallpaper != null) { "Unknown theme format" }
    wallpaper?.let {
        WallpaperManager.getInstance(context)
            .setStream(it.inputStream(), null, true, WallpaperManager.FLAG_SYSTEM)
    }
    val target = themeIconDir(context).apply { deleteRecursively() }
    staging.renameTo(target)
    return icons
}

/** Icon packs in the common ADW format (an appfilter.xml inside an installed app). */
class IconPacks(private val context: Context) {
    private var loaded = ""
    private var resources: Resources? = null
    private var map = emptyMap<String, String>()

    fun installed(): List<Pair<String, String>> {
        val pm = context.packageManager
        return listOf("org.adw.launcher.THEMES", "com.gau.go.launcherex.theme")
            .flatMap { pm.queryIntentActivities(Intent(it), 0) }
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
    }

    @Synchronized
    fun icon(pack: String, component: ComponentName): Drawable? {
        if (pack != loaded) load(pack)
        val res = resources ?: return null
        val name = map[component.flattenToString()] ?: return null
        val id = res.getIdentifier(name, "drawable", pack)
        return if (id == 0) null else res.getDrawable(id, null)
    }

    private fun load(pack: String) {
        loaded = pack
        map = emptyMap()
        resources = runCatching { context.packageManager.getResourcesForApplication(pack) }.getOrNull()
        val res = resources ?: return
        runCatching {
            val id = res.getIdentifier("appfilter", "xml", pack)
            val parser: XmlPullParser = if (id != 0) res.getXml(id) else {
                XmlPullParserFactory.newInstance().newPullParser().apply { setInput(res.assets.open("appfilter.xml"), null) }
            }
            val found = HashMap<String, String>()
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType != XmlPullParser.START_TAG || parser.name != "item") continue
                val raw = parser.getAttributeValue(null, "component") ?: continue
                val drawable = parser.getAttributeValue(null, "drawable") ?: continue
                val flat = raw.substringAfter('{', "").substringBefore('}')
                val parsed = ComponentName.unflattenFromString(flat) ?: continue
                found[parsed.flattenToString()] = drawable
            }
            map = found
        }
    }
}
