package org.kastoriadev.unicalendar.data.parser

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.DataFormatException
import java.util.zip.Inflater
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Minimal, dependency-free PDF reader for university timetables, exam schedules, and semester
 * schedules (chronodiagrammata).
 *
 * Extracts positioned Unicode text items (honouring ToUnicode CMaps and PDF content-stream
 * transforms) alongside filled rectangular cell boxes in top-down page coordinates, with zero
 * Android or AWT dependencies so it runs identically on devices and in JVM unit tests.
 */
internal object PdfReader {

    private const val MAX_STREAM_BYTES = 16 * 1024 * 1024
    private const val PDF_MAGIC = "%PDF-"

    data class TextItem(
        val text: String,
        val x: Double,
        val y: Double,
        val fontSize: Double,
        val xEnd: Double
    )

    data class PdfRect(
        val x0: Double,
        val y0: Double,
        val x1: Double,
        val y1: Double
    ) {
        val width: Double get() = x1 - x0
        val height: Double get() = y1 - y0
        val centerX: Double get() = (x0 + x1) / 2.0
        val centerY: Double get() = (y0 + y1) / 2.0
    }

    data class PdfLine(
        val y: Double,
        val x: Double,
        val text: String,
        val items: List<TextItem>
    )

    data class PdfPage(
        val width: Double,
        val height: Double,
        val textItems: List<TextItem>,
        val rects: List<PdfRect>
    ) {
        /** Reconstructs reading-order lines by clustering [textItems] on vertical Y proximity. */
        fun lines(yTolerance: Double = 4.5): List<PdfLine> = groupItemsIntoLines(textItems, yTolerance)
    }

    data class PdfDocument(val pages: List<PdfPage>)

    fun isPdf(bytes: ByteArray): Boolean {
        if (bytes.size < PDF_MAGIC.length) return false
        val limit = min(bytes.size, 1024)
        val header = String(bytes, 0, limit, Charsets.ISO_8859_1)
        return header.contains(PDF_MAGIC)
    }

    /** Reads pages, text items, and filled cell rectangles from raw PDF [bytes]. */
    fun read(bytes: ByteArray): PdfDocument? {
        if (!isPdf(bytes)) return null
        val store = ObjectStore(bytes)
        val pageNums = store.orderedPageNumbers()
        if (pageNums.isEmpty()) return null

        val pages = mutableListOf<PdfPage>()
        for (pageNum in pageNums) {
            val pageDict = store.objectText(pageNum) ?: continue
            val mediaBox = store.resolveMediaBox(pageNum, pageDict)
            val width = mediaBox[2] - mediaBox[0]
            val height = mediaBox[3] - mediaBox[1]
            val resources = store.resolveResources(pageNum, pageDict)
            val fonts = store.loadFonts(resources)
            val xObjects = store.loadFormXObjects(resources)
            val content = store.loadPageContents(pageDict)
            val (items, rects) = interpretContent(content, fonts, xObjects, height, mediaBox[0], mediaBox[1])
            pages += PdfPage(width = width, height = height, textItems = items, rects = rects)
        }
        return PdfDocument(pages)
    }

    /** Groups positioned [items] into reading-order lines, gluing split characters cleanly. */
    fun groupItemsIntoLines(items: List<TextItem>, yTolerance: Double = 4.5): List<PdfLine> {
        if (items.isEmpty()) return emptyList()
        val sorted = items.sortedWith(compareBy<TextItem> { it.y }.thenBy { it.x })
        val clusters = mutableListOf<MutableList<TextItem>>()
        val clusterYs = mutableListOf<Double>()

        for (item in sorted) {
            val lastIdx = clusters.lastIndex
            if (lastIdx >= 0 && abs(item.y - clusterYs[lastIdx]) <= yTolerance) {
                clusters[lastIdx] += item
            } else {
                clusters += mutableListOf(item)
                clusterYs += item.y
            }
        }

        return clusters.map { cluster ->
            val ordered = cluster.sortedBy { it.x }
            val merged = mergeLineItems(ordered)
            val avgY = ordered.map { it.y }.average()
            PdfLine(y = avgY, x = ordered.first().x, text = merged, items = ordered)
        }.filter { it.text.isNotEmpty() }
    }

    fun mergeLineItems(ordered: List<TextItem>): String {
        val sb = StringBuilder()
        var prev: TextItem? = null
        for (item in ordered) {
            if (prev != null) {
                val gap = item.x - prev.xEnd
                val refSize = max(prev.fontSize, item.fontSize)
                when {
                    gap > refSize * 1.6 -> {
                        if (sb.isNotEmpty() && !sb.endsWith("  ")) {
                            if (sb.endsWith(" ")) sb.append(' ') else sb.append("  ")
                        }
                    }
                    gap > refSize * 0.22 -> {
                        if (sb.isNotEmpty() && !sb.endsWith(" ") && !item.text.startsWith(" ")) {
                            sb.append(' ')
                        }
                    }
                }
            }
            sb.append(item.text)
            prev = item
        }
        return sb.toString().replace('\u00A0', ' ').trim()
    }

