package ch.opumlabs.opumbrowser.main

import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.os.Build
import android.view.View
import android.view.View.OnFocusChangeListener
import android.widget.EditText
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import kotlin.Boolean
import kotlin.Exception
import kotlin.plus
import kotlin.times
import ch.opumlabs.opumbrowser.main.ScreenUtil.editTextValue

// Soft keyboard tasks: show, hide, hide later, input method picker and focus changes.

internal class InputMethodsTask(val context: Context?,
                                val view: View?
) : Runnable {
    override fun run() {
        val context = this.context
        MainApp.inputMethods(context)
        if (context == null) return
        val view = this.view ?: return
        MainApp.postToMain(context, ShowKeyboardTask(context, view))
    }
}

internal class ShowKeyboardTask(val context: Context?,
                                val view: View?
) : Runnable {
    override fun run() {
        try {
            MainApp.inputMethods(context)?.showSoftInput(
                view,
                @Suppress("DEPRECATION") // the old flag only below API 37, where it still applies
                if (Build.VERSION.SDK_INT < 37) InputMethodManager.SHOW_IMPLICIT else 0
            )
        } catch (e: Exception) {
            AppLog.skipped("MainUtil.run", e)
        }
    }
}

internal class HideKeyboardLaterTask(val context: Context?,
                                     val view: View?
) : Runnable {
    override fun run() {
        val context = this.context
        MainApp.inputMethods(context)
        if (context == null) return
        val view = this.view ?: return
        MainApp.postToMain(context, HideKeyboardTask(context, view))
    }
}

internal class HideKeyboardTask(val context: Context?,
                                val view: View
) : Runnable {
    override fun run() {
        try {
            MainApp.inputMethods(context)?.hideSoftInputFromWindow(
                view.windowToken,
                @Suppress("DEPRECATION") // the old flag only below API 37, where it still applies
                if (Build.VERSION.SDK_INT < 37) InputMethodManager.HIDE_NOT_ALWAYS else 0
            )
        } catch (e: Exception) {
            AppLog.skipped("MainUtil.run", e)
        }
    }
}

internal class EditTextFocusChange(val editText: EditText) : OnFocusChangeListener {

    internal class CheckValueStep(val editText: EditText?) : Runnable {
        override fun run() {
            val editText = this.editText ?: return
            val fileName = editTextValue(editText, false)
            if (fileName.isNullOrEmpty()) {
                return
            }
            val dotIndex = fileName.lastIndexOf('.')
            if (dotIndex == -1) {
                editText.selectAll()
            } else if ((fileName.length - dotIndex) - 1 > 4) {
                editText.selectAll()
            } else {
                if (dotIndex == 0) {
                    return
                }
                editText.setSelection(0, dotIndex)
            }
        }
    }

    override fun onFocusChange(view: View?, hasFocus: Boolean) {
        if (hasFocus) {
            val editText = this.editText
            editText.postDelayed(CheckValueStep(editText), 100L)
        }
    }
}
