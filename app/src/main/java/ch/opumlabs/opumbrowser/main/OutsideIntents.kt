package ch.opumlabs.opumbrowser.main

import android.app.Activity
import android.content.Intent

/**
 * The viewers (text, picture, zip, PDF, video, audio, picture editor) are opened by other apps only through their
 * `…Open` aliases in the manifest; the activities themselves are not exported. An intent that came in through an alias
 * is from another app: it keeps only its data (no extras, which are the app's own: file paths, referers, flags), and a
 * file inside the app's own data ([UrlUtil.isPrivateSource]) is refused, so no app can make OPUM Browser show or pass
 * on its settings, databases or saved passwords (2026-12-10).
 *
 * The app itself also opens files through the system ("Open with", the download list): those go through the aliases
 * too, so [allowOwn] marks them with a random key tied to that one address; another app picked in the chooser gets a
 * key that only works for the file the user chose anyway.
 */
object OutsideIntents {
    private const val EXTRA_OWN = "ch.opumlabs.opumbrowser.extra.OWN"
    private val random = java.security.SecureRandom()
    private val issued = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Marks [intent] (a view intent the app sends through the system) so its own file may open in its viewers. */
    @JvmStatic
    fun allowOwn(intent: Intent): Intent {
        val data = intent.data?.toString() ?: return intent
        val key = java.math.BigInteger(80, random).toString(36)
        if (issued.size > 200) issued.clear()
        issued[key] = data
        return intent.putExtra(EXTRA_OWN, key)
    }

    /** Launched through an alias: the intent names another component than the activity's own class. */
    @JvmStatic
    fun fromOutside(activity: Activity, intent: Intent?): Boolean {
        val component = intent?.component ?: return false
        return component.packageName == activity.packageName && component.className != activity.javaClass.name
    }

    /**
     * Makes [intent] safe to read: from the app itself it is left as it is; from another app its extras are dropped and
     * a private file is refused. False: refused (an "invalid path" message is shown; the caller does not open it).
     */
    @JvmStatic
    fun screen(activity: Activity, intent: Intent? = activity.intent): Boolean {
        if (intent == null || !fromOutside(activity, intent)) return true
        val key = try { intent.getStringExtra(EXTRA_OWN) } catch (_: Exception) { null }
        intent.replaceExtras(null as android.os.Bundle?)
        val data = intent.data
        if (data != null && key != null && issued[key] == data.toString()) return true
        if (data != null && !UrlUtil.isPrivateSource(activity, data.toString())) return true
        intent.data = null
        MainUtil.showToast(activity, ch.opumlabs.opumbrowser.R.string.invalid_path)
        return false
    }
}
