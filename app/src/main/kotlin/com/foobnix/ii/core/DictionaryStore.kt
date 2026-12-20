package com.foobnix.ii.core

import android.content.Context
import android.text.Html
import com.foobnix.LibreraApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

/** A downloadable offline dictionary (FreeDict StarDict packs, GPL-2.0-or-later / CC-BY-SA per pack). */
data class DictPack(
    val id: String,
    val name: String,
    val src: String,
    val dst: String,
    val url: String,
    val approxBytes: Long,
    val headwords: Int,
    val credit: String = "FreeDict",
    val mono: Boolean = false,
)

data class DictLookup(
    val word: String,
    val definition: String,
    val packId: String,
    val packName: String,
)

object DictionaryStore {
    private const val BASE = "https://download.freedict.org/dictionaries"

    /** Monolingual definition dictionaries (same language in → same language definition). */
    val MONO_PACKS: List<DictPack> = listOf(
        DictPack("koreader-ar-ar", "العربية · Arabic definitions", "ar", "ar", "https://github.com/DanielGregorini/koreader-dicts/releases/download/v1.5.0/ar-ar.zip", 2_935_627, 12_766, "KOReader Dicts · CC BY-SA 3.0", mono = true),
        DictPack("koreader-en-en", "English · English definitions", "en", "en", "https://github.com/DanielGregorini/koreader-dicts/releases/download/v1.5.0/en-en.zip", 95_268_567, 867_372, "KOReader Dicts · CC BY-SA 4.0", mono = true),
        DictPack("koreader-de-de", "Deutsch · German definitions", "de", "de", "https://github.com/DanielGregorini/koreader-dicts/releases/download/v1.5.0/de-de.zip", 34_192_450, 192_410, "KOReader Dicts · CC BY-SA 4.0", mono = true),
        DictPack("koreader-fr-fr", "Français · French definitions", "fr", "fr", "https://github.com/DanielGregorini/koreader-dicts/releases/download/v1.5.0/fr-fr.zip", 74_664_495, 556_294, "KOReader Dicts · CC BY-SA 4.0", mono = true),
        DictPack("koreader-es-es", "Español · Spanish definitions", "es", "es", "https://github.com/DanielGregorini/koreader-dicts/releases/download/v1.5.0/es-es.zip", 11_743_165, 133_146, "KOReader Dicts · CC BY-SA 4.0", mono = true),
        DictPack("koreader-it-it", "Italiano · Italian definitions", "it", "it", "https://github.com/DanielGregorini/koreader-dicts/releases/download/v1.5.0/it-it.zip", 6_547_268, 68_917, "KOReader Dicts · CC BY-SA 4.0", mono = true),
        DictPack("koreader-nl-nl", "Nederlands · Dutch definitions", "nl", "nl", "https://github.com/DanielGregorini/koreader-dicts/releases/download/v1.5.0/nl-nl.zip", 29_641_797, 211_818, "KOReader Dicts · CC BY-SA 4.0", mono = true),
        DictPack("koreader-ru-ru", "Русский · Russian definitions", "ru", "ru", "https://github.com/DanielGregorini/koreader-dicts/releases/download/v1.5.0/ru-ru.zip", 50_331_648, 450_186, "KOReader Dicts · CC BY-SA 4.0", mono = true),
    )

