package ch.opumlabs.opumbrowser.dialog

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.R as AppR
import android.animation.Animator
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.widget.RelativeLayout
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAgent.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookCmp.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookMemo.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTabOld.Companion.get
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.pref.PrefZtri
import ch.opumlabs.opumbrowser.view.MyWebBody
import kotlin.Boolean
import kotlin.Int
import kotlin.also
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.RoundOutline

internal fun DialogViewRead.setMiniModeNow() {
    setMiniMode(false)
    opening = false
}

internal fun DialogViewRead.miniAnimListener(): Animator.AnimatorListener {
    return object : Animator.AnimatorListener {
        override fun onAnimationCancel(animator: Animator) {
            if (miniWin.miniAnim == null) {
                return
            }
            miniWin.miniAnim = null
            invalidate()
        }

        override fun onAnimationEnd(animator: Animator) {
            if (miniWin.miniAnim == null) {
                return
            }
            MainApp.postToMain(ctx, Runnable { miniAnimEnd() })
        }

        override fun onAnimationRepeat(animator: Animator) {
        }

        override fun onAnimationStart(animator: Animator) {
        }
    }
}

internal fun DialogViewRead.setValAnimMiniNow() {
    miniWin.miniAnimPosted = false
    if (miniWin.miniAnim == null) {
        return
    }
    setValAnimMini(miniWin.miniAnimValue)
}

internal fun DialogViewRead.setPosNow() {
    setPos(true)
}

internal fun DialogViewRead.moveToMiniPos() {
    setX(miniWin.miniX.toFloat())
    setY(miniWin.miniY.toFloat())
}

internal fun DialogViewRead.miniAnimEnd() {
    if (miniWin.miniAnim != null) {
        miniWin.miniAnim = null
        if (alive) {
            if (miniWin.miniMode) {
                setValAnimMini(0.0f)
            } else {
                setValAnimMini(1.0f)
            }
            invalidate()
        }
    }
}

internal fun DialogViewRead.enterMiniModeTask(): Runnable {
    fun enterMiniMode() {
        setMiniMode(true)
    }
    return Runnable {
        buildMiniBar()
        val handler = uiHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post { enterMiniMode() }
    }
}

internal fun DialogViewRead.updatePosTask(): Runnable {
    return Runnable {
        scrollBar?.updatePos(0, 0)
        scrollLocked = false
    }
}

internal fun DialogViewRead.setAnimPos(miniAnimValue: kotlin.Float) {
    var miniX: Int
    var miniY: Int
    if (!alive || miniWin.miniLayoutParams == null) {
        return
    }
    var posX = Math.round((miniWin.maxX - miniWin.minX) * miniAnimValue) + miniWin.minX
    val posY = Math.round((miniWin.maxY - miniWin.minY) * miniAnimValue)
    var minY = miniWin.minY
    val bottomY = posY + minY
    var maxX = miniWin.maxX
    maxX = miniWin.minX
    if (posX > maxX || posX < maxX) {
        posX = maxX
    }
    val maxY = miniWin.maxY
    if (bottomY > maxY) {
        minY = maxY
    } else if (bottomY >= minY) {
        minY = bottomY
    }
    val miniLayoutParams = miniWin.miniLayoutParams ?: return
    miniLayoutParams.width = posX
    miniLayoutParams.height = minY
    setLayoutParams(miniLayoutParams)
    val leftX = ZtriSettings.readLtX.value
    val rightX = ZtriSettings.readRtX.value
    val upY = ZtriSettings.readUpY.value
    val downY = ZtriSettings.readDnY.value
    if (leftX >= 0.0f || rightX >= 0.0f || upY >= 0.0f || downY >= 0.0f) {
        miniX = Math.round((((miniWin.maxX - posX).toFloat()) / (leftX + rightX)) * leftX)
        miniY = Math.round((((miniWin.maxY - minY).toFloat()) / (upY + downY)) * upY)
    } else {
        miniX = (miniWin.maxX - posX) / 2
        miniY = (miniWin.maxY - minY) / 2
    }
    val right = miniX + posX
    val maxXNow = miniWin.maxX
    if (right > maxXNow) {
        miniX = maxXNow - posX
    }
    val bottom = miniY + minY
    val maxYNow = miniWin.maxY
    if (bottom > maxYNow) {
        miniY = maxYNow - minY
    }
    if (miniX < 0) {
        miniX = 0
    }
    if (miniY < 0) {
        miniY = 0
    }
    setX((miniX + miniWin.miniX).toFloat())
    setY((miniY + miniWin.miniY).toFloat())
}

