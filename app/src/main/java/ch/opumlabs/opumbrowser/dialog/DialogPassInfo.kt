package ch.opumlabs.opumbrowser.dialog

import android.app.Activity
import ch.opumlabs.opumbrowser.list.ListKind
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookPass
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * A site password. New ([itemIdParam] = 0, from a page's login form): "Save password?", the site [siteUrlParam], Name [userTextParam] and Password
 * [passTextParam] fields and Save (stores with the page icon in `DbBookPass`). Saved ([itemIdParam] = row id, from the password list):
 * header with the site icon and name, the site / name / password with copy buttons and a show-password toggle; Edit
 * makes name and password editable with Save (updates the row). [PassInfoListener] hears a save (`onFailed`) and the close
 * (`onLoaded`). Saving work is the old code. Compose now (on [ComposeBottomDialog]); same constructor, shows itself.
 */
@Suppress("deprecation")
class DialogPassInfo(
    activity: Activity?,
    itemIdParam: Long,
    siteUrlParam: String?,
    userTextParam: String?,
    passTextParam: String?,
    siteKey: String?,
    passInfoListener: PassInfoListener?,
) : ComposeBottomDialog(activity) {
    var saveIcon: Bitmap? = null
    var saveName: String? = null
    var saveWord: String? = null
    var appContext: Context? = context
    var infoListener: PassInfoListener? = passInfoListener
    var itemId: Long = itemIdParam
    var siteUrl: String? = siteUrlParam
    var userText: String? = userTextParam
    var passText: String? = passTextParam
    var siteKey: String? = siteKey
    var listLoader: MainListLoader? = null
    var saving: Boolean = false
    var doneListener: PassInfoListener? = null

    val mainHandler = Handler(Looper.getMainLooper())

    private var editing by mutableStateOf(itemIdParam == 0L)
    /** A new login for a name already saved with another password: "Update password?" (2026-11-28). */
    var updating by mutableStateOf(false)
    private var user by mutableStateOf(userTextParam ?: "")
    private var pass by mutableStateOf(passTextParam ?: "")
    private var showPass by mutableStateOf(false)
    private var busy by mutableStateOf(false)
    private var iconBmp by mutableStateOf<Bitmap?>(null)

    interface PassInfoListener {
        fun onSaved(name: String?, password: String?)
        fun onDelete(name: String?)
        val icon: Bitmap?
    }

    init {
        if (itemIdParam != 0L) loadIcon()
        setSheet {
            if (itemId != 0L) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 16.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val bmp = iconBmp
                    val mod = Modifier.size(40.dp).clip(CircleShape)
                    if (bmp != null) {
                        Image(bmp.asImageBitmap(), contentDescription = null, modifier = mod)
                    } else {
                        Box(mod.background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                            Icon(painterResource(AppR.drawable.outline_public_black_24), contentDescription = null, modifier = Modifier.size(24.dp))
                        }
                    }
                    Text(
                        siteUrl ?: "", maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(start = 16.dp),
                    )
                    if (!editing) {
                        IconButton(onClick = { editing = true }) {
                            Icon(painterResource(AppR.drawable.outline_edit_black_24), contentDescription = stringResource(AppR.string.edit))
                        }
                    }
                }
            } else {
                Text(
                    stringResource(if (updating) AppR.string.password_update else AppR.string.password_confirm), style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp),
                )
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(AppR.string.site), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(siteUrl ?: "", style = MaterialTheme.typography.bodyLarge)
                    }
                    if (itemId != 0L && !editing) CopyButton { copy("Copied host", siteUrl) }
                }
                Field(stringResource(AppR.string.name), user, { user = it }, password = false) {
                    if (itemId != 0L && !editing) CopyButton { copy("Copied username", userText) }
                }
                Field(stringResource(AppR.string.password), pass, { pass = it }, password = true) {
                    IconButton(onClick = { showPass = !showPass }) {
                        Icon(
                            painterResource(if (showPass) AppR.drawable.outline_visibility_black_24 else AppR.drawable.outline_visibility_off_black_24),
                            contentDescription = stringResource(if (showPass) AppR.string.a11y_hide_password else AppR.string.a11y_show_password),
                        )
                    }
                    if (itemId != 0L && !editing) CopyButton { ch.opumlabs.opumbrowser.main.SecretClip.copyPassword(appContext, passText) }
                }
            }
            if (busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp))
            }
            if (editing) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                    // offered from a page: never ask again for this site
                    if (itemId == 0L && !updating) {
                        TextButton(onClick = { neverForSite() }, enabled = !busy) { Text(stringResource(AppR.string.pass_never)) }
                        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    }
                    TextButton(onClick = { save() }, enabled = !busy) { Text(stringResource(if (updating) AppR.string.pass_update_button else AppR.string.save)) }
                }
            } else {
                Box(Modifier.padding(bottom = 16.dp))
            }
        }
        show()
    }

    private fun neverForSite() {
        PassNever.add(appContext, siteUrl)
        dismiss()
    }

    @Composable
    private fun CopyButton(onClick: () -> Unit) {
        IconButton(onClick = onClick) {
            Icon(painterResource(AppR.drawable.outline_content_copy_black_24), contentDescription = stringResource(android.R.string.copy))
        }
    }

    /** The password field, so the keyboard's Next key in the name field moves there. */
    private val passFocus = androidx.compose.ui.focus.FocusRequester()

    @Composable
    private fun Field(label: String, value: String, onChange: (String) -> Unit, password: Boolean, trailing: @Composable () -> Unit) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = value,
                onValueChange = onChange,
                label = { Text(label) },
                singleLine = true,
                readOnly = !editing,
                visualTransformation = if (password && !showPass) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (password) KeyboardType.Password else KeyboardType.Text,
                    // name: Next goes to the password; password: Done saves
                    imeAction = if (password) ImeAction.Done else ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onDone = { save() }, onNext = { passFocus.requestFocus() }),
                modifier = Modifier.weight(1f).then(if (password) Modifier.focusRequester(passFocus) else Modifier),
            )
            Row(verticalAlignment = Alignment.CenterVertically) { trailing() }
        }
    }

    private fun copy(label: String, siteUrl: String?) {
        MainUtil.copyTextToast(appContext, AppR.string.copied_clipboard, label, siteUrl)
    }

    /** Saved entry: the site icon (cached, or the list loader into a throw-away view). */
    private fun loadIcon() {
        val host = siteUrl
        if (host.isNullOrEmpty()) return
        val item = ChildItem()
        item.listType = ListKind.PASSWORDS
        item.itemType = 11
        item.path = host
        val cached = MainListLoader.cachedIconFor(item)
        if (ImageUtil.isBitmapOk(cached)) {
            iconBmp = cached
            return
        }
        val ctx = appContext ?: return
        val target = View(ctx)
        target.setTag(0)
        val loader = MainListLoader(ctx, false, object : ListLoadListener {
            override fun onFailed(childItem: ChildItem?, view: View?) {}
            override fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?) {
                if (ImageUtil.isBitmapOk(bitmap)) iconBmp = bitmap
            }
        })
        listLoader = loader
        loader.enqueue(item, target)
    }

    private fun save() {
        if (!editing || saving || busy) return
        saving = true
        mainHandler.post { savePass() }
    }

    /** Save: checks name and password, then stores (new) or updates (saved entry) in the background. */
    fun savePass() {
        val listener = infoListener
        if (listener == null) {
            saving = false
            return
        }
        var name: String? = user.trim { it <= ' ' }
        var word: String? = pass.trim { it <= ' ' }
        val icon: Bitmap?
        if (itemId == 0L) {
            icon = listener.icon
        } else {
            name = if (name.isNullOrEmpty()) null else name.replace(",", "")
            word = if (word.isNullOrEmpty()) null else word.replace(",", "")
            icon = null
        }
        if (name.isNullOrEmpty()) {
            showToast(appContext, AppR.string.input_name)
            saving = false
            return
        }
        if (word.isNullOrEmpty()) {
            showToast(appContext, AppR.string.input_password)
            saving = false
            return
        }
        doneListener = infoListener
        saveIcon = icon
        saveName = name
        saveWord = word
        infoListener = null
        busy = true
        setCanceledOnTouchOutside(false)
        runInBackground(Runnable {
            val ctx = appContext
            if (itemId == 0L) {
                DbBookPass.saveItem(ctx, siteUrl, saveIcon, saveName, saveWord, siteKey)
            } else {
                val saveNameNow = saveName
                val saveWordNow = saveWord
                if (ctx != null && itemId > 0 && !saveNameNow.isNullOrEmpty() && !saveWordNow.isNullOrEmpty()) {
                    DbUtil.updateById(
                        DbBookPass.get(ctx).writableDatabase,
                        "DbBookPass_table",
                        android.content.ContentValues().also { cv -> cv.put("_user_val", saveNameNow); cv.put("_pass_val", ch.opumlabs.opumbrowser.db.book.PassCrypt.seal(saveWordNow)) },
                        itemId,
                    )
                }
            }
            mainHandler.post {
                val listener = doneListener
                doneListener = null
                listener?.onSaved(saveName, saveWord)
                saveIcon = null
                saveName = null
                saveWord = null
                saving = false
                busy = false
                if (isShowing) dismiss()
            }
        })
    }

    override fun canCancelFromScrim(): Boolean = !busy

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        val listener = infoListener
        infoListener = null
        listener?.onDelete(siteUrl)
        listLoader?.release()
        listLoader = null
        appContext = null
        super.dismiss()
    }

    companion object {
    }
}
