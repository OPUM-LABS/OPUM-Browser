package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.web.START_URL
import ch.opumlabs.opumbrowser.web.VideoSource
import android.app.Activity
import android.content.Intent
import android.webkit.WebView
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.main.FileNames.isImagePath
import ch.opumlabs.opumbrowser.main.MainUtil.EvaluateJavascriptTask
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.WebData.lacksAlgorithmicDark
import ch.opumlabs.opumbrowser.main.WebData.needsDesktopMode
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.web.WebNestView
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.String
import kotlin.code
import kotlin.plus
import kotlin.times
import kotlin.toString
import ch.opumlabs.opumbrowser.web.isDesktopAgent

object PageScripts {
    /** Element picker: switch between one and several elements. */
    @JvmStatic
    fun areaMultiJs(multi: Boolean): String = JsAssets.fill("area_multi", "multi" to multiFlag(multi))

    private fun multiFlag(multi: Boolean) = if (multi) "true;" else "false;"

    /** Element picker: move the mark to the parent of the focused element. */
    @JvmStatic
    fun areaUpScript(): String = JsAssets.text("area_up")

    @JvmStatic
    fun googleLensJs(lensMode: Int): String = getGoogleLens(lensMode)

    @JvmStatic
    fun snsJs1(index: Int): String = getSnsJs1(index)

    @JvmStatic
    fun snsJs2(index: Int): String = getSnsJs2(index)

    @JvmStatic
    fun nativeDialogJs(message: String?): StringBuilder? {
        if (message.isNullOrEmpty()) {
            return null
        }
        return StringBuilder("var gtb=document.querySelector('$TRANS_FRAME');if(gtb){var gte=$TRANS_DOC.querySelector(\"[id*='")
            .append(message).append("']\");if(gte){gte.click();}}")
    }

    @JvmStatic
    fun evalConfirmJs(webView: WebView?, message: String?) {
        val sb = nativeDialogJs(message) ?: return
        sb.insert(0, "(function(){")
        sb.append("})();")
        evalJs(webView, sb.toString(), false)
    }

    @JvmStatic
    fun snsUrl(index: Int): String = getSnsUrl(index)

    @JvmStatic
    fun evalLongPressJs(webView: WebView?, js: String?) {
        if (webView == null || js.isNullOrEmpty()) return
        val sbG = nativeDialogJs("confirm") ?: return
        val script = sbG.toString()
        if (script.isNullOrEmpty()) {
            return
        }
        val sb = StringBuilder()
        sb.append("changeLang('")
        sb.append(js)
        sb.append("');")
        sb.append(script)
        sb.insert(0, "(function(){")
        sb.append("})();")
        evalJs(webView, sb.toString(), true)
    }

    @JvmStatic
    fun evalJs(webView: WebView?, pendingJs: String?, now: Boolean) {
        if (BrowserSettings.enableJs.value) {
            evalJsNow(webView, pendingJs, now)
        }
    }

    /** The meta tag removed from pages loaded through the site fix (siteFixMode 2). */
    const val CSP_META = "meta[http-equiv='x-pjax-csp-version']"

    /** The Google translate element's frame, its document, and the language frame translate.js marks. */
    private const val TRANS_FRAME = "iframe[id=\":0.container\"]"
    private const val TRANS_DOC = "gtb.contentDocument.documentElement"
    private const val TRANS_LANG_FRAME = "iframe[id='sbtr_lang']"