    val PACKS: List<DictPack> = MONO_PACKS + listOf(
        DictPack("freedict-ara-eng", "Arabic → English", "ar", "en", "$BASE/ara-eng/0.6.3/freedict-ara-eng-0.6.3.stardict.tar.xz", 1_000_000, 52996),
        DictPack("freedict-eng-ara", "English → Arabic", "en", "ar", "$BASE/eng-ara/0.6.3/freedict-eng-ara-0.6.3.stardict.tar.xz", 1_250_000, 87424),
        DictPack("freedict-eng-fra", "English → French", "en", "fr", "$BASE/eng-fra/0.1.6/freedict-eng-fra-0.1.6.stardict.tar.xz", 2_500_000, 8799),
        DictPack("freedict-fra-eng", "French → English", "fr", "en", "$BASE/fra-eng/0.4.1/freedict-fra-eng-0.4.1.stardict.tar.xz", 2_500_000, 8505),
        DictPack("freedict-eng-spa", "English → Spanish", "en", "es", "$BASE/eng-spa/2026.12.07/freedict-eng-spa-2026.12.07.stardict.tar.xz", 6_000_000, 68800),
        DictPack("freedict-spa-eng", "Spanish → English", "es", "en", "$BASE/spa-eng/0.3.1/freedict-spa-eng-0.3.1.stardict.tar.xz", 900_000, 4502),
        DictPack("freedict-eng-ita", "English → Italian", "en", "it", "$BASE/eng-ita/2026.12.07/freedict-eng-ita-2026.12.07.stardict.tar.xz", 5_000_000, 55859),
        DictPack("freedict-ita-eng", "Italian → English", "it", "en", "$BASE/ita-eng/2026.12.07/freedict-ita-eng-2026.12.07.stardict.tar.xz", 3_000_000, 27438),
        DictPack("freedict-eng-deu", "English → German", "en", "de", "$BASE/eng-deu/1.9-fd1/freedict-eng-deu-1.9-fd1.stardict.tar.xz", 40_000_000, 460315),
        DictPack("freedict-deu-eng", "German → English", "de", "en", "$BASE/deu-eng/1.9-fd1/freedict-deu-eng-1.9-fd1.stardict.tar.xz", 45_000_000, 517534),
        DictPack("freedict-eng-tur", "English → Turkish", "en", "tr", "$BASE/eng-tur/0.3/freedict-eng-tur-0.3.stardict.tar.xz", 3_500_000, 36589),
        DictPack("freedict-tur-eng", "Turkish → English", "tr", "en", "$BASE/tur-eng/0.3/freedict-tur-eng-0.3.stardict.tar.xz", 300_000, 1026),
        DictPack("freedict-eng-rus", "English → Russian", "en", "ru", "$BASE/eng-rus/2026.12.07/freedict-eng-rus-2026.12.07.stardict.tar.xz", 6_000_000, 64670),
        DictPack("freedict-rus-eng", "Russian → English", "ru", "en", "$BASE/rus-eng/2026.12.07/freedict-rus-eng-2026.12.07.stardict.tar.xz", 4_000_000, 42779),
        DictPack("freedict-eng-nld", "English → Dutch", "en", "nl", "$BASE/eng-nld/0.2/freedict-eng-nld-0.2.stardict.tar.xz", 900_000, 7714),
        DictPack("freedict-nld-eng", "Dutch → English", "nl", "en", "$BASE/nld-eng/0.2/freedict-nld-eng-0.2.stardict.tar.xz", 2_000_000, 22747),
        DictPack("freedict-eng-por", "English → Portuguese", "en", "pt", "$BASE/eng-por/0.3/freedict-eng-por-0.3.stardict.tar.xz", 1_500_000, 15766),
        DictPack("freedict-por-eng", "Portuguese → English", "pt", "en", "$BASE/por-eng/0.2/freedict-por-eng-0.2.stardict.tar.xz", 1_000_000, 10661),
        DictPack("freedict-eng-hin", "English → Hindi", "en", "hi", "$BASE/eng-hin/1.6/freedict-eng-hin-1.6.stardict.tar.xz", 2_000_000, 25642),
        DictPack("freedict-eng-ind", "English → Indonesian", "en", "id", "$BASE/eng-ind/2026.12.07/freedict-eng-ind-2026.12.07.stardict.tar.xz", 2_000_000, 16798),
        DictPack("freedict-eng-zho", "English → Chinese", "en", "zh", "$BASE/eng-zho/2026.12.07/freedict-eng-zho-2026.12.07.stardict.tar.xz", 2_000_000, 19345),
        DictPack("freedict-eng-jpn", "English → Japanese", "en", "ja", "$BASE/eng-jpn/2026.12.07/freedict-eng-jpn-2026.12.07.stardict.tar.xz", 3_000_000, 40269),
        DictPack("freedict-eng-swe", "English → Swedish", "en", "sv", "$BASE/eng-swe/2026.12.07/freedict-eng-swe-2026.12.07.stardict.tar.xz", 4_000_000, 45661),
        DictPack("freedict-eng-pol", "English → Polish", "en", "pl", "$BASE/eng-pol/0.2.1/freedict-eng-pol-0.2.1.stardict.tar.xz", 2_000_000, 16362),
        DictPack("freedict-pol-eng", "Polish → English", "pl", "en", "$BASE/pol-eng/2026.12.07/freedict-pol-eng-2026.12.07.stardict.tar.xz", 4_000_000, 44959),
        DictPack("freedict-eng-ell", "English → Greek", "en", "el", "$BASE/eng-ell/0.1.1/freedict-eng-ell-0.1.1.stardict.tar.xz", 2_000_000, 20973),
    )

