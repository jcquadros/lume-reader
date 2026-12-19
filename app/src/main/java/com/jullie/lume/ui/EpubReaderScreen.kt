package com.jullie.lume.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.jullie.lume.data.Epub
import com.jullie.lume.data.EpubInfo
import com.jullie.lume.data.Library
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

private const val HOST = "appassets.androidplatform.net"
private const val BASE = "https://$HOST/book/"

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpubReaderScreen(bookId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val book = remember { Library.get(bookId) }
    if (book == null) { LaunchedEffect(Unit) { onBack() }; return }
    val settings by Library.settings.collectAsState()
    val theme = settings.theme
    val bg = Color(theme.bg)
    val fg = Color(theme.fg)
    val accent = Color(theme.accent)

    var info by remember { mutableStateOf<EpubInfo?>(null) }
    var failed by remember { mutableStateOf(false) }
    var chapter by remember { mutableIntStateOf(book.chapter) }
    var frac by remember { mutableFloatStateOf(book.chapterFrac) }
    var page by remember { mutableIntStateOf(0) }
    var pages by remember { mutableIntStateOf(1) }
    var uiVisible by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    // posição a restaurar ao carregar o próximo capítulo
    val pending = remember { floatArrayOf(book.chapterFrac) }
    val pendingAnchor = remember { arrayOfNulls<String>(1) }

    val readerJs = remember { context.assets.open("reader/reader.js").bufferedReader().use { it.readText() } }

    LaunchedEffect(bookId) {
        info = withContext(Dispatchers.IO) {
            runCatching {
                val dir = Library.bookDir(bookId)
                if (!dir.exists() || dir.list().isNullOrEmpty()) {
                    context.contentResolver.openInputStream(Uri.parse(book.uri))!!.use { Epub.extract(it, dir) }
                }
                Epub.parse(dir).takeIf { it.spine.isNotEmpty() }
            }.getOrNull()
        }
        if (info == null) failed = true
        Library.update(bookId) { it.copy(lastOpened = System.currentTimeMillis()) }
    }

    val spine = info?.spine ?: emptyList()
    val curSpine by rememberUpdatedState(spine)
    val overall = if (spine.isEmpty()) 0f else ((chapter + frac) / spine.size).coerceIn(0f, 1f)

    fun persist() {
        val sz = curSpine.size
        if (sz == 0) return
        val c = chapter; val f = frac
        Library.update(bookId) {
            it.copy(chapter = c, chapterFrac = f, progress = ((c + f) / sz).coerceIn(0f, 1f), lastOpened = System.currentTimeMillis())
        }
    }

    val webView = remember {
        WebView(context).apply {
            this.settings.javaScriptEnabled = true
            this.settings.allowFileAccess = false
            this.settings.allowContentAccess = false
            this.settings.textZoom = 100
            this.settings.setSupportZoom(false)
            this.settings.builtInZoomControls = false
            this.settings.displayZoomControls = false
            this.settings.loadWithOverviewMode = false
            this.settings.useWideViewPort = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(theme.bg.toInt())
        }
    }

    fun load(index: Int, restore: Float, anchor: String? = null) {
        val sp = curSpine
        if (sp.isEmpty()) return
        val i = index.coerceIn(0, sp.size - 1)
        chapter = i
        pending[0] = restore
        pendingAnchor[0] = anchor
        loading = true
        webView.loadUrl(BASE + sp[i].split('/').joinToString("/") { Uri.encode(it) })
    }

    val main = remember { Handler(Looper.getMainLooper()) }
    val bridge = remember {
        object {
            @JavascriptInterface fun onProgress(f: Double, p: Int, n: Int) = main.post {
                frac = f.toFloat().coerceIn(0f, 1f); page = p; pages = n; persist()
            }
            @JavascriptInterface fun next() = main.post {
                if (chapter < curSpine.size - 1) load(chapter + 1, 0f)
            }
            @JavascriptInterface fun prev() = main.post {
                if (chapter > 0) load(chapter - 1, 1f)
            }
            @JavascriptInterface fun toggleUi() = main.post { uiVisible = !uiVisible }
        }
    }

    val currentSettings by rememberUpdatedState(settings)
    DisposableEffect(webView) {
        val dir = Library.bookDir(bookId)
        val loader = WebViewAssetLoader.Builder()
            .setDomain(HOST)
            .addPathHandler("/book/", WebViewAssetLoader.InternalStoragePathHandler(context, dir))
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
        webView.addJavascriptInterface(bridge, "Android")
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                if (u.host == HOST) {
                    val path = u.path?.removePrefix("/book/") ?: return false
                    val idx = curSpine.indexOf(path)
                    if (idx >= 0) {
                        val frag = u.fragment
                        if (idx == chapter && frag != null) {
                            view.evaluateJavascript("Lume.goAnchor(${JSONObject.quote(frag)})", null)
                        } else load(idx, 0f, frag)
                        return true
                    }
                    return false
                }
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, u)) }
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                view.setBackgroundColor(currentSettings.theme.bg.toInt())
            }

            override fun onPageFinished(view: WebView, url: String?) {
                val restore = pending[0]
                val anchor = pendingAnchor[0]
                pendingAnchor[0] = null
                view.evaluateJavascript(readerJs, null)
                view.evaluateJavascript("Lume.apply(${currentSettings.toCssJson()}, $restore)", null)
                if (anchor != null) view.evaluateJavascript("setTimeout(function(){Lume.goAnchor(${JSONObject.quote(anchor)})},350)", null)
                view.postDelayed({ loading = false }, 120)
            }
        }
        onDispose {
            persist()
            webView.stopLoading()
            webView.destroy()
        }
    }

    // primeiro carregamento
    LaunchedEffect(info) {
        if (info != null) load(chapter, frac)
    }
    // mudanças de aparência ao vivo
    LaunchedEffect(settings) {
        webView.setBackgroundColor(settings.theme.bg.toInt())
        webView.evaluateJavascript("window.Lume && Lume.apply(${settings.toCssJson()})", null)
    }

    ReaderWindowEffects(settings, uiVisible || showSettings || showToc, theme.dark)

    BackHandler {
        when {
            showSettings -> showSettings = false
            showToc -> showToc = false
            else -> onBack()
        }
    }

    val chapterTitle = remember(info, chapter) {
        val inf = info ?: return@remember ""
        val cur = inf.spine.getOrNull(chapter) ?: return@remember ""
        inf.toc.firstOrNull { it.href.substringBefore('#') == cur }?.title
            ?: inf.toc.lastOrNull { inf.spine.indexOf(it.href.substringBefore('#')) in 0..chapter }?.title
            ?: "Capítulo ${chapter + 1}"
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        if (failed) {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Não consegui abrir este EPUB.", color = fg, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("O arquivo pode estar corrompido, protegido por DRM ou ter sido movido.", color = fg.copy(alpha = 0.7f))
            }
        } else {
            AndroidView(
                factory = { webView },
                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)
            )
            if (loading) Box(Modifier.fillMaxSize().background(bg)) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = accent)
            }
        }

        // rodapé discreto
        if (!uiVisible && spine.isNotEmpty()) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                Text(chapterTitle, color = fg.copy(alpha = 0.45f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                val left = if (settings.paged && pages > 1) "${page + 1}/$pages · " else ""
                Text("$left${(overall * 100).toInt()}%", color = fg.copy(alpha = 0.45f), fontSize = 11.sp)
            }
        }

        // barra superior
        AnimatedVisibility(uiVisible, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }, modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier.fillMaxWidth().background(bg.copy(alpha = 0.97f)).statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Voltar", tint = fg) }
                Column(Modifier.weight(1f)) {
                    Text(book.title, color = fg, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(chapterTitle, color = fg.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { showToc = true }) { Icon(Icons.AutoMirrored.Rounded.List, "Sumário", tint = fg) }
                IconButton(onClick = { showSettings = true }) { Icon(Icons.Rounded.TextFields, "Aparência", tint = fg) }
            }
        }

        // barra inferior
        AnimatedVisibility(uiVisible, enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }, modifier = Modifier.align(Alignment.BottomCenter)) {
            var drag by remember { mutableStateOf<Float?>(null) }
            Column(Modifier.fillMaxWidth().background(bg.copy(alpha = 0.97f)).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = chapter > 0, onClick = { load(chapter - 1, 0f) }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Capítulo anterior", tint = fg.copy(alpha = if (chapter > 0) 1f else 0.3f))
                    }
                    Slider(
                        value = drag ?: overall,
                        onValueChange = { drag = it },
                        onValueChangeFinished = {
                            val v = drag ?: return@Slider
                            drag = null
                            val pos = v * spine.size
                            val c = pos.toInt().coerceIn(0, (spine.size - 1).coerceAtLeast(0))
                            load(c, (pos - c).coerceIn(0f, 1f))
                        },
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = fg.copy(alpha = 0.15f)),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(enabled = chapter < spine.size - 1, onClick = { load(chapter + 1, 0f) }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Próximo capítulo", tint = fg.copy(alpha = if (chapter < spine.size - 1) 1f else 0.3f))
                    }
                }
                Text(
                    "Capítulo ${chapter + 1} de ${spine.size} · ${((drag ?: overall) * 100).toInt()}% do livro",
                    color = fg.copy(alpha = 0.6f), fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }

    if (showSettings) ReaderSettingsSheet(settings, isPdf = false, onChange = { Library.updateSettings(it) }, onDismiss = { showSettings = false })

    if (showToc) {
        val inf = info
        ModalBottomSheet(onDismissRequest = { showToc = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)) {
            Text("Sumário", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            val items = inf?.toc?.takeIf { it.isNotEmpty() }
                ?: spine.mapIndexed { i, s -> com.jullie.lume.data.TocItem("Seção ${i + 1}", s, 0) }
            val curIdx = items.indexOfLast { spine.indexOf(it.href.substringBefore('#')) in 0..chapter }.coerceAtLeast(0)
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = (curIdx - 3).coerceAtLeast(0))
            LazyColumn(state = listState, modifier = Modifier.navigationBarsPadding()) {
                itemsIndexed(items) { i, t ->
                    val current = i == curIdx
                    Text(
                        t.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                        color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().clickable {
                            showToc = false
                            val file = t.href.substringBefore('#')
                            val frag = t.href.substringAfter('#', "").ifEmpty { null }
                            val idx = spine.indexOf(file)
                            if (idx >= 0) load(idx, 0f, frag)
                        }.padding(start = (24 + t.depth * 16).dp, end = 24.dp, top = 12.dp, bottom = 12.dp)
                    )
                }
            }
        }
    }
}

