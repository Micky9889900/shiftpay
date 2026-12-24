package com.frostcoregames.shiftpay.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.frostcoregames.shiftpay.domain.*
import com.frostcoregames.shiftpay.trucker.*
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object ReportExporter {

    private val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    private fun csvEscape(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return if (clean.contains(",") || clean.contains("\"") || clean.contains("\n")) "\"$clean\"" else clean
    }

    fun exportCsvAndShare(
        context: Context,
        periodLabel: String,
        shifts: List<ShiftEntry>,
        breakdowns: Map<String, ShiftPayBreakdown>,
        jobLookup: (String) -> PayRule,
        currency: CurrencyOption
    ) {
        val zone = ZoneId.systemDefault()
        val sb = StringBuilder()
        sb.appendLine("Date,Job,Start,End,BreakMin,PaidHours,OvertimeHours,NightHours,Holiday,BasePay(${currency.code}),OTPremium,NightPremium,WeekendHolidayPremium,TotalPay(${currency.code}),Notes")

        shifts.sortedBy { it.startEpochMillis }.forEach { s ->
            val b = breakdowns[s.id] ?: return@forEach
            val startZ = Instant.ofEpochMilli(s.startEpochMillis).atZone(zone)
            val endZ = Instant.ofEpochMilli(s.endEpochMillis).atZone(zone)
            val job = jobLookup(s.jobId)
            sb.appendLine(
                listOf(
                    startZ.format(dateFmt),
                    csvEscape(job.jobName),
                    startZ.format(timeFmt),
                    endZ.format(timeFmt),
                    s.breakMinutes.toString(),
                    String.format("%.2f", b.totalHours),
                    String.format("%.2f", b.overtimeHours),
                    String.format("%.2f", b.nightHours),
                    if (s.isHoliday) "Yes" else "No",
                    String.format("%.2f", b.basePayCents / 100.0),
                    String.format("%.2f", b.overtimePremiumCents / 100.0),
                    String.format("%.2f", b.nightPremiumCents / 100.0),
                    String.format("%.2f", b.weekendHolidayPremiumCents / 100.0),
                    String.format("%.2f", b.totalPayCents / 100.0),
                    csvEscape(s.notes)
                ).joinToString(",")
            )
        }

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = periodLabel.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "ShiftPay_${safeName}.csv")
        file.writeText(sb.toString(), Charsets.UTF_8)
        shareFile(context, file, "text/csv", "ShiftPay CSV Export - $periodLabel")
    }

    fun exportPdfAndShare(
        context: Context,
        periodLabel: String,
        shifts: List<ShiftEntry>,
        breakdowns: Map<String, ShiftPayBreakdown>,
        summary: PeriodSummary,
        jobLookup: (String) -> PayRule,
        currency: CurrencyOption
    ) {
        val zone = ZoneId.systemDefault()
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
        var page = doc.startPage(pageInfo)
        var canvas = page.canvas

        val headerBg = Paint().apply { color = Color.parseColor("#0A0E17") }
        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#94A3B8")
            textSize = 11f
            isAntiAlias = true
        }
        val accentPaint = Paint().apply {
            color = Color.parseColor("#10B981")
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val headingPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 10f
            isAntiAlias = true
        }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }

        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 108f, headerBg)
        canvas.drawText("ShiftPay — Pay Summary Report", 36f, 44f, titlePaint)
        canvas.drawText("Period: $periodLabel   •   Shifts: ${summary.shiftCount}   •   Total Hours: ${PayCalculator.formatHours(summary.totalWorkedMinutes)}", 36f, 68f, subtitlePaint)
        canvas.drawText(PayCalculator.formatMoney(summary.totalPayCents, currency.symbol), 36f, 94f, accentPaint)

        var y = 138f
        canvas.drawText("Earnings Breakdown", 36f, y, headingPaint)
        y += 20f

        val rows = listOf(
            "Base Pay" to PayCalculator.formatMoney(summary.basePayCents, currency.symbol),
            "Overtime Premium (${PayCalculator.formatHours(summary.overtimeMinutes)})" to PayCalculator.formatMoney(summary.overtimePremiumCents, currency.symbol),
            "Night Premium (${PayCalculator.formatHours(summary.nightMinutes)})" to PayCalculator.formatMoney(summary.nightPremiumCents, currency.symbol),
            "Weekend / Holiday Premium" to PayCalculator.formatMoney(summary.weekendHolidayPremiumCents, currency.symbol),
            "Expected Gross Total" to PayCalculator.formatMoney(summary.totalPayCents, currency.symbol)
        )
        rows.forEach { (label, amount) ->
            canvas.drawText(label, 36f, y, bodyPaint)
            canvas.drawText(amount, 450f, y, headingPaint)
            y += 18f
        }

        y += 10f
        canvas.drawLine(36f, y, pageWidth - 36f, y, dividerPaint)
        y += 22f
        canvas.drawText("Shift Log", 36f, y, headingPaint)
        y += 18f

        canvas.drawText("Date", 36f, y, headingPaint)
        canvas.drawText("Time", 115f, y, headingPaint)
        canvas.drawText("Job", 205f, y, headingPaint)
        canvas.drawText("Hours", 360f, y, headingPaint)
        canvas.drawText("OT", 415f, y, headingPaint)
        canvas.drawText("Total", 475f, y, headingPaint)
        y += 8f
        canvas.drawLine(36f, y, pageWidth - 36f, y, dividerPaint)
        y += 16f

        shifts.sortedBy { it.startEpochMillis }.forEach { s ->
            if (y > pageHeight - 50) {
                doc.finishPage(page)
                pageNum++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                page = doc.startPage(pageInfo)
                canvas = page.canvas
                y = 48f
            }
            val b = breakdowns[s.id] ?: return@forEach
            val startZ = Instant.ofEpochMilli(s.startEpochMillis).atZone(zone)
            val endZ = Instant.ofEpochMilli(s.endEpochMillis).atZone(zone)
            val job = jobLookup(s.jobId)

            canvas.drawText(startZ.format(dateFmt), 36f, y, bodyPaint)
            canvas.drawText("${startZ.format(timeFmt)}-${endZ.format(timeFmt)}", 115f, y, bodyPaint)
            canvas.drawText(job.jobName.take(22), 205f, y, bodyPaint)
            canvas.drawText(PayCalculator.formatHours(b.totalWorkedMinutes), 360f, y, bodyPaint)
            canvas.drawText(if (b.overtimeMinutes > 0) PayCalculator.formatHours(b.overtimeMinutes) else "-", 415f, y, bodyPaint)
            canvas.drawText(PayCalculator.formatMoney(b.totalPayCents, currency.symbol), 475f, y, bodyPaint)
            y += 16f
        }

        doc.finishPage(page)
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = periodLabel.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "ShiftPay_Report_${safeName}.pdf")
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()

        shareFile(context, file, "application/pdf", "ShiftPay PDF Report - $periodLabel")
    }

    private fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }


    // ---------------- Trucker edition exports ----------------

    fun exportTruckerCsvAndShare(
        context: Context,
        periodLabel: String,
        trips: List<TripEntry>,
        expenses: List<ExpenseEntry>,
        settings: TruckerSettings,
        currency: CurrencyOption
    ) {
        val zone = ZoneId.systemDefault()
        val unit = settings.distanceUnit
        val sb = StringBuilder()
        sb.appendLine("Type,Date,Start,End,From,To,LoadNo,Distance(${unit.label}),PayMode,TripPay(${currency.code}),DetentionMin,DetentionPay,DaysAway,IntlDaysAway,PerDiem,Gross(${currency.code}),Category,Amount(${currency.code}),Notes")
        trips.sortedBy { it.startEpochMillis }.forEach { t ->
            val b = TruckerPayCalculator.breakdown(t, settings)
            val s = Instant.ofEpochMilli(t.startEpochMillis).atZone(zone)
            val en = Instant.ofEpochMilli(t.endEpochMillis).atZone(zone)
            sb.appendLine(
                listOf(
                    "Trip", s.format(dateFmt), s.format(timeFmt), en.format(timeFmt),
                    csvEscape(t.fromLocation), csvEscape(t.toLocation), csvEscape(t.loadNumber),
                    String.format(java.util.Locale.US, "%.1f", unit.fromKm(t.distanceKm)),
                    t.payMode.name,
                    String.format(java.util.Locale.US, "%.2f", b.tripPayCents / 100.0),
                    t.detentionMinutes.toString(),
                    String.format(java.util.Locale.US, "%.2f", b.detentionPayCents / 100.0),
                    t.nationalDaysAway.toString(),
                    t.internationalDaysAway.toString(),
                    String.format(java.util.Locale.US, "%.2f", b.perDiemCents / 100.0),
                    String.format(java.util.Locale.US, "%.2f", b.grossCents / 100.0),
                    "", "", csvEscape(t.notes)
                ).joinToString(",")
            )
        }
        expenses.sortedBy { it.epochMillis }.forEach { x ->
            val d = Instant.ofEpochMilli(x.epochMillis).atZone(zone)
            val isAdv = x.kind == AdvanceKind.ADVANCE
            sb.appendLine(
                listOf(
                    if (isAdv) "CashAdvance" else "Expense", d.format(dateFmt), "", "", "", "", "", "", "", "", "", "", "", "", "", "",
                    if (isAdv) "ADVANCE" else x.category.name,
                    String.format(java.util.Locale.US, "%.2f", x.amountCents / 100.0),
                    csvEscape(x.note)
                ).joinToString(",")
            )
        }
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = periodLabel.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "ShiftPay_Trucker_${safeName}.csv")
        file.writeText(sb.toString(), Charsets.UTF_8)
        shareFile(context, file, "text/csv", "ShiftPay CSV Export - $periodLabel")
    }

    fun exportTruckerPdfAndShare(
        context: Context,
        periodLabel: String,
        trips: List<TripEntry>,
        expenses: List<ExpenseEntry>,
        summary: TruckerPeriodSummary,
        settings: TruckerSettings,
        currency: CurrencyOption
    ) {
        val zone = ZoneId.systemDefault()
        val unit = settings.distanceUnit
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        val headerBg = Paint().apply { color = Color.parseColor("#0A0E17") }
        val titlePaint = Paint().apply { color = Color.WHITE; textSize = 20f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true }
        val subtitlePaint = Paint().apply { color = Color.parseColor("#94A3B8"); textSize = 11f; isAntiAlias = true }
        val accentPaint = Paint().apply { color = Color.parseColor("#10B981"); textSize = 22f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true }
        val headingPaint = Paint().apply { color = Color.parseColor("#0F172A"); textSize = 12f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true }
        val bodyPaint = Paint().apply { color = Color.parseColor("#334155"); textSize = 10f; isAntiAlias = true }
        val dividerPaint = Paint().apply { color = Color.parseColor("#E2E8F0"); strokeWidth = 1f }
        fun money(c: Long) = PayCalculator.formatMoney(c, currency.symbol)

        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 108f, headerBg)
        canvas.drawText("ShiftPay Trucker — Pay Summary", 36f, 44f, titlePaint)
        canvas.drawText("Period: $periodLabel   •   Trips: ${summary.tripCount}   •   Distance: ${TruckerPayCalculator.formatDistance(summary.distanceKm, unit)}   •   Driving: ${DrivingHoursCalculator.formatHm(summary.drivingMinutes)}", 36f, 68f, subtitlePaint)
        canvas.drawText(money(summary.grossCents) + " gross   /   " + money(summary.netCents) + " net", 36f, 94f, accentPaint)

        var y = 138f
        canvas.drawText("Earnings Breakdown", 36f, y, headingPaint)
        y += 20f
        val perUnit = summary.earningsPerKm(unit)
        val rows = mutableListOf(
            "Trip pay" to money(summary.tripPayCents),
            "Detention / waiting pay" to money(summary.detentionPayCents),
            "Per diem / daily allowances" to money(summary.perDiemCents),
            "Gross total" to money(summary.grossCents),
            "Expenses (fuel, tolls, parking, food, other)" to "- " + money(summary.expensesCents),
            "Net profit" to money(summary.netCents),
            "Earnings per ${unit.label}" to currency.symbol.trim() + String.format(java.util.Locale.US, "%.2f", perUnit)
        )
        if (summary.advancesCents > 0) {
            rows.add("Cash advances received" to money(summary.advancesCents))
            rows.add("Advance balance (advances - expenses)" to money(summary.advancesCents - summary.expensesCents))
        }
        rows.forEach { (label, amount) ->
            canvas.drawText(label, 36f, y, bodyPaint)
            canvas.drawText(amount, 440f, y, headingPaint)
            y += 18f
        }
        y += 8f
        canvas.drawLine(36f, y, pageWidth - 36f, y, dividerPaint)
        y += 22f
        canvas.drawText("Trip Log", 36f, y, headingPaint)
        y += 18f
        canvas.drawText("Date", 36f, y, headingPaint)
        canvas.drawText("Route", 105f, y, headingPaint)
        canvas.drawText("Load", 300f, y, headingPaint)
        canvas.drawText(unit.label, 360f, y, headingPaint)
        canvas.drawText("Gross", 420f, y, headingPaint)
        y += 8f
        canvas.drawLine(36f, y, pageWidth - 36f, y, dividerPaint)
        y += 16f
        trips.sortedBy { it.startEpochMillis }.forEach { t ->
            if (y > pageHeight - 50) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 48f
            }
            val b = TruckerPayCalculator.breakdown(t, settings)
            val s = Instant.ofEpochMilli(t.startEpochMillis).atZone(zone)
            val route = listOf(t.fromLocation, t.toLocation).filter { it.isNotBlank() }.joinToString(" - ").ifBlank { "-" }
            canvas.drawText(s.format(dateFmt), 36f, y, bodyPaint)
            canvas.drawText(route.take(36), 105f, y, bodyPaint)
            canvas.drawText(t.loadNumber.take(10).ifBlank { "-" }, 300f, y, bodyPaint)
            canvas.drawText(String.format(java.util.Locale.US, "%.0f", unit.fromKm(t.distanceKm)), 360f, y, bodyPaint)
            canvas.drawText(money(b.grossCents), 420f, y, bodyPaint)
            y += 16f
        }
        if (expenses.isNotEmpty()) {
            y += 10f
            if (y > pageHeight - 60) {
                doc.finishPage(page); pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas; y = 48f
            }
            canvas.drawText("Expenses & Cash Advances", 36f, y, headingPaint)
            y += 16f
            expenses.sortedBy { it.epochMillis }.forEach { x ->
                if (y > pageHeight - 50) {
                    doc.finishPage(page); pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas; y = 48f
                }
                val d = Instant.ofEpochMilli(x.epochMillis).atZone(zone)
                val isAdv = x.kind == AdvanceKind.ADVANCE
                canvas.drawText(d.format(dateFmt), 36f, y, bodyPaint)
                canvas.drawText((if (isAdv) "Cash advance" else x.category.name.lowercase().replaceFirstChar { it.uppercase() }) + (if (x.note.isNotBlank()) " - " + x.note.take(40) else ""), 105f, y, bodyPaint)
                canvas.drawText((if (isAdv) "+ " else "- ") + money(x.amountCents), 420f, y, bodyPaint)
                y += 16f
            }
        }
        doc.finishPage(page)
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = periodLabel.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "ShiftPay_Trucker_Report_${safeName}.pdf")
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()
        shareFile(context, file, "application/pdf", "ShiftPay PDF Report - $periodLabel")
    }
}
