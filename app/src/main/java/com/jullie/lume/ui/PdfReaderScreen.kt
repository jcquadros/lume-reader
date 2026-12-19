package com.jullie.lume.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jullie.lume.data.Library
import com.jullie.lume.data.PdfColorMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private class PdfDoc(private val pfd: ParcelFileDescriptor) {
    private val renderer = PdfRenderer(pfd)
    val count = renderer.pageCount
    private val mutex = Mutex()
    private var closed = false
    val ratios = FloatArray(count) { 0.707f }
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 5).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val io = Dispatchers.IO.limitedParallelism(1)

    suspend fun measure() = withContext(io) {
        mutex.withLock {
            for (i in 0 until count) {
                if (closed) break
                renderer.openPage(i).use { ratios[i] = it.width.toFloat() / it.height.coerceAtLeast(1) }
            }
        }
    }

    fun cached(i: Int, w: Int): Bitmap? = cache.get("$i@$w")

    suspend fun render(i: Int, w: Int): Bitmap? = withContext(io) {
        cache.get("$i@$w")?.let { return@withContext it }
        mutex.withLock {
            if (closed) return@withLock null
            runCatching {
                renderer.openPage(i).use { p ->
                    val h = (w.toFloat() * p.height / p.width.coerceAtLeast(1)).toInt().coerceIn(1, 8000)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    cache.put("$i@$w", bmp)
                    bmp
                }
            }.getOrNull()
        }
    }

    fun close() {
        CoroutineScope(Dispatchers.IO).launch {
            withContext(NonCancellable) {
                mutex.withLock {
                    closed = true
                    runCatching { renderer.close() }
                    runCatching { pfd.close() }
                    cache.evictAll()
                }
            }
        }
    }

    companion object {
        fun open(ctx: Context, uri: Uri): PdfDoc? = runCatching {
            PdfDoc(ctx.contentResolver.openFileDescriptor(uri, "r")!!)
        }.getOrNull()
    }
}

private fun colorFilterFor(mode: PdfColorMode): ColorFilter? = when (mode) {
    PdfColorMode.NORMAL -> null
    PdfColorMode.SEPIA -> ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        0.97f, 0f, 0f, 0f, 0f,
        0f, 0.91f, 0f, 0f, 0f,
        0f, 0f, 0.78f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )))
    PdfColorMode.DARK -> ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        -0.80f, 0f, 0f, 0f, 232f,
        0f, -0.80f, 0f, 0f, 228f,
        0f, 0f, -0.80f, 0f, 222f,
        0f, 0f, 0f, 1f, 0f,
    )))
}

