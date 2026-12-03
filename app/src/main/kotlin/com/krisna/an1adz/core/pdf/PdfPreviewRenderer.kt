package com.krisna.an1adz.core.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

interface PdfPreviewRenderer {
    suspend fun renderPages(pdfFile: File): Result<List<Bitmap>>
}

class DefaultPdfPreviewRenderer : PdfPreviewRenderer {

    override suspend fun renderPages(pdfFile: File): Result<List<Bitmap>> = withContext(Dispatchers.IO) {
        runCatching {
            val fileDescriptor = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val pdfRenderer = PdfRenderer(fileDescriptor)
            val bitmaps = mutableListOf<Bitmap>()
            val totalPages = pdfRenderer.pageCount
            val maxTargetDimension = if (totalPages > 15) 1280f else 1800f

            for (i in 0 until totalPages) {
                val page = pdfRenderer.openPage(i)
                val baseMax = max(page.width, page.height).coerceAtLeast(1)
                val scale = (maxTargetDimension / baseMax.toFloat()).coerceIn(1.5f, 3.0f)
                val targetWidth = (page.width * scale).roundToInt().coerceAtLeast(1)
                val targetHeight = (page.height * scale).roundToInt().coerceAtLeast(1)

                val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmaps.add(bitmap)
                page.close()
            }

            pdfRenderer.close()
            fileDescriptor.close()
            bitmaps
        }
    }
}
