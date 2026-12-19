package com.jullie.lume.data

import org.json.JSONArray
import org.json.JSONObject

enum class BookType { EPUB, PDF }

enum class ReadStatus(val label: String) {
    NONE("Sem status"), WANT("Quero ler"), READING("Lendo"), DONE("Lido")
}

data class Book(
    val id: String,
    val title: String,
    val author: String,
    val type: BookType,
    val uri: String,
    val fileName: String,
    val coverPath: String? = null,
    val opfPath: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val lastOpened: Long = 0L,
    val progress: Float = 0f,
    val status: ReadStatus = ReadStatus.NONE,
    val favorite: Boolean = false,
    val collections: List<String> = emptyList(),
    // posição
    val chapter: Int = 0,
    val chapterFrac: Float = 0f,
    val page: Int = 0,
    val totalPages: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("title", title); put("author", author)
        put("type", type.name); put("uri", uri); put("fileName", fileName)
        put("coverPath", coverPath ?: ""); put("opfPath", opfPath ?: "")
        put("addedAt", addedAt); put("lastOpened", lastOpened)
        put("progress", progress.toDouble()); put("status", status.name)
        put("favorite", favorite)
        put("collections", JSONArray(collections))
        put("chapter", chapter); put("chapterFrac", chapterFrac.toDouble())
        put("page", page); put("totalPages", totalPages)
    }

    companion object {
        fun fromJson(o: JSONObject): Book {
            val cols = o.optJSONArray("collections") ?: JSONArray()
            return Book(
                id = o.getString("id"),
                title = o.optString("title"),
                author = o.optString("author"),
                type = runCatching { BookType.valueOf(o.optString("type")) }.getOrDefault(BookType.PDF),
                uri = o.optString("uri"),
                fileName = o.optString("fileName"),
                coverPath = o.optString("coverPath").ifBlank { null },
                opfPath = o.optString("opfPath").ifBlank { null },
                addedAt = o.optLong("addedAt"),
                lastOpened = o.optLong("lastOpened"),
                progress = o.optDouble("progress", 0.0).toFloat(),
                status = runCatching { ReadStatus.valueOf(o.optString("status")) }.getOrDefault(ReadStatus.NONE),
                favorite = o.optBoolean("favorite"),
                collections = (0 until cols.length()).map { cols.getString(it) },
                chapter = o.optInt("chapter"),
                chapterFrac = o.optDouble("chapterFrac", 0.0).toFloat(),
                page = o.optInt("page"),
                totalPages = o.optInt("totalPages"),
            )
        }
    }
}

enum class ReaderTheme(val label: String, val bg: Long, val fg: Long, val accent: Long, val dark: Boolean) {
    LIGHT("Claro", 0xFFFFFFFF, 0xFF1E1E1E, 0xFFC4553B, false),
    PAPER("Papel", 0xFFFBF6EF, 0xFF2B2622, 0xFFC4553B, false),
    SEPIA("Sépia", 0xFFF1E4C9, 0xFF4A3B28, 0xFF9C5A2E, false),
    SAGE("Sálvia", 0xFFE3EBDD, 0xFF26332A, 0xFF4F7A57, false),
    DUSK("Noite", 0xFF22252B, 0xFFD6D2CB, 0xFFE8977F, true),
    BLACK("Preto", 0xFF000000, 0xFFBDB8B0, 0xFFE8977F, true),
}

enum class ReaderFont(val label: String, val css: String) {
    ORIGINAL("Original", ""),
    LITERATA("Literata", "'Literata', serif"),
    MERRIWEATHER("Merriweather", "'Merriweather', serif"),
    SANS("Sans", "'Atkinson Hyperlegible', sans-serif"),
    LEXEND("Lexend", "'Lexend', sans-serif"),
    DYSLEXIC("OpenDyslexic", "'OpenDyslexic', sans-serif"),
    SERIF_SYS("Serif", "serif"),
}

enum class PdfColorMode(val label: String) { NORMAL("Normal"), SEPIA("Sépia"), DARK("Escuro") }

data class ReaderSettings(
    val theme: ReaderTheme = ReaderTheme.PAPER,
    val font: ReaderFont = ReaderFont.LITERATA,
    val fontSize: Int = 105,          // %
    val lineHeight: Float = 1.6f,
    val margin: Int = 24,             // px css
    val justify: Boolean = true,
    val paged: Boolean = true,
    val brightness: Float = -1f,      // -1 = sistema
    val keepScreenOn: Boolean = true,
    val pdfColor: PdfColorMode = PdfColorMode.NORMAL,
    val pdfPaged: Boolean = false,
) {
    fun toCssJson(): String = JSONObject().apply {
        put("bg", hex(theme.bg)); put("fg", hex(theme.fg)); put("accent", hex(theme.accent))
        put("dark", theme.dark)
        put("font", font.css); put("size", fontSize); put("lh", lineHeight.toDouble())
        put("margin", margin); put("justify", justify); put("paged", paged)
    }.toString()

    private fun hex(c: Long) = String.format("#%06X", c and 0xFFFFFF)
}
