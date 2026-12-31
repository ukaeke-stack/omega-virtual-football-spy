package com.example.data.phase9

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import org.json.JSONObject

/**
 * Exports StructuredReportDocument into validated CSV, JSON, PDF, and self-contained HTML files
 * stored under app-internal storage (zero broad storage permissions required).
 * Enforces secret stripping, XSS-safe HTML escaping, RFC-4180 CSV escaping, and output validation.
 */
object ReportExporter {

    fun exportToDirectory(
        document: StructuredReportDocument,
        format: ReportOutputFormat,
        outputDir: File
    ): Result<ExportArtifactResult> {
        return runCatching {
            if (!outputDir.exists() && !outputDir.mkdirs()) {
                throw IllegalStateException("Unable to create report export directory: ${outputDir.absolutePath}")
            }
            val exportId = "exp-${UUID.randomUUID().toString().take(12)}"
            val safeFileName = ExportSecretSanitizer.sanitizeFileName(
                "${document.title}_v${document.versionNumber}_${document.datasetFingerprint.take(8)}",
                format.extension
            )
            val targetFile = File(outputDir, safeFileName)
            // Canonical path guard preventing path traversal
            val canonDir = outputDir.canonicalPath
            val canonTarget = targetFile.canonicalPath
            if (!canonTarget.startsWith(canonDir + File.separator)) {
                throw SecurityException("Invalid export path detected.")
            }

            val bytes: ByteArray
            val preview: String
            var secretsStripped = true

            when (format) {
                ReportOutputFormat.CSV -> {
                    val rawCsv = buildCsv(document)
                    val safeCsv = ExportSecretSanitizer.redactSecrets(rawCsv)
                    if (ExportSecretSanitizer.containsExposedSecrets(safeCsv)) {
                        secretsStripped = false
                        throw SecurityException("CSV export blocked: potential sensitive credential detected.")
                    }
                    validateCsv(safeCsv)
                    bytes = safeCsv.toByteArray(Charsets.UTF_8)
                    preview = safeCsv.take(2000)
                }

                ReportOutputFormat.JSON -> {
                    val rawJson = document.toJsonString()
                    val safeJson = ExportSecretSanitizer.redactSecrets(rawJson)
                    if (ExportSecretSanitizer.containsExposedSecrets(safeJson)) {
                        secretsStripped = false
                        throw SecurityException("JSON export blocked: potential sensitive credential detected.")
                    }
                    // Verify parseability
                    val parsed = JSONObject(safeJson)
                    require(parsed.has("schemaVersion") && parsed.has("datasetFingerprint")) {
                        "JSON export missing required provenance fields."
                    }
                    bytes = safeJson.toByteArray(Charsets.UTF_8)
                    preview = safeJson.take(2000)
                }

                ReportOutputFormat.HTML -> {
                    val html = buildHtml(document)
                    if (ExportSecretSanitizer.containsExposedSecrets(html)) {
                        secretsStripped = false
                        throw SecurityException("HTML export blocked: potential sensitive credential detected.")
                    }
                    require(html.startsWith("<!DOCTYPE html>") && html.contains("</html>")) {
                        "HTML export failed structural validation."
                    }
                    bytes = html.toByteArray(Charsets.UTF_8)
                    preview = html.take(2000)
                }

                ReportOutputFormat.PDF -> {
                    val pdfBytes = buildPdfBytes(document)
                    validatePdf(pdfBytes)
                    bytes = pdfBytes
                    preview = "PDF document (${pdfBytes.size} bytes) · ${document.title} v${document.versionNumber}"
                }
            }

            require(bytes.isNotEmpty()) { "Generated export file is empty." }
            targetFile.writeBytes(bytes)
            val checksum = Phase9Utils.sha256Hex(bytes)

            ExportArtifactResult(
                exportId = exportId,
                format = format,
                fileName = safeFileName,
                filePath = targetFile.absolutePath,
                mimeType = format.mimeType,
                sizeBytes = bytes.size.toLong(),
                sha256Checksum = checksum,
                validationPassed = true,
                secretsStripped = secretsStripped,
                contentPreview = preview
            )
        }
    }

