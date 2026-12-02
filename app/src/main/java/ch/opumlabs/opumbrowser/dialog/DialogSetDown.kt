package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.async.offMain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import java.util.Collections
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * "Open with" / app picker: the apps that can take [fileUrl] (a link, or for the settings pickers only a MIME type [mimeType]),
 * found with the old intent queries in [findApps] (web search, view and send, by address and by type; this app and
 * one download manager left out; when the first app found is Chrome, a "Chrome Custom Tab" entry is added for the
 * 8-argument constructor), sorted by name. A 4-column grid of icons and names; tap calls [SetDownListener.onPick] with
 * (name, package, activity) and closes; "No apps" when nothing was found. Compose now (on [ComposeBottomDialog]); same
 * constructors and listener, shows itself once the list is loading.
 */
class DialogSetDown : ComposeBottomDialog {
    var hostActivity: Activity? = null
    var appContext: Context? = null
    var chooserMode: Boolean
    var downListener: SetDownListener? = null
    private var loadJob: Job? = null
    var fileUrl: String? = null
    var mimeType: String? = null

    private var loading by mutableStateOf(true)
    private var apps by mutableStateOf<List<Pair<ChildItem, Bitmap?>>>(emptyList())

    /** The default app for a file type ([action] = a MIME type, for example all videos). */
    constructor(
        activity: Activity?,
        action: String?,
        setDownListener: SetDownListener?,
    ) : super(activity) {
        this.chooserMode = false
        setup(activity, null, action, setDownListener)
    }

    /** Pick an app to open [url] with ([action] = its MIME type or folder name). */
    constructor(
        activity: Activity?,
        url: String?,
        action: String?,
        setDownListener: SetDownListener?,
    ) : super(activity) {
        this.chooserMode = true
        setup(activity, url, action, setDownListener)
    }

