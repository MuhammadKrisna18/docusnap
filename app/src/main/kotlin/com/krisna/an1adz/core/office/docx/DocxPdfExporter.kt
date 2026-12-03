package com.krisna.an1adz.core.office.docx

import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import java.io.File
import java.io.FileOutputStream

class DocxPdfExporter {

    private val pageWidth = 595
    private val pageHeight = 842
    private val marginLeft = 48f
    private val marginRight = 48f
    private val marginTop = 52f
    private val marginBottom = 52f
    private val contentWidth = (pageWidth - marginLeft - marginRight).toInt()

    fun exportToPdf(document: DocxDocument, destinationFile: File): Result<File> {
        return try {
            destinationFile.parentFile?.let {
                if (!it.exists()) it.mkdirs()
            }

            val pdfDocument = PdfDocument()
            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var currentPage = pdfDocument.startPage(pageInfo)
            var canvas = currentPage.canvas
            var currentY = marginTop

            val titlePaint = TextPaint().apply {
                isAntiAlias = true
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                color = Color.rgb(15, 23, 42)
            }

            val bodyPaint = TextPaint().apply {
                isAntiAlias = true
                textSize = 11.5f
                color = Color.rgb(30, 41, 59)
            }

            val heading1Paint = TextPaint().apply {
                isAntiAlias = true
                textSize = 15.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                color = Color.rgb(29, 78, 216)
            }

            val heading2Paint = TextPaint().apply {
                isAntiAlias = true
                textSize = 13.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                color = Color.rgb(30, 41, 59)
            }

            val heading3Paint = TextPaint().apply {
                isAntiAlias = true
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                color = Color.rgb(51, 65, 85)
            }

            val tableHeaderPaint = TextPaint().apply {
                isAntiAlias = true
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                color = Color.rgb(15, 23, 42)
            }

            val tableCellPaint = TextPaint().apply {
                isAntiAlias = true
                textSize = 10.5f
                color = Color.rgb(30, 41, 59)
            }

            val footerPaint = TextPaint().apply {
                isAntiAlias = true
                textSize = 9f
                color = Color.rgb(100, 116, 139)
            }

            val accentPaint = Paint().apply {
                isAntiAlias = true
                color = Color.rgb(37, 99, 235)
                strokeWidth = 2f
            }

            val dividerPaint = Paint().apply {
                isAntiAlias = true
                color = Color.rgb(226, 232, 240)
                strokeWidth = 0.8f
            }

            val tableBorderPaint = Paint().apply {
                isAntiAlias = true
                color = Color.rgb(203, 213, 225)
                style = Paint.Style.STROKE
                strokeWidth = 0.75f
            }

            val tableHeaderBgPaint = Paint().apply {
                color = Color.rgb(241, 245, 249)
                style = Paint.Style.FILL
            }

            val tableAltBgPaint = Paint().apply {
                color = Color.rgb(248, 250, 252)
                style = Paint.Style.FILL
            }

            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

            fun drawFooter() {
                val lineY = pageHeight - 34f
                canvas.drawLine(marginLeft, lineY, pageWidth - marginRight, lineY, dividerPaint)
                val shortTitle = if (document.title.length > 48) {
                    "${document.title.take(45)}..."
                } else {
                    document.title
                }
                canvas.drawText(shortTitle, marginLeft, pageHeight - 20f, footerPaint)
                val pageLabel = "Halaman $pageNumber"
                val labelWidth = footerPaint.measureText(pageLabel)
                canvas.drawText(pageLabel, pageWidth - marginRight - labelWidth, pageHeight - 20f, footerPaint)
            }

            fun checkPageBreak(requiredHeight: Float) {
                if (currentY + requiredHeight > pageHeight - marginBottom) {
                    drawFooter()
                    pdfDocument.finishPage(currentPage)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    currentPage = pdfDocument.startPage(pageInfo)
                    canvas = currentPage.canvas
                    currentY = marginTop
                }
            }

            val titleLayout = createStaticLayout(document.title, titlePaint, contentWidth, Layout.Alignment.ALIGN_NORMAL, false)
            checkPageBreak(titleLayout.height.toFloat() + 24f)
            canvas.save()
            canvas.translate(marginLeft, currentY)
            titleLayout.draw(canvas)
            canvas.restore()
            currentY += titleLayout.height + 8f
            canvas.drawLine(marginLeft, currentY, marginLeft + 80f, currentY, accentPaint)
            currentY += 16f

            for (element in document.elements) {
                when (element) {
                    is DocxElement.Heading -> {
                        val paint = when {
                            element.level <= 1 -> heading1Paint
                            element.level == 2 -> heading2Paint
                            else -> heading3Paint
                        }
                        val layout = createStaticLayout(element.text, paint, contentWidth, Layout.Alignment.ALIGN_NORMAL, false)
                        checkPageBreak(layout.height.toFloat() + 34f)
                        currentY += 6f
                        canvas.save()
                        canvas.translate(marginLeft, currentY)
                        layout.draw(canvas)
                        canvas.restore()
                        currentY += layout.height + 8f
                    }

                    is DocxElement.Paragraph -> {
                        val indentOffset = if (element.isBullet) {
                            12f + (element.indentLevel.coerceIn(0, 4) * 14f)
                        } else {
                            0f
                        }
                        val availableWidth = (contentWidth - indentOffset).toInt().coerceAtLeast(100)

                        val spannable = SpannableStringBuilder()
                        if (element.isBullet) {
                            val bulletChar = if (element.indentLevel > 0) "◦  " else "•  "
                            spannable.append(bulletChar)
                        }
                        for (run in element.runs) {
                            val start = spannable.length
                            spannable.append(run.text)
                            val end = spannable.length

                            if (run.isBold && run.isItalic) {
                                spannable.setSpan(StyleSpan(Typeface.BOLD_ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            } else if (run.isBold) {
                                spannable.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            } else if (run.isItalic) {
                                spannable.setSpan(StyleSpan(Typeface.ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            }

                            if (run.isUnderline) {
                                spannable.setSpan(UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            }
                            if (run.isStrike) {
                                spannable.setSpan(StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            }
                            if (run.colorHex != null) {
                                try {
                                    val parsedColor = Color.parseColor("#${run.colorHex.removePrefix("#")}")
                                    spannable.setSpan(ForegroundColorSpan(parsedColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                } catch (_: Exception) {
                                }
                            }
                            if (run.fontSizeSp != null) {
                                val ratio = (run.fontSizeSp / 11.5f).coerceIn(0.65f, 2.5f)
                                spannable.setSpan(RelativeSizeSpan(ratio), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            }
                        }

                        val alignment = when (element.alignment) {
                            DocxAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
                            DocxAlignment.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                            else -> Layout.Alignment.ALIGN_NORMAL
                        }
                        val isJustify = element.alignment == DocxAlignment.JUSTIFY && !element.isBullet

                        val layout = createStaticLayout(spannable, bodyPaint, availableWidth, alignment, isJustify)
                        val spacingAfter = if (element.isBullet) 5f else 9f
                        checkPageBreak(layout.height.toFloat() + spacingAfter)
                        canvas.save()
                        canvas.translate(marginLeft + indentOffset, currentY)
                        layout.draw(canvas)
                        canvas.restore()
                        currentY += layout.height + spacingAfter
                    }

                    is DocxElement.Table -> {
                        val maxCols = element.rows.maxOfOrNull { it.cells.size } ?: 1
                        val colWidth = contentWidth / maxCols.toFloat()
                        val cellPadding = 7f

                        element.rows.forEachIndexed { rowIndex, row ->
                            val isHeaderRow = rowIndex == 0
                            val cellPaint = if (isHeaderRow) tableHeaderPaint else tableCellPaint
                            val cellLayouts = row.cells.map { cell ->
                                createStaticLayout(
                                    cell.text,
                                    cellPaint,
                                    (colWidth - (cellPadding * 2)).toInt().coerceAtLeast(10),
                                    Layout.Alignment.ALIGN_NORMAL,
                                    false
                                )
                            }
                            val rowHeight = (cellLayouts.maxOfOrNull { it.height } ?: 18) + (cellPadding * 2)

                            checkPageBreak(rowHeight + 4f)

                            if (isHeaderRow) {
                                canvas.drawRect(marginLeft, currentY, marginLeft + contentWidth, currentY + rowHeight, tableHeaderBgPaint)
                            } else if (rowIndex % 2 == 0) {
                                canvas.drawRect(marginLeft, currentY, marginLeft + contentWidth, currentY + rowHeight, tableAltBgPaint)
                            }

                            var cellX = marginLeft
                            for (colIdx in 0 until maxCols) {
                                canvas.drawRect(cellX, currentY, cellX + colWidth, currentY + rowHeight, tableBorderPaint)
                                val layout = cellLayouts.getOrNull(colIdx)
                                if (layout != null) {
                                    canvas.save()
                                    canvas.translate(cellX + cellPadding, currentY + cellPadding)
                                    layout.draw(canvas)
                                    canvas.restore()
                                }
                                cellX += colWidth
                            }
                            currentY += rowHeight
                        }
                        currentY += 14f
                    }

                    is DocxElement.Image -> {
                        try {
                            val bitmap = BitmapFactory.decodeByteArray(element.bytes, 0, element.bytes.size)
                            if (bitmap != null) {
                                val maxImgHeight = 380f
                                val scale = minOf(
                                    contentWidth.toFloat() / bitmap.width.toFloat(),
                                    maxImgHeight / bitmap.height.toFloat(),
                                    1f
                                )
                                val destWidth = bitmap.width * scale
                                val destHeight = bitmap.height * scale

                                checkPageBreak(destHeight + 14f)
                                val leftOffset = marginLeft + ((contentWidth - destWidth) / 2f)
                                val matrix = Matrix().apply {
                                    postScale(scale, scale)
                                    postTranslate(leftOffset, currentY)
                                }
                                canvas.drawBitmap(bitmap, matrix, bitmapPaint)
                                currentY += destHeight + 14f
                                bitmap.recycle()
                            }
                        } catch (_: Exception) {
                        }
                    }

                    is DocxElement.Divider -> {
                        checkPageBreak(14f)
                        canvas.drawLine(marginLeft, currentY + 4f, marginLeft + contentWidth, currentY + 4f, dividerPaint)
                        currentY += 14f
                    }
                }
            }

            drawFooter()
            pdfDocument.finishPage(currentPage)

            FileOutputStream(destinationFile).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfDocument.close()

            Result.success(destinationFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun createStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        width: Int,
        alignment: Layout.Alignment,
        justify: Boolean
    ): StaticLayout {
        val safeWidth = width.coerceAtLeast(10)
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(alignment)
            .setLineSpacing(0f, 1.22f)
            .setIncludePad(true)
        if (justify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
        }
        return builder.build()
    }
}
