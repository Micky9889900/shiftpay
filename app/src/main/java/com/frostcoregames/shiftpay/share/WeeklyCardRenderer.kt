package com.frostcoregames.shiftpay.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.trucker.DistanceUnit
import com.frostcoregames.shiftpay.trucker.TruckerPayCalculator
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.min

enum class CardFormat(val width: Int, val height: Int) {
    STORY(1080, 1920),
    SQUARE(1080, 1080)
}

/** Text shown on the card, already translated by the caller. */
data class CardLabels(
    val title: String,          // "MY WEEK ON THE ROAD"
    val distance: String,
    val earnings: String,
    val hours: String,
    val trips: String,
    val perUnit: String,        // "per km" / "per mi"
    val streak: String,
    val streakValue: String,    // "5 days"
    val region: String,
    val brandTagline: String,   // "Pay, trips & driving hours"
    val playLink: String,       // Play Store link placeholder
    val hiddenAmount: String = "••••",
    /** v1.3: truck type of the active vehicle ("" = not set, nothing drawn). */
    val truckType: String = ""
)

object WeeklyCardRenderer {

    // v1.4 rebrand: navy background, neon green and electric blue
    private const val BG_TOP = 0xFF04163A.toInt()
    private const val BG_BOTTOM = 0xFF010713.toInt()
    private const val EMERALD = 0xFF5CFF3A.toInt()
    private const val CYAN = 0xFF4DB2FF.toInt()
    private const val AMBER = 0xFFF59E0B.toInt()
    private const val TEXT = 0xFFF8FAFC.toInt()
    private const val MUTED = 0xFF94A3B8.toInt()
    private const val TILE = 0xFF071A3C.toInt()
    private const val BORDER = 0xFF1E4C8F.toInt()