    private fun setup(activity: Activity?, url: String?, action: String?, setDownListener: SetDownListener?) {
        hostActivity = activity
        appContext = context
        downListener = setDownListener
        fileUrl = url
        mimeType = action
        setSheet {
            Box(Modifier.fillMaxWidth().heightIn(min = 100.dp), contentAlignment = Alignment.Center) {
                when {
                    loading -> CircularProgressIndicator(Modifier.padding(24.dp))
                    apps.isEmpty() -> Text(
                        stringResource(AppR.string.apps_none),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp),
                    )
                    else -> Grid()
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { dismiss() }) { Text(stringResource(AppR.string.close)) }
            }
        }
        show()
        val link = fileUrl
        val type = mimeType
        loadJob?.cancel()
        loadJob = taskScope.launch {
            apps = offMain(appContext, "DialogSetDown.load") { findApps(link, type) }
            loading = false
        }
    }

    @androidx.compose.runtime.Composable
    private fun Grid() {
        Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp)) {
            for (row in apps.chunked(4)) {
                Row(Modifier.fillMaxWidth()) {
                    for ((item, icon) in row) {
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { pick(item) }.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (icon != null) {
                                Image(icon.asImageBitmap(), null, Modifier.size(48.dp))
                            } else {
                                Box(Modifier.size(48.dp))
                            }
                            Text(
                                item.name ?: "",
                                style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                    repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }

    /** report (name, package, activity) and close. */
    private fun pick(item: ChildItem) {
        val listener = downListener ?: return
        listener.onPick(item.name, item.path, item.subText)
        dismiss()
    }

    /**
     * The apps for [link] / [mimeType] (old intent queries: web search, view and send, by address and by type), sorted by
     * name, each with its icon (the old grid adapter loaded them per cell).
     */
    private fun CoroutineScope.findApps(link: String?, mimeType: String?): List<Pair<ChildItem, Bitmap?>> {
        var path = mimeType
        val pathEmpty = path.isNullOrEmpty()
        if (pathEmpty) {
            path = "*/*"
        }
        var name = link
        var hasApp = true
        if (name.isNullOrEmpty()) {
            if (path.startsWith("image")) {
                name = "https://test.com/test.jpg"
            } else if (path.startsWith("video")) {
                name = "https://test.com/test.mp4"
            } else {
                hasApp = false
                name = "https://test.com"
            }
        }
        val intent = Intent(Intent.ACTION_WEB_SEARCH)
        intent.data = Uri.parse(name)
        val viewApps = withExtraApps(intent, null)
        val openIntent = Intent(Intent.ACTION_VIEW)
        openIntent.data = Uri.parse(name)
        val withExtraApps = withExtraApps(openIntent, viewApps)
        val sendIntent = Intent(Intent.ACTION_SEND)
        sendIntent.data = Uri.parse(name)
        val withSend = withExtraApps(sendIntent, withExtraApps)
        val textIntent = Intent(Intent.ACTION_SEND)
        textIntent.type = "text/plain"
        textIntent.putExtra(Intent.EXTRA_TEXT, name)
        val withText = withExtraApps(textIntent, withSend)
        val searchIntent = Intent(Intent.ACTION_WEB_SEARCH)
        searchIntent.type = path
        val withSearch = withExtraApps(searchIntent, withText)
        val typedViewIntent = Intent(Intent.ACTION_VIEW)
        typedViewIntent.type = path
        val withTypedView = withExtraApps(typedViewIntent, withSearch)
        val typedSendIntent = Intent(Intent.ACTION_SEND)
        typedSendIntent.type = path
        var items = withExtraApps(
            viewIntent(Intent.ACTION_SEND, name, path), withExtraApps(
                viewIntent(Intent.ACTION_VIEW, name, path),
                withExtraApps(viewIntent(Intent.ACTION_WEB_SEARCH, name, path), withExtraApps(typedSendIntent, withTypedView)),
            ),
        )
        if (!pathEmpty && hasApp) {
            items = withExtraApps(
                viewIntent(Intent.ACTION_SEND, "https://test.com", "*/*"), withExtraApps(
                    viewIntent(Intent.ACTION_VIEW, "https://test.com", "*/*"),
                    withExtraApps(viewIntent(Intent.ACTION_WEB_SEARCH, "https://test.com", "*/*"), items),
                ),
            )
        }
        if (!items.isNullOrEmpty()) {
            try {
                Collections.sort<ChildItem?>(items, SortApp())
            } catch (e: Exception) {
                AppLog.skipped("DialogSetDown.findApps", e)
            }
        }
        val pm = appContext?.packageManager
        return items.orEmpty().filterIsInstance<ChildItem>().map { item ->
            val icon = if (!isActive || pm == null) null else try {
                ImageUtil.drawableToBitmap(MainApp.dp48, item.resolveInfo?.loadIcon(pm))
            } catch (_: Exception) {
                null
            }
            item to icon
        }
    }

    interface SetDownListener {
        fun onPick(label: String?, packageName: String?, className: String?)
    }

    private class SortApp : Comparator<ChildItem?> {
        override fun compare(first: ChildItem?, second: ChildItem?): Int {
            if (first == null) {
                return if (second == null) 0 else 1
            }
            if (second == null) {
                return -1
            }
            val nameOrder = TextFormat.compareStringsIgnoreCase(first.name, second.name, false)
            if (nameOrder != 0) {
                return nameOrder
            }
            val pathOrder = TextFormat.compareStringsIgnoreCase(first.path, second.path, false)
            return if (pathOrder != 0) pathOrder else TextFormat.compareStringsIgnoreCase(first.subText, second.subText, false)
        }
    }

    /** Adds the exported activities (other than this app and one download manager) that can handle [intent] to [list] (old code). */
    fun withExtraApps(intent: Intent, list: MutableList<ChildItem?>?): MutableList<ChildItem?>? {
        var list = list
        val activity = hostActivity
        if (activity == null || loadJob?.isCancelled == true) {
            return list
        }
        try {
            val packageManager = activity.packageManager
            val listQueryIntentActivities =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) packageManager.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(0L)
                ) else packageManager.queryIntentActivities(intent, 0)
            for (resolveInfo in listQueryIntentActivities) {
                var found = true
                if (loadJob?.isCancelled == true) {
                    return list
                }
                val activityInfo: ActivityInfo? = if (resolveInfo != null) resolveInfo.activityInfo else null
                if (resolveInfo != null && activityInfo != null && activityInfo.exported) {
                    val packageName = activityInfo.packageName
                    if (!packageName.isNullOrEmpty() && packageName != "ch.opumlabs.opumbrowser") {
                        val name = resolveInfo.activityInfo.name
                        val charSequenceLoadLabel: CharSequence? = if (!name.isNullOrEmpty() && (name != "com.logiclooper.idm.activities.MainActivity")) resolveInfo.loadLabel(
                            packageManager
                        ) else null
                        if (!name.isNullOrEmpty() && (name != "com.logiclooper.idm.activities.MainActivity") && charSequenceLoadLabel != null) {
                            val newName = charSequenceLoadLabel.toString()
                            if (!newName.isNullOrEmpty()) {
                                val folderNames: Array<String?> = folders
                                if (list != null) {
                                    val it = list.iterator()
                                    while (true) {
                                        if (!it.hasNext()) {
                                            val childItem = ChildItem()
                                            childItem.resolveInfo = resolveInfo
                                            childItem.path = packageName
                                            childItem.name = newName
                                            childItem.subText = name
                                            list.add(childItem)
                                            if (!chooserMode) {
                                                break
                                            }
                                            if (packageName.isNullOrEmpty()) {
                                                found = false
                                                break
                                            }
                                            var index = 0
                                            while (true) {
                                                if (index >= 4) {
                                                    found = false
                                                    break
                                                }
                                                if (packageName == folderNames[index]) {
                                                    break
                                                }
                                                index++
                                            }
                                            if (!found) {
                                                break
                                            }
                                            chooserMode = false
                                            list.add(Companion.customTabItem(resolveInfo, packageName))
                                            break
                                        }
                                        val childItem = it.next()
                                        if (childItem != null && name == childItem.subText) {
                                            break
                                        }
                                    }
                                } else {
                                    val apps: ArrayList<ChildItem?> = ArrayList()
                                    try {
                                        val childItem = ChildItem()
                                        childItem.resolveInfo = resolveInfo
                                        childItem.path = packageName
                                        childItem.name = newName
                                        childItem.subText = name
                                        apps.add(childItem)
                                        if (chooserMode) {
                                            if (packageName.isNullOrEmpty()) {
                                                found = false
                                                break
                                            }
                                            var index = 0
                                            while (true) {
                                                if (index >= 4) {
                                                    found = false
                                                    break
                                                }
                                                if (packageName == folderNames[index]) {
                                                    break
                                                }
                                                index++
                                            }
                                            if (found) {
                                                chooserMode = false
                                                apps.add(Companion.customTabItem(resolveInfo, packageName))
                                            }
                                        }
                                        list = apps
                                    } catch (_: Exception) {
                                        return apps
                                    }
                                }
                            } else {
                                continue
                            }
                        }
                    }
                }
            }
            return list
            return list
        } catch (_: Exception) {
            return list
        }
    }

    override fun dismiss() {
        loadJob?.cancel()
        hostActivity = null
        appContext = null
        downListener = null
        fileUrl = null
        mimeType = null
        super.dismiss()
    }

    companion object {
        val folders: Array<String?> = arrayOf<String?>(
            "com.android.chrome",
            "com.chrome.beta",
            "com.chrome.dev",
            "com.google.android.apps.chrome"
        )

        @JvmStatic
        fun customTabItem(resolveInfo: ResolveInfo?, packageName: String?): ChildItem {
            val childItem = ChildItem()
            childItem.resolveInfo = resolveInfo
            childItem.path = "isCustomTab:" + packageName
            childItem.name = "Chrome Custom Tab"
            childItem.subText = null
            return childItem
        }

        @JvmStatic
        fun viewIntent(action: String?, input: String?, mimeType: String?): Intent {
            val intent = Intent(action)
            intent.setDataAndType(Uri.parse(input), mimeType)
            return intent
        }
    }
}