    // region Object Store & XRef

    private class ObjectStore(private val bytes: ByteArray) {
        private val latin1 = String(bytes, Charsets.ISO_8859_1)
        private val offsets = HashMap<Int, Int>()
        private val embedded = HashMap<Int, String>()
        private val streamCache = HashMap<Int, ByteArray>()

        init {
            indexClassicXref()
            indexDirectObjectsIfMissing()
            indexObjectStreams()
        }

        private fun indexClassicXref() {
            val matcher = XREF_SECTION.findAll(latin1)
            for (match in matcher) {
                var objNum = match.groupValues[1].toIntOrNull() ?: continue
                val lines = match.groupValues[3].trim().split(NEWLINE_REGEX)
                for (line in lines) {
                    val parts = line.trim().split(WHITESPACE_REGEX)
                    if (parts.size >= 3 && parts[2] == "n") {
                        val offset = parts[0].toIntOrNull() ?: continue
                        if (offset in 1 until bytes.size) {
                            offsets[objNum] = offset
                        }
                    }
                    objNum++
                }
            }
        }

        private fun indexDirectObjectsIfMissing() {
            for (match in INDIRECT_OBJ.findAll(latin1)) {
                val objNum = match.groupValues[1].toIntOrNull() ?: continue
                if (objNum !in offsets) {
                    offsets[objNum] = match.range.first
                }
            }
        }

        /** Unpacks PDF 1.5+ `/Type /ObjStm` compressed object streams. */
        private fun indexObjectStreams() {
            val candidateNums = offsets.keys.toList()
            for (num in candidateNums) {
                val dict = objectText(num) ?: continue
                if (!OBJ_STM_TYPE.containsMatchIn(dict)) continue
                val first = FIRST_ENTRY.find(dict)?.groupValues?.get(1)?.toIntOrNull() ?: continue
                val count = N_ENTRY.find(dict)?.groupValues?.get(1)?.toIntOrNull() ?: continue
                val stream = streamBytes(num) ?: continue
                if (first > stream.size) continue

                val headerTokens = String(stream, 0, first, Charsets.ISO_8859_1)
                    .trim()
                    .split(WHITESPACE_REGEX)
                    .mapNotNull { it.toIntOrNull() }
                val pairs = mutableListOf<Pair<Int, Int>>()
                var i = 0
                while (i + 1 < headerTokens.size && pairs.size < count) {
                    pairs += headerTokens[i] to (first + headerTokens[i + 1])
                    i += 2
                }
                for (p in pairs.indices) {
                    val (objNum, start) = pairs[p]
                    val end = if (p + 1 < pairs.size) pairs[p + 1].second else stream.size
                    if (start in 0..end && end <= stream.size && objNum !in embedded) {
                        embedded[objNum] = String(stream, start, end - start, Charsets.ISO_8859_1)
                    }
                }
            }
        }

        fun objectText(num: Int): String? {
            embedded[num]?.let { return it }
            val offset = offsets[num] ?: return null
            val probeEnd = min(latin1.length, offset + 48)
            val header = OBJ_HEADER_AT_START.find(latin1.substring(offset, probeEnd))
            val bodyStart = offset + (header?.range?.last?.plus(1) ?: 0)
            val streamIdx = latin1.indexOf("stream", bodyStart)
            val endObjIdx = latin1.indexOf("endobj", bodyStart)
            val end = when {
                streamIdx >= 0 && (endObjIdx < 0 || streamIdx < endObjIdx) -> streamIdx
                endObjIdx >= 0 -> endObjIdx
                else -> return null
            }
            return latin1.substring(bodyStart, end)
        }

        fun streamBytes(num: Int): ByteArray? {
            streamCache[num]?.let { return it }
            val offset = offsets[num] ?: return null
            val probeEnd = min(latin1.length, offset + 48)
            val header = OBJ_HEADER_AT_START.find(latin1.substring(offset, probeEnd))
            val bodyStart = offset + (header?.range?.last?.plus(1) ?: 0)
            val streamIdx = latin1.indexOf("stream", bodyStart)
            if (streamIdx < 0) return null
            val dict = latin1.substring(bodyStart, streamIdx)

            var dataStart = streamIdx + 6
            if (dataStart + 1 < bytes.size && bytes[dataStart] == 0x0D.toByte() && bytes[dataStart + 1] == 0x0A.toByte()) {
                dataStart += 2
            } else if (dataStart < bytes.size && (bytes[dataStart] == 0x0A.toByte() || bytes[dataStart] == 0x0D.toByte())) {
                dataStart += 1
            }

            val length = resolveLength(dict)
            val dataEnd = if (length != null && dataStart + length <= bytes.size) {
                dataStart + length
            } else {
                var end = latin1.indexOf("endstream", dataStart)
                if (end < 0) return null
                while (end > dataStart && (bytes[end - 1] == 0x0A.toByte() || bytes[end - 1] == 0x0D.toByte())) {
                    end--
                }
                end
            }
            if (dataEnd < dataStart) return null

            val raw = bytes.copyOfRange(dataStart, dataEnd)
            val decoded = decodeStream(raw, dict) ?: return null
            streamCache[num] = decoded
            return decoded
        }