    private val client by lazy { OkHttpClient.Builder().connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS).readTimeout(120, java.util.concurrent.TimeUnit.SECONDS).build() }

    @Volatile private var appContext: Context? = null
    private fun ctx(): Context = appContext ?: LibreraApp.context.applicationContext.also { appContext = it }

    fun rootDir(): File = File(ctx().filesDir, "dictionaries").apply { mkdirs() }
    fun packDir(id: String): File = File(rootDir(), id)
    fun pack(id: String): DictPack? = PACKS.firstOrNull { it.id == id }

    fun isInstalled(id: String): Boolean {
        val d = packDir(id)
        return d.isDirectory && (d.listFiles()?.any { it.name.endsWith(".ifo") } == true)
    }

    fun installedPacks(): List<DictPack> = PACKS.filter { isInstalled(it.id) }

    fun installedSize(id: String): Long = packDir(id).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun delete(id: String) {
        cache.remove(id)?.close()
        packDir(id).deleteRecursively()
    }

    /** Downloads, unpacks (.tar.xz) and prepares a StarDict pack. */
    suspend fun download(id: String, onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val p = pack(id) ?: error("Unknown dictionary $id")
            val dest = packDir(id)
            val tmp = File(rootDir(), "$id.tmp")
            tmp.deleteRecursively(); tmp.mkdirs()
            val isZip = p.url.endsWith(".zip", ignoreCase = true)
            val archive = File(rootDir(), if (isZip) "$id.zip" else "$id.tar.xz")
            val req = Request.Builder().url(p.url).header("User-Agent", "Librera-ii/1.0 (offline dictionary)").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} for ${p.url}")
                val body = resp.body ?: error("Empty response")
                val total = body.contentLength()
                body.byteStream().use { input ->
                    FileOutputStream(archive).use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var last = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (done - last > 64 * 1024 || done == total) {
                                last = done
                                withContext(Dispatchers.Main) { onProgress(done, total) }
                            }
                        }
                    }
                }
            }
            // extract the stardict files we need, then normalise to .ifo/.idx/.dict
            if (isZip) {
                java.util.zip.ZipInputStream(archive.inputStream().buffered()).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (!entry.isDirectory) {
                            val name = File(entry.name).name
                            if (name.endsWith(".ifo") || name.endsWith(".idx.gz") || name.endsWith(".idx") || name.endsWith(".dict.dz") || name.endsWith(".dict")) {
                                FileOutputStream(File(tmp, name)).use { out -> zis.copyTo(out) }
                            }
                        }
                    }
                }
            } else {
                BufferedInputStream(XZInputStream(archive.inputStream().buffered())).use { xz ->
                    TarArchiveInputStream(xz).use { tar ->
                        var entry = tar.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory) {
                                val name = File(entry.name).name
                                if (name.endsWith(".ifo") || name.endsWith(".idx.gz") || name.endsWith(".idx") || name.endsWith(".dict.dz") || name.endsWith(".dict")) {
                                    val outFile = File(tmp, name)
                                    FileOutputStream(outFile).use { out -> tar.copyTo(out) }
                                }
                            }
                            entry = tar.nextEntry
                        }
                    }
                }
            }
            archive.delete()
            var ifo = tmp.listFiles()?.firstOrNull { it.name.endsWith(".ifo") } ?: error("Dictionary archive has no .ifo file")
            val baseName = ifo.name.removeSuffix(".ifo")
            // .idx
            val idxGz = File(tmp, "$baseName.idx.gz")
            val idx = File(tmp, "$baseName.idx")
            if (idxGz.exists()) {
                GZIPInputStream(idxGz.inputStream().buffered()).use { input -> FileOutputStream(idx).use { input.copyTo(it) } }
                idxGz.delete()
            }
            // .dict (dictzip is a gzip stream; decompress fully)
            val dictDz = File(tmp, "$baseName.dict.dz")
            val dict = File(tmp, "$baseName.dict")
            if (dictDz.exists()) {
                GZIPInputStream(dictDz.inputStream().buffered()).use { input -> FileOutputStream(dict).use { input.copyTo(it) } }
                dictDz.delete()
            }
            if (!idx.exists() || !dict.exists()) error("Dictionary archive is missing idx/dict")
            dest.deleteRecursively()
            if (!tmp.renameTo(dest)) error("Could not move dictionary into place")
        }
    }

    private val cache = ConcurrentHashMap<String, StarDict>()

    @Synchronized
    fun dict(id: String): StarDict? {
        cache[id]?.let { return it }
        if (!isInstalled(id)) return null
        return try {
            val d = packDir(id)
            val ifo = d.listFiles()?.firstOrNull { it.name.endsWith(".ifo") } ?: return null
            val sd = StarDict(d, ifo)
            cache[id] = sd
            sd
        } catch (t: Throwable) {
            null
        }
    }

    fun lookup(id: String, query: String): DictLookup? {
        val d = dict(id) ?: return null
        val pack = pack(id)
        val hit = d.lookup(query) ?: return null
        return DictLookup(hit.first, hit.second, id, pack?.name ?: id)
    }

    fun suggestions(id: String, prefix: String, limit: Int = 12): List<String> = dict(id)?.suggest(prefix, limit) ?: emptyList()

    fun normalizeArabic(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        val s = Normalizer.normalize(input, Normalizer.Form.NFC)
        while (i < s.length) {
            val c = s[i]
            when (c) {
                in '\u064B'..'\u065F', '\u0670', '\u0640', in '\u06D6'..'\u06ED', '\u0610', '\u061A' -> {}
                'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> sb.append('ا')
                'ى', 'ی', 'ئ' -> sb.append('ي')
                'ة' -> sb.append('ه')
                'ؤ' -> sb.append('و')
                else -> sb.append(c.lowercaseChar())
            }
            i++
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }
}