    internal fun buildCsv(doc: StructuredReportDocument): String = buildString {
        appendLine("record_section,content_kind,category,title_or_id,metric_or_value,sample_size,timestamp_utc,details_or_ref")
        val ts = Phase9Utils.formatIsoUtc(doc.generatedAtMs)

        // Metadata rows
        appendCsvRow("METADATA", "REPORT_HEADER", doc.reportCategory.id, doc.reportId, "v${doc.versionNumber} (${doc.status.name})", "0", ts, "fingerprint=${doc.datasetFingerprint}")
        appendCsvRow("METADATA", "EXECUTIVE_SUMMARY", doc.reportCategory.id, doc.title, doc.reliabilitySummary, doc.exclusions.totalIncluded.toString(), ts, doc.executiveSummary)
        appendCsvRow("METADATA", "METHODOLOGY", doc.reportCategory.id, "methodology", "scope", doc.exclusions.totalExamined.toString(), ts, doc.methodology)
        appendCsvRow("EXCLUSION", "BREAKDOWN", doc.reportCategory.id, "exclusions", "excluded=${doc.exclusions.totalExcluded}", doc.exclusions.totalExamined.toString(), ts, doc.exclusions.toJsonString())

        // Derived findings
        doc.findings.forEach { f ->
            appendCsvRow("DERIVED_RESULT", f.contentKind.name, doc.reportCategory.id, f.title, f.metricValue, f.sampleSize.toString(), ts, "${f.detail} ${f.evidenceRef}".trim())
        }

        // Source & derived tables
        doc.tables.forEach { t ->
            val sec = if (t.contentKind == ReportContentKind.OBSERVED_FACT) "SOURCE_RECORD" else "DERIVED_RESULT"
            t.rows.forEachIndexed { idx, row ->
                appendCsvRow(
                    sec,
                    t.contentKind.name,
                    t.id,
                    row.firstOrNull() ?: "row_${idx + 1}",
                    row.getOrNull(1) ?: "",
                    row.size.toString(),
                    ts,
                    t.headers.zip(row).joinToString(" | ") { (h, v) -> "$h=$v" }
                )
            }
        }

        // Limitations
        doc.limitations.forEachIndexed { idx, lim ->
            appendCsvRow("LIMITATION", "DISCLAIMER", doc.reportCategory.id, "lim_${idx + 1}", "MANDATORY", "0", ts, lim)
        }
    }

    private fun StringBuilder.appendCsvRow(vararg cols: String) {
        appendLine(cols.joinToString(",") { ExportSecretSanitizer.escapeCsv(it) })
    }

    private fun validateCsv(csv: String) {
        val lines = csv.lineSequence().filter { it.isNotBlank() }.toList()
        require(lines.isNotEmpty() && lines.first().startsWith("record_section,content_kind,")) {
            "CSV export missing required header row."
        }
    }

