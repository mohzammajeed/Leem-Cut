package com.leemcut.app.localization

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.os.LocaleListCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.leemcut.app.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.langDataStore by preferencesDataStore(name = "leemcut_prefs")

enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val sampleGreeting: String,
    val isRtl: Boolean
) {
    ENGLISH("en", "English", "English", "Edit like a pro, 100% free", false),
    URDU("ur", "اردو", "Urdu", "پروفیشنل ویڈیو ایڈیٹنگ، بالکل مفت", true),
    ARABIC("ar", "العربية", "Arabic", "تحرير فيديو احترافي، مجاني تماماً", true),
    HINDI("hi", "हिन्दी", "Hindi", "प्रोफेशनल वीडियो एडिटिंग, बिल्कुल मुफ़्त", false),
    BENGALI("bn", "বাংলা", "Bengali", "প্রফেশনাল ভিডিও এডিটিং, সম্পূর্ণ ফ্রি", false);

    fun fontFamily(): FontFamily = when (this) {
        ENGLISH -> FontFamily.SansSerif
        URDU -> FontFamily(Font(R.font.noto_nastaliq_urdu, FontWeight.Normal))
        ARABIC -> FontFamily(Font(R.font.noto_sans_arabic, FontWeight.Normal))
        HINDI -> FontFamily(Font(R.font.noto_sans_devanagari, FontWeight.Normal))
        BENGALI -> FontFamily(Font(R.font.noto_sans_bengali, FontWeight.Normal))
    }

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

class LanguageManager(private val context: Context) {
    companion object {
        private val KEY_LANG = stringPreferencesKey("selected_language")
        private val KEY_PICKED = booleanPreferencesKey("language_picked")
    }

    val selectedLanguage: Flow<AppLanguage> = context.langDataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[KEY_LANG])
    }

    val hasPickedLanguage: Flow<Boolean> = context.langDataStore.data.map { prefs ->
        prefs[KEY_PICKED] ?: false
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.langDataStore.edit { prefs ->
            prefs[KEY_LANG] = language.code
            prefs[KEY_PICKED] = true
        }
        AppCompatDelegate.setApplicationLocales(
            LocaleListCompat.forLanguageTags(language.code)
        )
    }

    fun applyLocale(language: AppLanguage) {
        AppCompatDelegate.setApplicationLocales(
            LocaleListCompat.forLanguageTags(language.code)
        )
    }
}