internal fun DialogViewRead.setPos(force: Boolean) {
    val miniX: Int
    val miniY: Int
    val webBody: MyWebBody? = if (miniWin.miniMode && alive) this.webBody else null
    if (miniWin.miniMode && alive && webBody != null) {
        if (force || miniWin.miniAnim == null) {
            val paddingLeft = webBody.paddingLeft
            val paddingTop = webBody.paddingTop
            val width = (webBody.width - paddingLeft) - webBody.paddingRight
            val height = (webBody.height - paddingTop) - webBody.paddingBottom
            if (!force && paddingLeft == miniWin.miniX && paddingTop == miniWin.miniY && width == miniWin.maxX && height == miniWin.maxY) {
                return
            }
            miniWin.miniX = paddingLeft
            miniWin.miniY = paddingTop
            miniWin.maxX = width
            miniWin.maxY = height
            val leftX = ZtriSettings.readLtX.value
            val rightX = ZtriSettings.readRtX.value
            val upY = ZtriSettings.readUpY.value
            val downY = ZtriSettings.readDnY.value
            if (leftX >= 0.0f || rightX >= 0.0f || upY >= 0.0f || downY >= 0.0f) {
                miniX = Math.round((((width - miniWin.minX).toFloat()) / (leftX + rightX)) * leftX)
                miniY = Math.round((((miniWin.maxY - miniWin.minY).toFloat()) / (upY + downY)) * upY)
            } else {
                miniX = (width - miniWin.minX) / 2
                miniY = (height - miniWin.minY) / 2
            }
            moveMini(miniX, miniY)
            if ((leftX).compareTo(ZtriSettings.readLtX.value) == 0 && (rightX).compareTo(ZtriSettings.readRtX.value) == 0 && (upY).compareTo(ZtriSettings.readUpY.value) == 0 && (downY).compareTo(ZtriSettings.readDnY.value) == 0
            ) {
                return
            }
            saveMiniPos()
        }
    }
}

internal fun DialogViewRead.setValAnimMini(miniAnimValue: kotlin.Float) {
    if (alive) {
        if (miniWin.miniLayoutParams == null) {
            miniWin.miniLayoutParams = getLayoutParams() as RelativeLayout.LayoutParams?
        }
        val miniMode = miniWin.miniMode
        val miniAnimating = miniWin.miniAnimating
        var translating = true
        if (miniMode) {
            if (miniAnimating) {
                readListener?.applyColors(statusColor, naviColor, windowColor)
                statusColor = savedStatusColor
                naviColor = savedNaviColor
                windowColor = savedWindowColor
                miniWin.miniLayoutParams?.removeRule(2)
                content?.setVisibility(View.GONE)
                speakBar?.hide(false)
            }
            if ((miniAnimValue).compareTo(0.0f) == 0) {
                miniBar?.setVisibility(View.VISIBLE)
                updateMiniElevation()
                updateMiniShape()
            } else {
                translating = false
            }
        } else {
            if (miniAnimating) {
                readListener?.onClosed()
                miniBar?.setVisibility(View.GONE)
                updateMiniElevation()
                updateMiniShape()
            }
            if ((miniAnimValue).compareTo(1.0f) == 0) {
                val darkUi = AppState.darkUi
                applyWindow(if (darkUi) 0xFF000000.toInt() else -1, darkUi)
                content?.setVisibility(View.VISIBLE)
                if (aloud.speaking) {
                    setIconCurr(false)
                }
            } else {
                translating = false
            }
        }
        miniWin.miniAnimating = false
        if (translating) {
            val miniModeNow = miniWin.miniMode
            val miniLayoutParams = miniWin.miniLayoutParams ?: return
            if (miniModeNow) {
                miniLayoutParams.width = miniWin.minX
                miniLayoutParams.height = miniWin.minY
                setLayoutParams(miniLayoutParams)
                val handler = uiHandler
                if (handler == null) {
                    return
                } else {
                    handler.post { setPosNow() }
                }
            } else {
                miniLayoutParams.width = MATCH_PARENT
                miniLayoutParams.height = MATCH_PARENT
                miniLayoutParams.addRule(RelativeLayout.ABOVE, AppR.id.web_cast_ctrl)
                setLayoutParams(miniLayoutParams)
                val handler = uiHandler
                if (handler == null) {
                    return
                } else {
                    handler.post { moveToMiniPos() }
                }
            }
        } else {
            setAnimPos(miniAnimValue)
        }
        if (translating) {
            miniWin.miniLayoutParams = null
        }
    }
}