    internal fun buildHtml(doc: StructuredReportDocument): String = buildString {
        append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"UTF-8\">")
        append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1.0\">")
        append("<title>${ExportSecretSanitizer.escapeHtml(doc.title)}</title>")
        append(
            """
            <style>
              body{font-family:-apple-system,Segoe UI,Roboto,sans-serif;background:#07131E;color:#E6F1FA;margin:0;padding:24px;line-height:1.5;}
              .card{background:#0E1E2E;border:1px solid #1E3A54;border-radius:10px;padding:18px;margin-bottom:16px;}
              h1{color:#22D3EE;margin:0 0 6px 0;font-size:22px;}
              h2{color:#7DD3FC;margin:0 0 10px 0;font-size:16px;}
              .meta{font-size:12px;color:#94A3B8;}
              .badge{display:inline-block;padding:2px 8px;border-radius:999px;font-size:11px;font-weight:600;background:#163047;color:#38BDF8;margin-right:6px;}
              .sim{background:#3B220A;color:#FBBF24;}
              table{width:100%;border-collapse:collapse;font-size:12px;margin-top:8px;}
              th,td{border:1px solid #1E3A54;padding:6px 8px;text-align:left;}
              th{background:#12283C;color:#7DD3FC;}
              .bar-row{display:flex;align-items:center;margin:4px 0;font-size:12px;}
              .bar-lbl{width:120px;color:#CBD5E1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;}
              .bar-track{flex:1;background:#12283C;height:14px;border-radius:4px;overflow:hidden;margin:0 8px;}
              .bar-fill{height:100%;background:#22D3EE;}
              @media print{body{background:#fff;color:#000;}.card{background:#fff;border-color:#ccc;}h1,h2{color:#000;}th{background:#eee;color:#000;}}
            </style>
            """.trimIndent()
        )
        append("</head><body>")
        append("<div class=\"card\">")
        append("<div class=\"meta\">OMEGA VIRTUAL FOOTBALL SPY · ANALYTICS &amp; REPORTING · PHASE 9</div>")
        append("<h1>${ExportSecretSanitizer.escapeHtml(doc.title)}</h1>")
        append("<div class=\"meta\">Report ID: ${ExportSecretSanitizer.escapeHtml(doc.reportId)} · Version v${doc.versionNumber} · Status: ${doc.status.name} · Fingerprint: ${ExportSecretSanitizer.escapeHtml(doc.datasetFingerprint)}</div>")
        append("<div class=\"meta\">Generated: ${Phase9Utils.formatIsoUtc(doc.generatedAtMs)} by ${ExportSecretSanitizer.escapeHtml(doc.generatedByRole)}</div>")
        append("<p>${ExportSecretSanitizer.escapeHtml(doc.executiveSummary)}</p>")
        append("</div>")

        append("<div class=\"card\"><h2>Findings</h2>")
        doc.findings.forEach { f ->
            val cls = if (f.contentKind == ReportContentKind.SIMULATED_RESULT) "badge sim" else "badge"
            append("<div style=\"margin-bottom:10px;\"><span class=\"$cls\">${ExportSecretSanitizer.escapeHtml(f.contentKind.label)}</span>")
            append("<strong>${ExportSecretSanitizer.escapeHtml(f.title)}:</strong> ${ExportSecretSanitizer.escapeHtml(f.metricValue)}")
            append("<div class=\"meta\">${ExportSecretSanitizer.escapeHtml(f.detail)} (n=${f.sampleSize})</div></div>")
        }
        append("</div>")

        if (doc.charts.isNotEmpty()) {
            append("<div class=\"card\"><h2>Charts &amp; Visual Summaries</h2>")
            doc.charts.filter { it.points.isNotEmpty() }.forEach { chart ->
                val maxVal = chart.points.maxOfOrNull { it.value }?.coerceAtLeast(1.0) ?: 1.0
                append("<h3 style=\"font-size:14px;margin:10px 0 4px 0;\">${ExportSecretSanitizer.escapeHtml(chart.title)} (n=${chart.sampleSize})</h3>")
                chart.points.take(10).forEach { pt ->
                    val pct = ((pt.value / maxVal) * 100.0).coerceIn(0.0, 100.0)
                    append("<div class=\"bar-row\"><span class=\"bar-lbl\">${ExportSecretSanitizer.escapeHtml(pt.label)}</span>")
                    append("<div class=\"bar-track\"><div class=\"bar-fill\" style=\"width:${"%.1f".format(Locale.US, pct)}%\"></div></div>")
                    append("<span>${"%.2f".format(Locale.US, pt.value)}</span></div>")
                }
                append("<div class=\"meta\">${ExportSecretSanitizer.escapeHtml(chart.legend)} · ${ExportSecretSanitizer.escapeHtml(chart.disclaimer)}</div>")
            }
            append("</div>")
        }

        doc.tables.forEach { t ->
            append("<div class=\"card\"><h2>${ExportSecretSanitizer.escapeHtml(t.title)}</h2>")
            append("<div class=\"meta\">${ExportSecretSanitizer.escapeHtml(t.contentKind.label)}</div>")
            append("<table><thead><tr>")
            t.headers.forEach { append("<th>${ExportSecretSanitizer.escapeHtml(it)}</th>") }
            append("</tr></thead><tbody>")
            t.rows.forEach { row ->
                append("<tr>")
                row.forEach { append("<td>${ExportSecretSanitizer.escapeHtml(it)}</td>") }
                append("</tr>")
            }
            append("</tbody></table>")
            if (t.footnote.isNotBlank()) append("<div class=\"meta\" style=\"margin-top:6px;\">${ExportSecretSanitizer.escapeHtml(t.footnote)}</div>")
            append("</div>")
        }

        append("<div class=\"card\"><h2>Methodology, Exclusions &amp; Limitations</h2>")
        append("<p class=\"meta\">${ExportSecretSanitizer.escapeHtml(doc.methodology)}</p>")
        append("<p class=\"meta\">Exclusions: examined=${doc.exclusions.totalExamined}, included=${doc.exclusions.totalIncluded}, excluded=${doc.exclusions.totalExcluded}.</p>")
        append("<ul>")
        doc.limitations.forEach { append("<li class=\"meta\">${ExportSecretSanitizer.escapeHtml(it)}</li>") }
        append("</ul></div>")
        append("</body></html>")
    }

    internal fun buildPdfBytes(doc: StructuredReportDocument): ByteArray {
        val nativeAttempt = runCatching { buildNativePdfBytes(doc) }.getOrNull()
        if (nativeAttempt != null && nativeAttempt.size > 100 &&
            String(nativeAttempt.copyOfRange(0, 5), Charsets.US_ASCII) == "%PDF-"
        ) {
            return nativeAttempt
        }
        return buildPureKotlinPdf14(doc)
    }

    private fun buildNativePdfBytes(doc: StructuredReportDocument): ByteArray {
        val pageWidth = 595 // A4 points
        val pageHeight = 842
        val margin = 36f
        val contentWidth = pageWidth - margin * 2

        val pdf = PdfDocument()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas: Canvas = page.canvas
        var y = margin + 12f

        val titlePaint = Paint().apply { color = Color.rgb(10, 42, 67); textSize = 16f; isFakeBoldText = true; isAntiAlias = true }
        val h2Paint = Paint().apply { color = Color.rgb(14, 116, 144); textSize = 12f; isFakeBoldText = true; isAntiAlias = true }
        val bodyPaint = Paint().apply { color = Color.rgb(30, 41, 59); textSize = 9.5f; isAntiAlias = true }
        val mutedPaint = Paint().apply { color = Color.rgb(100, 116, 139); textSize = 8f; isAntiAlias = true }
        val barPaint = Paint().apply { color = Color.rgb(6, 182, 212); style = Paint.Style.FILL; isAntiAlias = true }
        val trackPaint = Paint().apply { color = Color.rgb(226, 232, 240); style = Paint.Style.FILL }
        val linePaint = Paint().apply { color = Color.rgb(203, 213, 225); strokeWidth = 0.8f }

        fun newPageIfNeeded(requiredHeight: Float) {
            if (y + requiredHeight > pageHeight - 48f) {
                canvas.drawText("OMEGA Spy Phase 9 · Page $pageNum", margin, pageHeight - 20f, mutedPaint)
                pdf.finishPage(page)
                pageNum += 1
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = margin + 12f
            }
        }

        fun drawWrapped(text: String, paint: Paint, lineHeight: Float, maxChars: Int = 92) {
            val safe = ExportSecretSanitizer.redactSecrets(text)
            val words = safe.split(" ")
            var line = ""
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (candidate.length > maxChars && line.isNotEmpty()) {
                    newPageIfNeeded(lineHeight)
                    canvas.drawText(line, margin, y, paint)
                    y += lineHeight
                    line = word
                } else {
                    line = candidate
                }
            }
            if (line.isNotEmpty()) {
                newPageIfNeeded(lineHeight)
                canvas.drawText(line, margin, y, paint)
                y += lineHeight
            }
        }

        val headerBg = Paint().apply { color = Color.rgb(7, 19, 30) }
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 58f, headerBg)
        val brandPaint = Paint().apply { color = Color.rgb(34, 211, 238); textSize = 11f; isFakeBoldText = true; isAntiAlias = true }
        canvas.drawText("OMEGA VIRTUAL FOOTBALL SPY · INTELLIGENCE REPORT", margin, 26f, brandPaint)
        val subPaint = Paint().apply { color = Color.rgb(203, 213, 225); textSize = 8.5f; isAntiAlias = true }
        canvas.drawText("Generated ${Phase9Utils.formatIsoUtc(doc.generatedAtMs)} · v${doc.versionNumber} · Fingerprint ${doc.datasetFingerprint.take(16)}", margin, 44f, subPaint)
        y = 82f

        drawWrapped(doc.title, titlePaint, 20f, 54)
        drawWrapped("Report ID: ${doc.reportId} | Category: ${doc.reportCategory.label} | Status: ${doc.status.name} | Role: ${doc.generatedByRole}", mutedPaint, 13f)
        y += 6f
        canvas.drawLine(margin, y, margin + contentWidth, y, linePaint)
        y += 14f

        drawWrapped("Executive Summary", h2Paint, 16f)
        drawWrapped(doc.executiveSummary, bodyPaint, 13f)
        y += 8f

        drawWrapped("Key Findings (Segregated by Evidence Type)", h2Paint, 16f)
        doc.findings.forEach { f ->
            newPageIfNeeded(30f)
            drawWrapped("[${f.contentKind.label}] ${f.title}: ${f.metricValue}", bodyPaint, 13f)
            drawWrapped("  ${f.detail} (n=${f.sampleSize})", mutedPaint, 11f)
            y += 2f
        }
        y += 8f

        doc.charts.filter { it.points.isNotEmpty() }.take(4).forEach { chart ->
            val maxVal = chart.points.maxOfOrNull { it.value }?.coerceAtLeast(1.0) ?: 1.0
            newPageIfNeeded(30f + chart.points.take(6).size * 14f)
            drawWrapped("${chart.title} (n=${chart.sampleSize})", h2Paint, 15f)
            chart.points.take(6).forEach { pt ->
                canvas.drawText(pt.label.take(16), margin, y, mutedPaint)
                val barLeft = margin + 96f
                val maxBarW = contentWidth - 150f
                canvas.drawRect(barLeft, y - 7f, barLeft + maxBarW, y + 2f, trackPaint)
                val fillW = ((pt.value / maxVal) * maxBarW).toFloat().coerceIn(0f, maxBarW)
                canvas.drawRect(barLeft, y - 7f, barLeft + fillW, y + 2f, barPaint)
                canvas.drawText("%.1f".format(Locale.US, pt.value), barLeft + maxBarW + 8f, y, mutedPaint)
                y += 13f
            }
            drawWrapped(chart.legend, mutedPaint, 11f)
            y += 6f
        }

        doc.tables.take(3).forEach { t ->
            newPageIfNeeded(40f)
            drawWrapped("${t.title} [${t.contentKind.label}]", h2Paint, 15f)
            drawWrapped(t.headers.joinToString(" | "), mutedPaint, 11f, 110)
            t.rows.take(12).forEach { row ->
                drawWrapped(row.joinToString(" | "), bodyPaint, 11.5f, 100)
            }
            y += 6f
        }

        newPageIfNeeded(60f)
        drawWrapped("Methodology, Exclusions & Limitations", h2Paint, 15f)
        drawWrapped(doc.methodology, bodyPaint, 12f)
        drawWrapped("Exclusions: examined=${doc.exclusions.totalExamined}, included=${doc.exclusions.totalIncluded}, excluded=${doc.exclusions.totalExcluded}.", bodyPaint, 12f)
        doc.limitations.forEach { lim ->
            drawWrapped("- $lim", mutedPaint, 11f, 100)
        }

        canvas.drawText("OMEGA Spy Phase 9 · Page $pageNum", margin, pageHeight - 20f, mutedPaint)
        pdf.finishPage(page)

        val baos = ByteArrayOutputStream()
        pdf.writeTo(baos)
        pdf.close()
        return baos.toByteArray()
    }

    /**
     * Standards-compliant pure-Kotlin PDF 1.4 generator used if Android native PdfDocument
     * cannot render in the current runtime environment (e.g., headless JVM / Robolectric).
     */
    private fun buildPureKotlinPdf14(doc: StructuredReportDocument): ByteArray {
        fun esc(s: String): String = ExportSecretSanitizer.redactSecrets(s)
            .replace(Regex("[^\\x20-\\x7E]"), " ")
            .replace("\\", "\\\\")
            .replace("(", "\\(")
            .replace(")", "\\)")

        val lines = mutableListOf<String>()
        lines.add("OMEGA VIRTUAL FOOTBALL SPY - INTELLIGENCE REPORT (PHASE 9)")
        lines.add("Title: ${doc.title}")
        lines.add("Report ID: ${doc.reportId} | Version: v${doc.versionNumber} | Status: ${doc.status.name}")
        lines.add("Generated: ${Phase9Utils.formatIsoUtc(doc.generatedAtMs)} | Fingerprint: ${doc.datasetFingerprint}")
        lines.add("Role: ${doc.generatedByRole} | Category: ${doc.reportCategory.label}")
        lines.add("----------------------------------------------------------------------")
        lines.add("EXECUTIVE SUMMARY")
        lines.add(doc.executiveSummary.chunked(92).joinToString("\n"))
        lines.add("----------------------------------------------------------------------")
        lines.add("FINDINGS (SEGREGATED BY EVIDENCE TYPE)")
        doc.findings.forEach { f ->
            lines.add("[${f.contentKind.label}] ${f.title}: ${f.metricValue} (n=${f.sampleSize})")
        }
        if (doc.tables.isNotEmpty()) {
            lines.add("----------------------------------------------------------------------")
            doc.tables.take(3).forEach { t ->
                lines.add("TABLE: ${t.title} [${t.contentKind.label}]")
                lines.add(t.headers.joinToString(" | "))
                t.rows.take(15).forEach { r -> lines.add(r.joinToString(" | ")) }
            }
        }
        lines.add("----------------------------------------------------------------------")
        lines.add("METHODOLOGY & LIMITATIONS")
        lines.addAll(doc.methodology.chunked(92))
        lines.add("Exclusions: examined=${doc.exclusions.totalExamined}, included=${doc.exclusions.totalIncluded}, excluded=${doc.exclusions.totalExcluded}")
        doc.limitations.forEach { lines.add("- $it") }

        val expanded = lines.flatMap { it.split("\n") }.flatMap { if (it.length <= 96) listOf(it) else it.chunked(96) }
        val pageChunks = expanded.chunked(52).ifEmpty { listOf(listOf("OMEGA Empty Report")) }

        val objects = mutableListOf<String>()
        // 1: Catalog, 2: Pages (placeholder), 3: Font
        objects.add("<< /Type /Catalog /Pages 2 0 R >>")
        objects.add("") // filled once page object numbers are known
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")

        val pageIds = mutableListOf<Int>()
        pageChunks.forEachIndexed { idx, chunk ->
            val streamText = buildString {
                append("BT\n/F1 9 Tf\n36 806 Td\n13 TL\n")
                chunk.forEach { ln ->
                    append("(${esc(ln)}) Tj T*\n")
                }
                append("ET\nBT\n/F1 8 Tf\n36 24 Td\n(OMEGA Spy Phase 9 - Page ${idx + 1} of ${pageChunks.size}) Tj\nET\n")
            }
            val contentId = objects.size + 1
            objects.add("<< /Length ${streamText.toByteArray(Charsets.US_ASCII).size} >>\nstream\n${streamText}endstream")
            val pageId = objects.size + 1
            pageIds.add(pageId)
            objects.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 3 0 R >> >> /Contents $contentId 0 R >>")
        }
        objects[1] = "<< /Type /Pages /Kids [${pageIds.joinToString(" ") { "$it 0 R" }}] /Count ${pageIds.size} >>"

        val sb = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf(0)
        objects.forEachIndexed { i, body ->
            offsets.add(sb.length)
            sb.append("${i + 1} 0 obj\n$body\nendobj\n")
        }
        val xrefPos = sb.length
        sb.append("xref\n0 ${objects.size + 1}\n")
        sb.append("0000000000 65535 f \n")
        for (i in 1..objects.size) {
            sb.append("%010d 00000 n \n".format(Locale.US, offsets[i]))
        }
        sb.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        return sb.toString().toByteArray(Charsets.US_ASCII)
    }

    private fun validatePdf(bytes: ByteArray) {
        require(bytes.size > 100) { "PDF export output is unexpectedly small (${bytes.size} bytes)." }
        val header = String(bytes.copyOfRange(0, 5), Charsets.US_ASCII)
        require(header == "%PDF-") { "PDF export failed magic-header validation." }
    }
}
