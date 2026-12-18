package com.example.domain.subtitle

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.entity.SubtitlePosition
import com.example.data.local.entity.SubtitleSegmentEntity
import com.example.domain.timeline.AssembledTimeline
import java.io.File
import java.io.FileOutputStream
import java.text.BreakIterator
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

object MyanmarSubtitleEngine {

    /**
     * Generates Myanmar Unicode-safe subtitle cues aligned with scene & narration timings.
     * Splits text using grapheme clusters (BreakIterator) so Burmese consonant+vowel stacks
     * are never corrupted mid-syllable.
     */
    fun generateSubtitlesFromTimeline(
        projectId: String,
        timeline: AssembledTimeline,
        position: SubtitlePosition = SubtitlePosition.BOTTOM,
        fontSizeSp: Float = 22f,
        textColorHex: String = "#F5F1E8",
        outlineColorHex: String = "#090909"
    ): List<SubtitleSegmentEntity> {
        val output = mutableListOf<SubtitleSegmentEntity>()

        timeline.segments.forEach { segment ->
            val rawText = segment.narration?.narrationText?.takeIf { it.isNotBlank() }
                ?: segment.scene.narration.takeIf { it.isNotBlank() }
                ?: segment.scene.dialogue
            val clean = rawText.trim().replace(Regex("\\s+"), " ")
            if (clean.isBlank()) return@forEach

            val windowStart = segment.startTimeMs
            val actualNarrationDur = segment.narration?.actualDurationMs ?: 0L
            val windowDur = if (actualNarrationDur > 0L) {
                actualNarrationDur.coerceAtMost(segment.durationMs)
            } else {
                segment.durationMs
            }.coerceAtLeast(800L)

            val chunks = splitIntoTwoLineSafeChunks(clean, maxGraphemesPerCue = 56)
            val totalWeight = chunks.sumOf { countGraphemes(it).coerceAtLeast(1) }.coerceAtLeast(1)

            var cursor = windowStart
            chunks.forEachIndexed { idx, chunk ->
                val weight = countGraphemes(chunk).coerceAtLeast(1)
                val sliceMs = if (idx == chunks.lastIndex) {
                    (windowStart + windowDur) - cursor
                } else {
                    ((windowDur * weight.toDouble()) / totalWeight.toDouble()).roundToInt().toLong()
                        .coerceAtLeast(700L)
                }
                val endMs = (cursor + sliceMs).coerceAtMost(segment.endTimeMs)
                if (endMs > cursor) {
                    output.add(
                        SubtitleSegmentEntity(
                            id = UUID.randomUUID().toString(),
                            projectId = projectId,
                            sceneId = segment.scene.id,
                            text = formatMaxTwoLines(chunk),
                            startTimeMs = cursor,
                            endTimeMs = endMs,
                            position = position.id,
                            fontSizeSp = fontSizeSp,
                            textColorHex = textColorHex,
                            outlineColorHex = outlineColorHex,
                            outlineWidthPx = 4f,
                            safeMarginPx = 52,
                            maxLines = 2,
                            isEnabled = true
                        )
                    )
                }
                cursor = endMs
            }
        }
        return output
    }

