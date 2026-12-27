package app.aurora.launcher.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Settings, layout and notes. Widgets are skipped: their ids are only valid on this install. */
class Backup(private val context: Context, private val db: LauncherDb, private val settings: SettingsRepository) {
    suspend fun export(uri: Uri, current: Settings) = withContext(Dispatchers.IO) {
        val items = JSONArray()
        db.dao().items().filter { it.type != ItemType.WIDGET }.forEach {
            items.put(
                JSONObject().put("id", it.id).put("type", it.type).put("page", it.page).put("x", it.x).put("y", it.y)
                    .put("spanX", it.spanX).put("spanY", it.spanY).put("appKey", it.appKey)
                    .put("folderId", it.folderId).put("title", it.title)
            )
        }
        val notes = JSONArray(db.dao().notes().map { it.text })
        val root = JSONObject().put("version", 1).put("settings", current.toJson()).put("items", items).put("notes", notes)
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(root.toString(2).toByteArray()) }
    }

    suspend fun restore(uri: Uri) = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        require(root.getInt("version") == 1)
        // Parse everything before touching the database, so a broken file changes nothing.
        val array = root.getJSONArray("items")
        val items = List(array.length()) { i ->
            val o = array.getJSONObject(i)
            Item(
                id = o.getLong("id"), type = o.getString("type"), page = o.getInt("page"),
                x = o.getInt("x"), y = o.getInt("y"), spanX = o.getInt("spanX"), spanY = o.getInt("spanY"),
                appKey = o.getString("appKey"), folderId = o.getLong("folderId"), title = o.getString("title"),
            )
        }
        val notes = root.getJSONArray("notes").let { a -> List(a.length()) { Note(text = a.getString(it)) } }
        val restored = Settings.fromJson(root.getJSONObject("settings"))
        db.withTransaction {
            db.dao().clearItems()
            db.dao().clearNotes()
            items.forEach { db.dao().insert(it) }
            notes.asReversed().forEach { db.dao().insert(it) }
        }
        settings.update { restored }
    }
}