    private val bold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    private val black: Typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
    private val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    fun render(
        data: WeeklyCardData,
        labels: CardLabels,
        format: CardFormat,
        hideAmount: Boolean,
        currencySymbol: String,
        unit: DistanceUnit,
        locale: Locale = Locale.getDefault(),
        /** v1.4 brand logo (from res). When null the old drawn mark is used. */
        logo: Bitmap? = null
    ): Bitmap {
        val w = format.width
        val h = format.height
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // Background with subtle glows
        p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), BG_TOP, BG_BOTTOM, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = RadialGradient(w * 0.85f, h * 0.08f, w * 0.7f, 0x335CFF3A, 0x005CFF3A, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = RadialGradient(w * 0.1f, h * 0.95f, w * 0.6f, 0x331E8CFF, 0x001E8CFF, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null

        // Thin route lines in the background
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        p.color = 0x14FFFFFF
        val path = Path()
        path.moveTo(-50f, h * 0.62f)
        path.cubicTo(w * 0.3f, h * 0.55f, w * 0.55f, h * 0.72f, w + 50f, h * 0.58f)
        c.drawPath(path, p)
        path.reset()
        path.moveTo(-50f, h * 0.66f)
        path.cubicTo(w * 0.35f, h * 0.60f, w * 0.6f, h * 0.76f, w + 50f, h * 0.63f)
        c.drawPath(path, p)
        p.style = Paint.Style.FILL

        val story = format == CardFormat.STORY
        val margin = 80f

        // Header: brand
        var y = if (story) 230f else 110f
        if (logo != null) {
            val lh = if (story) 190f else 150f
            val lw = lh * logo.width / logo.height
            p.isFilterBitmap = true
            p.alpha = 255
            c.drawBitmap(logo, null, RectF(margin, y - lh / 2f - 16f, margin + lw, y + lh / 2f - 16f), p)
        } else {
            drawBrandMark(c, margin, y - 44f, 64f)
            p.typeface = bold
            p.textSize = 44f
            p.color = TEXT
            c.drawText("ShiftPay", margin + 86f, y + 6f, p)
            val brandW = p.measureText("ShiftPay")
            p.color = EMERALD
            c.drawText(" Trucker", margin + 86f + brandW, y + 6f, p)
        }

        // Region pill (top right)
        p.typeface = medium
        p.textSize = 32f
        val regionText = labels.region.uppercase(locale)
        val rw = p.measureText(regionText)
        val pill = RectF(w - margin - rw - 56f, y - 46f, w - margin, y + 18f)
        p.color = 0x3310B981
        c.drawRoundRect(pill, 32f, 32f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.color = 0x8810B981.toInt()
        c.drawRoundRect(pill, 32f, 32f, p)
        p.style = Paint.Style.FILL
        p.color = EMERALD
        c.drawText(regionText, pill.left + 28f, y, p)

        // Title + week range
        y += if (story) 190f else 120f
        p.typeface = bold
        p.textSize = 34f
        p.color = MUTED
        p.letterSpacing = 0.18f
        c.drawText(labels.title.uppercase(locale), margin, y, p)
        p.letterSpacing = 0f
        y += if (story) 70f else 56f
        p.typeface = medium
        p.textSize = if (story) 46f else 40f
        p.color = TEXT
        c.drawText(WeeklyCardStats.formatRange(data.weekStart, data.weekEnd, locale), margin, y, p)
        if (labels.truckType.isNotBlank()) {
            // v1.3: truck type pill on the right of the week range
            val rangeW = p.measureText(WeeklyCardStats.formatRange(data.weekStart, data.weekEnd, locale))
            val baseY = y
            p.typeface = medium
            p.textSize = 30f
            val tt = labels.truckType
            fitText(p, tt, w - 2 * margin - rangeW - 120f)
            val tw = p.measureText(tt)
            if (tw > 40f && w - margin - tw - 48f > margin + rangeW + 30f) {
                val tp = RectF(w - margin - tw - 48f, baseY - 42f, w - margin, baseY + 14f)
                p.color = 0x3322D3EE
                c.drawRoundRect(tp, 28f, 28f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2f
                p.color = 0x8822D3EE.toInt()
                c.drawRoundRect(tp, 28f, 28f, p)
                p.style = Paint.Style.FILL
                p.color = CYAN
                c.drawText(tt, tp.left + 24f, baseY, p)
            }
        }

        // Hero: distance
        y += if (story) 210f else 130f
        p.typeface = black
        p.textSize = if (story) 230f else 170f
        p.color = TEXT
        val dist = String.format(locale, "%,.0f", unit.fromKm(data.distanceKm))
        c.drawText(dist, margin, y, p)
        val dw = p.measureText(dist)
        p.typeface = bold
        p.textSize = if (story) 90f else 70f
        p.color = CYAN
        c.drawText(unit.label, margin + dw + 24f, y, p)
        y += if (story) 60f else 46f
        p.typeface = medium
        p.textSize = 36f
        p.color = MUTED
        c.drawText(labels.distance, margin, y, p)

        // Earnings block
        y += if (story) 150f else 90f
        p.typeface = medium
        p.textSize = 34f
        p.color = MUTED
        c.drawText(labels.earnings.uppercase(locale), margin, y, p)
        y += if (story) 120f else 90f
        p.typeface = black
        p.textSize = if (story) 140f else 104f
        p.color = EMERALD
        val money = if (hideAmount) labels.hiddenAmount else formatMoney(data.grossCents, currencySymbol, locale)
        fitText(p, money, w - 2 * margin)
        c.drawText(money, margin, y, p)

        // Stat tiles: hours, trips, per km, streak
        y += if (story) 110f else 64f
        val gap = 28f
        val tileW = (w - 2 * margin - gap) / 2f
        val tileH = if (story) 210f else 118f
        val tiles = listOf(
            Triple(formatHm(data.drivingMinutes), labels.hours, CYAN),
            Triple(data.tripCount.toString(), labels.trips, AMBER),
            Triple(if (hideAmount) labels.hiddenAmount else currencySymbol.trim() + String.format(locale, "%.2f", data.earningsPerKm), labels.perUnit, EMERALD),
            Triple(labels.streakValue, labels.streak, AMBER)
        )
        tiles.forEachIndexed { i, (value, label, color) ->
            val col = i % 2
            val row = i / 2
            val left = margin + col * (tileW + gap)
            val top = y + row * (tileH + gap)
            val r = RectF(left, top, left + tileW, top + tileH)
            p.color = TILE
            c.drawRoundRect(r, 32f, 32f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2f
            p.color = BORDER
            c.drawRoundRect(r, 32f, 32f, p)
            p.style = Paint.Style.FILL
            p.color = color
            c.drawRoundRect(RectF(left, top + 30f, left + 8f, top + tileH - 30f), 4f, 4f, p)
            p.typeface = bold
            p.textSize = if (story) 72f else 58f
            p.color = TEXT
            fitText(p, value, tileW - 80f)
            c.drawText(value, left + 44f, top + tileH * 0.55f, p)
            p.typeface = medium
            p.textSize = if (story) 32f else 28f
            p.color = MUTED
            c.drawText(label, left + 44f, top + tileH * 0.80f, p)
        }

        // Footer branding
        val footerY = h - if (story) 170f else 44f
        p.color = BORDER
        c.drawRect(margin, footerY - 60f, w - margin, footerY - 58f, p)
        if (logo != null) {
            val lh = if (story) 76f else 52f
            val lw = lh * logo.width / logo.height
            c.drawBitmap(logo, null, RectF(margin, footerY - 40f - lh / 2f + 10f, margin + lw, footerY - 40f + lh / 2f + 10f), p)
        } else drawBrandMark(c, margin, footerY - 34f, 48f)
        p.typeface = bold
        p.textSize = 34f
        p.color = TEXT
        val footerTextX = margin + if (logo != null) (if (story) 76f else 52f) * logo.width / logo.height + 18f else 66f
        c.drawText("ShiftPay Trucker", footerTextX, footerY, p)
        p.typeface = medium
        p.textSize = 28f
        p.color = MUTED
        val tagW = p.measureText(labels.brandTagline)
        if (story) c.drawText(labels.brandTagline, footerTextX, footerY + 40f, p)
        p.textSize = 28f
        p.color = MUTED
        val linkW = p.measureText(labels.playLink)
        c.drawText(labels.playLink, w - margin - linkW, footerY + if (story) 6f else 0f, p)
        if (!story && tagW > 0) { /* tagline omitted on square to keep the footer clean */ }
        return bmp
    }

    /** Loads the v1.4 brand logo for the share card. */
    fun loadLogo(context: Context): Bitmap? = try {
        BitmapFactory.decodeResource(context.resources, R.drawable.brand_logo_solid)
    } catch (e: Exception) {
        null
    }

    private fun drawBrandMark(c: Canvas, x: Float, y: Float, size: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(x, y, x + size, y + size, EMERALD, CYAN, Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(x, y, x + size, y + size), size * 0.28f, size * 0.28f, p)
        p.shader = null
        // simple truck silhouette
        p.color = 0xFF06110D.toInt()
        val u = size / 64f
        c.drawRoundRect(RectF(x + 10 * u, y + 20 * u, x + 38 * u, y + 42 * u), 3 * u, 3 * u, p)
        val cab = Path()
        cab.moveTo(x + 40 * u, y + 26 * u)
        cab.lineTo(x + 50 * u, y + 26 * u)
        cab.lineTo(x + 55 * u, y + 34 * u)
        cab.lineTo(x + 55 * u, y + 42 * u)
        cab.lineTo(x + 40 * u, y + 42 * u)
        cab.close()
        c.drawPath(cab, p)
        c.drawCircle(x + 20 * u, y + 46 * u, 5 * u, p)
        c.drawCircle(x + 47 * u, y + 46 * u, 5 * u, p)
    }

    private fun fitText(p: Paint, text: String, maxWidth: Float) {
        while (p.measureText(text) > maxWidth && p.textSize > 20f) p.textSize -= 4f
    }

    fun formatMoney(cents: Long, symbol: String, locale: Locale): String =
        String.format(locale, "%s%,d", symbol, Math.round(cents / 100.0))

    fun formatHm(minutes: Int): String = (minutes / 60).toString() + "h " + String.format(Locale.US, "%02d", minutes % 60) + "m"

    fun save(context: Context, bmp: Bitmap, name: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, name)
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    fun share(context: Context, file: File, text: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    @Suppress("unused")
    private fun unused(x: Int) = min(x, 1)
}