        private fun resolveLength(dict: String): Int? {
            LENGTH_REF.find(dict)?.let { match ->
                val refNum = match.groupValues[1].toIntOrNull() ?: return null
                return objectText(refNum)?.trim()?.toIntOrNull()
            }
            return LENGTH_DIRECT.find(dict)?.groupValues?.get(1)?.toIntOrNull()
        }

        private fun decodeStream(raw: ByteArray, dict: String): ByteArray? {
            var data = raw
            if (ASCII_HEX_FILTER.containsMatchIn(dict)) {
                data = decodeAsciiHex(data)
            }
            if (FLATE_FILTER.containsMatchIn(dict)) {
                data = inflateBounded(data) ?: return null
            }
            return data
        }

        fun orderedPageNumbers(): List<Int> {
            val fromTree = mutableListOf<Int>()
            val rootRef = ROOT_REF.findAll(latin1).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()
            val catalog = rootRef?.let(::objectText)
            val pagesRef = catalog?.let { PAGES_REF.find(it)?.groupValues?.get(1)?.toIntOrNull() }
            if (pagesRef != null) {
                collectPages(pagesRef, HashSet(), fromTree)
            }
            if (fromTree.isNotEmpty()) return fromTree

            // Fallback: scan objects in numeric order for /Type /Page
            val allNums = (offsets.keys + embedded.keys).sorted()
            return allNums.filter { num ->
                val text = objectText(num) ?: return@filter false
                PAGE_TYPE.containsMatchIn(text)
            }
        }

        private fun collectPages(nodeNum: Int, visited: MutableSet<Int>, out: MutableList<Int>) {
            if (!visited.add(nodeNum)) return
            val text = objectText(nodeNum) ?: return
            val kidsMatch = KIDS_ARRAY.find(text)
            if (kidsMatch != null) {
                for (ref in OBJ_REF.findAll(kidsMatch.groupValues[1])) {
                    ref.groupValues[1].toIntOrNull()?.let { collectPages(it, visited, out) }
                }
            } else if (PAGE_TYPE.containsMatchIn(text)) {
                out += nodeNum
            }
        }

        fun resolveMediaBox(pageNum: Int, pageDict: String): DoubleArray {
            var currentNum: Int? = pageNum
            var currentDict: String? = pageDict
            val visited = HashSet<Int>()
            while (currentNum != null && currentDict != null && visited.add(currentNum)) {
                MEDIA_BOX.find(currentDict)?.let { m ->
                    return doubleArrayOf(
                        m.groupValues[1].toDoubleOrNull() ?: 0.0,
                        m.groupValues[2].toDoubleOrNull() ?: 0.0,
                        m.groupValues[3].toDoubleOrNull() ?: 595.0,
                        m.groupValues[4].toDoubleOrNull() ?: 842.0
                    )
                }
                currentNum = PARENT_REF.find(currentDict)?.groupValues?.get(1)?.toIntOrNull()
                currentDict = currentNum?.let(::objectText)
            }
            return doubleArrayOf(0.0, 0.0, 595.0, 842.0)
        }

        fun resolveResources(pageNum: Int, pageDict: String): String {
            var currentNum: Int? = pageNum
            var currentDict: String? = pageDict
            val visited = HashSet<Int>()
            while (currentNum != null && currentDict != null && visited.add(currentNum)) {
                RESOURCES_REF.find(currentDict)?.let { m ->
                    val refNum = m.groupValues[1].toIntOrNull()
                    if (refNum != null) return objectText(refNum).orEmpty()
                }
                if (currentDict.contains("/Resources")) return currentDict
                currentNum = PARENT_REF.find(currentDict)?.groupValues?.get(1)?.toIntOrNull()
                currentDict = currentNum?.let(::objectText)
            }
            return pageDict
        }

        fun loadFonts(resources: String): Map<String, FontInfo> {
            val fontBlock = FONT_REF.find(resources)
                ?.groupValues?.get(1)?.toIntOrNull()
                ?.let(::objectText)
                ?: extractSubDict(resources, "/Font")
                ?: resources

            val result = HashMap<String, FontInfo>()
            for (match in NAME_TO_REF.findAll(fontBlock)) {
                val name = match.groupValues[1]
                val refNum = match.groupValues[2].toIntOrNull() ?: continue
                val fontDict = objectText(refNum) ?: continue
                if (!FONT_MARKER.containsMatchIn(fontDict)) continue

                val toUnicodeRef = TO_UNICODE_REF.find(fontDict)?.groupValues?.get(1)?.toIntOrNull()
                val cmap = toUnicodeRef?.let(::streamBytes)?.let { parseCMap(String(it, Charsets.ISO_8859_1)) }
                val twoByte = isTwoByteFont(fontDict, cmap)
                result[name] = FontInfo(cmap = cmap, isTwoByte = twoByte)
            }
            return result
        }

