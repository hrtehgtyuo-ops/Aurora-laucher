package app.aurora.launcher.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.BatteryManager
import android.os.CancellationSignal
import android.provider.CalendarContract
import android.provider.ContactsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

fun Context.granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

data class Weather(val temperature: Int, val description: String)
data class CalendarEvent(val id: Long, val title: String, val begin: Long)
data class Contact(val name: String, val uri: Uri)
data class Battery(val percent: Int, val charging: Boolean)

/** Open-Meteo: no API key; the free tier is for non-commercial use. */
class WeatherRepository(private val context: Context) {
    @SuppressLint("MissingPermission")
    suspend fun load(): Weather? {
        if (!context.granted(Manifest.permission.ACCESS_COARSE_LOCATION)) return null
        val manager = context.getSystemService(LocationManager::class.java)
        val location = suspendCancellableCoroutine<Location?> { cont ->
            val cancel = CancellationSignal()
            cont.invokeOnCancellation { cancel.cancel() }
            runCatching {
                manager.getCurrentLocation(LocationManager.FUSED_PROVIDER, cancel, context.mainExecutor) { cont.resume(it) }
            }.onFailure { cont.resume(null) }
        } ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                // Coordinates rounded to about 1 km before leaving the device.
                val lat = "%.2f".format(java.util.Locale.US, location.latitude)
                val lon = "%.2f".format(java.util.Locale.US, location.longitude)
                val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code")
                val connection = url.openConnection() as HttpURLConnection
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                val current = JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getJSONObject("current")
                Weather(Math.round(current.getDouble("temperature_2m")).toInt(), describe(current.getInt("weather_code")))
            }.getOrNull()
        }
    }

    private fun describe(code: Int) = when (code) {
        0 -> "Ясно"
        1, 2 -> "Переменная облачность"
        3 -> "Пасмурно"
        45, 48 -> "Туман"
        in 51..67, in 80..82 -> "Дождь"
        in 71..77, 85, 86 -> "Снег"
        in 95..99 -> "Гроза"
        else -> "—"
    }
}

suspend fun upcomingEvents(context: Context): List<CalendarEvent> = withContext(Dispatchers.IO) {
    if (!context.granted(Manifest.permission.READ_CALENDAR)) return@withContext emptyList()
    val now = System.currentTimeMillis()
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
        ContentUris.appendId(it, now)
        ContentUris.appendId(it, now + 7L * 24 * 60 * 60 * 1000)
    }.build()
    val columns = arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN)
    buildList {
        context.contentResolver.query(uri, columns, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use {
            while (it.moveToNext() && size < 4) add(CalendarEvent(it.getLong(0), it.getString(1) ?: "Без названия", it.getLong(2)))
        }
    }
}

suspend fun findContacts(context: Context, query: String): List<Contact> = withContext(Dispatchers.IO) {
    if (query.isBlank() || !context.granted(Manifest.permission.READ_CONTACTS)) return@withContext emptyList()
    val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(query))
    val columns = arrayOf(
        ContactsContract.Contacts._ID,
        ContactsContract.Contacts.LOOKUP_KEY,
        ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
    )
    buildList {
        context.contentResolver.query(uri, columns, null, null, null)?.use {
            while (it.moveToNext() && size < 5) {
                val link = ContactsContract.Contacts.getLookupUri(it.getLong(0), it.getString(1))
                add(Contact(it.getString(2) ?: continue, link))
            }
        }
    }
}

fun batteryFlow(context: Context): Flow<Battery> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            trySend(Battery(level * 100 / scale, plugged))
        }
    }
    context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    awaitClose { context.unregisterReceiver(receiver) }
}
