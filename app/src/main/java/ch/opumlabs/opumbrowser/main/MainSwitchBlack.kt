package ch.opumlabs.opumbrowser.main

import android.os.Bundle
import ch.opumlabs.opumbrowser.pref.store.TtsSettings

class MainSwitchBlack : MainActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        ownBackHandling = true
        super.onCreate(savedInstanceState)
        val stringExtra = getIntent().getStringExtra("EXTRA_PATH")
        try {
            val intent = AppIntents.browserIntent(this)
            if (!stringExtra.isNullOrEmpty()) {
                intent.putExtra("EXTRA_PATH", stringExtra)
                if (TtsSettings.appKeypad.value && stringExtra == "short_new_tab") {
                    intent.putExtra("EXTRA_KEYPAD", true)
                }
            }
            startActivity(intent)
        } catch (e: Exception) {
            AppLog.skipped("MainSwitchBlack.onCreate", e)
        }
        finish()
    }
}