internal fun DialogViewRead.buildMiniBar() {
    if (miniBar != null) return
    val mainActivity = activity ?: return
    val frameLayout = ReaderBar(mainActivity)
    frameLayout.setVisibility(View.GONE)
    addView(frameLayout, dpToPx(mainActivity, 160.0f).toInt(), dpToPx(mainActivity, 96.0f).toInt())
    val host: View = this
    val full = ReadBtn(host)
    val close = ReadBtn(host)
    val rew = ReadBtn(host)
    val play = ReadBtn(host)
    val fwd = ReadBtn(host)
    rew.labelRes = AppR.string.seek_rewind
    fwd.labelRes = AppR.string.seek_forward
    frameLayout.content({ readerDark }) { ReaderMiniControls(frameLayout, full, close, rew, play, fwd) }
    miniBar = frameLayout
    fullBtn = full
    closeBtn = close
    rewindBtn = rew
    playBtn = play
    forwardBtn = fwd
    miniWin.minX = Math.round(dpToPx(ctx, 160.0f))
    miniWin.minY = Math.round(dpToPx(ctx, 96.0f))
    applyMiniBarColors()
    updateMiniShape()
    full.setOnClickListener(setMiniModeClick())
    close.setOnClickListener(closeReaderClick())
    rew.setOnClickListener(ttsPrevClick())
    play.setOnClickListener(ttsPauseClick())
    fwd.setOnClickListener(ttsNextClick())
}

internal fun DialogViewRead.applyMiniBarColors() {
    readerDark = AppState.darkUi
    if (!miniWin.miniMode) return
    val frameLayout = miniBar ?: return
    val dark = AppState.darkUi
    frameLayout.setBackgroundColor(if (dark) 0xFF212121.toInt() else -1)
    fullBtn?.setImageResource(if (dark) AppR.drawable.outline_fullscreen_dark_24 else AppR.drawable.outline_fullscreen_black_24)
    closeBtn?.setImageResource(if (dark) AppR.drawable.outline_close_dark_24 else AppR.drawable.outline_close_black_24)
    applyTtsIcons()
    updatePlayIcon()
}

internal fun DialogViewRead.updateMiniShape() {
    if (miniBar != null) {
        if (!miniWin.miniMode) {
            miniWin.miniColor = 0
            miniWin.miniRect = null
            miniWin.miniPaint = null
            return
        }
        if (miniWin.miniRect == null) {
            miniWin.miniRect = RectF()
        }
        val miniColor = if (AppState.darkUi) 0xFFB0B0B0.toInt() else 0xFF000000.toInt()
        if (miniWin.miniColor != miniColor) {
            miniWin.miniColor = miniColor
            val paint = miniWin.miniPaint ?: Paint().also {
                it.setAntiAlias(true)
                it.style = Paint.Style.STROKE
                it.strokeWidth = MainApp.dp1.toFloat()
                miniWin.miniPaint = it
            }
            paint.setColor(miniWin.miniColor)
            invalidate()
        }
    }
}

internal fun DialogViewRead.updateMiniElevation() {
    if (miniBar == null) {
        return
    }
    if (!miniWin.miniMode) {
        setElevation(0.0f)
        setClipToOutline(false)
    } else {
        setElevation(MainApp.dp16.toFloat())
        setOutlineProvider(RoundOutline())
        setClipToOutline(true)
    }
}

internal fun DialogViewRead.moveMini(x: Int, y: Int) {
    var x = x
    var y = y
    if (alive) {
        val dp48Px = MainApp.dp48
        val minX = miniWin.minX
        var leftX = dp48Px - minX
        val minY = miniWin.minY
        var upY = dp48Px - minY
        val right = x + dp48Px
        val maxX = miniWin.maxX
        if (right > maxX) {
            x = maxX - dp48Px
        }
        val bottom = y + dp48Px
        val maxY = miniWin.maxY
        if (bottom > maxY) {
            y = maxY - dp48Px
        }
        if (x >= leftX) {
            leftX = x
        }
        if (y >= upY) {
            upY = y
        }
        ZtriSettings.editLocal { set(ZtriSettings.readLtX, leftX.toFloat()) }
        ZtriSettings.editLocal { set(ZtriSettings.readRtX, (maxX - (minX + leftX)).toFloat()) }
        ZtriSettings.editLocal { set(ZtriSettings.readUpY, upY.toFloat()) }
        ZtriSettings.editLocal { set(ZtriSettings.readDnY, (maxY - (minY + upY)).toFloat()) }
        setX((leftX + miniWin.miniX).toFloat())
        setY((upY + miniWin.miniY).toFloat())
    }
}

internal fun DialogViewRead.saveMiniPos() {
    val context = ctx
    if (context == null) return
    val prefZtri = PrefZtri.get(context)
    prefZtri.putFloat("mReadLtX", ZtriSettings.readLtX.value)
    prefZtri.putFloat("mReadRtX", ZtriSettings.readRtX.value)
    prefZtri.putFloat("mReadUpY", ZtriSettings.readUpY.value)
    prefZtri.putFloat("mReadDnY", ZtriSettings.readDnY.value)
    prefZtri.saveAsync()
}
