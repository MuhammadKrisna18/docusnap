package com.krisna.an1adz.core.office.pptx

import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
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

class PptxPdfExporter {

    private val pageWidth = 960
    private val pageHeight = 540
    private val marginLeft = 48f
    private val marginRight = 48f
    private val marginTop = 44f
    private val marginBottom = 46f
    private val contentWidth = (pageWidth - marginLeft - marginRight).toInt()

    fun exportToPdf(presentation: PptxPresentation, destinationFile: File): Result<File> {
        return try {
            destinationFile.parentFile?.let {
                if (!it.exists()) it.mkdirs()
            }

            val pdfDocument = PdfDocument()
            var pdfPageNumber = 1

            val cardBorderPaint = Paint().apply {
                isAntiAlias = true
                color = Color.rgb(203, 213, 225)
                style = Paint.Style.STROKE
                strokeWidth = 1.25f
            }

            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

            presentation.slides.forEachIndexed { index, slide ->
                val slideNum = index + 1
                val bgColor = parseHexColor(slide.backgroundColorHex) ?: Color.WHITE
                val isDarkBg = isColorDark(bgColor)

                val primaryTextColor = if (isDarkBg) Color.rgb(248, 250, 252) else Color.rgb(24, 30, 42)
                val secondaryTextColor = if (isDarkBg) Color.rgb(203, 213, 225) else Color.rgb(71, 85, 105)
                val accentColor = if (isDarkBg) Color.rgb(96, 165, 250) else Color.rgb(37, 99, 235)
                val footerColor = if (isDarkBg) Color.rgb(148, 163, 184) else Color.rgb(100, 116, 139)

                val slideTitle = slide.title?.takeIf { !it.startsWith("Slide ", ignoreCase = true) } ?: "Slide $slideNum"

                val contentElements = slide.elements.filterNot {
                    it is PptxElement.Title && it.text.trim().equals(slideTitle.trim(), ignoreCase = true)
                }
                val imageElements = contentElements.filterIsInstance<PptxElement.Image>()
                val textAndTableElements = contentElements.filterNot { it is PptxElement.Image }

                val useTwoColumn = textAndTableElements.isNotEmpty() && imageElements.isNotEmpty()
                val textColWidth = if (useTwoColumn) (contentWidth * 0.58f).toInt() else contentWidth
                val imageColWidth = if (useTwoColumn) (contentWidth * 0.38f).toInt() else contentWidth
                val imageColLeft = if (useTwoColumn) marginLeft + (contentWidth * 0.62f) else marginLeft

                var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pdfPageNumber++).create()
                var page = pdfDocument.startPage(pageInfo)
                var canvas = page.canvas

                drawSlideCardFrame(canvas, bgColor, cardBorderPaint)

                val titlePaint = TextPaint().apply {
                    isAntiAlias = true
                    textSize = 23f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    color = primaryTextColor
                }

                val accentPaint = Paint().apply {
                    isAntiAlias = true
                    color = accentColor
                    style = Paint.Style.FILL
                }

                val footerPaint = TextPaint().apply {
                    isAntiAlias = true
                    textSize = 10f
                    color = footerColor
                }

                val titleLayout = createStaticLayout(slideTitle, titlePaint, contentWidth - 24, Layout.Alignment.ALIGN_NORMAL)
                canvas.drawRoundRect(
                    RectF(marginLeft, marginTop + 2f, marginLeft + 6f, marginTop + titleLayout.height.coerceAtLeast(24)),
                    3f,
                    3f,
                    accentPaint
                )
                canvas.save()
                canvas.translate(marginLeft + 16f, marginTop)
                titleLayout.draw(canvas)
                canvas.restore()

                val contentStartY = marginTop + titleLayout.height + 20f
                val maxBottomY = pageHeight - marginBottom
                val availableHeight = (maxBottomY - contentStartY).coerceAtLeast(60f)

                val fitScale = chooseBestFontScale(
                    elements = textAndTableElements,
                    columnWidth = textColWidth,
                    availableHeight = availableHeight,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor
                )

                if (imageElements.isNotEmpty()) {
                    drawImagesColumn(
                        canvas = canvas,
                        images = imageElements,
                        startX = imageColLeft,
                        startY = if (textAndTableElements.isEmpty()) contentStartY else contentStartY,
                        columnWidth = imageColWidth.toFloat(),
                        maxBottomY = maxBottomY,
                        bitmapPaint = bitmapPaint
                    )
                }

                var currentY = contentStartY
                for (element in textAndTableElements) {
                    val neededHeight = measureElementHeight(
                        element = element,
                        columnWidth = textColWidth,
                        fontScale = fitScale,
                        primaryTextColor = primaryTextColor,
                        secondaryTextColor = secondaryTextColor
                    )

                    if (currentY + neededHeight > maxBottomY && currentY > contentStartY + 10f) {
                        drawSlideFooter(canvas, presentation.title, slideNum, presentation.totalSlides, footerPaint)
                        pdfDocument.finishPage(page)

                        pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pdfPageNumber++).create()
                        page = pdfDocument.startPage(pageInfo)
                        canvas = page.canvas
                        drawSlideCardFrame(canvas, bgColor, cardBorderPaint)

                        val contTitle = "$slideTitle (Lanjutan)"
                        val contLayout = createStaticLayout(contTitle, titlePaint, contentWidth - 24, Layout.Alignment.ALIGN_NORMAL)
                        canvas.drawRoundRect(
                            RectF(marginLeft, marginTop + 2f, marginLeft + 6f, marginTop + contLayout.height.coerceAtLeast(24)),
                            3f,
                            3f,
                            accentPaint
                        )
                        canvas.save()
                        canvas.translate(marginLeft + 16f, marginTop)
                        contLayout.draw(canvas)
                        canvas.restore()
                        currentY = marginTop + contLayout.height + 20f
                    }

                    currentY += drawTextOrTableElement(
                        canvas = canvas,
                        element = element,
                        startX = marginLeft,
                        startY = currentY,
                        columnWidth = if (currentY == contentStartY || !useTwoColumn) textColWidth else contentWidth,
                        fontScale = fitScale,
                        primaryTextColor = primaryTextColor,
                        secondaryTextColor = secondaryTextColor,
                        accentColor = accentColor,
                        isDarkBg = isDarkBg
                    )
                }

                drawSlideFooter(canvas, presentation.title, slideNum, presentation.totalSlides, footerPaint)
                pdfDocument.finishPage(page)
            }

