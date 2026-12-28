package app.aurora.launcher.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode(val title: String) { SYSTEM("Системная"), LIGHT("Светлая"), DARK("Тёмная") }
enum class IconShape(val title: String, val corner: Float) {
    CIRCLE("Круг", 0.5f), SQUIRCLE("Сквиркл", 0.4f), ROUNDED("Скруглённый", 0.24f), SQUARE("Квадрат", 0.08f)
}
enum class MotionLevel(val title: String) { OFF("Выкл"), NORMAL("Обычные"), EXPRESSIVE("Выразительные") }
enum class Gesture(val title: String) {
    NONE("Ничего"), SEARCH("Поиск"), DRAWER("Все приложения"), SETTINGS("Настройки"),
    NOTIFICATIONS("Шторка уведомлений"), LOCK("Заблокировать экран")
}
enum class UiStyle(val title: String) { MATERIAL("Material You"), GLASS("Жидкое стекло"), DOTS("Точки"), MIUI("Карточки") }
enum class ClockStyle(val title: String) { DIGITAL("Цифровые"), DOTS("Точечные"), ANALOG("Стрелочные"), GLASS("Жидкое стекло") }
enum class DrawerSort(val title: String) { NAME("По имени"), USAGE("По частоте"), INSTALLED("Сначала новые") }

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val cols: Int = 4,
    val rows: Int = 6,
    val iconSize: Int = 56,
    val shape: IconShape = IconShape.SQUIRCLE,
    val themedIcons: Boolean = false,
    val labels: Boolean = true,
    val motion: MotionLevel = MotionLevel.EXPRESSIVE,
    val swipeDown: Gesture = Gesture.SEARCH,
    val doubleTap: Gesture = Gesture.NONE,
    val hidden: Set<String> = emptySet(),
    val onboarded: Boolean = false,
    val lockLayout: Boolean = false,
    val dots: Boolean = true,
    val sort: DrawerSort = DrawerSort.NAME,
    val style: UiStyle = UiStyle.MATERIAL,
    val clock: ClockStyle = ClockStyle.DIGITAL,
    val iconPack: String = "",
    /** Time of the last imported theme file, 0 when none is active. */
    val themeStamp: Long = 0,
    val accent: Int = 0,
    val corner: Int = 32,
    val panelAlpha: Int = 65,
    val sidePanel: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("theme", theme.name).put("cols", cols).put("rows", rows).put("iconSize", iconSize)
        .put("shape", shape.name).put("themedIcons", themedIcons).put("labels", labels)
        .put("motion", motion.name).put("swipeDown", swipeDown.name).put("doubleTap", doubleTap.name)
        .put("hidden", JSONArray(hidden.toList())).put("onboarded", onboarded)
        .put("lockLayout", lockLayout).put("dots", dots).put("sort", sort.name)
        .put("style", style.name).put("clock", clock.name).put("iconPack", iconPack).put("themeStamp", themeStamp)
        .put("accent", accent).put("corner", corner).put("panelAlpha", panelAlpha).put("sidePanel", sidePanel)

    companion object {
        private inline fun <reified T : Enum<T>> JSONObject.enum(key: String, default: T): T =
            enumValues<T>().firstOrNull { it.name == optString(key) } ?: default

        fun fromJson(o: JSONObject): Settings {
            val d = Settings()
            val hidden = o.optJSONArray("hidden")
            return Settings(
                theme = o.enum("theme", d.theme),
                cols = o.optInt("cols", d.cols).coerceIn(3, 6),
                rows = o.optInt("rows", d.rows).coerceIn(4, 8),
                iconSize = o.optInt("iconSize", d.iconSize).coerceIn(40, 72),
                shape = o.enum("shape", d.shape),
                themedIcons = o.optBoolean("themedIcons", d.themedIcons),
                labels = o.optBoolean("labels", d.labels),
                motion = o.enum("motion", d.motion),
                swipeDown = o.enum("swipeDown", d.swipeDown),
                doubleTap = o.enum("doubleTap", d.doubleTap),
                hidden = buildSet { if (hidden != null) repeat(hidden.length()) { add(hidden.getString(it)) } },
                onboarded = o.optBoolean("onboarded", d.onboarded),
                lockLayout = o.optBoolean("lockLayout", d.lockLayout),
                dots = o.optBoolean("dots", d.dots),
                sort = o.enum("sort", d.sort),
                style = o.enum("style", d.style),
                clock = o.enum("clock", d.clock),
                iconPack = o.optString("iconPack", d.iconPack),
                themeStamp = o.optLong("themeStamp", d.themeStamp),
                accent = o.optInt("accent", d.accent),
                corner = o.optInt("corner", d.corner).coerceIn(8, 48),
                sidePanel = o.optBoolean("sidePanel", d.sidePanel),
                panelAlpha = o.optInt("panelAlpha", d.panelAlpha).coerceIn(10, 100),
            )
        }
    }
}

private val Context.store by preferencesDataStore("settings")
private val KEY = stringPreferencesKey("json")

class SettingsRepository(private val context: Context) {
    private fun parse(text: String?) = text?.let { Settings.fromJson(JSONObject(it)) } ?: Settings()

    val settings: Flow<Settings> = context.store.data.map { parse(it[KEY]) }

    suspend fun update(change: (Settings) -> Settings) {
        context.store.edit { it[KEY] = change(parse(it[KEY])).toJson().toString() }
    }
}
