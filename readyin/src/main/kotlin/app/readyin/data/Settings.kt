package app.readyin.data

import android.content.Context
import app.readyin.reader.ReaderConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, PAPER, LIGHT, NIGHT, BLACK }
enum class FontChoice { SERIF, SANS, MONO }

/** Colours offered for the pivot letter. Several selected = they cycle in the order picked. */
val HighlightPalette = listOf(
    0xFFD93A3A.toInt(), 0xFFE8710A.toInt(), 0xFFD9A400.toInt(), 0xFF2E9E5B.toInt(),
    0xFF12A594.toInt(), 0xFF3E8EF7.toInt(), 0xFF8E4EC6.toInt(), 0xFFE93D82.toInt(),
)

data class Settings(
    val wpm: Int = 300,
    val pacing: Float = 1f,
    val countdownSeconds: Int = 3,
    val chapterPauseSeconds: Int = 4,
    val sectionPauseSeconds: Int = 2,
    /** 0 = wait for a tap. */
    val imagePauseSeconds: Int = 0,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val font: FontChoice = FontChoice.SERIF,
    val fontScale: Float = 1f,
    val highlight: List<Int> = listOf(HighlightPalette[0]),
    val guides: Boolean = true,
    val keepScreenOn: Boolean = true,
    val immersive: Boolean = true,
    val showContextWhenPaused: Boolean = true,
) {
    fun toConfig() = ReaderConfig(
        wpm = wpm, pacing = pacing, countdownSeconds = countdownSeconds,
        chapterPauseSeconds = chapterPauseSeconds.toFloat(), sectionPauseSeconds = sectionPauseSeconds.toFloat(),
        rulePauseSeconds = 1f, imagePauseSeconds = imagePauseSeconds,
    )

    companion object {
        const val MIN_WPM = 100
        const val MAX_WPM = 1000
        const val WPM_STEP = 25
    }
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private fun load(): Settings {
        val d = Settings()
        return Settings(
            wpm = prefs.getInt("wpm", d.wpm).coerceIn(Settings.MIN_WPM, Settings.MAX_WPM),
            pacing = prefs.getFloat("pacing", d.pacing),
            countdownSeconds = prefs.getInt("countdown", d.countdownSeconds),
            chapterPauseSeconds = prefs.getInt("chapterPause", d.chapterPauseSeconds),
            sectionPauseSeconds = prefs.getInt("sectionPause", d.sectionPauseSeconds),
            imagePauseSeconds = prefs.getInt("imagePause", d.imagePauseSeconds),
            theme = enumOr(prefs.getString("theme", null), d.theme),
            font = enumOr(prefs.getString("font", null), d.font),
            fontScale = prefs.getFloat("fontScale", d.fontScale),
            highlight = prefs.getString("highlight", null)?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.isNotEmpty() } ?: d.highlight,
            guides = prefs.getBoolean("guides", d.guides),
            keepScreenOn = prefs.getBoolean("keepOn", d.keepScreenOn),
            immersive = prefs.getBoolean("immersive", d.immersive),
            showContextWhenPaused = prefs.getBoolean("context", d.showContextWhenPaused),
        )
    }

    fun update(change: Settings.() -> Settings) {
        val s = _settings.value.change()
        _settings.value = s
        prefs.edit()
            .putInt("wpm", s.wpm).putFloat("pacing", s.pacing).putInt("countdown", s.countdownSeconds)
            .putInt("chapterPause", s.chapterPauseSeconds).putInt("sectionPause", s.sectionPauseSeconds)
            .putInt("imagePause", s.imagePauseSeconds).putString("theme", s.theme.name).putString("font", s.font.name)
            .putFloat("fontScale", s.fontScale).putString("highlight", s.highlight.joinToString(","))
            .putBoolean("guides", s.guides).putBoolean("keepOn", s.keepScreenOn).putBoolean("immersive", s.immersive)
            .putBoolean("context", s.showContextWhenPaused)
            .apply()
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}
