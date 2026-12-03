package app.readyin.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import app.readyin.model.ParsedBook
import app.readyin.model.ReadingPlan
import app.readyin.model.Tokenizer
import app.readyin.parse.BookParser
import app.readyin.parse.EpubParser
import java.io.File
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

data class BookEntry(
    val id: String,
    val uri: Uri,
    val name: String,
    val ext: String,
    val size: Long,
    val modified: Long,
    val title: String,
    val author: String = "",
    val cover: File? = null,
    val progress: Float = 0f,
    val lastRead: Long = 0L,
)

data class Bookmark(val index: Int, val snippet: String, val created: Long)

/**
 * The reader's dedicated shelf: a folder chosen through the system picker (plus the app's own
 * `Books` folder, where imported files are copied).
 */
class Library(private val context: Context) {
    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
    private val coverDir = File(context.filesDir, "covers").apply { mkdirs() }

    /** Folder the app owns: files copied in with "Add a book" live here. */
    val appFolder: File = (context.getExternalFilesDir(null)?.let { File(it, "Books") } ?: File(context.filesDir, "books"))
        .apply { mkdirs() }

    var folderUri: Uri?
        get() = prefs.getString("folder", null)?.let(Uri::parse)
        private set(v) = prefs.edit().putString("folder", v?.toString()).apply()

    fun folderName(): String? = folderUri?.let { DocumentFile.fromTreeUri(context, it)?.name }

    fun setFolder(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        folderUri = uri
    }

    private data class Raw(val uri: Uri, val name: String, val size: Long, val modified: Long)

    /** Lists book files without parsing them. */
    fun scan(): List<BookEntry> {
        val raw = ArrayList<Raw>()
        folderUri?.let { tree ->
            runCatching { DocumentFile.fromTreeUri(context, tree)?.let { collect(it, 0, raw) } }
        }
        appFolder.listFiles()?.filter { it.isFile }?.forEach { raw.add(Raw(Uri.fromFile(it), it.name, it.length(), it.lastModified())) }
        return raw.filter { BookParser.isSupported(it.name) }
            .distinctBy { it.name.lowercase() + it.size }
            .map { entry(it) }
    }

    private fun collect(dir: DocumentFile, depth: Int, out: MutableList<Raw>) {
        for (f in dir.listFiles()) {
            if (f.isDirectory) { if (depth < 3) collect(f, depth + 1, out) }
            else f.name?.let { out.add(Raw(f.uri, it, f.length(), f.lastModified())) }
        }
    }

    private fun idOf(uri: Uri): String =
        MessageDigest.getInstance("SHA-1").digest(uri.toString().toByteArray()).take(8).joinToString("") { "%02x".format(it) }

    private fun entry(r: Raw): BookEntry {
        val id = idOf(r.uri)
        val meta = prefs.getString("meta:$id", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        val valid = meta != null && meta.optLong("size") == r.size
        val pos = progressOf(id)
        val cover = File(coverDir, "$id.jpg").takeIf { it.exists() }
        return BookEntry(
            id, r.uri, r.name, BookParser.extensionOf(r.name), r.size, r.modified,
            title = if (valid) meta!!.optString("title").ifEmpty { titleOf(r.name) } else titleOf(r.name),
            author = if (valid) meta!!.optString("author") else "",
            cover = cover, progress = pos.first, lastRead = pos.second,
        )
    }

    private fun titleOf(name: String) = name.substringBeforeLast('.').replace('_', ' ').trim()

    /** Reads title/author/cover of EPUBs not seen yet. Returns true if anything changed. */
    fun enrich(entries: List<BookEntry>): Boolean {
        var changed = false
        for (e in entries) {
            if (e.ext != "epub" || prefs.contains("meta:${e.id}")) continue
            runCatching {
                val file = materialize(e)
                val (title, author, cover) = EpubParser.metadata(file)
                if (cover != null) saveCover(e.id, cover)
                prefs.edit().putString("meta:${e.id}", JSONObject().put("size", e.size).put("title", title.orEmpty()).put("author", author.orEmpty()).toString()).apply()
                changed = true
            }.onFailure { prefs.edit().putString("meta:${e.id}", JSONObject().put("size", e.size).toString()).apply() }
        }
        return changed
    }

    private fun saveCover(id: String, bytes: ByteArray) {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (opts.outWidth / (sample * 2) >= 400) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
        File(coverDir, "$id.jpg").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
        bmp.recycle()
    }

    /** A real file on disk for [e], copied into the cache when it lives behind a content URI. */
    fun materialize(e: BookEntry): File {
        if (e.uri.scheme == "file") return File(e.uri.path!!)
        val dir = File(context.cacheDir, "open").apply { mkdirs() }
        val target = File(dir, "${e.id}.${e.ext}")
        if (!target.exists() || target.length() != e.size) {
            context.contentResolver.openInputStream(e.uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
        }
        return target
    }

    /** Copies a picked file into the app folder. */
    fun import(uri: Uri): BookEntry? {
        val name = displayName(uri) ?: return null
        if (!BookParser.isSupported(name)) return null
        var target = File(appFolder, name)
        var n = 1
        while (target.exists()) {
            target = File(appFolder, name.substringBeforeLast('.') + " ($n)." + name.substringAfterLast('.')); n++
        }
        context.contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } } ?: return null
        return entry(Raw(Uri.fromFile(target), target.name, target.length(), target.lastModified()))
    }

