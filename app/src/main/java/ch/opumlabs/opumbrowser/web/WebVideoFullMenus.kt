package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.ScreenUtil.setOverlayDark
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.web.WebVideoFull

internal fun WebVideoFull.clearMenuHidePendingTask() {
    menuHidePending = false
}

internal fun WebVideoFull.hideTopIfZoomMenu() {
    if (zoomMenu != null) {
        hideTopLater()
    }
}

internal fun WebVideoFull.hideTopIfSpeedMenuTask() {
    if (speedMenu != null) {
        hideTopLater()
    }
}

internal fun WebVideoFull.dismissAudioDialog() {
    val dialogSeekAudio = audioDialog ?: return
    dialogSeekAudio.dismiss()
    audioDialog = null
    dialogOpen = false
    setOverlayDark(ownerActivity, false)
}

internal fun WebVideoFull.dismissSpeedMenu() {
    if (speedMenu != null) {
        ownerActivity?.popupMenu = null
        hideMenuLater()
        speedMenu?.dismissNow()
        speedMenu = null
    }
    controlsPanel?.setAutoHide(true)
}

internal fun WebVideoFull.dismissRotationMenu() {
    if (rotationMenu != null) {
        ownerActivity?.popupMenu = null
        hideMenuLater()
        rotationMenu?.dismissNow()
        rotationMenu = null
    }
    controlsPanel?.setAutoHide(true)
}

internal fun WebVideoFull.dismissZoomMenu() {
    if (zoomMenu != null) {
        ownerActivity?.popupMenu = null
        hideMenuLater()
        zoomMenu?.dismissNow()
        zoomMenu = null
    }
    controlsPanel?.setAutoHide(true)
}

internal fun WebVideoFull.hideMenuLater() {
    val viewGroup = container ?: return
    menuHidePending = true
    viewGroup.postDelayed({ clearMenuHidePendingTask() }, 800L)
}
