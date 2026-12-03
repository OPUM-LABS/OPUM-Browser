package ch.opumlabs.opumbrowser.quick

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import java.util.Locale

/** Where the top stories come from: Google News (its topics and locale) or the user's own news address. */
object NewsSource {
    val topics: Array<String?> = arrayOf(
        "HEADLINE",
        "WORLD",
        "NATION",
        "BUSINESS",
        "TECHNOLOGY",
        "ENTERTAINMENT",
        "SPORTS",
        "SCIENCE",
        "HEALTH",
    )

    /**
     * Google News locale parameters ("hl=..&gl=..&ceid=..") from `locales`: the chosen one
     * (ZtwoSettings.newsLang.value), else the device language + country (saved as the choice), else English/US.
     */
    @JvmStatic
    fun newsLocale(context: Context?, locales: Array<String>?): String? {
        if (locales == null) {
            return "en-US&gl=US&ceid=US:en"
        }
        var index = ZtwoSettings.newsLang.value
        if (index < 0 || index >= locales.size) {
            index = -1
            val locale: Locale? = MainApp.currentLocale()
            if (locale != null) {
                val language = locale.language
                val country = locale.country
                if (!language.isNullOrEmpty() && !country.isNullOrEmpty()) {
                    for (i in locales.indices) {
                        val entry = locales[i]
                        if (entry.startsWith(language) && entry.startsWith(country, entry.lastIndexOf('=') + 1)) {
                            index = i
                            break
                        }
                    }
                }
            }
            if (index == -1) {
                index = 27
            }
            if (ZtwoSettings.newsLang.value != index) {
                ZtwoSettings.edit(context) { set(ZtwoSettings.newsLang, index) }
            }
        }
        return if (index < locales.size) locales[index] else "en-US&gl=US&ceid=US:en"
    }

    /** The news comes from the user's own address, not Google News. */
    @JvmStatic
    fun isCustomNewsUrl(): Boolean {
        if (ZtwoSettings.newsUrl.value.isNullOrEmpty()) {
            return false
        }
        return "https://news.google.com/rss" != ZtwoSettings.newsUrl.value
    }
}