    private fun displayName(uri: Uri): String? {
        if (uri.scheme == "file") return File(uri.path!!).name
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: uri.lastPathSegment
    }

    fun parse(e: BookEntry): ParsedBook {
        val file = materialize(e)
        return if (e.ext == "pdf") PdfParser.parse(context, file, titleOf(e.name), File(context.cacheDir, "pdfimg/${e.id}"))
        else BookParser.parse(file, e.name)
    }

    fun plan(e: BookEntry): Pair<ReadingPlan, ParsedBook> {
        val book = parse(e)
        return Tokenizer.build(book) to book
    }

    // ---- progress & bookmarks -----------------------------------------------------------

    fun progressOf(id: String): Pair<Float, Long> {
        val p = prefs.getString("pos:$id", null)?.split('|') ?: return 0f to 0L
        val idx = p.getOrNull(0)?.toIntOrNull() ?: 0
        val total = p.getOrNull(1)?.toIntOrNull() ?: 1
        return (if (total > 1) idx.toFloat() / (total - 1) else 0f) to (p.getOrNull(2)?.toLongOrNull() ?: 0L)
    }

    /** Saved position, rescaled if the book now tokenises to a different length. */
    fun savedIndex(id: String, total: Int): Int {
        val p = prefs.getString("pos:$id", null)?.split('|') ?: return 0
        val idx = p.getOrNull(0)?.toIntOrNull() ?: return 0
        val oldTotal = p.getOrNull(1)?.toIntOrNull() ?: total
        return (if (oldTotal == total) idx else (idx.toLong() * total / oldTotal.coerceAtLeast(1)).toInt()).coerceIn(0, (total - 1).coerceAtLeast(0))
    }

    fun saveProgress(id: String, index: Int, total: Int) {
        prefs.edit().putString("pos:$id", "$index|$total|${System.currentTimeMillis()}").apply()
    }

    fun bookmarks(id: String): List<Bookmark> {
        val arr = runCatching { JSONArray(prefs.getString("bm:$id", "[]")) }.getOrDefault(JSONArray())
        return (0 until arr.length()).map { arr.getJSONObject(it) }.map { Bookmark(it.getInt("i"), it.getString("s"), it.optLong("t")) }
            .sortedBy { it.index }
    }

    fun saveBookmarks(id: String, list: List<Bookmark>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("i", it.index).put("s", it.snippet).put("t", it.created)) }
        prefs.edit().putString("bm:$id", arr.toString()).apply()
    }

    fun forget(e: BookEntry) {
        prefs.edit().remove("pos:${e.id}").remove("bm:${e.id}").apply()
    }

    fun delete(e: BookEntry): Boolean = e.uri.scheme == "file" && File(e.uri.path!!).delete().also { if (it) forget(e) }
}
