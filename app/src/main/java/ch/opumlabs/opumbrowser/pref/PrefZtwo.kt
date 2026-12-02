package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefZtwo(context: Context?) : PrefCore(context, "PrefZtwo") {
    companion object {
        var loadedTag: String? = null
        // the values live in pref/store/ZtwoSettings since 2026-11-17

        @JvmStatic
        fun get(context: Context?, reload: Boolean): PrefZtwo {
            var reload = reload
            val mainApp = MainApp.from(context) ?: return PrefZtwo(null)
            if (!reload && loadedTag.isNullOrEmpty()) {
                reload = true
            }
            val prefZtwo = mainApp.prefZtwo
            if (prefZtwo == null) {
                synchronized(PrefZtwo::class.java) {
                    if (mainApp.prefZtwo == null) {
                        mainApp.prefZtwo = PrefZtwo(context)
                        reload = false
                    }
                }
            } else if (prefZtwo.filePath.isNullOrEmpty()) {
                synchronized(PrefZtwo::class.java) {
                    prefZtwo.init(context, "PrefZtwo")
                }
                reload = false
            }
            val loaded = mainApp.prefZtwo ?: PrefZtwo(context).also { mainApp.prefZtwo = it }
            if (reload || loaded.notLoaded()) {
                loaded.load()
            }
            return loaded
        }

        /** Loads the settings ([reload] = read the file again first, e.g. after a backup restore). */
        @JvmStatic
        fun load(context: Context?, reload: Boolean) {
            if (context == null) return
            if (reload) get(context, true)
            ch.opumlabs.opumbrowser.pref.store.ZtwoSettings.load(context)
        }

        /** Saves the user agent choice (type and custom text). */
        @JvmStatic
        fun saveAgent(context: Context?) {
            val st = ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
            st.save(context, listOf(st.agentType, st.agentUser))
        }

        /** Saves the news topic and search. */
        @JvmStatic
        fun saveNews(context: Context?) {
            val st = ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
            st.save(context, listOf(st.newsTopic, st.newsSearch))
        }

        /** Works out whether the custom search address takes the query (`%s`) and saves the search choice. */
        @JvmStatic
        fun saveSearch(context: Context?) {
            if (context == null) return
            val st = ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
            val user = st.searchUser.value
            st.editLocal { set(st.searchForm, st.searchType.value >= 10 && !user.isNullOrEmpty() && user.contains("%s")) }
            st.save(context, listOf(st.searchType, st.searchUser, st.searchForm, st.searchColor))
        }
    }
}
