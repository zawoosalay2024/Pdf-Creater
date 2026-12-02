package com.example.scanner

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.io.FileOutputStream

sealed interface TypedBlock {
    data class Title(val text: String) : TypedBlock
    data class Heading(val text: String) : TypedBlock
    data class Bullet(val text: String) : TypedBlock
    data class Numbered(val numberLabel: String, val text: String) : TypedBlock
    data class Paragraph(val text: String) : TypedBlock
    data object Divider : TypedBlock
}

object TypedDocumentRenderer {

    private const val PAGE_WIDTH_PT = 595 // A4
    private const val PAGE_HEIGHT_PT = 842 // A4
    private const val MARGIN_X = 48f
    private const val MARGIN_TOP = 54f
    private const val MARGIN_BOTTOM = 52f

    /**
     * Parses lightweight structured text (# Title, ## Heading, - Bullet, 1. Item, ---) into typed blocks.
     */
    fun parseBlocks(rawText: String): List<TypedBlock> {
        val blocks = mutableListOf<TypedBlock>()
        val paragraphBuffer = StringBuilder()

        fun flushParagraph() {
            val text = paragraphBuffer.toString().trim()
            if (text.isNotEmpty()) {
                blocks.add(TypedBlock.Paragraph(text))
            }
            paragraphBuffer.clear()
        }

        val lines = rawText.replace("\r\n", "\n").split("\n")
        for (line in lines) {
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> flushParagraph()
                trimmed == "---" || trimmed == "***" -> {
                    flushParagraph()
                    blocks.add(TypedBlock.Divider)
                }
                trimmed.startsWith("# ") -> {
                    flushParagraph()
                    blocks.add(TypedBlock.Title(cleanInlineMarkdown(trimmed.removePrefix("# ").trim())))
                }
                trimmed.startsWith("## ") || trimmed.startsWith("### ") -> {
                    flushParagraph()
                    val headingText = trimmed.replaceFirst(Regex("^#{2,3}\\s+"), "").trim()
                    blocks.add(TypedBlock.Heading(cleanInlineMarkdown(headingText)))
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                    flushParagraph()
                    val bulletText = trimmed.substring(2).trim()
                    blocks.add(TypedBlock.Bullet(cleanInlineMarkdown(bulletText)))
                }
                Regex("^\\d+[.)]\\s+.+").matches(trimmed) -> {
                    flushParagraph()
                    val match = Regex("^(\\d+[.)])\\s+(.+)$").find(trimmed)
                    if (match != null) {
                        blocks.add(
                            TypedBlock.Numbered(
                                numberLabel = match.groupValues[1],
                                text = cleanInlineMarkdown(match.groupValues[2].trim())
                            )
                        )
                    }
                }
                else -> {
                    if (paragraphBuffer.isNotEmpty()) {
                        paragraphBuffer.append(" ")
                    }
                    paragraphBuffer.append(cleanInlineMarkdown(trimmed))
                }
            }
        }
        flushParagraph()
        return blocks
    }

    private fun cleanInlineMarkdown(text: String): String {
        return text
            .replace("**", "")
            .replace("__", "")
    }

    /**
     * Renders parsed typed blocks into a crisp, multi-page computer-typeset A4 PDF.
     */
    fun renderToTypedPdf(
        context: Context,
        formattedText: String,
        docTitle: String,
        fontStyle: TypedFontStyle,
        textSize: TypedTextSize,
        outputFileName: String,
        writerFactory: () -> ScanPdfPageWriter = { DefaultTypedPdfWriter() }
    ): File {
        val blocks = parseBlocks(formattedText)
        require(blocks.isNotEmpty()) { "Document text is empty." }

        val outDir = File(context.getExternalFilesDir(null), "PDF2Go_Documents")
        if (!outDir.exists()) outDir.mkdirs()

        val safeName = ScanPdfBuilder.sanitizePdfName(outputFileName, "Typed_Document")
        val outputFile = File(outDir, safeName)

        val baseFamily = when (fontStyle) {
            TypedFontStyle.MODERN_SANS -> Typeface.SANS_SERIF
            TypedFontStyle.CLASSIC_SERIF -> Typeface.SERIF
            TypedFontStyle.TYPEWRITER_MONO -> Typeface.MONOSPACE
        }

        val bodySize = textSize.bodySp
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1B20")
            this.textSize = bodySize + 8f
            typeface = Typeface.create(baseFamily, Typeface.BOLD)
        }
        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4F378B")
            this.textSize = bodySize + 3f
            typeface = Typeface.create(baseFamily, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1B20")
            this.textSize = bodySize
            typeface = Typeface.create(baseFamily, Typeface.NORMAL)
        }
        val bulletMarkerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6750A4")
            this.textSize = bodySize
            typeface = Typeface.create(baseFamily, Typeface.BOLD)
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6750A4")
            strokeWidth = 2f
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6E0E9")
            strokeWidth = 1f
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#79747E")
            this.textSize = 9f
            typeface = Typeface.create(baseFamily, Typeface.NORMAL)
        }

        val usableWidth = (PAGE_WIDTH_PT - MARGIN_X * 2).toInt()
        val maxContentY = PAGE_HEIGHT_PT - MARGIN_BOTTOM

        val writer = writerFactory()
        var pageNum = 0
        var currentCanvas: Canvas? = null
        var cursorY = MARGIN_TOP

        fun startNewPage() {
            if (currentCanvas != null) {
                writer.endPage()
            }
            pageNum++
            currentCanvas = writer.beginPage(PAGE_WIDTH_PT, PAGE_HEIGHT_PT, pageNum).apply {
                drawColor(Color.WHITE)
                // Clean subtle header rule
                drawLine(MARGIN_X, 34f, PAGE_WIDTH_PT - MARGIN_X, 34f, dividerPaint)
                val headerLabel = if (docTitle.isNotBlank()) docTitle else "Typed Document"
                drawText(headerLabel, MARGIN_X, 27f, footerPaint)
                drawText("Page $pageNum", PAGE_WIDTH_PT - MARGIN_X - 36f, PAGE_HEIGHT_PT - 24f, footerPaint)
            }
            cursorY = MARGIN_TOP
        }

        try {
            startNewPage()

            for (block in blocks) {
                when (block) {
                    is TypedBlock.Title -> {
                        val layout = StaticLayout.Builder.obtain(
                            block.text, 0, block.text.length, titlePaint, usableWidth
                        ).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(2f, 1.15f)
                            .setIncludePad(true)
                            .build()

                        if (cursorY + layout.height + 16f > maxContentY && cursorY > MARGIN_TOP + 20f) {
                            startNewPage()
                        }
                        val canvas = currentCanvas!!
                        canvas.save()
                        canvas.translate(MARGIN_X, cursorY)
                        layout.draw(canvas)
                        canvas.restore()
                        cursorY += layout.height + 6f
                        canvas.drawLine(MARGIN_X, cursorY, MARGIN_X + 96f, cursorY, accentPaint)
                        cursorY += 14f
                    }
                    is TypedBlock.Heading -> {
                        val layout = StaticLayout.Builder.obtain(
                            block.text, 0, block.text.length, headingPaint, usableWidth
                        ).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(2f, 1.15f)
                            .setIncludePad(true)
                            .build()

                        if (cursorY + layout.height + 12f > maxContentY && cursorY > MARGIN_TOP + 20f) {
                            startNewPage()
                        }
                        cursorY += 4f
                        val canvas = currentCanvas!!
                        canvas.save()
                        canvas.translate(MARGIN_X, cursorY)
                        layout.draw(canvas)
                        canvas.restore()
                        cursorY += layout.height + 8f
                    }
                    is TypedBlock.Bullet -> {
                        val indent = 18f
                        val layout = StaticLayout.Builder.obtain(
                            block.text, 0, block.text.length, bodyPaint, (usableWidth - indent).toInt()
                        ).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(2f, 1.25f)
                            .setIncludePad(true)
                            .build()

                        if (cursorY + layout.height + 8f > maxContentY && cursorY > MARGIN_TOP + 20f) {
                            startNewPage()
                        }
                        val canvas = currentCanvas!!
                        canvas.drawText("•", MARGIN_X + 4f, cursorY + bodyPaint.textSize, bulletMarkerPaint)
                        canvas.save()
                        canvas.translate(MARGIN_X + indent, cursorY)
                        layout.draw(canvas)
                        canvas.restore()
                        cursorY += layout.height + 6f
                    }
                    is TypedBlock.Numbered -> {
                        val indent = 24f
                        val layout = StaticLayout.Builder.obtain(
                            block.text, 0, block.text.length, bodyPaint, (usableWidth - indent).toInt()
                        ).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(2f, 1.25f)
                            .setIncludePad(true)
                            .build()

                        if (cursorY + layout.height + 8f > maxContentY && cursorY > MARGIN_TOP + 20f) {
                            startNewPage()
                        }
                        val canvas = currentCanvas!!
                        canvas.drawText(block.numberLabel, MARGIN_X, cursorY + bodyPaint.textSize, bulletMarkerPaint)
                        canvas.save()
                        canvas.translate(MARGIN_X + indent, cursorY)
                        layout.draw(canvas)
                        canvas.restore()
                        cursorY += layout.height + 6f
                    }
                    is TypedBlock.Paragraph -> {
                        val layout = StaticLayout.Builder.obtain(
                            block.text, 0, block.text.length, bodyPaint, usableWidth
                        ).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(2f, 1.3f)
                            .setIncludePad(true)
                            .build()

                        if (cursorY + layout.height <= maxContentY) {
                            val canvas = currentCanvas!!
                            canvas.save()
                            canvas.translate(MARGIN_X, cursorY)
                            layout.draw(canvas)
                            canvas.restore()
                            cursorY += layout.height + 10f
                        } else {
                            // Draw line-by-line across pages for very long paragraphs
                            for (lineIdx in 0 until layout.lineCount) {
                                val lineTop = layout.getLineTop(lineIdx)
                                val lineBottom = layout.getLineBottom(lineIdx)
                                val lineH = (lineBottom - lineTop).toFloat()
                                if (cursorY + lineH > maxContentY) {
                                    startNewPage()
                                }
                                val lineStart = layout.getLineStart(lineIdx)
                                val lineEnd = layout.getLineEnd(lineIdx)
                                val lineText = block.text.substring(lineStart, lineEnd).trimEnd('\n')
                                currentCanvas!!.drawText(lineText, MARGIN_X, cursorY - layout.getLineAscent(lineIdx), bodyPaint)
                                cursorY += lineH
                            }
                            cursorY += 10f
                        }
                    }
                    is TypedBlock.Divider -> {
                        if (cursorY + 18f > maxContentY) {
                            startNewPage()
                        }
                        cursorY += 6f
                        currentCanvas!!.drawLine(MARGIN_X, cursorY, PAGE_WIDTH_PT - MARGIN_X, cursorY, dividerPaint)
                        cursorY += 12f
                    }
                }
            }

            if (currentCanvas != null) {
                writer.endPage()
                currentCanvas = null
            }

            writer.writeToFile(outputFile)
        } finally {
            writer.close()
        }

        return outputFile
    }

    /**
     * Exports the digitized handwritten document as a cleanly formatted Word (.doc) file.
     */
    fun renderToWordDoc(
        context: Context,
        formattedText: String,
        docTitle: String,
        fontStyle: TypedFontStyle,
        outputFileName: String
    ): File {
        val outDir = File(context.getExternalFilesDir(null), "PDF2Go_Documents")
        if (!outDir.exists()) outDir.mkdirs()

        val baseName = outputFileName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('_')
            .ifEmpty { "Typed_Document_${System.currentTimeMillis()}" }
            .removeSuffix(".pdf")
            .removeSuffix(".doc")
        val outputFile = File(outDir, "$baseName.doc")

        val cssFont = when (fontStyle) {
            TypedFontStyle.MODERN_SANS -> "'Segoe UI', 'Noto Sans Myanmar', Arial, sans-serif"
            TypedFontStyle.CLASSIC_SERIF -> "'Georgia', 'Noto Serif Myanmar', 'Times New Roman', serif"
            TypedFontStyle.TYPEWRITER_MONO -> "'Consolas', 'Courier New', monospace"
        }

        val blocks = parseBlocks(formattedText)
        val html = StringBuilder()
        html.append("<html xmlns:o='urn:schemas-microsoft-com:office:office' xmlns:w='urn:schemas-microsoft-com:office:word' xmlns='http://www.w3.org/TR/REC-html40'>\n")
        html.append("<head><meta charset='utf-8'><title>").append(escapeHtml(docTitle)).append("</title>\n")
        html.append("<style>\n")
        html.append("body { font-family: $cssFont; font-size: 11.5pt; line-height: 1.6; margin: 1in; color: #1D1B20; }\n")
        html.append("h1 { font-size: 20pt; color: #1D1B20; border-bottom: 2px solid #6750A4; padding-bottom: 6px; margin-bottom: 14px; }\n")
        html.append("h2 { font-size: 14pt; color: #4F378B; margin-top: 16px; margin-bottom: 8px; }\n")
        html.append("p { margin-bottom: 10px; }\n")
        html.append("ul, ol { margin-left: 20px; margin-bottom: 10px; }\n")
        html.append("hr { border: none; border-top: 1px solid #E6E0E9; margin: 18px 0; }\n")
        html.append("</style></head><body>\n")

        var inUl = false
        var inOl = false
        fun closeLists() {
            if (inUl) {
                html.append("</ul>\n")
                inUl = false
            }
            if (inOl) {
                html.append("</ol>\n")
                inOl = false
            }
        }

        for (block in blocks) {
            when (block) {
                is TypedBlock.Title -> {
                    closeLists()
                    html.append("<h1>").append(escapeHtml(block.text)).append("</h1>\n")
                }
                is TypedBlock.Heading -> {
                    closeLists()
                    html.append("<h2>").append(escapeHtml(block.text)).append("</h2>\n")
                }
                is TypedBlock.Bullet -> {
                    if (inOl) {
                        html.append("</ol>\n")
                        inOl = false
                    }
                    if (!inUl) {
                        html.append("<ul>\n")
                        inUl = true
                    }
                    html.append("<li>").append(escapeHtml(block.text)).append("</li>\n")
                }
                is TypedBlock.Numbered -> {
                    if (inUl) {
                        html.append("</ul>\n")
                        inUl = false
                    }
                    if (!inOl) {
                        html.append("<ol>\n")
                        inOl = true
                    }
                    html.append("<li>").append(escapeHtml(block.text)).append("</li>\n")
                }
                is TypedBlock.Paragraph -> {
                    closeLists()
                    html.append("<p>").append(escapeHtml(block.text)).append("</p>\n")
                }
                is TypedBlock.Divider -> {
                    closeLists()
                    html.append("<hr/>\n")
                }
            }
        }
        closeLists()
        html.append("</body></html>")

        FileOutputStream(outputFile).use { fos ->
            fos.write(html.toString().toByteArray(Charsets.UTF_8))
        }
        return outputFile
    }

    fun renderToTextFile(
        context: Context,
        formattedText: String,
        outputFileName: String
    ): File {
        val outDir = File(context.getExternalFilesDir(null), "PDF2Go_Documents")
        if (!outDir.exists()) outDir.mkdirs()

        val baseName = outputFileName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('_')
            .ifEmpty { "Typed_Document_${System.currentTimeMillis()}" }
            .removeSuffix(".pdf")
            .removeSuffix(".txt")
        val outputFile = File(outDir, "$baseName.txt")

        FileOutputStream(outputFile).use { fos ->
            fos.write(formattedText.toByteArray(Charsets.UTF_8))
        }
        return outputFile
    }

    private fun escapeHtml(text: String): String {
        return text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }
}

private class DefaultTypedPdfWriter : ScanPdfPageWriter {
    private val document = PdfDocument()
    private var currentPage: PdfDocument.Page? = null

    override fun beginPage(widthPt: Int, heightPt: Int, pageNumber: Int): Canvas {
        val info = PdfDocument.PageInfo.Builder(widthPt, heightPt, pageNumber).create()
        val page = document.startPage(info)
        currentPage = page
        return page.canvas
    }

    override fun endPage() {
        currentPage?.let { document.finishPage(it) }
        currentPage = null
    }

    override fun writeToFile(outputFile: File) {
        FileOutputStream(outputFile).use { fos ->
            document.writeTo(fos)
        }
    }

    override fun close() {
        document.close()
    }
}