@OptIn(kotlinx.coroutines.FlowPreview::class)
@Composable
fun PdfReaderScreen(bookId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val book = remember { Library.get(bookId) }
    if (book == null) { LaunchedEffect(Unit) { onBack() }; return }
    val settings by Library.settings.collectAsState()
    val scope = rememberCoroutineScope()

    var doc by remember { mutableStateOf<PdfDoc?>(null) }
    var failed by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var uiVisible by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(bookId) {
        val d = withContext(Dispatchers.IO) { PdfDoc.open(context, Uri.parse(book.uri)) }
        if (d == null) { failed = true; return@LaunchedEffect }
        doc = d
        d.measure()
        ready = true
        Library.update(bookId) { it.copy(lastOpened = System.currentTimeMillis(), totalPages = d.count) }
    }
    DisposableEffect(Unit) { onDispose { doc?.close() } }

    val dark = settings.pdfColor == PdfColorMode.DARK
    val bg = when (settings.pdfColor) {
        PdfColorMode.NORMAL -> Color(0xFFE6E1DB)
        PdfColorMode.SEPIA -> Color(0xFFD9CCB4)
        PdfColorMode.DARK -> Color(0xFF0E0E0F)
    }
    val fg = if (dark) Color(0xFFE6E1DB) else Color(0xFF221C18)
    val barBg = if (dark) Color(0xFF1B1B1D) else Color(0xFFFBF6EF)
    val accent = MaterialTheme.colorScheme.primary
    val cf = remember(settings.pdfColor) { colorFilterFor(settings.pdfColor) }

    ReaderWindowEffects(settings, uiVisible || showSettings, dark)
    BackHandler { if (showSettings) showSettings = false else onBack() }

    val count = doc?.count ?: 0
    val startPage = book.page.coerceIn(0, (book.totalPages - 1).coerceAtLeast(0))
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startPage)
    val pagerState = rememberPagerState(initialPage = startPage) { count }
    var current by remember { mutableStateOf(startPage) }

    // página atual
    LaunchedEffect(settings.pdfPaged, ready) {
        if (!ready) return@LaunchedEffect
        if (settings.pdfPaged) {
            if (pagerState.currentPage != current) pagerState.scrollToPage(current.coerceIn(0, (count - 1).coerceAtLeast(0)))
            snapshotFlow { pagerState.currentPage }.collect { current = it }
        } else {
            if (listState.firstVisibleItemIndex != current) listState.scrollToItem(current.coerceIn(0, (count - 1).coerceAtLeast(0)))
            snapshotFlow {
                val info = listState.layoutInfo
                val mid = info.viewportEndOffset / 2
                info.visibleItemsInfo.firstOrNull { it.offset <= mid && it.offset + it.size > mid }?.index ?: listState.firstVisibleItemIndex
            }.collect { current = it }
        }
    }
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        snapshotFlow { current }.distinctUntilChanged().debounce(400).collect { p ->
            Library.update(bookId) {
                it.copy(page = p, progress = if (count <= 1) 1f else p.toFloat() / (count - 1), lastOpened = System.currentTimeMillis())
            }
        }
    }

    fun jump(p: Int) {
        val t = p.coerceIn(0, (count - 1).coerceAtLeast(0))
        current = t
        scope.launch { if (settings.pdfPaged) pagerState.scrollToPage(t) else listState.scrollToItem(t) }
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        when {
            failed -> Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Não consegui abrir este PDF.", color = fg, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("Ele pode ter sido movido, apagado ou estar protegido por senha. Remova da estante e adicione de novo.", color = fg.copy(alpha = 0.7f))
            }
            !ready -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = accent)
            else -> BoxWithConstraints(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.size >= 2) {
                                    val z = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    scale = (scale * z).coerceIn(1f, 5f)
                                    val maxX = (size.width * (scale - 1f)) / 2f
                                    offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                } else if (scale > 1.01f) {
                                    val pan = event.calculatePan()
                                    val maxX = (size.width * (scale - 1f)) / 2f
                                    offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
                                }
                            } while (event.changes.any { it.pressed })
                            if (scale < 1.02f) { scale = 1f; offsetX = 0f }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { uiVisible = !uiVisible },
                            onDoubleTap = { if (scale > 1.05f) { scale = 1f; offsetX = 0f } else scale = 2.2f }
                        )
                    }
            ) {
                val density = LocalDensity.current
                val widthPx = with(density) { maxWidth.roundToPx() }
                val renderW = (widthPx * 1.3f).toInt().coerceIn(400, 2200)
                val d = doc!!
                val layer = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale; scaleY = scale; translationX = offsetX
                }
                if (settings.pdfPaged) {
                    HorizontalPager(
                        state = pagerState,
                        userScrollEnabled = scale <= 1.01f,
                        beyondViewportPageCount = 1,
                        modifier = layer,
                    ) { i ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            PdfPage(d, i, renderW, cf, dark, Modifier.fillMaxWidth().aspectRatio(d.ratios[i]))
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = layer,
                    ) {
                        items(count, key = { it }) { i ->
                            PdfPage(d, i, renderW, cf, dark, Modifier.fillMaxWidth().aspectRatio(d.ratios[i]))
                        }
                    }
                }
            }
        }

        if (!uiVisible && ready) {
            Text(
                "${current + 1} / $count",
                color = fg.copy(alpha = 0.6f), fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                    .background(bg.copy(alpha = 0.8f), MaterialTheme.shapes.small).padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }

        AnimatedVisibility(uiVisible, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }, modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier.fillMaxWidth().background(barBg.copy(alpha = 0.97f)).statusBarsPadding().padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Voltar", tint = fg) }
                Text(book.title, color = fg, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { showSettings = true }) { Icon(Icons.Rounded.Tune, "Aparência", tint = fg) }
            }
        }
        AnimatedVisibility(uiVisible && count > 0, enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }, modifier = Modifier.align(Alignment.BottomCenter)) {
            var drag by remember { mutableStateOf<Float?>(null) }
            Column(Modifier.fillMaxWidth().background(barBg.copy(alpha = 0.97f)).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                val shown = drag?.let { (it * (count - 1)).toInt() } ?: current
                Text("Página ${shown + 1} de $count", color = fg, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                Slider(
                    value = drag ?: if (count <= 1) 0f else current.toFloat() / (count - 1),
                    onValueChange = { drag = it },
                    onValueChangeFinished = { drag?.let { jump((it * (count - 1)).toInt()) }; drag = null },
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = fg.copy(alpha = 0.15f)),
                )
            }
        }
    }

    if (showSettings) ReaderSettingsSheet(settings, isPdf = true, onChange = { Library.updateSettings(it) }, onDismiss = { showSettings = false })
}

@Composable
private fun PdfPage(d: PdfDoc, i: Int, w: Int, cf: ColorFilter?, dark: Boolean, modifier: Modifier) {
    val bmp by produceState<ImageBitmap?>(d.cached(i, w)?.asImageBitmap(), i, w) {
        if (value == null) value = d.render(i, w)?.asImageBitmap()
    }
    Box(modifier.background(if (dark) Color(0xFF1A1A1A) else Color.White), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b, contentDescription = "Página ${i + 1}", colorFilter = cf, modifier = Modifier.fillMaxSize())
        else CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = Color.Gray)
    }
}
