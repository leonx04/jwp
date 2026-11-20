package com.jwp.app.feature.settings.language

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.annotation.StringRes
import com.jwp.app.R

/** Ngôn ngữ app. `tag` rỗng nghĩa là theo hệ thống. Thêm ngôn ngữ: thêm giá trị + thư mục values-xx. */
enum class AppLanguage(val tag: String, @StringRes val labelRes: Int) {
    SYSTEM("", R.string.language_system),
    VIETNAMESE("vi", R.string.language_vi),
    ENGLISH("en", R.string.language_en),
}

/** Đọc và đổi ngôn ngữ từng app bằng LocaleManager của hệ thống (Android 13+). */
object AppLanguages {

    fun current(context: Context): AppLanguage {
        val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
        if (locales.isEmpty) return AppLanguage.SYSTEM
        val tag = locales[0].language
        return AppLanguage.entries.firstOrNull { it.tag == tag } ?: AppLanguage.SYSTEM
    }

    /** Đổi ngôn ngữ; hệ thống tự dựng lại màn hình với chuỗi mới. */
    fun apply(context: Context, language: AppLanguage) {
        val manager = context.getSystemService(LocaleManager::class.java)
        manager.applicationLocales =
            if (language == AppLanguage.SYSTEM) LocaleList.getEmptyLocaleList()
            else LocaleList.forLanguageTags(language.tag)
    }
}
