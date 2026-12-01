package ch.rolfwalker.leafdoc.store

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import ch.rolfwalker.leafdoc.api.PdfEditOperation
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.ByteArrayOutputStream
import java.io.File

/** Writing PDFs: page rearranging with pdfbox, images → PDF with the system PdfDocument. */
object PdfTools {

    /** Builds [out] from the pages of [src] in the order and rotation of [ops]. Returns the page count. */
    fun rearrange(src: File, out: File, ops: List<PdfEditOperation>): Int =
        PDDocument.load(src).use { source ->
            PDDocument().use { result ->
                for (op in ops) {
                    if (op.page !in 1..source.numberOfPages) continue
                    val page = source.getPage(op.page - 1)
                    val imported = result.importPage(page)
                    imported.rotation = ((page.rotation + op.rotate) % 360 + 360) % 360
                }
                if (result.numberOfPages > 0) result.save(out)
                result.numberOfPages
            }
        }

    /** One PDF per output document (`op.doc`), in order. */
    fun split(src: ByteArray, ops: List<PdfEditOperation>): List<ByteArray> =
        PDDocument.load(src).use { source ->
            ops.groupBy { it.doc }.toSortedMap().values.mapNotNull { list ->
                PDDocument().use { result ->
                    for (op in list) {
                        if (op.page !in 1..source.numberOfPages) continue
                        val page = source.getPage(op.page - 1)
                        result.importPage(page).rotation = ((page.rotation + op.rotate) % 360 + 360) % 360
                    }
                    if (result.numberOfPages == 0) null else ByteArrayOutputStream().also { result.save(it) }.toByteArray()
                }
            }
        }

    /** All pages of several PDFs in one. */
    fun merge(pdfs: List<ByteArray>): ByteArray = PDDocument().use { result ->
        val sources = pdfs.map { PDDocument.load(it) }
        try {
            for (s in sources) for (p in s.pages) result.importPage(p)
            ByteArrayOutputStream().also { result.save(it) }.toByteArray()
        } finally { sources.forEach { it.close() } }
    }

    fun rotateAll(pdf: ByteArray, degrees: Int): ByteArray = PDDocument.load(pdf).use { d ->
        d.pages.forEach { it.rotation = ((it.rotation + degrees) % 360 + 360) % 360 }
        ByteArrayOutputStream().also { d.save(it) }.toByteArray()
    }

    fun deletePages(pdf: ByteArray, pages: List<Int>): ByteArray = PDDocument.load(pdf).use { d ->
        pages.sortedDescending().filter { it in 1..d.numberOfPages }.forEach { d.removePage(it - 1) }
        ByteArrayOutputStream().also { d.save(it) }.toByteArray()
    }

    fun pageCount(pdf: ByteArray): Int = runCatching { PDDocument.load(pdf).use { it.numberOfPages } }.getOrDefault(0)

    /** Images (A4 pages, image fitted and centered) → PDF. */
    fun imagesToPdf(images: List<Bitmap>): ByteArray {
        val doc = PdfDocument()
        images.forEachIndexed { i, img ->
            val w = 595; val h = 842
            val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
            val s = minOf(w.toFloat() / img.width, h.toFloat() / img.height)
            val m = Matrix().apply { postScale(s, s); postTranslate((w - img.width * s) / 2, (h - img.height * s) / 2) }
            page.canvas.drawBitmap(img, m, Paint(Paint.FILTER_BITMAP_FLAG))
            doc.finishPage(page)
        }
        return ByteArrayOutputStream().also { doc.writeTo(it); doc.close() }.toByteArray()
    }

    /** Decodes an image file downscaled to [maxPixel] and turned upright according to EXIF. */
    fun loadImage(file: File, maxPixel: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPixel) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val rot = runCatching {
            when (ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
            }
        }.getOrDefault(0f)
        val scale = minOf(1f, maxPixel.toFloat() / maxOf(bmp.width, bmp.height))
        if (rot == 0f && scale >= 1f) return bmp
        val m = Matrix().apply { postScale(scale, scale); postRotate(rot) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    fun jpeg(bmp: Bitmap, quality: Int = 85): ByteArray = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
}
