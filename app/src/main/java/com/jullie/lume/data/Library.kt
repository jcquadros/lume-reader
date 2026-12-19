package com.jullie.lume.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

object Library {
    private lateinit var app: Context
    private val _books = MutableStateFlow<List<Book>>(emptyList())
    val books: StateFlow<List<Book>> = _books
    private val _collections = MutableStateFlow<List<String>>(emptyList())
    val collections: StateFlow<List<String>> = _collections
    private val _settings = MutableStateFlow(ReaderSettings())
    val settings: StateFlow<ReaderSettings> = _settings

    private val libFile get() = File(app.filesDir, "library.json")
    fun bookDir(id: String) = File(app.filesDir, "books/$id")
    private val coverDir get() = File(app.filesDir, "covers").apply { mkdirs() }

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        load()
        loadSettings()
    }

    private fun load() {
        runCatching {
            if (!libFile.exists()) return
            val o = JSONObject(libFile.readText())
            val arr = o.optJSONArray("books") ?: JSONArray()
            _books.value = (0 until arr.length()).map { Book.fromJson(arr.getJSONObject(it)) }
            val cols = o.optJSONArray("collections") ?: JSONArray()
            _collections.value = (0 until cols.length()).map { cols.getString(it) }
        }
    }

    @Synchronized
    private fun save() {
        val o = JSONObject()
        o.put("books", JSONArray().apply { _books.value.forEach { put(it.toJson()) } })
        o.put("collections", JSONArray(_collections.value))
        val tmp = File(app.filesDir, "library.json.tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(libFile)
    }

    fun get(id: String): Book? = _books.value.firstOrNull { it.id == id }

    fun update(id: String, f: (Book) -> Book) {
        _books.value = _books.value.map { if (it.id == id) f(it) else it }
        save()
    }

    fun remove(id: String) {
        _books.value = _books.value.filterNot { it.id == id }
        bookDir(id).deleteRecursively()
        File(coverDir, "$id.png").delete()
        File(coverDir, "$id.jpg").delete()
        save()
    }

    fun addCollection(name: String) {
        val n = name.trim()
        if (n.isEmpty() || _collections.value.contains(n)) return
        _collections.value = _collections.value + n
        save()
    }

    fun renameCollection(old: String, new: String) {
        val n = new.trim()
        if (n.isEmpty() || _collections.value.contains(n)) return
        _collections.value = _collections.value.map { if (it == old) n else it }
        _books.value = _books.value.map { b -> b.copy(collections = b.collections.map { if (it == old) n else it }) }
        save()
    }

    fun deleteCollection(name: String) {
        _collections.value = _collections.value - name
        _books.value = _books.value.map { it.copy(collections = it.collections - name) }
        save()
    }

    // ---------- configurações ----------
    private fun loadSettings() {
        val sp = app.getSharedPreferences("reader", Context.MODE_PRIVATE)
        _settings.value = ReaderSettings(
            theme = runCatching { ReaderTheme.valueOf(sp.getString("theme", "PAPER")!!) }.getOrDefault(ReaderTheme.PAPER),
            font = runCatching { ReaderFont.valueOf(sp.getString("font", "LITERATA")!!) }.getOrDefault(ReaderFont.LITERATA),
            fontSize = sp.getInt("fontSize", 105),
            lineHeight = sp.getFloat("lineHeight", 1.6f),
            margin = sp.getInt("margin", 24),
            justify = sp.getBoolean("justify", true),
            paged = sp.getBoolean("paged", true),
            brightness = sp.getFloat("brightness", -1f),
            keepScreenOn = sp.getBoolean("keepScreenOn", true),
            pdfColor = runCatching { PdfColorMode.valueOf(sp.getString("pdfColor", "NORMAL")!!) }.getOrDefault(PdfColorMode.NORMAL),
            pdfPaged = sp.getBoolean("pdfPaged", false),
        )
    }

    fun updateSettings(f: (ReaderSettings) -> ReaderSettings) {
        val s = f(_settings.value)
        _settings.value = s
        app.getSharedPreferences("reader", Context.MODE_PRIVATE).edit()
            .putString("theme", s.theme.name).putString("font", s.font.name)
            .putInt("fontSize", s.fontSize).putFloat("lineHeight", s.lineHeight)
            .putInt("margin", s.margin).putBoolean("justify", s.justify)
            .putBoolean("paged", s.paged).putFloat("brightness", s.brightness)
            .putBoolean("keepScreenOn", s.keepScreenOn).putString("pdfColor", s.pdfColor.name)
            .putBoolean("pdfPaged", s.pdfPaged)
            .apply()
    }

    // ---------- importação ----------
    private fun displayName(uri: Uri): String {
        runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0) ?: ""
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "arquivo"
    }

    private fun typeOf(name: String, mime: String?): BookType? {
        val n = name.lowercase()
        return when {
            n.endsWith(".epub") || mime == "application/epub+zip" -> BookType.EPUB
            n.endsWith(".pdf") || mime == "application/pdf" -> BookType.PDF
            else -> null
        }
    }

    private fun prettyTitle(fileName: String): String =
        fileName.substringBeforeLast('.').replace('_', ' ').replace(Regex("\\s+"), " ").trim()

    /** Lista arquivos suportados dentro de uma pasta (recursivo). */
    suspend fun scanTree(tree: Uri): List<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            app.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val out = ArrayList<Uri>()
        fun walk(d: DocumentFile, depth: Int) {
            if (depth > 8) return
            for (f in d.listFiles()) {
                if (f.isDirectory) walk(f, depth + 1)
                else if (typeOf(f.name ?: "", f.type) != null) out.add(f.uri)
            }
        }
        DocumentFile.fromTreeUri(app, tree)?.let { walk(it, 0) }
        out
    }

    /** Importa um arquivo. Retorna o livro (ou o existente, se já estava na biblioteca). */
    suspend fun import(uri: Uri, persist: Boolean = true): Book? = withContext(Dispatchers.IO) {
        val key = uri.toString()
        _books.value.firstOrNull { it.uri == key }?.let { return@withContext it }
        if (persist) runCatching {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val name = displayName(uri)
        val type = typeOf(name, app.contentResolver.getType(uri)) ?: return@withContext null
        val id = UUID.randomUUID().toString()
        val book = runCatching {
            when (type) {
                BookType.EPUB -> importEpub(id, uri, name)
                BookType.PDF -> importPdf(id, uri, name)
            }
        }.getOrNull() ?: return@withContext null
        _books.value = listOf(book) + _books.value
        save()
        book
    }

    private fun importEpub(id: String, uri: Uri, name: String): Book {
        val dir = bookDir(id)
        app.contentResolver.openInputStream(uri)!!.use { Epub.extract(it, dir) }
        val info = Epub.parse(dir)
        var cover: String? = null
        info.coverPath?.let { cp ->
            val src = File(dir, cp)
            val bmp = decodeSampled(src, 600)
            if (bmp != null) {
                val out = File(coverDir, "$id.jpg")
                out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                cover = out.path
            }
        }
        return Book(
            id = id,
            title = info.title.ifBlank { prettyTitle(name) },
            author = info.author,
            type = BookType.EPUB,
            uri = uri.toString(),
            fileName = name,
            coverPath = cover,
            opfPath = info.opfPath,
        )
    }

    private fun importPdf(id: String, uri: Uri, name: String): Book {
        var pages = 0
        var cover: String? = null
        app.contentResolver.openFileDescriptor(uri, "r")!!.use { pfd ->
            PdfRenderer(pfd).use { r ->
                pages = r.pageCount
                if (pages > 0) r.openPage(0).use { page ->
                    val w = 600
                    val h = (w.toFloat() * page.height / page.width).toInt().coerceIn(1, 2400)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val out = File(coverDir, "$id.jpg")
                    out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                    cover = out.path
                }
            }
        }
        return Book(
            id = id,
            title = prettyTitle(name),
            author = "",
            type = BookType.PDF,
            uri = uri.toString(),
            fileName = name,
            coverPath = cover,
            totalPages = pages,
        )
    }

    fun decodeSampled(file: File, targetW: Int): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        var s = 1
        while (o.outWidth / (s * 2) >= targetW) s *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = s })
    }.getOrNull()
}