    @JvmStatic
    fun getContent(mainActivity: android.app.Activity?, type: Int, multiple: Boolean, requestCode: Int): Boolean {
        val mimeType: String?
        if (mainActivity == null) {
            return false
        }
        if (type == 4) {
            mimeType = "image/*"
        } else if (type == 5) {
            mimeType = "video/*"
        } else if (type == 6) {
            mimeType = "audio/*"
        } else {
            mimeType = if (type == 7) "text/*" else null
        }
        try {
            val intent = Intent("android.provider.action.PICK_IMAGES")
            if (!mimeType.isNullOrEmpty()) {
                intent.type = mimeType
            }
            if (multiple) {
                intent.putExtra("android.provider.extra.PICK_IMAGES_MAX", 100)
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            (mainActivity as? ActivityHost)?.launchExternalForResult(intent, requestCode)
            return true
        } catch (_: Exception) {
            return false
        }
    }

    @JvmStatic
    fun checkTransClassJs(webView: WebView?) {
        if (webView == null) {
            return
        }
        evalJs(
            webView,
            "(function(){var tag='onTransClass';var val=0;var gtb=document.querySelector('$TRANS_FRAME');if(gtb){val=gtb.className;}android.onJsResult(tag,val);})();",
            true
        )
    }

    @JvmStatic
    fun evalJsNow(webView: WebView?, pendingJs: String?, now: Boolean) {
        if (webView == null || pendingJs == null) {
            return
        }
        if (!now) {
            webView.evaluateJavascript(pendingJs, null)
            return
        }
        val mainWebDestroy: MainWebDestroy? = if ((webView is WebNestView)) webView.webDestroy else null
        if ((webView is WebNestView) && mainWebDestroy != null) {
            mainWebDestroy.busyChecked = true
        }
        webView.post(EvaluateJavascriptTask(webView, pendingJs))
    }

    /**
     * Google page translation: loads the translate element (assets/js/translate.js). [bannerClass]: the class prefix
     * of Google's banner divs found on this page (langPrefix; "-" or empty when none), hidden too when longer than 2.
     */
    @JvmStatic
    fun translateLoadJs(bannerClass: String?): String = JsAssets.fill(
        "translate",
        "hideClass" to if (bannerClass != null && bannerClass.length > 2) "div[class*=\"$bannerClass\"]," else ""
    )

    @JvmStatic
    fun injectTransJs(webView: WebView?) {
        if (webView == null) {
            return
        }
        evalJs(
            webView,
            "(function(){var tag='onTransList';var val=null;if(setLangId(document,window)){var gtb=document.querySelector(\"$TRANS_LANG_FRAME\");if(gtb){val=$TRANS_DOC.innerHTML;}}android.onJsResult(tag,val);})();",
            true
        )
    }

    @JvmStatic
    fun checkTransJs(webView: WebView?, tag: String?) {
        if (webView == null || tag.isNullOrEmpty()) {
            return
        }
        evalJs(
            webView,
            "(function(){var tag='$tag';var val=0;var gtb=document.querySelector('$TRANS_FRAME');if(gtb){val=2;}else if(document.getElementById('sb_trs_style')){val=1;}android.onJsResult(tag,val);})();",
            true
        )
    }

    /** Read aloud: setSelRange(element, start, end) marks the words being spoken. */
    @JvmStatic
    fun ttsMarkJs(): String = JsAssets.text("tts_mark")

    /** Google page translation: reports the prompt and finished language of the translate frame. */
    @JvmStatic
    fun translateWatchJs(): String = JsAssets.text("translate_watch")

    /** Google page translation, not loaded yet: [translateLoadJs] then [translateWatchJs]. */
    @JvmStatic
    fun translateJs(bannerClass: String?): String = translateLoadJs(bannerClass) + translateWatchJs()

    @JvmStatic
    fun injectVideoObserver(webView: WebView?, sb: StringBuilder, withAudio: Boolean) {
        if (webView != null) {
            sb.append("(function(){")
            if (withAudio) {
                sb.append("if(window.sb_vi1){window.sb_vi1.disconnect();window.sb_vi1=null;}")
                sb.append("if(window.sb_vi2){window.sb_vi2.disconnect();window.sb_vi2=null;}")
            }
            sb.append("if(myVd(document,window))return;").append("if(!document.body||window.sb_vi1||window.sb_vi2)return;").append("window.sb_vi1=new MutationObserver(e=>{for(var i=0;i<e.length;i++){").append("var tgt=e[i].target;if(myVd(tgt,window)){")
            evalJs(
                webView,
                sb.append("if(window.sb_vi1){window.sb_vi1.disconnect();window.sb_vi1=null;}").append("break;}if(tgt.tagName=='BODY')break;}}),").append("window.sb_vi1.observe(document.body,{childList:!0,subtree:!0});})();").toString(),
                true
            )
        }
    }

    @JvmStatic
    fun injectWindowOpenJs(webView: WebView?, exitedVideoType: VideoSource, videoUrl: String?, inject: Boolean) {
        var sb: StringBuilder?
        val openScript: String?
        if (webView != null) {
            var darkStyle: String? = null
            if (exitedVideoType != VideoSource.YOUTUBE) {
                sb = null
            } else {
                if (inject) {
                    openScript =
                        "if(window.sb_win_open){window.sb_win_open.disconnect();window.sb_win_open=null;}"
                } else {
                    openScript = if (ZtwoSettings.addPage.value || (ZtwoSettings.tabOpen.value and 2) == 2) youTubeNewTabJs() else null
                }
                if (openScript.isNullOrEmpty()) {
                    sb = null
                } else {
                    sb = StringBuilder().append(openScript)
                }
            }
            if (lacksAlgorithmicDark() && AppState.darkWeb) {
                val host = hostOf(videoUrl, true)
                val darkWeb = !inject
                if (if (!lacksAlgorithmicDark()) !(host.isNullOrEmpty() || !needsDesktopMode(
                        videoUrl,
                        host
                    )) else (START_URL != videoUrl)
                ) {
                    darkStyle = SiteDarkStyles.forPage(videoUrl, host, darkWeb, true)
                }
                if (!darkStyle.isNullOrEmpty()) {
                    if (sb == null) {
                        sb = StringBuilder()
                    }
                    sb.append(darkStyle)
                }
            }
            if (sb == null) {
                return
            }
            sb.insert(0, "(function(){")
            sb.append("})();")
            evalJs(webView, sb.toString(), true)
        }
    }

    @JvmStatic
    fun appendAmpJs(sb: StringBuilder?): StringBuilder = (sb ?: StringBuilder()).append(JsAssets.text("amp"))

    @JvmStatic
    fun evalPageJs(webNestView: WebNestView?, url: String?, pageHost: String?) {
        if (webNestView == null) {
            return
        }
        val sb = viewportJs(null, webNestView, url, pageHost)
        sb.insert(0, "(function(){")
        sb.append("})();")
        evalJs(webNestView, sb.toString(), true)
    }

    @JvmStatic
    fun youTubeAutoplayJs(webView: WebView?) {
        if (webView != null) {
            var sb =
                if (ZtwoSettings.youUnmute.value) StringBuilder().append("var el1=document.querySelector(\"button[class*='ytp-unmute']\");if(el1){el1.click();}") else null
            if (!ZtwoSettings.autoPlay.value) {
                if (sb == null) {
                    sb = StringBuilder()
                }
                sb.append("var el2=document.querySelector(\"video\");if(el2){el2.pause();}")
            }
            if (sb == null) {
                return
            }
            sb.insert(0, "(function(){")
            sb.append("})();")
            evalJs(webView, sb.toString(), true)
        }
    }

    @JvmStatic
    fun findMediaJs(backPlaySrc: String?): StringBuilder {
        val sb = StringBuilder()
        if (backPlaySrc.isNullOrEmpty()) {
            sb.append("var ele=null;")
        } else {
            sb.append("var ele=document.querySelector(\"video[src*='").append(backPlaySrc).append("']\");if(!ele){ele=document.querySelector(\"source[src*='").append(backPlaySrc)
            sb.append("']\");if(ele){ele=ele.parentNode;}else{ele=document.querySelector(\"audio[src*='").append(backPlaySrc).append("']\");}if(!ele){")
        }
        sb.append("var eles=document.querySelectorAll(\"video,audio\");if(eles&&(eles.length>0)){if(eles.length==1){ele=eles[0];}else{for(var i=0;i<eles.length;i++){if(!eles[i].paused&&eles[i].duration){ele=eles[i];break;}}if(!ele){ele=eles[0];}}}if(!ele){eles=document.querySelectorAll(\"source[type*='video'],source[type*='audio']\");if(eles&&(eles.length>0)){if(eles.length==1){ele=eles[0].parentNode;}else{for(var i=0;i<eles.length;i++){if(!eles[i].parentNode.paused&&eles[i].parentNode.duration){ele=eles[i].parentNode;break;}}if(!ele){ele=eles[0].parentNode;}}}}")
        if (!backPlaySrc.isNullOrEmpty()) {
            sb.append("if(ele){function myVideoPlaying(evt){var src=null;var ele=evt.target||evt.srcElement;if(ele){src=ele.src;}android.onVideoPaused(src,false);}function myVideoPaused(evt){var src=null;var ele=evt.target||evt.srcElement;if(ele){src=ele.src;}android.onVideoPaused(src,true);}ele.addEventListener(\"playing\",myVideoPlaying);ele.addEventListener(\"pause\",myVideoPaused);}}}")
        }
        return sb
    }

    @JvmStatic
    fun hideDivsByClass(webView: WebView?, className: String?) {
        if (webView == null || className.isNullOrEmpty()) {
            return
        }
        val sb = StringBuilder()
        sb.append("var clns=document.querySelectorAll('div[class^=\"")
        sb.append(className)
        sb.append("\"]');if(clns&&(clns.length>0)){for(var i=0;i<clns.length;i++){clns[i].style.display='none';}}")
        sb.insert(0, "(function(){")
        sb.append("})();")
        evalJs(webView, sb.toString(), true)
    }

    /**
     * Inlined search used by [.b5]: looks for `pattern` in `str` starting at index 7 and
     * ending before `iMin`. If the first character matched as upper case, the rest may match either case.
     */
    internal fun b5Find(text: String?, pattern: String?, endLimit: Int): Boolean {
        if (text == null) {
            return false
        }
        val len = text.length
        if (len == 0 || 7 >= len) {
            return false
        }
        val end = if (endLimit >= len) len - 1 else endLimit
        if (pattern == null) {
            return false
        }
        val plen = pattern.length
        if (plen == 0) {
            return false
        }
        val p0 = pattern[0]
        val p0Upper = (p0.code - 32).toChar()
        val limit = end - plen + 2
        var pos = 7
        while (pos < limit) {
            var upper = false
            if (text[pos] != p0) {
                while (true) {
                    pos++
                    if (pos >= limit) {
                        break
                    }
                    val c = text[pos]
                    if (c == p0) {
                        break
                    }
                    if (c == p0Upper) {
                        upper = true
                        break
                    }
                }
            }
            if (pos >= limit) {
                return false
            }
            val stop = pos + plen
            var idx = pos + 1
            var k = 1
            if (upper) {
                while (idx < stop) {
                    val s = text[idx]
                    val pc = pattern[k]
                    if (s != pc && s != (pc.code - 32).toChar()) {
                        break
                    }
                    idx++
                    k++
                }
            } else {
                while (idx < stop && text[idx] == pattern[k]) {
                    idx++
                    k++
                }
            }
            if (idx == stop) {
                return true
            }
            pos++
        }
        return false
    }

    private fun getGoogleLens(i: Int): String = when (i) {
        1 -> "com.google.android.apps.search.lens.LensShareEntryPointActivity"
        else -> "com.google.android.googlequicksearchbox"
    }

    internal fun getSearchImage(i: Int): String = when (i) {
        1 -> "https://www.bing.com/images/search?view=detailv2&iss=sbi&form=SBIHMP&sbisrc=UrlPaste&idpbck=1&selectedindex=0&vt=2&sim=11&q=imgurl:%s&id=%s&mediaurl=%s"
        2 -> "https://yandex.ru/images/search?rpt=imageview&url="
        else -> "https://lens.google.com/uploadbyurl?url="
    }

    private fun getSnsJs1(i: Int): String = when (i) {
        2 -> "(function(){var ele=document.querySelector(\"input[name='tweet']\");if(ele){ele.value='"
        else -> "(function(){var ele=document.querySelector(\"input[type='text']\");if(ele){ele.value='"
    }

    private fun getSnsJs2(i: Int): String = when (i) {
        2 -> "var __cfRLUnblockHandlers=1;var ele=document.querySelector(\"input[type='submit']\");if(ele){ele.onclick='';ele.click();}"
        else -> "var __cfRLUnblockHandlers=1;var ele=document.querySelector(\"button[type='submit']\");if(ele){ele.onclick='';ele.click();}"
    }

    private fun getSnsUrl(i: Int): String = when (i) {
        1 -> "https://indown.io"
        2 -> "https://twittervideodownloader.com"
        else -> "https://snapsave.app"
    }

    @JvmStatic
    fun viewportJs(
        sb: StringBuilder?,
        webNestView: WebNestView,
        pageUrl: String?,
        pageHost: String?
    ): StringBuilder {
        var sb = sb
        if (sb == null) {
            sb = StringBuilder()
        }
        if (START_URL != pageUrl) {
            if (isImagePath(pageUrl)) {
                sb.append("var evp=document.querySelector(\"meta[name=viewport]\");if(evp){evp.setAttribute('content','width=device-width,minimum-scale=0.1');}")
                return sb
            }
            if (webNestView.isDesktopAgent()) {
                // desktop mode: the page's own viewport goes (zoom allowed), so it is laid out at the WebView's 980 px
                // and fits the screen; a site's own wider width (Wikipedia: 1120) would not fit, the WebView only
                // zooms out to 980 at load (tried 2026-12-01)
                sb.append("var evp=document.querySelector(\"meta[name=viewport]\");if(evp){evp.setAttribute('content','user-scalable=yes');}")
                return sb
            }
            if (ZtwoSettings.webScale.value != 0) {
                sb.append("var evp=document.querySelector(\"meta[name=viewport]\");if(evp){var vwcnt=evp.content;if(!vwcnt||(vwcnt.includes('user-scalable=no')||vwcnt.includes('user-scalable=0')||vwcnt.includes('maximum-scale=1'))){")
                // namu.wiki starts slightly zoomed in (before 2026-12-01 its line was overwritten at once by the 1.0 line)
                val startZoom = if (!pageHost.isNullOrEmpty() && pageHost.endsWith("namu.wiki")) "1.1" else "1.0"
                sb.append("evp.setAttribute('content','width=device-width,initial-scale=").append(startZoom)
                    .append(",minimum-scale=1.0,maximum-scale=5.0,user-scalable=yes');")
                // the engine takes the new limits over with the page's next layout, and a page that stands still has
                // none: it could not be zoomed (2026-12-12). An invisible dot, there for a moment, brings one about.
                sb.append("var zmNudge=function(){if(!document.body)return;var d=document.createElement('div');")
                    .append("d.style.cssText='position:absolute;width:1px;height:1px;visibility:hidden;pointer-events:none';")
                    .append("document.body.appendChild(d);setTimeout(function(){d.remove();},60);};")
                    .append("if(document.readyState==='complete')zmNudge();else window.addEventListener('load',zmNudge,{once:true});}}")
                return sb
            }
        }
        return sb
    }

    /** YouTube: drops the ad entries from player responses. */
    @JvmStatic
    fun youTubeNoAdsJs(): String = JsAssets.text("youtube_no_ads")

    /** YouTube: video links open in a new tab. */
    @JvmStatic
    fun youTubeNewTabJs(): String = JsAssets.text("youtube_new_tab")

    /** Removes full-page iframe overlays; with checkOver 1 only once, else also on every later change. */
    @JvmStatic
    fun injectOverlayJs(webView: WebView?) {
        val watch = if (TtsSettings.checkOver.value == 1) "(function(){myOvr1(document);})();" else JsAssets.text("overlay_watch")
        evalJs(webView, JsAssets.text("overlay") + watch, true)
    }

    @JvmStatic
    fun injectPhVideoJs(webNestView: WebNestView?, downVideo: String?, host: String?) {
        if (downVideo.isNullOrEmpty() || host.isNullOrEmpty() || !downVideo.startsWith("http")) {
            return
        }
        if (!host.endsWith("pornhub.com")) {
            val sb = StringBuilder()
            sb.append("var ele=document.querySelector(\"video[src*='")
            sb.append(downVideo)
            sb.append("']\");if(!ele){ele=document.querySelector(\"source[src*='")
            sb.append(downVideo)
            sb.append("']\");if(ele){ele=ele.parentNode;}}if(ele){android.onPstDet('")
            sb.append(downVideo)
            sb.append("',ele.poster,null);}")
            sb.insert(0, "(function(){")
            sb.append("})();")
            evalJs(webNestView, sb.toString(), true)
            return
        }
        val length = downVideo.length
        var videoName: String? = null
        if (length != 0) {
            var mp4Index = downVideo.lastIndexOf(".mp4")
            if (mp4Index == -1) {
                mp4Index = downVideo.lastIndexOf(".webm")
            }
            val nameEnd = if (mp4Index > 0 && mp4Index <= length) downVideo.lastIndexOf(
                    '/',
                    mp4Index - 1
                ) else 0
            val nameStart = if (mp4Index > 0 && mp4Index <= length && nameEnd > 0 && nameEnd < mp4Index) downVideo.lastIndexOf(
                    '/',
                    nameEnd - 1
                ) else 0
            val index = if (mp4Index > 0 && mp4Index <= length && nameEnd > 0 && nameEnd < mp4Index && nameStart >= 0) (nameStart + 1) else 0
            if (mp4Index > 0 && mp4Index <= length && nameEnd > 0 && nameEnd < mp4Index && nameStart >= 0 && index < nameEnd) {
                videoName = downVideo.substring(index, nameEnd)
            }
        }
        if (videoName.isNullOrEmpty()) {
            return
        }
        val sb = StringBuilder()
        sb.append("var ele=document.querySelector(\"img[src*='")
        sb.append(videoName)
        sb.append("'],img[data-src*='")
        sb.append(videoName)
        sb.append("']\");if(ele){var par=ele.parentNode;if(par){android.onPhPstDet('")
        sb.append(videoName).append("',ele.src,par.innerHTML);}else{android.onPstDet('").append(videoName).append("',ele.src,null);}}")
        sb.insert(0, "(function(){")
        sb.append("})();")
        evalJs(webNestView, sb.toString(), true)
    }

    /** Element picker: the touch handlers, with the toolbar variant when [areaToolbarOn]. */
    @JvmStatic
    fun areaScriptJs(areaToolbarOn: Boolean): String = JsAssets.fill(
        "area",
        "multi" to multiFlag(ReadSettings.areaMulti.value),
        "toolbar" to if (areaToolbarOn) JsAssets.text("area_toolbar") else ""
    )
}