        private fun isTwoByteFont(fontDict: String, cmap: CMap?): Boolean {
            if (cmap != null && cmap.codeByteLength == 2) return true
            if (fontDict.contains("/Type0") && (fontDict.contains("Identity-H") || fontDict.contains("Identity-V"))) {
                return true
            }
            return false
        }

        fun loadFormXObjects(resources: String): Map<String, String> {
            val xObjBlock = XOBJECT_REF.find(resources)
                ?.groupValues?.get(1)?.toIntOrNull()
                ?.let(::objectText)
                ?: extractSubDict(resources, "/XObject")
                ?: return emptyMap()

            val result = HashMap<String, String>()
            for (match in NAME_TO_REF.findAll(xObjBlock)) {
                val name = match.groupValues[1]
                val refNum = match.groupValues[2].toIntOrNull() ?: continue
                val dict = objectText(refNum) ?: continue
                if (!FORM_SUBTYPE.containsMatchIn(dict)) continue
                val stream = streamBytes(refNum) ?: continue
                result[name] = String(stream, Charsets.ISO_8859_1)
            }
            return result
        }

        fun loadPageContents(pageDict: String): String {
            val refs = mutableListOf<Int>()
            CONTENTS_ARRAY.find(pageDict)?.let { arrayMatch ->
                for (r in OBJ_REF.findAll(arrayMatch.groupValues[1])) {
                    r.groupValues[1].toIntOrNull()?.let { refs += it }
                }
            } ?: CONTENTS_SINGLE.find(pageDict)?.groupValues?.get(1)?.toIntOrNull()?.let { refs += it }

            return refs.mapNotNull { streamBytes(it)?.let { b -> String(b, Charsets.ISO_8859_1) } }
                .joinToString("\n")
        }

        private fun extractSubDict(text: String, key: String): String? {
            val idx = text.indexOf(key)
            if (idx < 0) return null
            val open = text.indexOf("<<", idx + key.length)
            if (open < 0) return null
            var depth = 0
            var i = open
            while (i + 1 < text.length) {
                if (text[i] == '<' && text[i + 1] == '<') {
                    depth++
                    i += 2
                } else if (text[i] == '>' && text[i + 1] == '>') {
                    depth--
                    i += 2
                    if (depth == 0) return text.substring(open, i)
                } else {
                    i++
                }
            }
            return null
        }
    }

    // endregion

    // region CMap & Text Decoding

    private class CMap(
        val map: Map<Int, String>,
        val codeByteLength: Int
    )

    private class FontInfo(
        val cmap: CMap?,
        val isTwoByte: Boolean
    ) {
        fun decode(raw: ByteArray): String {
            val sb = StringBuilder(raw.size)
            val cMap = cmap?.map
            if (isTwoByte && raw.size >= 2) {
                var i = 0
                while (i + 1 < raw.size) {
                    val code = ((raw[i].toInt() and 0xFF) shl 8) or (raw[i + 1].toInt() and 0xFF)
                    val mapped = cMap?.get(code)
                    if (mapped != null) {
                        sb.append(mapped)
                    } else if (code in 32..126) {
                        sb.append(code.toChar())
                    }
                    i += 2
                }
            } else {
                for (byte in raw) {
                    val code = byte.toInt() and 0xFF
                    val mapped = cMap?.get(code)
                    if (mapped != null) {
                        sb.append(mapped)
                    } else {
                        val fallback = winAnsiChar(code)
                        if (fallback != null) sb.append(fallback)
                    }
                }
            }
            return sb.toString()
        }
    }

    private fun parseCMap(cmapText: String): CMap {
        val map = HashMap<Int, String>()
        var codeByteLength = 1

        CODESPACE_RANGE.find(cmapText)?.let { cs ->
            val firstHex = HEX_TOKEN.find(cs.groupValues[1])?.groupValues?.get(1)
            if (firstHex != null && firstHex.length >= 4) codeByteLength = 2
        }

        for (section in BFCHAR_SECTION.findAll(cmapText)) {
            for (pair in BFCHAR_PAIR.findAll(section.groupValues[1])) {
                val srcHex = pair.groupValues[1]
                if (srcHex.length >= 4) codeByteLength = 2
                val src = srcHex.toIntOrNull(16) ?: continue
                map[src] = hexToUnicode(pair.groupValues[2])
            }
        }

        for (section in BFRANGE_SECTION.findAll(cmapText)) {
            val body = section.groupValues[1]
            for (arr in BFRANGE_ARRAY.findAll(body)) {
                val loHex = arr.groupValues[1]
                if (loHex.length >= 4) codeByteLength = 2
                val lo = loHex.toIntOrNull(16) ?: continue
                val hexes = HEX_TOKEN.findAll(arr.groupValues[3]).map { it.groupValues[1] }.toList()
                hexes.forEachIndexed { idx, hex -> map[lo + idx] = hexToUnicode(hex) }
            }
            for (rng in BFRANGE_SCALAR.findAll(body)) {
                val loHex = rng.groupValues[1]
                if (loHex.length >= 4) codeByteLength = 2
                val lo = loHex.toIntOrNull(16) ?: continue
                val hi = rng.groupValues[2].toIntOrNull(16) ?: continue
                val dstHex = rng.groupValues[3]
                if (hi < lo || hi - lo > 4096) continue
                val startCp = dstHex.toIntOrNull(16) ?: continue
                for (code in lo..hi) {
                    val cp = startCp + (code - lo)
                    if (Character.isValidCodePoint(cp)) {
                        map[code] = String(Character.toChars(cp))
                    }
                }
            }
        }
        return CMap(map, codeByteLength)
    }

