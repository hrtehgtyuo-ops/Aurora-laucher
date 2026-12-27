package app.aurora.launcher.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

object ItemType {
    const val APP = "app"
    const val FOLDER = "folder"
    const val WIDGET = "widget"
    const val CLOCK = "clock"
}

const val DOCK_PAGE = -1
const val FOLDER_PAGE = -2

@Entity(tableName = "items")
data class Item(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val page: Int,
    val x: Int,
    val y: Int,
    val spanX: Int = 1,
    val spanY: Int = 1,
    val appKey: String = "",
    val folderId: Long = 0,
    val title: String = "",
    val widgetId: Int = -1,
)

@Entity(tableName = "notes")
data class Note(@PrimaryKey(autoGenerate = true) val id: Long = 0, val text: String)

@Entity(tableName = "stats")
data class LaunchStat(@PrimaryKey val appKey: String, val count: Int)

@Dao
interface LauncherDao {
    @Query("SELECT * FROM items") fun observeItems(): Flow<List<Item>>
    @Query("SELECT * FROM items") suspend fun items(): List<Item>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(item: Item): Long
    @Update suspend fun update(item: Item)
    @Delete suspend fun delete(item: Item)
    @Query("DELETE FROM items") suspend fun clearItems()

    @Query("SELECT * FROM notes ORDER BY id DESC") fun observeNotes(): Flow<List<Note>>
    @Query("SELECT * FROM notes") suspend fun notes(): List<Note>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(note: Note)
    @Delete suspend fun delete(note: Note)
    @Query("DELETE FROM notes") suspend fun clearNotes()

    @Query("SELECT * FROM stats ORDER BY count DESC LIMIT 8") fun observeTop(): Flow<List<LaunchStat>>
    @Query("SELECT * FROM stats") fun observeStats(): Flow<List<LaunchStat>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertStat(stat: LaunchStat)
    @Query("UPDATE stats SET count = count + 1 WHERE appKey = :key") suspend fun bump(key: String)

    @Transaction
    suspend fun countLaunch(key: String) {
        insertStat(LaunchStat(key, 0))
        bump(key)
    }
}

@Database(entities = [Item::class, Note::class, LaunchStat::class], version = 1, exportSchema = false)
abstract class LauncherDb : RoomDatabase() {
    abstract fun dao(): LauncherDao
}