/** Minimal StarDict reader (sametypesequence=h or plain text; .dict already decompressed). */
class StarDict(dir: File, ifo: File) {
    val bookName: String
    val wordCount: Int
    private val keys: MutableList<String> = ArrayList()
    private val normIndex = HashMap<String, MutableList<Int>>()
    private val offsets = IntArray(0)
    private val sizes = IntArray(0)
    private val offs: IntArray
    private val szs: IntArray
    private val data: ByteArray
    private val sequence: String
    private val normalized: List<String>

    init {
        var bn = ifo.nameWithoutExtension; var wc = 0; var seq = "m"
        ifo.forEachLine { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                val k = line.substring(0, idx).trim(); val v = line.substring(idx + 1).trim()
                when (k) {
                    "bookname" -> bn = v
                    "wordcount" -> wc = v.toIntOrNull() ?: 0
                    "sametypesequence" -> if (v.isNotEmpty()) seq = v
                }
            }
        }
        bookName = bn; wordCount = wc; sequence = seq
        val base = ifo.name.removeSuffix(".ifo")
        val idxFile = File(dir, "$base.idx").takeIf { it.exists() } ?: File(dir, "$base.idx.gz")
        val dictFile = File(dir, "$base.dict").takeIf { it.exists() } ?: File(dir, "$base.dict.dz")
        val idxBytes = if (idxFile.name.endsWith(".gz")) GZIPInputStream(idxFile.inputStream().buffered()).use { it.readBytes() } else idxFile.readBytes()
        data = if (dictFile.name.endsWith(".dz")) GZIPInputStream(dictFile.inputStream().buffered()).use { it.readBytes() } else dictFile.readBytes()