    private fun hexToUnicode(hex: String): String {
        val clean = hex.trim()
        if (clean.length >= 4 && clean.length % 4 == 0) {
            val sb = StringBuilder(clean.length / 4)
            var i = 0
            while (i + 4 <= clean.length) {
                val unit = clean.substring(i, i + 4).toIntOrNull(16) ?: 0
                if (unit != 0) sb.append(unit.toChar())
                i += 4
            }
            return sb.toString()
        }
        val cp = clean.toIntOrNull(16) ?: return ""
        return if (Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else ""
    }

    private fun winAnsiChar(code: Int): Char? = when (code) {
        in 32..126 -> code.toChar()
        0x80 -> '\u20AC'
        0x91 -> '\u2018'
        0x92 -> '\u2019'
        0x93 -> '\u201C'
        0x94 -> '\u201D'
        0x96 -> '\u2013'
        0x97 -> '\u2014'
        in 0xA0..0xFF -> code.toChar()
        else -> null
    }

    // endregion

    // region Content Stream Interpreter

    private sealed interface Token {
        data class Num(val value: Double) : Token
        data class Name(val value: String) : Token
        data class Str(val bytes: ByteArray) : Token
        data class Op(val value: String) : Token
        data class Arr(val items: List<Token>) : Token
        data object ArrStart : Token
        data object ArrEnd : Token
    }

    private class GraphicsState(
        val ctm: DoubleArray,
        val fillColor: DoubleArray
    )

    private fun interpretContent(
        content: String,
        fonts: Map<String, FontInfo>,
        xObjects: Map<String, String>,
        pageHeight: Double,
        originX: Double,
        originY: Double
    ): Pair<List<TextItem>, List<PdfRect>> {
        val textItems = mutableListOf<TextItem>()
        val rects = mutableListOf<PdfRect>()
        val stack = ArrayDeque<GraphicsState>()

        var ctm = identityMatrix()
        var fillColor = doubleArrayOf(0.0, 0.0, 0.0)
        var tm = identityMatrix()
        var tlm = identityMatrix()
        var leading = 0.0
        var fontSizeParam = 1.0
        var curFont: FontInfo? = null
        val pathXs = mutableListOf<Double>()
        val pathYs = mutableListOf<Double>()

        fun emitText(decoded: String) {
            val cleaned = decoded.replace('\u00A0', ' ')
            if (cleaned.isBlank()) return
            val m = multiplyMatrix(tm, ctm)
            val x = m[4] - originX
            val y = pageHeight - (m[5] - originY)
            val effSize = max(4.0, hypot(m[0], m[1]) * abs(fontSizeParam))
            val xEnd = x + cleaned.length * effSize * 0.50
            textItems += TextItem(text = cleaned, x = x, y = y, fontSize = effSize, xEnd = xEnd)
        }

        fun runTokens(tokens: List<Token>, depth: Int) {
            if (depth > 4) return
            val operands = mutableListOf<Token>()
            var i = 0
            while (i < tokens.size) {
                val tok = tokens[i]
                if (tok is Token.ArrStart) {
                    val arr = mutableListOf<Token>()
                    i++
                    while (i < tokens.size && tokens[i] !is Token.ArrEnd) {
                        arr += tokens[i]
                        i++
                    }
                    operands += Token.Arr(arr)
                    i++
                    continue
                }
                if (tok !is Token.Op) {
                    operands += tok
                    i++
                    continue
                }

                val op = tok.value
                fun nums(): List<Double> = operands.filterIsInstance<Token.Num>().map { it.value }

                when (op) {
                    "q" -> stack.addLast(GraphicsState(ctm.copyOf(), fillColor.copyOf()))
                    "Q" -> stack.removeLastOrNull()?.let { saved ->
                        ctm = saved.ctm
                        fillColor = saved.fillColor
                    }
                    "cm" -> {
                        val a = nums()
                        if (a.size >= 6) {
                            val tail = a.subList(a.size - 6, a.size).toDoubleArray()
                            ctm = multiplyMatrix(tail, ctm)
                        }
                    }
                    "sc", "rg", "scn" -> {
                        val a = nums()
                        if (a.size >= 3) {
                            fillColor = doubleArrayOf(a[a.size - 3], a[a.size - 2], a[a.size - 1])
                        }
                    }
                    "g" -> {
                        val a = nums()
                        if (a.isNotEmpty()) {
                            val v = a.last()
                            fillColor = doubleArrayOf(v, v, v)
                        }
                    }
                    "BT" -> {
                        tm = identityMatrix()
                        tlm = identityMatrix()
                    }
                    "Tm" -> {
                        val a = nums()
                        if (a.size >= 6) {
                            tm = a.subList(a.size - 6, a.size).toDoubleArray()
                            tlm = tm.copyOf()
                        }
                    }
                    "Td" -> {
                        val a = nums()
                        if (a.size >= 2) {
                            tlm = multiplyMatrix(doubleArrayOf(1.0, 0.0, 0.0, 1.0, a[a.size - 2], a[a.size - 1]), tlm)
                            tm = tlm.copyOf()
                        }
                    }
                    "TD" -> {
                        val a = nums()
                        if (a.size >= 2) {
                            val ty = a[a.size - 1]
                            leading = -ty
                            tlm = multiplyMatrix(doubleArrayOf(1.0, 0.0, 0.0, 1.0, a[a.size - 2], ty), tlm)
                            tm = tlm.copyOf()
                        }
                    }
                    "TL" -> {
                        nums().lastOrNull()?.let { leading = it }
                    }
                    "T*" -> {
                        tlm = multiplyMatrix(doubleArrayOf(1.0, 0.0, 0.0, 1.0, 0.0, -leading), tlm)
                        tm = tlm.copyOf()
                    }
                    "Tf" -> {
                        val name = operands.filterIsInstance<Token.Name>().lastOrNull()?.value
                        curFont = name?.let { fonts[it] }
                        fontSizeParam = nums().lastOrNull() ?: 1.0
                    }
                    "Tj", "'", "\"" -> {
                        if (op == "'" || op == "\"") {
                            tlm = multiplyMatrix(doubleArrayOf(1.0, 0.0, 0.0, 1.0, 0.0, -leading), tlm)
                            tm = tlm.copyOf()
                        }
                        val str = operands.filterIsInstance<Token.Str>().lastOrNull()
                        if (str != null) {
                            val text = curFont?.decode(str.bytes) ?: decodeFallback(str.bytes)
                            emitText(text)
                        }
                    }
                    "TJ" -> {
                        val arr = operands.filterIsInstance<Token.Arr>().lastOrNull()
                        if (arr != null) {
                            val sb = StringBuilder()
                            for (item in arr.items) {
                                when (item) {
                                    is Token.Str -> sb.append(curFont?.decode(item.bytes) ?: decodeFallback(item.bytes))
                                    is Token.Num -> if (item.value < -180.0) sb.append(' ')
                                    else -> Unit
                                }
                            }
                            emitText(sb.toString())
                        }
                    }
                    "m", "l" -> {
                        val a = nums()
                        if (a.size >= 2) {
                            val px = a[a.size - 2]
                            val py = a[a.size - 1]
                            pathXs += ctm[0] * px + ctm[2] * py + ctm[4] - originX
                            pathYs += pageHeight - (ctm[1] * px + ctm[3] * py + ctm[5] - originY)
                        }
                    }
                    "re" -> {
                        val a = nums()
                        if (a.size >= 4) {
                            val rx = a[a.size - 4]
                            val ry = a[a.size - 3]
                            val rw = a[a.size - 2]
                            val rh = a[a.size - 1]
                            pathXs += ctm[0] * rx + ctm[2] * ry + ctm[4] - originX
                            pathYs += pageHeight - (ctm[1] * rx + ctm[3] * ry + ctm[5] - originY)
                            pathXs += ctm[0] * (rx + rw) + ctm[2] * (ry + rh) + ctm[4] - originX
                            pathYs += pageHeight - (ctm[1] * (rx + rw) + ctm[3] * (ry + rh) + ctm[5] - originY)
                        }
                    }
                    "f", "f*", "F", "B", "B*" -> {
                        if (pathXs.size >= 2) {
                            val x0 = pathXs.min()
                            val x1 = pathXs.max()
                            val y0 = pathYs.min()
                            val y1 = pathYs.max()
                            val isWhite = fillColor[0] > 0.99 && fillColor[1] > 0.99 && fillColor[2] > 0.99
                            if (!isWhite && x1 - x0 > 35.0 && y1 - y0 > 15.0) {
                                rects += PdfRect(x0 = x0, y0 = y0, x1 = x1, y1 = y1)
                            }
                        }
                        pathXs.clear()
                        pathYs.clear()
                    }
                    "n", "S", "s" -> {
                        pathXs.clear()
                        pathYs.clear()
                    }
                    "Do" -> {
                        val name = operands.filterIsInstance<Token.Name>().lastOrNull()?.value
                        val formContent = name?.let { xObjects[it] }
                        if (formContent != null) {
                            runTokens(tokenize(formContent), depth + 1)
                        }
                    }
                }
                operands.clear()
                i++
            }
        }

        runTokens(tokenize(content), depth = 0)
        return textItems to rects
    }

    private fun decodeFallback(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size)
        for (b in bytes) {
            winAnsiChar(b.toInt() and 0xFF)?.let { sb.append(it) }
        }
        return sb.toString()
    }

