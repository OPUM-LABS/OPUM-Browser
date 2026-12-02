package ch.opumlabs.opumbrowser.widget

import android.content.Intent
import android.os.IBinder

class WidgetBookServiceDark : WidgetBookServiceBody() {
    override fun onBind(intent: Intent?): IBinder? {
        darkTheme = true
        return super.onBind(intent)
    }

    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory? {
        darkTheme = true
        return super.onGetViewFactory(intent)
    }
}