        // parse idx
        val o = ArrayList<Int>(); val s = ArrayList<Int>()
        var p = 0
        while (p < idxBytes.size) {
            var z = p
            while (z < idxBytes.size && idxBytes[z].toInt() != 0) z++
            if (z >= idxBytes.size) break
            val word = String(idxBytes, p, z - p, Charsets.UTF_8)
            p = z + 1
            if (p + 8 > idxBytes.size) break
            val off = ((idxBytes[p].toInt() and 0xFF) shl 24) or ((idxBytes[p + 1].toInt() and 0xFF) shl 16) or
                ((idxBytes[p + 2].toInt() and 0xFF) shl 8) or (idxBytes[p + 3].toInt() and 0xFF)
            val size = ((idxBytes[p + 4].toInt() and 0xFF) shl 24) or ((idxBytes[p + 5].toInt() and 0xFF) shl 16) or
                ((idxBytes[p + 6].toInt() and 0xFF) shl 8) or (idxBytes[p + 7].toInt() and 0xFF)
            p += 8
            keys.add(word); o.add(off); s.add(size)
        }
        offs = o.toIntArray(); szs = s.toIntArray()
        normalized = ArrayList<String>(keys.size).also { list ->
            for (i in keys.indices) {
                val nk = norm(keys[i])
                list.add(nk)
                normIndex.getOrPut(nk) { ArrayList(2) }.add(i)
            }
        }
    }

    private fun norm(s: String): String = DictionaryStore.normalizeArabic(s)

    fun close() {}

    fun lookup(raw: String): Pair<String, String>? {
        val q = norm(raw.trim())
        if (q.isEmpty()) return null
        normIndex[q]?.firstOrNull()?.let { return render(it) }
        // strip common Arabic prefixes (و ف ب ك ل ال) when nothing matched
        val stripped = stripArabicPrefix(q)
        if (stripped != q) normIndex[stripped]?.firstOrNull()?.let { return render(it) }
        // English stem fallback: plural / -ing / -ed
        val stem = englishStem(q)
        if (stem != q) normIndex[stem]?.firstOrNull()?.let { return render(it) }
        // multi-word phrase: try the first word
        val first = q.split(' ').firstOrNull()
        if (!first.isNullOrEmpty() && first != q) normIndex[first]?.firstOrNull()?.let { return render(it) }
        return null
    }

    private fun stripArabicPrefix(q: String): String {
        for (p in listOf("وال", "بال", "كال", "فال", "لل", "ال", "و", "ف", "ب", "ك", "ل")) {
            if (q.startsWith(p) && q.length > p.length + 1) return q.substring(p.length)
        }
        return q
    }

    private fun englishStem(q: String): String {
        if (q.any { it.code in 0x0600..0x06FF }) return q
        return when {
            q.length > 4 && q.endsWith("ies") -> q.dropLast(3) + "y"
            q.length > 4 && q.endsWith("es") -> q.dropLast(2)
            q.length > 3 && q.endsWith("s") && !q.endsWith("ss") -> q.dropLast(1)
            q.length > 5 && q.endsWith("ing") -> q.dropLast(3)
            q.length > 4 && q.endsWith("ed") -> q.dropLast(2)
            else -> q
        }
    }

    fun suggest(prefix: String, limit: Int): List<String> {
        val q = norm(prefix.trim())
        if (q.isEmpty()) return emptyList()
        val out = ArrayList<String>(limit)
        for (i in normalized.indices) {
            val nk = normalized[i]
            if (nk.startsWith(q) || (q.length >= 3 && nk.contains(q))) {
                val k = keys[i]
                if (!out.contains(k)) out.add(k)
                if (out.size >= limit) break
            }
        }
        return out
    }

    private fun render(i: Int): Pair<String, String> {
        val off = offs[i]; val size = szs[i]
        if (off < 0 || off >= data.size) return keys[i] to ""
        val end = minOf(data.size, off + size)
        var body = String(data, off, end - off, Charsets.UTF_8)
        // StarDict: if sametypesequence is not given, each entry starts with a type byte; FreeDict uses 'h'/'m'
        if (sequence.isEmpty() && body.isNotEmpty() && body[0].code in 0x20..0x7F && body.length > 1) {
            body = body.substring(1)
        }
        return keys[i] to cleanHtml(body)
    }

    companion object {
        fun cleanHtml(html: String): String {
            var s = html
            s = s.replace(Regex("(?i)<br\\s*/?>"), "\n")
            s = s.replace(Regex("(?i)</(div|p|li|tr|h[1-6]|blockquote)>"), "\n")
            s = s.replace(Regex("(?i)<li[^>]*>"), "• ")
            s = s.replace(Regex("(?i)<(div|p|ol|ul|table|tbody|tr)[^>]*>"), "")
            s = try {
                Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString()
            } catch (t: Throwable) {
                s.replace(Regex("<[^>]+>"), " ")
            }
            s = s.replace('\u00A0', ' ')
            s = s.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
            s = s.replace(Regex("\\n{3,}"), "\n\n")
            return s.trim()
        }
    }
}
