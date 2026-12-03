package com.krisna.an1adz.core.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.krisna.an1adz.core.signature.SignatureAlignment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

interface PdfSignatureStamper {
    suspend fun stampSignature(
        pdfFile: File,
        signatureFile: File,
        pageIndex: Int,
        alignment: SignatureAlignment,
        targetFile: File
    ): Result<File>
}

class DefaultPdfSignatureStamper : PdfSignatureStamper {

    override suspend fun stampSignature(
        pdfFile: File,
        signatureFile: File,
        pageIndex: Int,
        alignment: SignatureAlignment,
        targetFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val sigBitmap = BitmapFactory.decodeFile(signatureFile.absolutePath)
                ?: throw IllegalArgumentException("Gagal membaca file tanda tangan")

            val fileDescriptor = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val pdfRenderer = PdfRenderer(fileDescriptor)
            val pdfDocument = PdfDocument()

            val validTargetPage = pageIndex.coerceIn(0, max(0, pdfRenderer.pageCount - 1))

            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

            for (i in 0 until pdfRenderer.pageCount) {
                val page = pdfRenderer.openPage(i)
                val pageWidth = page.width
                val pageHeight = page.height
                val baseMax = max(pageWidth, pageHeight).coerceAtLeast(1)
                val renderScale = (1654f / baseMax.toFloat()).coerceIn(1.5f, 2.5f)
                val renderWidth = (pageWidth * renderScale).roundToInt().coerceAtLeast(1)
                val renderHeight = (pageHeight * renderScale).roundToInt().coerceAtLeast(1)

                val pageBitmap = Bitmap.createBitmap(renderWidth, renderHeight, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(pageBitmap)
                canvas.drawColor(Color.WHITE)
                page.render(pageBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                if (i == validTargetPage) {
                    val maxSigW = renderWidth * 0.35f
                    val maxSigH = renderHeight * 0.15f
                    val scale = min(maxSigW / sigBitmap.width, maxSigH / sigBitmap.height)
                    val sigW = (sigBitmap.width * scale).toInt()
                    val sigH = (sigBitmap.height * scale).toInt()

                    val scaledSig = Bitmap.createScaledBitmap(sigBitmap, max(1, sigW), max(1, sigH), true)

                    val margin = 32f * renderScale
                    val x = when (alignment) {
                        SignatureAlignment.BOTTOM_LEFT -> margin
                        SignatureAlignment.BOTTOM_CENTER -> (renderWidth - sigW) / 2f
                        SignatureAlignment.BOTTOM_RIGHT -> renderWidth - sigW - margin
                    }
                    val y = renderHeight - sigH - margin

                    canvas.drawBitmap(scaledSig, x, y, paint)
                    if (scaledSig != sigBitmap) {
                        scaledSig.recycle()
                    }
                }

                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, i + 1).create()
                val newPage = pdfDocument.startPage(pageInfo)
                val matrix = Matrix().apply {
                    setScale(pageWidth.toFloat() / renderWidth.toFloat(), pageHeight.toFloat() / renderHeight.toFloat())
                }
                newPage.canvas.drawBitmap(pageBitmap, matrix, paint)
                pdfDocument.finishPage(newPage)

                pageBitmap.recycle()
                page.close()
            }

            sigBitmap.recycle()
            pdfRenderer.close()
            fileDescriptor.close()

            if (targetFile.parentFile?.exists() == false) {
                targetFile.parentFile?.mkdirs()
            }

            FileOutputStream(targetFile).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfDocument.close()

            targetFile
        }
    }
}

