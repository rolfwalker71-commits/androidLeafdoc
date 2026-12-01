package ch.rolfwalker.leafdoc.store

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import ch.rolfwalker.leafdoc.api.PaperlessApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** File cache for PDFs, thumbnails and staged uploads. One folder per account. */
class FileStore(val root: File) {
    init { listOf("files", "thumbs", "staging").forEach { File(root, it).mkdirs() } }

    fun fileFor(id: Int) = File(root, "files/$id.pdf")
    fun thumbFor(id: Int) = File(root, "thumbs/$id.png")
    fun staging(name: String) = File(root, "staging/$name")

    fun hasFile(id: Int) = fileFor(id).exists()
    fun hasThumb(id: Int) = thumbFor(id).exists()

    fun write(data: ByteArray, to: File) {
        val tmp = File(to.parentFile, to.name + ".tmp")
        tmp.writeBytes(data)
        tmp.renameTo(to)
    }

    fun removeFile(id: Int) { fileFor(id).delete() }
    fun removeAll(id: Int) { fileFor(id).delete(); thumbFor(id).delete() }

    /** Space used per folder (files, thumbs, staging) */
    fun bytes(sub: String): Long = File(root, sub).listFiles()?.sumOf { it.length() } ?: 0

    fun cachedIds(): Set<Int> = File(root, "files").list()?.mapNotNull { it.removeSuffix(".pdf").toIntOrNull() }?.toSet() ?: emptySet()

    fun clearThumbs() { File(root, "thumbs").listFiles()?.forEach { it.delete() } }
}

/** PDF rendering with the system PdfRenderer. */
object Pdf {
    fun pageCount(file: File): Int = runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { it.pageCount } }
    }.getOrDefault(0)

    /** Renders [page] (0-based) to the given width on white. */
    fun render(file: File, page: Int, width: Int): Bitmap? = runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                if (page !in 0 until r.pageCount) return null
                r.openPage(page).use { p ->
                    val h = (width.toFloat() * p.height / p.width).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    }.getOrNull()

    fun png(bmp: Bitmap): ByteArray = java.io.ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}

/** Loads and caches thumbnails (memory + disk). Order: disk, first page of the local PDF, server (max 4 at a time, with retries). */
class ThumbnailLoader(private val files: FileStore, private val api: PaperlessApi) {
    private val cache = LruCache<Int, Bitmap>(600)
    private val inflight = HashMap<Int, CompletableDeferred<Bitmap?>>()
    private val gate = Semaphore(4)

    fun cached(id: Int): Bitmap? = cache.get(id)

    suspend fun image(id: Int, online: Boolean): Bitmap? {
        cache.get(id)?.let { return it }
        val existing = synchronized(inflight) { inflight[id] }
        if (existing != null) return existing.await()
        val d = CompletableDeferred<Bitmap?>()
        synchronized(inflight) { inflight[id] = d }
        val img = try { load(id, online) } catch (e: Exception) { null }
        synchronized(inflight) { inflight.remove(id) }
        img?.let { cache.put(id, it) }
        d.complete(img)
        return img
    }

    private suspend fun load(id: Int, online: Boolean): Bitmap? = withContext(Dispatchers.IO) {
        // 1. already stored
        files.thumbFor(id).takeIf { it.exists() }?.let { f -> BitmapFactory.decodeFile(f.absolutePath)?.let { return@withContext it } }
        // 2. from the local PDF (works offline for pinned and viewed documents)
        if (files.hasFile(id)) {
            Pdf.render(files.fileFor(id), 0, 360)?.let { bmp ->
                runCatching { FileOutputStream(files.thumbFor(id)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                return@withContext bmp
            }
        }
        // 3. from the server, at most four at a time, up to three attempts
        if (!online) return@withContext null
        gate.withPermit {
            repeat(3) { attempt ->
                if (attempt > 0) delay(attempt * 900L)
                val data = runCatching { api.thumbnail(id) }.getOrNull()
                val bmp = data?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                if (bmp != null) { files.write(data, files.thumbFor(id)); return@withContext bmp }
            }
        }
        null
    }

    fun invalidate(id: Int) { cache.remove(id); files.thumbFor(id).delete() }
}
