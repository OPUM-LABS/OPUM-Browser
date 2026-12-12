package ch.opumlabs.opumbrowser.start

import androidx.compose.foundation.gestures.animateScrollBy
import android.graphics.Bitmap
import android.webkit.URLUtil
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.data.DataNews
import ch.opumlabs.opumbrowser.glide.ImageCache
import ch.opumlabs.opumbrowser.glide.ThumbLoader
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainItem
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ViewItemListener
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.quick.GlassPictureDrawable
import ch.opumlabs.opumbrowser.quick.QuickItem
import ch.opumlabs.opumbrowser.quick.NewsSource
import ch.opumlabs.opumbrowser.quick.RssFeedsDialog
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.view.MyProgressBar
import ch.opumlabs.opumbrowser.web.ReadHtml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * The news page (2026-12-03, start page rewrite, same look as the old one): a newspaper masthead with the tabs, then
 * one paper card per article. On a picture with the glass look the page lies on the blurred picture.
 */
@Composable
fun NewsPage(model: StartPageModel, news: StartNews, actions: StartActions, style: StartStyle) {
    val view = LocalView.current
    val glass = remember(view) { GlassPictureDrawable(view) }
    val density = LocalDensity.current
    val bottomBars = with(density) { (if (BrowserSettings.fixBot.value) 0 else ScreenUtil.bottomInsetTotal()).toDp() }
    val state = rememberLazyListState()
    LaunchedEffect(news.tab) { state.scrollToItem(0) }
    LaunchedEffect(state) { androidx.compose.runtime.snapshotFlow { state.canScrollForward }.collect { model.atEnd = !it } }
    LaunchedEffect(state) { model.stickScrolls.collect { state.dispatchRawDelta(it.toFloat()) } }
    LaunchedEffect(state) {
        model.pageScrolls.collect { up ->
            if (up) {
                state.animateScrollToItem(0)
            } else {
                state.animateScrollBy(state.layoutInfo.viewportSize.height * 0.9f)
            }
        }
    }
    // the browser's up button shows once the page is well down
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex >= 3 }.collect { far ->
            model.farDown = far
            actions.scrolled()
        }
    }
    LaunchedEffect(state) { snapshotFlow { state.canScrollBackward }.collect { model.atTop = !it } }
    // the translation starts at the first article in view
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex }.collect { index ->
            news.firstShown = news.articles.getOrNull((index - 1).coerceAtLeast(0))?.newsIndex ?: 0
        }
    }
    val backdrop = style.picture && style.glass
    val version = news.version
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize()
            .then(if (backdrop) Modifier.drawBehind { drawIntoCanvas { glass.dark = style.dark; glass.setBounds(0, 0, size.width.toInt(), size.height.toInt()); glass.draw(it.nativeCanvas) } } else Modifier),
        contentPadding = PaddingValues(start = 8.dp, top = 40.dp, end = 8.dp),
    ) {
        item(key = "\u0000mast") {
            Masthead(news, style.dark, onBack = { model.closeNews() }, onSettings = actions::openNewsSettings)
        }
        if (news.notice != 0) {
            item(key = "\u0000notice") { Notice(news, style) }
        }
        for (article in news.articles) {
            item(key = "${article.newsIndex}\u0000${article.path}") {
                ArticleCard(article, style.dark, version, news, actions)
            }
        }
        item(key = "\u0000foot") { Spacer(Modifier.height(bottomBars)) }
    }
}

/** The masthead: back arrow, serif title, date, double rule and the tabs as pills. */
@Composable
private fun Masthead(news: StartNews, dark: Boolean, onBack: () -> Unit, onSettings: () -> Unit) {
    val ink = if (dark) Color(0xFFF2EFE8) else Color(0xFF1A1A1A)
    val muted = ink.copy(alpha = 0.6f)
    val context = LocalContext.current
    val date = remember {
        android.text.format.DateUtils.formatDateTime(
            context, System.currentTimeMillis(),
            android.text.format.DateUtils.FORMAT_SHOW_WEEKDAY or android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_YEAR,
        )
    }
    val press = if (dark) Color(0xFF3F3F3F) else Color(0xFFE0E0E0)
    Column(Modifier.fillMaxWidth().height(164.dp).padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Sym.ArrowBack, stringResource(R.string.navigate_up), tint = ink)
            }
            Text(
                stringResource(R.string.news_title),
                style = TextStyle(color = ink, fontSize = 30.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            IconButton(
                onClick = onSettings,
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.iconButtonColors(contentColor = press),
            ) {
                Image(
                    painterResource(if (dark) R.drawable.outline_settings_dark_24 else R.drawable.outline_settings_black_24),
                    stringResource(R.string.setting), Modifier.alpha(0.7f),
                )
            }
        }
        Text(
            date.uppercase(),
            style = TextStyle(color = muted, fontSize = 11.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
            modifier = Modifier.padding(start = 8.dp, top = 2.dp),
        )
        // the newspaper's double rule
        Canvas(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 10.dp).height(6.dp)) {
            drawRect(ink, Offset(0f, 0f), Size(size.width, 2.dp.toPx()))
            drawRect(ink, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
        }
        Tabs(news, ink, dark)
    }
}

