package com.castrolabs.kbplaybook.settings

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Idioma de la interfaz elegido dentro de la app ("" = el del teléfono).
 * Android 13+: LocaleManager (el sistema lo recuerda y lo muestra en sus Ajustes).
 * Android 10–12: se guarda en preferencias y la Activity envuelve su contexto.
 */
object AppLanguage {
    /** Códigos ofrecidos con su nombre en el propio idioma (endónimo: no se traduce). */
    val OPTIONS: List<Pair<String, String>> = listOf("es" to "Español", "en" to "English", "pt" to "Português")

    private const val PREFS = "kb_language"
    private const val KEY = "tag"

    fun current(context: Context): String =
        if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language.orEmpty()
        } else {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
        }

    /** Devuelve true si la Activity debe recrearse para aplicar el cambio (Android < 13). */
    fun set(context: Context, tag: String): Boolean {
        if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
            return false
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tag).apply()
        return true
    }

    private fun savedTag(base: Context): String =
        if (Build.VERSION.SDK_INT >= 33) "" else base.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()

    /** Para Android < 13: contexto con el idioma elegido (para la Application y servicios). */
    fun wrap(base: Context): Context {
        val config = overrideFor(base) ?: return base
        return base.createConfigurationContext(Configuration(base.resources.configuration).apply { setLocales(config.locales) })
    }

    /**
     * Para Android < 13: configuración a aplicar con `applyOverrideConfiguration` en la Activity (la forma que
     * Android respeta también al recrear). null = seguir al teléfono; en ese caso se restaura el idioma por defecto.
     */
    fun overrideFor(base: Context): Configuration? {
        if (Build.VERSION.SDK_INT >= 33) return null
        val tag = savedTag(base)
        if (tag.isEmpty()) {
            Locale.setDefault(android.content.res.Resources.getSystem().configuration.locales[0])
            return null
        }
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        return Configuration().apply { setLocales(LocaleList(locale)) }
    }
}