    private fun tokenize(content: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        val n = content.length
        while (i < n) {
            val ch = content[i]
            if (ch.isWhitespace()) {
                i++
                continue
            }
            if (ch == '%') {
                while (i < n && content[i] != '\n' && content[i] != '\r') i++
                continue
            }
            if (ch == '(') {
                var depth = 1
                i++
                val out = ByteArrayOutputStream()
                while (i < n && depth > 0) {
                    val c = content[i]
                    when {
                        c == '\\' -> {
                            i++
                            if (i >= n) break
                            when (val esc = content[i]) {
                                'n' -> out.write(10)
                                'r' -> out.write(13)
                                't' -> out.write(9)
                                'b' -> out.write(8)
                                'f' -> out.write(12)
                                in '0'..'7' -> {
                                    var oct = esc - '0'
                                    if (i + 1 < n && content[i + 1] in '0'..'7') oct = (oct shl 3) + (content[++i] - '0')
                                    if (i + 1 < n && content[i + 1] in '0'..'7') oct = (oct shl 3) + (content[++i] - '0')
                                    out.write(oct and 0xFF)
                                }
                                '\r' -> if (i + 1 < n && content[i + 1] == '\n') i++
                                '\n' -> Unit
                                else -> out.write(esc.code and 0xFF)
                            }
                            i++
                        }
                        c == '(' -> {
                            depth++
                            out.write('('.code)
                            i++
                        }
                        c == ')' -> {
                            depth--
                            if (depth > 0) out.write(')'.code)
                            i++
                        }
                        else -> {
                            out.write(c.code and 0xFF)
                            i++
                        }
                    }
                }
                tokens += Token.Str(out.toByteArray())
                continue
            }
            if (ch == '<') {
                if (i + 1 < n && content[i + 1] == '<') {
                    // Inline dictionary inside content stream (e.g. BDC properties); skip balanced << >>
                    var depth = 1
                    i += 2
                    while (i + 1 < n && depth > 0) {
                        if (content[i] == '<' && content[i + 1] == '<') {
                            depth++
                            i += 2
                        } else if (content[i] == '>' && content[i + 1] == '>') {
                            depth--
                            i += 2
                        } else {
                            i++
                        }
                    }
                    continue
                }
                val end = content.indexOf('>', i + 1)
                if (end < 0) break
                val hex = content.substring(i + 1, end).filterNot { it.isWhitespace() }
                val out = ByteArrayOutputStream((hex.length + 1) / 2)
                var j = 0
                while (j < hex.length) {
                    val hi = Character.digit(hex[j], 16)
                    val lo = if (j + 1 < hex.length) Character.digit(hex[j + 1], 16) else 0
                    if (hi >= 0 && lo >= 0) out.write((hi shl 4) or lo)
                    j += 2
                }
                tokens += Token.Str(out.toByteArray())
                i = end + 1
                continue
            }
            if (ch == '[') {
                tokens += Token.ArrStart
                i++
                continue
            }
            if (ch == ']') {
                tokens += Token.ArrEnd
                i++
                continue
            }
            if (ch == '/') {
                var j = i + 1
                while (j < n && !isDelimiter(content[j])) j++
                tokens += Token.Name(content.substring(i + 1, j))
                i = j
                continue
            }
            var j = i
            while (j < n && !isDelimiter(content[j])) j++
            val word = content.substring(i, j)
            val num = word.toDoubleOrNull()
            tokens += if (num != null && num.isFinite()) Token.Num(num) else Token.Op(word)
            i = j
        }
        return tokens
    }

