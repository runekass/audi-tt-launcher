package no.kasseth.ttlauncher.feature.maps

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import no.kasseth.ttlauncher.feature.alerts.SpeechLanguage

/**
 * The launcher's own language, as Android's per-app language, for [language]. Google's directions follow
 * it: the Navigation SDK speaks and writes in the app's language, and an app cannot change the unit's.
 */
fun directionsLanguageTag(language: SpeechLanguage): String = language.tags.first()

/**
 * Sets the launcher's language to [language], so Google's turn instructions and voice are in the
 * language the alerts are spoken in. The screens stay in English, as they have no other translation, but
 * times and numbers follow (24-hour clock, decimal comma). Android 13 and later; older units keep the
 * unit's language. Nothing changes, and the screen is not recreated, when it is already set.
 */
fun applyDirectionsLanguage(context: Context, language: SpeechLanguage) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val manager = context.getSystemService(LocaleManager::class.java) ?: return
    val wanted = LocaleList.forLanguageTags(directionsLanguageTag(language))
    if (manager.applicationLocales != wanted) manager.applicationLocales = wanted
}