    /**
     * Splits Burmese / English text cleanly by sentence punctuation first, then grapheme clusters,
     * never splitting inside a Burmese consonant-vowel-virama cluster.
     */
    fun splitIntoTwoLineSafeChunks(text: String, maxGraphemesPerCue: Int = 56): List<String> {
        val sentences = text.split(Regex("(?<=[။.!?\\n])\\s*"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val result = mutableListOf<String>()
        for (sentence in sentences) {
            if (countGraphemes(sentence) <= maxGraphemesPerCue) {
                result.add(sentence)
            } else {
                // Split by space or Burmese comma ၊ first, then grapheme cluster boundary
                val boundary = BreakIterator.getCharacterInstance(Locale("my", "MM"))
                boundary.setText(sentence)
                val clusters = mutableListOf<String>()
                var start = boundary.first()
                var end = boundary.next()
                while (end != BreakIterator.DONE) {
                    clusters.add(sentence.substring(start, end))
                    start = end
                    end = boundary.next()
                }
                var idx = 0
                while (idx < clusters.size) {
                    val endLimit = (idx + maxGraphemesPerCue).coerceAtMost(clusters.size)
                    var splitAt = endLimit
                    if (endLimit < clusters.size) {
                        for (probe in endLimit downTo (idx + maxGraphemesPerCue / 2)) {
                            val ch = clusters[probe - 1]
                            if (ch == " " || ch == "၊" || ch == ",") {
                                splitAt = probe
                                break
                            }
                        }
                    }
                    val piece = clusters.subList(idx, splitAt).joinToString("").trim()
                    if (piece.isNotBlank()) result.add(piece)
                    idx = splitAt
                }
            }
        }
        return result.ifEmpty { listOf(text) }
    }

    fun formatMaxTwoLines(text: String): String {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        val graphemeCount = countGraphemes(clean)
        if (graphemeCount <= 28 || clean.contains('\n')) return clean

        val boundary = BreakIterator.getCharacterInstance(Locale("my", "MM"))
        boundary.setText(clean)
        val clusters = mutableListOf<String>()
        var s = boundary.first()
        var e = boundary.next()
        while (e != BreakIterator.DONE) {
            clusters.add(clean.substring(s, e))
            s = e
            e = boundary.next()
        }
        val mid = clusters.size / 2
        var bestBreak = mid
        var bestDist = Int.MAX_VALUE
        for (i in (clusters.size / 3)..((clusters.size * 2) / 3)) {
            val ch = clusters[i]
            if (ch == " " || ch == "၊") {
                val dist = kotlin.math.abs(i - mid)
                if (dist < bestDist) {
                    bestDist = dist
                    bestBreak = i + if (ch == "၊") 1 else 0
                }
            }
        }
        val firstLine = clusters.subList(0, bestBreak).joinToString("").trim()
        val secondLine = clusters.subList(bestBreak, clusters.size).joinToString("").trim()
        return if (firstLine.isNotBlank() && secondLine.isNotBlank()) {
            "$firstLine\n$secondLine"
        } else {
            clean
        }
    }

    fun countGraphemes(text: String): Int {
        val it = BreakIterator.getCharacterInstance(Locale("my", "MM"))
        it.setText(text)
        var count = 0
        while (it.next() != BreakIterator.DONE) count++
        return count
    }

    /**
     * Renders Myanmar Unicode subtitle onto a transparent RGBA bitmap using Android's
     * native HarfBuzz/StaticLayout text shaping, Black Outline, Safe Margins, Max 2 Lines,
     * and NO large solid black rectangle background.
     */
    fun renderSubtitleOverlayBitmap(
        context: Context,
        segment: SubtitleSegmentEntity,
        videoWidth: Int,
        videoHeight: Int
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(videoWidth, videoHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawSubtitleOnCanvas(context, canvas, segment, videoWidth, videoHeight)
        return bitmap
    }

    fun drawSubtitleOnCanvas(
        context: Context,
        canvas: Canvas,
        segment: SubtitleSegmentEntity,
        videoWidth: Int,
        videoHeight: Int
    ) {
        if (!segment.isEnabled || segment.text.isBlank()) return

        val myanmarTypeface = runCatching {
            ResourcesCompat.getFont(context, R.font.noto_sans_myanmar)
        }.getOrNull() ?: Typeface.DEFAULT_BOLD

        val safeMargin = max(segment.safeMarginPx, (videoWidth * 0.065f).roundToInt())
        val maxTextWidth = (videoWidth - safeMargin * 2).coerceAtLeast(120)
        val scaleFactor = videoWidth / 360f
        val textSizePx = (segment.fontSizeSp * scaleFactor * 0.72f).coerceIn(18f, videoWidth * 0.085f)

        val textColor = runCatching { Color.parseColor(segment.textColorHex) }.getOrDefault(0xFFF5F1E8.toInt())
        val outlineColor = runCatching { Color.parseColor(segment.outlineColorHex) }.getOrDefault(0xFF090909.toInt())
        val computedStrokeWidth = (segment.outlineWidthPx * (videoWidth / 720f) * 1.4f).coerceIn(2.5f, 10f)

        val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = myanmarTypeface
            textSize = textSizePx
            color = outlineColor
            style = Paint.Style.STROKE
            strokeWidth = computedStrokeWidth
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }

        val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = myanmarTypeface
            textSize = textSizePx
            color = textColor
            style = Paint.Style.FILL
            setShadowLayer(computedStrokeWidth * 0.8f, 0f, 2f, Color.argb(180, 0, 0, 0))
        }

        val maxLinesAllowed = segment.maxLines.coerceIn(1, 2)
        val strokeLayout = StaticLayout.Builder
            .obtain(segment.text, 0, segment.text.length, strokePaint, maxTextWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(true)
            .setLineSpacing(4f, 1.12f)
            .setMaxLines(maxLinesAllowed)
            .build()

        val fillLayout = StaticLayout.Builder
            .obtain(segment.text, 0, segment.text.length, fillPaint, maxTextWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(true)
            .setLineSpacing(4f, 1.12f)
            .setMaxLines(maxLinesAllowed)
            .build()

        val layoutHeight = fillLayout.height
        val bottomSafeY = (videoHeight - safeMargin - layoutHeight).toFloat()
        val topSafeY = safeMargin.toFloat()
        val centerSafeY = ((videoHeight - layoutHeight) / 2f)

        val drawY = when (SubtitlePosition.fromId(segment.position)) {
            SubtitlePosition.TOP -> topSafeY
            SubtitlePosition.CENTER -> centerSafeY
            SubtitlePosition.BOTTOM -> (videoHeight - (videoHeight * 0.11f) - layoutHeight)
                .coerceIn(topSafeY, bottomSafeY.coerceAtLeast(topSafeY))
        }

        canvas.save()
        canvas.translate(safeMargin.toFloat(), drawY)
        strokeLayout.draw(canvas)
        fillLayout.draw(canvas)
        canvas.restore()
    }

    fun saveSubtitleOverlayPng(
        context: Context,
        segment: SubtitleSegmentEntity,
        videoWidth: Int,
        videoHeight: Int,
        outFile: File
    ): File {
        val bitmap = renderSubtitleOverlayBitmap(context, segment, videoWidth, videoHeight)
        try {
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
        } finally {
            bitmap.recycle()
        }
        return outFile
    }
}