    private fun isDelimiter(ch: Char): Boolean =
        ch.isWhitespace() || ch == '(' || ch == ')' || ch == '<' || ch == '>' ||
            ch == '[' || ch == ']' || ch == '{' || ch == '}' || ch == '/' || ch == '%'

    private fun identityMatrix(): DoubleArray = doubleArrayOf(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)

    private fun multiplyMatrix(a: DoubleArray, b: DoubleArray): DoubleArray = doubleArrayOf(
        a[0] * b[0] + a[1] * b[2],
        a[0] * b[1] + a[1] * b[3],
        a[2] * b[0] + a[3] * b[2],
        a[2] * b[1] + a[3] * b[3],
        a[4] * b[0] + a[5] * b[2] + b[4],
        a[4] * b[1] + a[5] * b[3] + b[5]
    )

    // endregion

    // region Stream Filters

    private fun inflateBounded(compressed: ByteArray): ByteArray? {
        val inflater = Inflater()
        return try {
            inflater.setInput(compressed)
            val output = ByteArrayOutputStream(min(compressed.size * 3, 64 * 1024))
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    total += count
                    if (total > MAX_STREAM_BYTES) throw IOException("PDF stream exceeds limit")
                    output.write(buffer, 0, count)
                }
            }
            output.toByteArray()
        } catch (_: DataFormatException) {
            null
        } finally {
            inflater.end()
        }
    }

    private fun decodeAsciiHex(data: ByteArray): ByteArray {
        val sb = StringBuilder(data.size)
        for (b in data) {
            val ch = (b.toInt() and 0xFF).toChar()
            if (ch == '>') break
            if (!ch.isWhitespace()) sb.append(ch)
        }
        val out = ByteArrayOutputStream((sb.length + 1) / 2)
        var i = 0
        while (i < sb.length) {
            val hi = Character.digit(sb[i], 16)
            val lo = if (i + 1 < sb.length) Character.digit(sb[i + 1], 16) else 0
            if (hi >= 0 && lo >= 0) out.write((hi shl 4) or lo)
            i += 2
        }
        return out.toByteArray()
    }

    // endregion

    // region Regex Constants

    private val NEWLINE_REGEX = Regex("\\r?\\n")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val XREF_SECTION = Regex("(\\d+)\\s+(\\d+)\\r?\\n((?:\\d{10}\\s+\\d{5}\\s+[nf]\\s*\\r?\\n)+)")
    private val INDIRECT_OBJ = Regex("(?:^|[\\r\\n])(\\d+)\\s+\\d+\\s+obj\\b")
    private val OBJ_HEADER_AT_START = Regex("^[\\r\\n]*\\d+\\s+\\d+\\s+obj\\b")
    private val OBJ_STM_TYPE = Regex("/Type\\s*/ObjStm\\b")
    private val FIRST_ENTRY = Regex("/First\\s+(\\d+)")
    private val N_ENTRY = Regex("/N\\s+(\\d+)")
    private val LENGTH_REF = Regex("/Length\\s+(\\d+)\\s+\\d+\\s+R\\b")
    private val LENGTH_DIRECT = Regex("/Length\\s+(\\d+)")
    private val FLATE_FILTER = Regex("/FlateDecode\\b")
    private val ASCII_HEX_FILTER = Regex("/ASCIIHexDecode\\b")
    private val ROOT_REF = Regex("/Root\\s+(\\d+)\\s+\\d+\\s+R\\b")
    private val PAGES_REF = Regex("/Pages\\s+(\\d+)\\s+\\d+\\s+R\\b")
    private val KIDS_ARRAY = Regex("/Kids\\s*\\[([^\\]]+)\\]")
    private val OBJ_REF = Regex("(\\d+)\\s+\\d+\\s+R\\b")
    private val PAGE_TYPE = Regex("/Type\\s*/Page\\b(?!s)")
    private val PARENT_REF = Regex("/Parent\\s+(\\d+)\\s+\\d+\\s+R\\b")
    private val MEDIA_BOX = Regex("/MediaBox\\s*\\[\\s*([\\d.+-]+)\\s+([\\d.+-]+)\\s+([\\d.+-]+)\\s+([\\d.+-]+)\\s*\\]")
    private val RESOURCES_REF = Regex("/Resources\\s+(\\d+)\\s+\\d+\\s+R\\b")
    private val FONT_REF = Regex("/Font\\s+(\\d+)\\s+\\d+\\s+R\\b")
    private val XOBJECT_REF = Regex("/XObject\\s+(\\d+)\\s+\\d+\\s+R\\b")
    private val NAME_TO_REF = Regex("/([A-Za-z0-9_+.-]+)\\s+(\\d+)\\s+\\d+\\s+R\\b")
    private val FONT_MARKER = Regex("/Type\\s*/Font\\b|/ToUnicode\\b|/BaseFont\\b")
    private val TO_UNICODE_REF = Regex("/ToUnicode\\s+(\\d+)\\s+\\d+\\s+R\\b")
    private val FORM_SUBTYPE = Regex("/Subtype\\s*/Form\\b")
    private val CONTENTS_ARRAY = Regex("/Contents\\s*\\[([^\\]]+)\\]")
    private val CONTENTS_SINGLE = Regex("/Contents\\s+(\\d+)\\s+\\d+\\s+R\\b")

    private val CODESPACE_RANGE = Regex("begincodespacerange([\\s\\S]*?)endcodespacerange")
    private val BFCHAR_SECTION = Regex("beginbfchar([\\s\\S]*?)endbfchar")
    private val BFRANGE_SECTION = Regex("beginbfrange([\\s\\S]*?)endbfrange")
    private val BFCHAR_PAIR = Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>")
    private val BFRANGE_ARRAY = Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*\\[([^\\]]+)\\]")
    private val BFRANGE_SCALAR = Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>")
    private val HEX_TOKEN = Regex("<([0-9A-Fa-f]+)>")

    // endregion
}
