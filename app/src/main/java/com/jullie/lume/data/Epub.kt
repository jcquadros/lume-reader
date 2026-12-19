package com.jullie.lume.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.net.URLDecoder
import java.util.zip.ZipInputStream

data class TocItem(val title: String, val href: String, val depth: Int)

data class EpubInfo(
    val title: String,
    val author: String,
    val opfPath: String,           // relativo à pasta do livro
    val spine: List<String>,       // caminhos relativos à pasta do livro
    val coverPath: String?,        // relativo à pasta do livro
    val toc: List<TocItem>,        // href relativo à pasta do livro (com #fragmento)
)

object Epub {

    /** Extrai o zip com proteção contra zip-slip. */
    fun extract(input: InputStream, dir: File) {
        dir.mkdirs()
        val root = dir.canonicalPath + File.separator
        ZipInputStream(input.buffered()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val out = File(dir, entry.name)
                if (!out.canonicalPath.startsWith(root)) continue
                if (entry.isDirectory) out.mkdirs() else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { zis.copyTo(it) }
                }
            }
        }
    }

    private fun parser(file: File): XmlPullParser {
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(file.inputStream().buffered(), null)
        return p
    }

    private fun local(name: String?) = name?.substringAfter(':')?.lowercase() ?: ""

    private fun attr(p: XmlPullParser, name: String): String? {
        for (i in 0 until p.attributeCount) {
            if (local(p.getAttributeName(i)) == name) return p.getAttributeValue(i)
        }
        return null
    }

    fun resolve(baseFile: String, href: String): String {
        val decoded = runCatching { URLDecoder.decode(href.replace("+", "%2B"), "UTF-8") }.getOrDefault(href)
        val baseDir = baseFile.substringBeforeLast('/', "")
        val parts = ArrayList<String>()
        if (baseDir.isNotEmpty()) parts.addAll(baseDir.split('/'))
        for (seg in decoded.split('/')) {
            when (seg) {
                "", "." -> {}
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
                else -> parts.add(seg)
            }
        }
        return parts.joinToString("/")
    }

    fun parse(dir: File): EpubInfo {
        // 1. container.xml -> opf
        var opfPath = "content.opf"
        val container = File(dir, "META-INF/container.xml")
        if (container.exists()) {
            val p = parser(container)
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType == XmlPullParser.START_TAG && local(p.name) == "rootfile") {
                    attr(p, "full-path")?.let { opfPath = it }
                    break
                }
            }
        } else {
            dir.walkTopDown().firstOrNull { it.extension.equals("opf", true) }?.let {
                opfPath = it.relativeTo(dir).path.replace(File.separatorChar, '/')
            }
        }

        val opf = File(dir, opfPath)
        var title = ""
        var author = ""
        var coverId: String? = null
        val manifest = HashMap<String, Pair<String, String>>() // id -> (href, props)
        val mediaTypes = HashMap<String, String>()
        val spineIds = ArrayList<String>()
        var ncxId: String? = null

        val p = parser(opf)
        var current = ""
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> {
                    current = local(p.name)
                    when (current) {
                        "meta" -> if (attr(p, "name") == "cover") coverId = attr(p, "content")
                        "item" -> {
                            val id = attr(p, "id") ?: continue
                            val href = attr(p, "href") ?: continue
                            manifest[id] = href to (attr(p, "properties") ?: "")
                            mediaTypes[id] = attr(p, "media-type") ?: ""
                        }
                        "spine" -> ncxId = attr(p, "toc")
                        "itemref" -> attr(p, "idref")?.let {
                            if (attr(p, "linear") != "no") spineIds.add(it)
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val t = p.text?.trim().orEmpty()
                    if (t.isNotEmpty()) {
                        if (current == "title" && title.isEmpty()) title = t
                        if (current == "creator" && author.isEmpty()) author = t
                    }
                }
                XmlPullParser.END_TAG -> current = ""
            }
        }

        fun abs(href: String) = resolve(opfPath, href)

        val spine = spineIds.mapNotNull { manifest[it]?.first?.let(::abs) }

        // capa
        var cover: String? = manifest.values.firstOrNull { it.second.contains("cover-image") }?.first?.let(::abs)
        if (cover == null && coverId != null) {
            cover = manifest[coverId]?.first?.let(::abs)
        }
        if (cover == null) {
            cover = manifest.entries.firstOrNull {
                mediaTypes[it.key]?.startsWith("image") == true &&
                    (it.key.contains("cover", true) || it.value.first.contains("cover", true))
            }?.value?.first?.let(::abs)
        }
        if (cover != null && !File(dir, cover).exists()) cover = null

        // sumário: nav (EPUB3) ou ncx (EPUB2)
        var toc: List<TocItem> = emptyList()
        val navHref = manifest.values.firstOrNull { it.second.split(' ').contains("nav") }?.first
        if (navHref != null) toc = runCatching { parseNav(dir, abs(navHref)) }.getOrDefault(emptyList())
        if (toc.isEmpty()) {
            val ncx = ncxId?.let { manifest[it]?.first }
                ?: manifest.entries.firstOrNull { mediaTypes[it.key] == "application/x-dtbncx+xml" }?.value?.first
            if (ncx != null) toc = runCatching { parseNcx(dir, abs(ncx)) }.getOrDefault(emptyList())
        }

        return EpubInfo(
            title = title.ifBlank { "" },
            author = author,
            opfPath = opfPath,
            spine = spine,
            coverPath = cover,
            toc = toc,
        )
    }

    private fun parseNav(dir: File, navPath: String): List<TocItem> {
        val out = ArrayList<TocItem>()
        val p = parser(File(dir, navPath))
        var inToc = false
        var navDepth = 0
        var olDepth = 0
        var href: String? = null
        val text = StringBuilder()
        var inA = false
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (local(p.name)) {
                    "nav" -> {
                        navDepth++
                        val type = attr(p, "type")
                        if (!inToc && (type == "toc" || (type == null && out.isEmpty() && navDepth == 1))) {
                            inToc = true
                        }
                    }
                    "ol" -> if (inToc) olDepth++
                    "a" -> if (inToc) { inA = true; href = attr(p, "href"); text.clear() }
                }
                XmlPullParser.TEXT -> if (inA) text.append(p.text)
                XmlPullParser.END_TAG -> when (local(p.name)) {
                    "a" -> if (inA) {
                        inA = false
                        val h = href
                        val t = text.toString().replace(Regex("\\s+"), " ").trim()
                        if (h != null && t.isNotEmpty()) {
                            val file = h.substringBefore('#')
                            val frag = h.substringAfter('#', "")
                            val resolved = if (file.isEmpty()) navPath else resolve(navPath, file)
                            out.add(TocItem(t, if (frag.isEmpty()) resolved else "$resolved#$frag", (olDepth - 1).coerceAtLeast(0)))
                        }
                    }
                    "ol" -> if (inToc) olDepth--
                    "nav" -> { if (inToc && navDepth >= 1) inToc = false; navDepth-- }
                }
            }
        }
        return out
    }

    private fun parseNcx(dir: File, ncxPath: String): List<TocItem> {
        val out = ArrayList<TocItem>()
        val p = parser(File(dir, ncxPath))
        var depth = 0
        var inLabel = false
        var label = StringBuilder()
        var pendingLabel: String? = null
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (local(p.name)) {
                    "navpoint" -> depth++
                    "navlabel" -> { inLabel = true; label = StringBuilder() }
                    "content" -> {
                        val src = attr(p, "src")
                        val l = pendingLabel
                        if (src != null && l != null) {
                            val file = src.substringBefore('#')
                            val frag = src.substringAfter('#', "")
                            val resolved = resolve(ncxPath, file)
                            out.add(TocItem(l, if (frag.isEmpty()) resolved else "$resolved#$frag", (depth - 1).coerceAtLeast(0)))
                            pendingLabel = null
                        }
                    }
                }
                XmlPullParser.TEXT -> if (inLabel) label.append(p.text)
                XmlPullParser.END_TAG -> when (local(p.name)) {
                    "navlabel" -> { inLabel = false; pendingLabel = label.toString().replace(Regex("\\s+"), " ").trim() }
                    "navpoint" -> depth--
                }
            }
        }
        return out
    }
}
