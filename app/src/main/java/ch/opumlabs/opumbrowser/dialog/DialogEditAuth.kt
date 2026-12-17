package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.components.AppPasswordField
import android.app.Activity
import android.webkit.HttpAuthHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog

/**
 * The HTTP authentication prompt of a page: name and password (with "show password"); Apply checks both are filled and
 * hands them to the WebView's [HttpAuthHandler]; closing the dialog any other way cancels the request. Compose now (on
 * [ComposeBottomDialog]); it shows itself. [siteHost] and [realm] (as WebView reports them) are shown on top, so the user
 * sees which server gets the sign-in.
 */
class DialogEditAuth(
    host: Activity?,
    httpAuthHandler: HttpAuthHandler?,
    siteHost: String? = null,
    realm: String? = null,
) : ComposeBottomDialog(host) {
    private var handler: HttpAuthHandler? = httpAuthHandler
    private var applying = false

    private fun apply(name: String, password: String): Boolean {
        val user = name.trim()
        // a password may start or end with a space: send it as typed
        val pass = password
        if (user.isEmpty()) { MainUtil.showToast(context, R.string.input_name); return false }
        if (pass.isEmpty()) { MainUtil.showToast(context, R.string.input_password); return false }
        handler?.proceed(user, pass)
        handler = null
        dismiss()
        return true
    }

    init {
        setSheet {
            var name by remember { mutableStateOf("") }
            var password by remember { mutableStateOf("") }
            var visible by remember { mutableStateOf(false) }
            val nameFocus = remember { FocusRequester() }
            val passwordFocus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            LaunchedEffect(Unit) {
                try { nameFocus.requestFocus(); keyboard?.show() } catch (e: Exception) { AppLog.skipped("DialogEditAuth.apply", e) }
            }
            // who asks: the host first (the realm is the server's own words, so it only follows in quotes)
            if (!siteHost.isNullOrBlank()) {
                Text(
                    siteHost, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp),
                )
                if (!realm.isNullOrBlank()) {
                    Text(
                        "\u201C" + realm.trim() + "\u201D", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp),
                    )
                }
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it }, singleLine = true,
                label = { Text(stringResource(R.string.name)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = if (siteHost.isNullOrBlank()) 24.dp else 16.dp).focusRequester(nameFocus),
            )
            AppPasswordField(
                value = password, onValueChange = { password = it }, visible = visible,
                label = { Text(stringResource(R.string.password)) },
                trailingIcon = {
                    androidx.compose.material3.IconButton(onClick = { visible = !visible }) {
                        androidx.compose.material3.Icon(
                            androidx.compose.ui.res.painterResource(if (visible) R.drawable.outline_visibility_black_20 else R.drawable.outline_visibility_off_black_20), contentDescription = androidx.compose.ui.res.stringResource(if (visible) R.string.a11y_hide_password else R.string.a11y_show_password),
                            tint = if (visible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                onDone = { if (!applying) { applying = true; apply(name, password); applying = false } },
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp).focusRequester(passwordFocus),
            )
            DialogButtonRow {
                DialogButton(stringResource(R.string.apply), { if (!applying) { applying = true; apply(name, password); applying = false } })
            }
        }
        show()
    }

    override fun dismiss() {
        handler?.cancel()
        handler = null
        super.dismiss()
    }
}