@Composable
private fun Tabs(news: StartNews, ink: Color, dark: Boolean) {
    val context = LocalContext.current
    val tabs = news.tabs
    LazyRow(
        Modifier.fillMaxWidth().padding(top = 12.dp).height(40.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(tabs.size) { index ->
            val (key, label) = tabs[index]
            val on = key == news.tab
            Box(
                Modifier.height(34.dp).clip(RoundedCornerShape(17.dp))
                    .then(if (on) Modifier.background(ink) else Modifier.border(1.dp, ink.copy(alpha = 0.35f), RoundedCornerShape(17.dp)))
                    .clickable { news.show(key) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = TextStyle(
                        color = if (on) (if (dark) Color(0xFF1A1A1A) else Color(0xFFF8F5EE)) else ink,
                        fontSize = 14.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    maxLines = 1,
                )
            }
        }
        item {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(17.dp)).border(1.dp, ink.copy(alpha = 0.35f), RoundedCornerShape(17.dp))
                    .clickable { RssFeedsDialog(context) { news.feedsChanged() } },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Sym.Add, stringResource(R.string.rss_feeds), tint = ink, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** "News loading…" (with the loader's bar), "No news", or a feeds notice. */
@Composable
private fun Notice(news: StartNews, style: StartStyle) {
    val top = news.tab == StartNews.TAB_TOP
    val text = if (style.dark) Color(MainConst.TEXT_LIGHT) else Color.Black
    // the top stories' notice lies on a card on a picture, the feeds' notice on the page
    val card = if (!top || !style.picture) Color.Transparent else if (style.dark) Color.Black else Color.White
    val bar = top && news.loading && !NewsSource.isCustomNewsUrl()
    Box(
        Modifier.fillMaxWidth().heightIn(min = 160.dp).clip(RoundedCornerShape(12.dp)).background(card),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(news.notice),
                style = TextStyle(color = text, fontSize = 16.sp, textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
            if (bar) {
                val progress = news.progress
                AndroidView(
                    factory = { MyProgressBar(it).also { b -> b.setHeader(true) } },
                    update = { it.progress = progress.toFloat() },
                    modifier = Modifier.padding(start = 72.dp, top = 32.dp, end = 72.dp).fillMaxWidth().height(2.dp),
                )
            }
        }
    }
}

/** One article on its own paper card: source and age, serif headline, the lead picture, the "translated" badge. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArticleCard(item: QuickItem, dark: Boolean, version: Int, news: StartNews, actions: StartActions) {
    val ink = if (dark) Color(0xFFF2EFE8) else Color(0xFF1A1A1A)
    val muted = ink.copy(alpha = 0.62f)
    val sheet = if (dark) Color(0xFF1D1C1A) else Color(0xFFF8F5EE)
    val edge = if (dark) Color(0x24FFFFFF) else Color(0x14000000)
    val translated = ZtwoSettings.newsTitle.value && item.transState == 2 && !item.transTitle.isNullOrEmpty()
    val title = (if (translated) item.transTitle else item.label).orEmpty()
    val source = (if (translated && !item.sourceName.isNullOrEmpty()) item.sourceName else item.summary).orEmpty()
    val age = remember(item.sourceHtml) { newsAge(item.sourceHtml) }
    Box(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 12.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(sheet)
                .border(1.dp, edge, RoundedCornerShape(14.dp))
                .combinedClickable(onClick = { actions.openArticle(item) }, onLongClick = { actions.articleMenu(item, true) })
                .padding(start = 14.dp, top = 10.dp, end = 4.dp, bottom = 14.dp),
        ) {
            Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                val icon = cachedPicture(item.thumbUrl, version)
                if (icon != null) {
                    Image(icon.asImageBitmap(), null, Modifier.size(16.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                } else {
                    Image(painterResource(if (dark) R.drawable.outline_public_dark_web_24 else R.drawable.outline_public_black_24), null, Modifier.size(16.dp))
                }
                Text(
                    source.uppercase(),
                    style = TextStyle(color = muted, fontSize = 11.sp, letterSpacing = 0.9.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp).widthIn(max = 190.dp),
                )
                if (age.isNotEmpty()) Text("  ·  $age", style = TextStyle(color = muted, fontSize = 11.sp), maxLines = 1)
                Box(Modifier.weight(1f))
                IconButton(
                    onClick = { actions.articleMenu(item, false) },
                    modifier = Modifier.size(32.dp),
                    colors = IconButtonDefaults.iconButtonColors(contentColor = if (dark) Color(0xFF3F3F3F) else Color(0xFFE0E0E0)),
                ) {
                    Image(
                        painterResource(if (dark) R.drawable.outline_more_vert_dark_20 else R.drawable.outline_more_vert_black_20),
                        stringResource(R.string.more_options), Modifier.size(18.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 10.dp), verticalAlignment = Alignment.Top) {
                Text(
                    title,
                    style = TextStyle(color = ink, fontSize = 18.sp, lineHeight = 24.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                )
                LeadPicture(item, dark, version, news)
            }
            if (translated) {
                Image(
                    painterResource(if (dark) R.drawable.trans_logo_short_trans_white else R.drawable.trans_logo_short_trans_color), null,
                    Modifier.align(Alignment.End).padding(top = 8.dp, end = 10.dp).width(122.dp).height(16.dp),
                )
            }
        }
    }
}

/** The article's lead picture: a wide one fits, others fill; none yet: the news logo (looked up the first time). */
@Composable
private fun LeadPicture(item: QuickItem, dark: Boolean, version: Int, news: StartNews) {
    LaunchedEffect(item.path) { if (findLeadImage(item)) news.changed() }
    val picture = cachedPicture(item.imageUrl, version)
    Box(Modifier.size(104.dp, 76.dp).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
        if (picture != null) {
            val wide = picture.width > picture.height * 2
            Image(picture.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = if (wide) ContentScale.Fit else ContentScale.Crop)
        } else {
            val logo = if (NewsSource.isCustomNewsUrl()) (if (dark) R.drawable.outline_newspaper_dark_24 else R.drawable.outline_newspaper_black_24) else R.drawable.google_news
            Image(painterResource(logo), null)
        }
    }
}

/** The picture at [url] from the cache, loaded the first time; [version] reads it again. */
@Composable
private fun cachedPicture(url: String?, version: Int): Bitmap? {
    var bitmap by remember(url, version) { mutableStateOf(ImageCache.get(ImageCache.key(2, url))) }
    LaunchedEffect(url) {
        if (bitmap != null || url.isNullOrEmpty()) return@LaunchedEffect
        val request = MainItem.ViewItem()
        request.itemType = 7
        request.url = url
        request.cacheType = 2
        ThumbLoader.loadAlone(request, object : ViewItemListener {
            override fun onComplete(item: MainItem.ViewItem?, view: android.view.View?, loaded: Bitmap?) {
                if (loaded != null && !loaded.isRecycled) bitmap = loaded
            }
        })
    }
    return bitmap
}

/**
 * Looks up the lead picture of an article without one: the loader's copy first, else (once per article) the
 * article's page. True when [item] has a picture address now.
 */
private suspend fun findLeadImage(item: QuickItem): Boolean {
    if (!item.imageUrl.isNullOrEmpty()) return false
    val app = ThumbLoader.appContext ?: return false
    val loaded = DataNews.instance(app).items?.getOrNull(item.newsIndex)?.takeIf { it.path == item.path }?.imageUrl
    if (!loaded.isNullOrEmpty()) {
        item.imageUrl = loaded
        return true
    }
    val path = item.path
    if (path.isNullOrEmpty() || path.startsWith("https://news.google.com/rss/articles/") || item.isChecked) return false
    item.isChecked = true
    val image = withContext(Dispatchers.IO) { leadImageOf(app, path) } ?: return false
    item.imageUrl = image
    DataNews.instance(app).items?.getOrNull(item.newsIndex)?.takeIf { it.path == path }?.let { it.imageUrl = image }
    return true
}

/** The lead picture of the page at [url] (following a script redirect once), as the old news list read it. */
private fun leadImageOf(context: android.content.Context, url: String): String? {
    val agent = WebData.defaultUserAgent(context)
    fun fetch(address: String?): Document? {
        if (!URLUtil.isNetworkUrl(address) || address == null) return null
        return try { Jsoup.connect(address).referrer(address).userAgent(agent).get() } catch (_: Exception) { null } catch (_: LinkageError) { null } catch (_: OutOfMemoryError) { null }
    }
    val page = fetch(url) ?: return null
    ReadHtml.mainImage(page, true)?.takeIf { it.isNotEmpty() }?.let { return it }
    val redirect = try {
        val code = page.selectFirst("script")?.html().orEmpty()
        val at = code.indexOf("location.href='http")
        val end = if (at != -1) code.indexOf('\'', at + 20) else -1
        if (at != -1 && end != -1) code.substring(at + 15, end).takeIf { it != page.location() } else null
    } catch (e: Exception) {
        AppLog.skipped("NewsPage.leadImageOf", e)
        null
    }
    return ReadHtml.mainImage(fetch(redirect) ?: return null, true)?.takeIf { it.isNotEmpty() }
}

private val newsDateFormat = java.text.SimpleDateFormat("yyyy.MM.dd HH:mm:ss", java.util.Locale.US)

/** "2 hours ago" for a news date ("yyyy.MM.dd HH:mm:ss") of the last week; other texts as they are. */
internal fun newsAge(date: String?): String {
    if (date.isNullOrEmpty()) return ""
    val time = try { synchronized(newsDateFormat) { newsDateFormat.parse(date)?.time } } catch (_: Exception) { null } ?: return date
    val now = System.currentTimeMillis()
    if (time > now + 60_000L || now - time > 7L * 86_400_000L) return date
    return android.text.format.DateUtils.getRelativeTimeSpanString(time, now, android.text.format.DateUtils.MINUTE_IN_MILLIS).toString()
}