            FileOutputStream(destinationFile).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfDocument.close()

            Result.success(destinationFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun drawSlideCardFrame(
        canvas: Canvas,
        bgColor: Int,
        borderPaint: Paint
    ) {
        canvas.drawColor(Color.rgb(241, 245, 249))
        val cardRect = RectF(18f, 18f, pageWidth - 18f, pageHeight - 18f)
        val fillPaint = Paint().apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(cardRect, 12f, 12f, fillPaint)
        canvas.drawRoundRect(cardRect, 12f, 12f, borderPaint)
    }

    private fun drawSlideFooter(
        canvas: Canvas,
        presentationTitle: String,
        slideNum: Int,
        totalSlides: Int,
        footerPaint: TextPaint
    ) {
        val shortTitle = if (presentationTitle.length > 56) {
            "${presentationTitle.take(53)}..."
        } else {
            presentationTitle
        }
        val footerText = "DocuSnap  |  $shortTitle"
        canvas.drawText(footerText, marginLeft, pageHeight - 30f, footerPaint)

        val slideNumberBadge = "Slide $slideNum / $totalSlides"
        val badgeWidth = footerPaint.measureText(slideNumberBadge)
        canvas.drawText(slideNumberBadge, pageWidth - marginRight - badgeWidth, pageHeight - 30f, footerPaint)
    }

    private fun chooseBestFontScale(
        elements: List<PptxElement>,
        columnWidth: Int,
        availableHeight: Float,
        primaryTextColor: Int,
        secondaryTextColor: Int
    ): Float {
        if (elements.isEmpty()) return 1.0f
        val candidates = listOf(1.0f, 0.90f, 0.80f, 0.72f, 0.65f)
        for (scale in candidates) {
            var totalH = 0f
            for (el in elements) {
                totalH += measureElementHeight(el, columnWidth, scale, primaryTextColor, secondaryTextColor)
            }
            if (totalH <= availableHeight) {
                return scale
            }
        }
        return 0.65f
    }

    private fun measureElementHeight(
        element: PptxElement,
        columnWidth: Int,
        fontScale: Float,
        primaryTextColor: Int,
        secondaryTextColor: Int
    ): Float {
        return when (element) {
            is PptxElement.Title -> {
                val paint = createTextPaint(20f * fontScale, true, primaryTextColor)
                createStaticLayout(element.text, paint, columnWidth, Layout.Alignment.ALIGN_NORMAL).height + 12f
            }
            is PptxElement.Subtitle -> {
                val paint = createTextPaint(15.5f * fontScale, true, secondaryTextColor)
                createStaticLayout(element.text, paint, columnWidth, Layout.Alignment.ALIGN_NORMAL).height + 12f
            }
            is PptxElement.Paragraph -> {
                val paint = createTextPaint(13f * fontScale, false, primaryTextColor)
                val spannable = buildParagraphSpannable(element, 13f * fontScale, primaryTextColor)
                createStaticLayout(spannable, paint, columnWidth, Layout.Alignment.ALIGN_NORMAL).height + 8f
            }
            is PptxElement.Table -> {
                val maxCols = element.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
                val colW = columnWidth / maxCols.toFloat()
                val paint = createTextPaint(11f * fontScale, false, primaryTextColor)
                var total = 10f
                for (row in element.rows) {
                    val rowH = row.maxOfOrNull { cellText ->
                        createStaticLayout(cellText, paint, (colW - 10f).toInt().coerceAtLeast(10), Layout.Alignment.ALIGN_NORMAL).height
                    } ?: 16
                    total += rowH + 10f
                }
                total
            }
            is PptxElement.Image -> 0f
        }
    }

    private fun drawTextOrTableElement(
        canvas: Canvas,
        element: PptxElement,
        startX: Float,
        startY: Float,
        columnWidth: Int,
        fontScale: Float,
        primaryTextColor: Int,
        secondaryTextColor: Int,
        accentColor: Int,
        isDarkBg: Boolean
    ): Float {
        return when (element) {
            is PptxElement.Title -> {
                val paint = createTextPaint(20f * fontScale, true, accentColor)
                val layout = createStaticLayout(element.text, paint, columnWidth, Layout.Alignment.ALIGN_NORMAL)
                canvas.save()
                canvas.translate(startX, startY)
                layout.draw(canvas)
                canvas.restore()
                layout.height + 12f
            }
            is PptxElement.Subtitle -> {
                val paint = createTextPaint(15.5f * fontScale, true, secondaryTextColor)
                val layout = createStaticLayout(element.text, paint, columnWidth, Layout.Alignment.ALIGN_NORMAL)
                canvas.save()
                canvas.translate(startX, startY)
                layout.draw(canvas)
                canvas.restore()
                layout.height + 12f
            }
            is PptxElement.Paragraph -> {
                val baseSize = 13f * fontScale
                val paint = createTextPaint(baseSize, false, primaryTextColor)
                val spannable = buildParagraphSpannable(element, baseSize, accentColor)
                val layout = createStaticLayout(spannable, paint, columnWidth, Layout.Alignment.ALIGN_NORMAL)
                canvas.save()
                canvas.translate(startX, startY)
                layout.draw(canvas)
                canvas.restore()
                layout.height + 8f
            }
            is PptxElement.Table -> {
                val maxCols = element.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
                val colW = columnWidth / maxCols.toFloat()
                val cellPadding = 5f
                val borderPaint = Paint().apply {
                    color = if (isDarkBg) Color.rgb(71, 85, 105) else Color.rgb(203, 213, 225)
                    style = Paint.Style.STROKE
                    strokeWidth = 0.75f
                }
                val headerBg = Paint().apply {
                    color = if (isDarkBg) Color.rgb(51, 65, 85) else Color.rgb(241, 245, 249)
                    style = Paint.Style.FILL
                }
                var y = startY
                element.rows.forEachIndexed { rIdx, row ->
                    val isHeader = rIdx == 0
                    val cellPaint = createTextPaint(11f * fontScale, isHeader, primaryTextColor)
                    val layouts = row.map { cellText ->
                        createStaticLayout(cellText, cellPaint, (colW - cellPadding * 2).toInt().coerceAtLeast(10), Layout.Alignment.ALIGN_NORMAL)
                    }
                    val rowH = (layouts.maxOfOrNull { it.height } ?: 16) + (cellPadding * 2)
                    if (isHeader) {
                        canvas.drawRect(startX, y, startX + columnWidth, y + rowH, headerBg)
                    }
                    var x = startX
                    for (cIdx in 0 until maxCols) {
                        canvas.drawRect(x, y, x + colW, y + rowH, borderPaint)
                        val l = layouts.getOrNull(cIdx)
                        if (l != null) {
                            canvas.save()
                            canvas.translate(x + cellPadding, y + cellPadding)
                            l.draw(canvas)
                            canvas.restore()
                        }
                        x += colW
                    }
                    y += rowH
                }
                (y - startY) + 10f
            }
            is PptxElement.Image -> 0f
        }
    }

    private fun drawImagesColumn(
        canvas: Canvas,
        images: List<PptxElement.Image>,
        startX: Float,
        startY: Float,
        columnWidth: Float,
        maxBottomY: Float,
        bitmapPaint: Paint
    ) {
        val availableH = (maxBottomY - startY).coerceAtLeast(60f)
        val perImageMaxH = ((availableH - ((images.size - 1) * 10f)) / images.size.coerceAtLeast(1)).coerceAtLeast(60f)
        var y = startY

        for (img in images) {
            if (y >= maxBottomY - 40f) break
            try {
                val bitmap = BitmapFactory.decodeByteArray(img.bytes, 0, img.bytes.size)
                if (bitmap != null) {
                    val scale = minOf(
                        columnWidth / bitmap.width.toFloat(),
                        perImageMaxH / bitmap.height.toFloat()
                    )
                    val destW = bitmap.width * scale
                    val destH = bitmap.height * scale
                    val left = startX + ((columnWidth - destW) / 2f)
                    val matrix = Matrix().apply {
                        postScale(scale, scale)
                        postTranslate(left, y)
                    }
                    canvas.drawBitmap(bitmap, matrix, bitmapPaint)
                    y += destH + 10f
                    bitmap.recycle()
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun buildParagraphSpannable(
        element: PptxElement.Paragraph,
        baseFontSize: Float,
        bulletColor: Int
    ): SpannableStringBuilder {
        val spannable = SpannableStringBuilder()
        if (element.isBullet) {
            val start = spannable.length
            spannable.append("•  ")
            spannable.setSpan(StyleSpan(Typeface.BOLD), start, spannable.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            spannable.setSpan(ForegroundColorSpan(bulletColor), start, spannable.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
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
                    val c = Color.parseColor("#${run.colorHex.removePrefix("#")}")
                    spannable.setSpan(ForegroundColorSpan(c), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                } catch (_: Exception) {
                }
            }
            if (run.fontSizeSp != null) {
                val ratio = (run.fontSizeSp / 16f).coerceIn(0.75f, 1.8f)
                if (kotlin.math.abs(ratio - 1f) > 0.08f && baseFontSize > 0f) {
                    spannable.setSpan(RelativeSizeSpan(ratio), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
        }
        return spannable
    }

    private fun createTextPaint(size: Float, bold: Boolean, textColor: Int): TextPaint {
        return TextPaint().apply {
            isAntiAlias = true
            textSize = size
            typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            color = textColor
        }
    }

    private fun parseHexColor(hex: String?): Int? {
        if (hex.isNullOrBlank()) return null
        return try {
            Color.parseColor("#${hex.removePrefix("#")}")
        } catch (_: Exception) {
            null
        }
    }

    private fun isColorDark(color: Int): Boolean {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        val luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        return luminance < 0.5
    }

    private fun createStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        width: Int,
        alignment: Layout.Alignment
    ): StaticLayout {
        val safeWidth = width.coerceAtLeast(10)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(alignment)
            .setLineSpacing(0f, 1.18f)
            .setIncludePad(true)
            .build()
    }
}
