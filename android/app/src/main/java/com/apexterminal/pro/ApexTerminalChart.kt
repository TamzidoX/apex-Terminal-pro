package com.apexterminal.pro

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun ApexTerminalChart(
    candles: List<Candle>,
    quote: SymbolQuote?,
    timeframe: String,
    visibleCount: Int,
    scrollOffset: Int,
    config: ChartIndicatorsConfig,
    activeTool: DrawingTool,
    magnetEnabled: Boolean,
    crosshairIndex: Int?,
    crosshairPrice: Double?,
    drawings: List<ChartDrawing>,
    smcSettings: SmcSettings,
    smcAnalysis: SmcAnalysisResult,
    onViewportChange: (Int, Int) -> Unit,
    onCrosshairMove: (Int?, Double?) -> Unit,
    onAddDrawing: (ChartDrawing) -> Unit,
    modifier: Modifier = Modifier
) {
    val digits = quote?.digits ?: 5
    val displayCandles = remember(candles, config.candleStyle) {
        if (config.candleStyle == CandleStyle.HEIKIN_ASHI) {
            TimeframeAggregator.toHeikinAshi(candles)
        } else {
            candles
        }
    }

    val ema20 = remember(displayCandles, config.showEma20) {
        if (config.showEma20) TimeframeAggregator.computeEma(displayCandles, 20) else emptyList()
    }
    val ema50 = remember(displayCandles, config.showEma50) {
        if (config.showEma50) TimeframeAggregator.computeEma(displayCandles, 50) else emptyList()
    }
    val ema200 = remember(displayCandles, config.showEma200) {
        if (config.showEma200) TimeframeAggregator.computeEma(displayCandles, 200) else emptyList()
    }
    val rsi14 = remember(candles, config.showRsi14) {
        if (config.showRsi14) TimeframeAggregator.computeRsi(candles, 14) else emptyList()
    }

    var draftStart by remember { mutableStateOf<Pair<Int, Double>?>(null) }
    var draftEnd by remember { mutableStateOf<Pair<Int, Double>?>(null) }

    if (displayCandles.isEmpty()) {
        Box(
            modifier = modifier.background(ObsidianColors.Background),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Waiting for live MT5 candles...",
                color = ObsidianColors.TextSecondary,
                fontSize = 13.sp
            )
        }
        return
    }

    val total = displayCandles.size
    val clampedVisible = visibleCount.coerceIn(18, max(18, total))
    val endIdx = (total - scrollOffset).coerceIn(1, total)
    val startIdx = (endIdx - clampedVisible).coerceAtLeast(0)
    val latestVisibleCount by rememberUpdatedState(visibleCount)
    val latestScrollOffset by rememberUpdatedState(scrollOffset)
    val latestTotal by rememberUpdatedState(total)
    val latestStartIdx by rememberUpdatedState(startIdx)
    val latestEndIdx by rememberUpdatedState(endIdx)
    val latestMagnet by rememberUpdatedState(magnetEnabled)

    val slice = displayCandles.subList(startIdx, endIdx)
    var minPrice = slice.minOf { it.low }
    var maxPrice = slice.maxOf { it.high }
    if (quote != null && quote.bid > 0.0) {
        minPrice = min(minPrice, quote.bid)
        maxPrice = max(maxPrice, quote.ask.takeIf { it > 0.0 } ?: quote.bid)
    }
    val rawRange = (maxPrice - minPrice).coerceAtLeast(1e-6)
    val paddedMin = minPrice - rawRange * 0.08
    val paddedMax = maxPrice + rawRange * 0.08
    val priceSpan = (paddedMax - paddedMin).coerceAtLeast(1e-6)
    val latestPaddedMax by rememberUpdatedState(paddedMax)
    val latestPriceSpan by rememberUpdatedState(priceSpan)

    val axisTextPaint = remember {
        Paint().apply {
            color = android.graphics.Color.parseColor("#8B949E")
            textSize = 26f
            typeface = Typeface.MONOSPACE
            isAntiAlias = true
        }
    }
    val badgePaint = remember {
        Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
    }

    fun snapPriceIfMagnet(barIdx: Int, rawPrice: Double): Double {
        if (!latestMagnet) return rawPrice
        val c = displayCandles.getOrNull(barIdx) ?: return rawPrice
        val levels = listOf(c.open, c.high, c.low, c.close)
        return levels.minByOrNull { abs(it - rawPrice) } ?: rawPrice
    }

    Column(modifier = modifier.background(ObsidianColors.Background)) {
        Box(
            modifier = Modifier
                .weight(if (config.showRsi14) 0.78f else 1f)
                .fillMaxWidth()
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(activeTool) {
                        if (activeTool == DrawingTool.NONE || activeTool == DrawingTool.MAGNET) {
                            var panRemainder = 0f
                            detectTransformGestures { _, pan, zoom, _ ->
                                val chartWidth = (size.width - 135f).coerceAtLeast(100f)
                                val curVisible = latestVisibleCount
                                val curOffset = latestScrollOffset
                                val curTotal = latestTotal
                                val newVisible = (curVisible / zoom).roundToInt().coerceIn(18, 220)
                                val candlesPerPx = newVisible / chartWidth
                                panRemainder += pan.x * candlesPerPx
                                val deltaBars = panRemainder.toInt()
                                panRemainder -= deltaBars
                                val newOffset = (curOffset + deltaBars).coerceIn(0, (curTotal - 1).coerceAtLeast(0))
                                onViewportChange(newVisible, newOffset)
                            }
                        } else if (activeTool == DrawingTool.CROSSHAIR) {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    val chartW = (size.width - 135f).coerceAtLeast(100f)
                                    val chartH = size.height.toFloat().coerceAtLeast(100f)
                                    val sIdx = latestStartIdx
                                    val eIdx = latestEndIdx
                                    val spanBars = (eIdx - sIdx).coerceAtLeast(1)
                                    val relIdx = ((pos.x / chartW) * spanBars).toInt().coerceIn(0, spanBars - 1)
                                    val absIdx = sIdx + relIdx
                                    val rawP = latestPaddedMax - (pos.y / chartH) * latestPriceSpan
                                    onCrosshairMove(absIdx, snapPriceIfMagnet(absIdx, rawP))
                                },
                                onDrag = { change, _ ->
                                    val pos = change.position
                                    val chartW = (size.width - 135f).coerceAtLeast(100f)
                                    val chartH = size.height.toFloat().coerceAtLeast(100f)
                                    val sIdx = latestStartIdx
                                    val eIdx = latestEndIdx
                                    val spanBars = (eIdx - sIdx).coerceAtLeast(1)
                                    val relIdx = ((pos.x / chartW) * spanBars).toInt().coerceIn(0, spanBars - 1)
                                    val absIdx = sIdx + relIdx
                                    val rawP = latestPaddedMax - (pos.y / chartH) * latestPriceSpan
                                    onCrosshairMove(absIdx, snapPriceIfMagnet(absIdx, rawP))
                                }
                            )
                        } else if (activeTool == DrawingTool.HORIZONTAL_LINE) {
                            detectTapGestures { pos ->
                                val chartW = (size.width - 135f).coerceAtLeast(100f)
                                val chartH = size.height.toFloat().coerceAtLeast(100f)
                                val sIdx = latestStartIdx
                                val eIdx = latestEndIdx
                                val spanBars = (eIdx - sIdx).coerceAtLeast(1)
                                val relIdx = ((pos.x / chartW) * spanBars).toInt().coerceIn(0, spanBars - 1)
                                val absIdx = sIdx + relIdx
                                val rawP = latestPaddedMax - (pos.y / chartH) * latestPriceSpan
                                val p = snapPriceIfMagnet(absIdx, rawP)
                                onAddDrawing(
                                    ChartDrawing(
                                        id = System.nanoTime(),
                                        tool = DrawingTool.HORIZONTAL_LINE,
                                        startIndex = absIdx,
                                        startPrice = p,
                                        endIndex = absIdx + 10,
                                        endPrice = p
                                    )
                                )
                            }
                        } else {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    val chartW = (size.width - 135f).coerceAtLeast(100f)
                                    val chartH = size.height.toFloat().coerceAtLeast(100f)
                                    val sIdx = latestStartIdx
                                    val eIdx = latestEndIdx
                                    val spanBars = (eIdx - sIdx).coerceAtLeast(1)
                                    val relIdx = ((pos.x / chartW) * spanBars).toInt().coerceIn(0, spanBars - 1)
                                    val absIdx = sIdx + relIdx
                                    val rawP = latestPaddedMax - (pos.y / chartH) * latestPriceSpan
                                    val p = snapPriceIfMagnet(absIdx, rawP)
                                    draftStart = absIdx to p
                                    draftEnd = absIdx to p
                                },
                                onDrag = { change, _ ->
                                    val pos = change.position
                                    val chartW = (size.width - 135f).coerceAtLeast(100f)
                                    val chartH = size.height.toFloat().coerceAtLeast(100f)
                                    val sIdx = latestStartIdx
                                    val eIdx = latestEndIdx
                                    val spanBars = (eIdx - sIdx).coerceAtLeast(1)
                                    val relIdx = ((pos.x / chartW) * spanBars).toInt().coerceIn(0, spanBars - 1)
                                    val absIdx = sIdx + relIdx
                                    val rawP = latestPaddedMax - (pos.y / chartH) * latestPriceSpan
                                    draftEnd = absIdx to snapPriceIfMagnet(absIdx, rawP)
                                },
                                onDragEnd = {
                                    val s = draftStart
                                    val e = draftEnd
                                    if (s != null && e != null) {
                                        onAddDrawing(
                                            ChartDrawing(
                                                id = System.nanoTime(),
                                                tool = activeTool,
                                                startIndex = s.first,
                                                startPrice = s.second,
                                                endIndex = e.first,
                                                endPrice = e.second
                                            )
                                        )
                                    }
                                    draftStart = null
                                    draftEnd = null
                                },
                                onDragCancel = {
                                    draftStart = null
                                    draftEnd = null
                                }
                            )
                        }
                    }
            ) {
                val axisWidth = 140f
                val chartW = (size.width - axisWidth).coerceAtLeast(100f)
                val chartH = size.height
                val barCount = (endIdx - startIdx).coerceAtLeast(1)
                val stepX = chartW / barCount.toFloat()
                val candleW = (stepX * 0.68f).coerceAtLeast(2.5f)

                fun xForIndex(absIdx: Int): Float = (absIdx - startIdx + 0.5f) * stepX
                fun yForPrice(price: Double): Float =
                    (((paddedMax - price) / priceSpan) * chartH).toFloat().coerceIn(-50f, chartH + 50f)

                // 1. Grid lines + right price axis labels
                val gridRows = 5
                for (r in 0..gridRows) {
                    val frac = r / gridRows.toFloat()
                    val y = frac * chartH
                    val levelPrice = paddedMax - frac * priceSpan
                    if (config.showGridLines) {
                        drawLine(
                            color = ObsidianColors.Border.copy(alpha = 0.5f),
                            start = Offset(0f, y),
                            end = Offset(chartW, y),
                            strokeWidth = 1f
                        )
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        SmcEngine.formatPrice(levelPrice, digits),
                        chartW + 10f,
                        (y + 9f).coerceIn(22f, chartH - 6f),
                        axisTextPaint
                    )
                }
                drawLine(
                    color = ObsidianColors.Border,
                    start = Offset(chartW, 0f),
                    end = Offset(chartW, chartH),
                    strokeWidth = 1.5f
                )

                // 2. SMC Structure & Zones (Order Blocks, FVG, BSL/SSL, BOS/CHoCH)
                if (smcSettings.showStructureAndZones) {
                    smcAnalysis.zones.forEach { z ->
                        if (z.endIndex >= startIdx && z.startIndex <= endIdx) {
                            val x1 = xForIndex(max(z.startIndex, startIdx))
                            val x2 = chartW
                            val yTop = yForPrice(z.topPrice)
                            val yBot = yForPrice(z.bottomPrice)
                            val zoneColor = when {
                                z.type == "OB" && z.bullish -> ObsidianColors.WinBuy.copy(alpha = 0.16f)
                                z.type == "OB" && !z.bullish -> ObsidianColors.LossSell.copy(alpha = 0.16f)
                                z.bullish -> ObsidianColors.SmcPurple.copy(alpha = 0.14f)
                                else -> ObsidianColors.WarningAmber.copy(alpha = 0.14f)
                            }
                            drawRect(
                                color = zoneColor,
                                topLeft = Offset(x1, min(yTop, yBot)),
                                size = Size((x2 - x1).coerceAtLeast(6f), abs(yBot - yTop).coerceAtLeast(3f))
                            )
                            drawContext.canvas.nativeCanvas.drawText(
                                "${if (z.bullish) "Bull" else "Bear"} ${z.type}",
                                x1 + 6f,
                                min(yTop, yBot) + 22f,
                                axisTextPaint
                            )
                        }
                    }

                    smcAnalysis.liquidityLevels.forEach { liq ->
                        if (liq.startIndex <= endIdx) {
                            val x1 = xForIndex(max(liq.startIndex, startIdx))
                            val y = yForPrice(liq.price)
                            val color = if (liq.type == "BSL") ObsidianColors.WarningAmber else ObsidianColors.SmcPurple
                            drawLine(
                                color = color.copy(alpha = 0.75f),
                                start = Offset(x1, y),
                                end = Offset(chartW, y),
                                strokeWidth = 1.4f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                            )
                            drawContext.canvas.nativeCanvas.drawText(
                                liq.type,
                                x1 + 4f,
                                y - 5f,
                                axisTextPaint
                            )
                        }
                    }

                    smcAnalysis.structures.forEach { st ->
                        if (st.index in startIdx until endIdx) {
                            val x = xForIndex(st.index)
                            val y = yForPrice(st.price)
                            val color = if (st.bullish) ObsidianColors.WinBuy else ObsidianColors.LossSell
                            drawLine(
                                color = color,
                                start = Offset((x - stepX * 3).coerceAtLeast(0f), y),
                                end = Offset(x, y),
                                strokeWidth = 2f
                            )
                            drawContext.canvas.nativeCanvas.drawText(
                                st.type,
                                (x - stepX * 2).coerceAtLeast(4f),
                                if (st.bullish) y - 8f else y + 22f,
                                axisTextPaint
                            )
                        }
                    }
                }

                // 3. Candles (Candlesticks, Hollow, or Heikin Ashi)
                for (i in startIdx until endIdx) {
                    val c = displayCandles[i]
                    val cx = xForIndex(i)
                    val isBull = c.close >= c.open
                    val color = if (isBull) ObsidianColors.WinBuy else ObsidianColors.LossSell
                    val yHigh = yForPrice(c.high)
                    val yLow = yForPrice(c.low)
                    val yOpen = yForPrice(c.open)
                    val yClose = yForPrice(c.close)
                    val top = min(yOpen, yClose)
                    val bodyH = abs(yClose - yOpen).coerceAtLeast(2f)

                    drawLine(color = color, start = Offset(cx, yHigh), end = Offset(cx, yLow), strokeWidth = 1.5f)
                    if (config.candleStyle == CandleStyle.HOLLOW && isBull) {
                        drawRect(
                            color = ObsidianColors.Background,
                            topLeft = Offset(cx - candleW / 2f, top),
                            size = Size(candleW, bodyH)
                        )
                        drawRect(
                            color = color,
                            topLeft = Offset(cx - candleW / 2f, top),
                            size = Size(candleW, bodyH),
                            style = Stroke(width = 1.6f)
                        )
                    } else {
                        drawRect(
                            color = color,
                            topLeft = Offset(cx - candleW / 2f, top),
                            size = Size(candleW, bodyH)
                        )
                    }
                }

                // 4. EMA Overlays
                fun drawEmaCurve(values: List<Double?>, color: Color) {
                    if (values.isEmpty()) return
                    val path = Path()
                    var started = false
                    for (i in startIdx until endIdx) {
                        val v = values.getOrNull(i) ?: continue
                        val px = xForIndex(i)
                        val py = yForPrice(v)
                        if (!started) {
                            path.moveTo(px, py)
                            started = true
                        } else {
                            path.lineTo(px, py)
                        }
                    }
                    if (started) {
                        drawPath(path = path, color = color, style = Stroke(width = 2f))
                    }
                }
                if (config.showEma20) drawEmaCurve(ema20, ObsidianColors.Primary)
                if (config.showEma50) drawEmaCurve(ema50, ObsidianColors.WarningAmber)
                if (config.showEma200) drawEmaCurve(ema200, ObsidianColors.SmcPurple)

                // 5. TradingView-style SMC Entry Signal Boxes (1:2.5 TP green zone, SL red zone, TF badge)
                if (smcSettings.showEntryBoxes) {
                    smcAnalysis.signals.forEach { sig ->
                        if (sig.barIndex in (startIdx - 8) until endIdx) {
                            val boxStartX = xForIndex(max(sig.barIndex, startIdx))
                            val boxEndX = min(chartW, boxStartX + max(stepX * 9f, 110f))
                            val yEntry = yForPrice(sig.entryPrice)
                            val yTp = yForPrice(sig.tpPrice)
                            val ySl = yForPrice(sig.slPrice)
                            val width = (boxEndX - boxStartX).coerceAtLeast(36f)

                            // Green TP Zone
                            drawRect(
                                color = ObsidianColors.WinBuy.copy(alpha = 0.20f),
                                topLeft = Offset(boxStartX, min(yEntry, yTp)),
                                size = Size(width, abs(yTp - yEntry).coerceAtLeast(4f))
                            )
                            // Red SL Zone
                            drawRect(
                                color = ObsidianColors.LossSell.copy(alpha = 0.20f),
                                topLeft = Offset(boxStartX, min(yEntry, ySl)),
                                size = Size(width, abs(ySl - yEntry).coerceAtLeast(4f))
                            )
                            // Entry line
                            drawLine(
                                color = Color.White.copy(alpha = 0.85f),
                                start = Offset(boxStartX, yEntry),
                                end = Offset(boxEndX, yEntry),
                                strokeWidth = 1.8f
                            )

                            val labelText = "${sig.side} [${sig.timeframe}] ${sig.status}"
                            val pillColor = when (sig.status) {
                                "TP HIT" -> android.graphics.Color.parseColor("#089981")
                                "SL HIT" -> android.graphics.Color.parseColor("#F23645")
                                else -> android.graphics.Color.parseColor("#8B5CF6")
                            }
                            val bgPaint = Paint().apply { color = pillColor }
                            val textW = badgePaint.measureText(labelText)
                            val labelY = min(yEntry, yTp) - 8f
                            drawContext.canvas.nativeCanvas.drawRoundRect(
                                boxStartX,
                                labelY - 24f,
                                boxStartX + textW + 16f,
                                labelY + 4f,
                                6f,
                                6f,
                                bgPaint
                            )
                            drawContext.canvas.nativeCanvas.drawText(
                                labelText,
                                boxStartX + 8f,
                                labelY - 3f,
                                badgePaint
                            )
                        }
                    }
                }

                // 6. User Drawings (anchored to candleIndex + price)
                val allDrawings = buildList {
                    addAll(drawings)
                    val ds = draftStart
                    val de = draftEnd
                    if (ds != null && de != null) {
                        add(ChartDrawing(-1L, activeTool, ds.first, ds.second, de.first, de.second))
                    }
                }
                allDrawings.forEach { d ->
                    val x1 = xForIndex(d.startIndex)
                    val y1 = yForPrice(d.startPrice)
                    val x2 = xForIndex(d.endIndex)
                    val y2 = yForPrice(d.endPrice)

                    when (d.tool) {
                        DrawingTool.TRENDLINE -> {
                            drawLine(ObsidianColors.Primary, Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.5f)
                        }
                        DrawingTool.HORIZONTAL_LINE -> {
                            drawLine(
                                ObsidianColors.WarningAmber,
                                Offset(0f, y1),
                                Offset(chartW, y1),
                                strokeWidth = 2f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                            )
                        }
                        DrawingTool.ZONE_BOX -> {
                            drawRect(
                                color = ObsidianColors.Primary.copy(alpha = 0.18f),
                                topLeft = Offset(min(x1, x2), min(y1, y2)),
                                size = Size(abs(x2 - x1).coerceAtLeast(10f), abs(y2 - y1).coerceAtLeast(6f))
                            )
                            drawRect(
                                color = ObsidianColors.Primary,
                                topLeft = Offset(min(x1, x2), min(y1, y2)),
                                size = Size(abs(x2 - x1).coerceAtLeast(10f), abs(y2 - y1).coerceAtLeast(6f)),
                                style = Stroke(width = 1.5f)
                            )
                        }
                        DrawingTool.FIBONACCI -> {
                            val levels = listOf(0.0, 0.382, 0.5, 0.618, 0.786, 1.0)
                            val leftX = min(x1, x2)
                            val rightX = max(x1, x2).coerceAtLeast(leftX + 80f)
                            levels.forEach { fib ->
                                val fibPrice = d.startPrice + (d.endPrice - d.startPrice) * fib
                                val fy = yForPrice(fibPrice)
                                drawLine(
                                    color = ObsidianColors.SmcPurple.copy(alpha = 0.8f),
                                    start = Offset(leftX, fy),
                                    end = Offset(rightX, fy),
                                    strokeWidth = 1.5f
                                )
                                drawContext.canvas.nativeCanvas.drawText(
                                    "%.3f".format(fib),
                                    leftX + 4f,
                                    fy - 4f,
                                    axisTextPaint
                                )
                            }
                        }
                        DrawingTool.LONG_RR, DrawingTool.SHORT_RR -> {
                            val isLong = d.tool == DrawingTool.LONG_RR
                            val risk = abs(d.endPrice - d.startPrice).coerceAtLeast(priceSpan * 0.03)
                            val slP = if (isLong) d.startPrice - risk else d.startPrice + risk
                            val tpP = if (isLong) d.startPrice + risk * 2.5 else d.startPrice - risk * 2.5
                            val yEntry = yForPrice(d.startPrice)
                            val ySl = yForPrice(slP)
                            val yTp = yForPrice(tpP)
                            val boxLeft = min(x1, x2)
                            val boxW = abs(x2 - x1).coerceAtLeast(90f)
                            drawRect(
                                color = ObsidianColors.WinBuy.copy(alpha = 0.22f),
                                topLeft = Offset(boxLeft, min(yEntry, yTp)),
                                size = Size(boxW, abs(yTp - yEntry).coerceAtLeast(4f))
                            )
                            drawRect(
                                color = ObsidianColors.LossSell.copy(alpha = 0.22f),
                                topLeft = Offset(boxLeft, min(yEntry, ySl)),
                                size = Size(boxW, abs(ySl - yEntry).coerceAtLeast(4f))
                            )
                            drawLine(Color.White, Offset(boxLeft, yEntry), Offset(boxLeft + boxW, yEntry), strokeWidth = 1.8f)
                        }
                        else -> Unit
                    }
                }

                // 7. Dashed Live Bid/Ask Price Line + Right-Axis Price Tag
                if (quote != null && quote.bid > 0.0) {
                    val bidY = yForPrice(quote.bid)
                    drawLine(
                        color = ObsidianColors.Primary,
                        start = Offset(0f, bidY),
                        end = Offset(chartW, bidY),
                        strokeWidth = 1.8f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                    )
                    val tagPaint = Paint().apply { color = android.graphics.Color.parseColor("#2962FF") }
                    drawContext.canvas.nativeCanvas.drawRoundRect(
                        chartW + 4f,
                        (bidY - 18f).coerceIn(2f, chartH - 36f),
                        size.width - 4f,
                        (bidY + 18f).coerceIn(38f, chartH - 2f),
                        6f,
                        6f,
                        tagPaint
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        SmcEngine.formatPrice(quote.bid, digits),
                        chartW + 10f,
                        (bidY + 8f).coerceIn(26f, chartH - 10f),
                        badgePaint
                    )
                }

                // 8. Crosshair overlay
                if (crosshairIndex != null && crosshairPrice != null && crosshairIndex in startIdx until endIdx) {
                    val cx = xForIndex(crosshairIndex)
                    val cy = yForPrice(crosshairPrice)
                    drawLine(
                        color = Color.White.copy(alpha = 0.5f),
                        start = Offset(cx, 0f),
                        end = Offset(cx, chartH),
                        strokeWidth = 1.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.5f),
                        start = Offset(0f, cy),
                        end = Offset(chartW, cy),
                        strokeWidth = 1.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }
            }

            if (crosshairIndex != null && crosshairPrice != null) {
                val c = displayCandles.getOrNull(crosshairIndex)
                if (c != null) {
                    Text(
                        text = "O:${SmcEngine.formatPrice(c.open, digits)} H:${SmcEngine.formatPrice(c.high, digits)} L:${SmcEngine.formatPrice(c.low, digits)} C:${SmcEngine.formatPrice(c.close, digits)}",
                        style = TabularNumberStyle,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .background(ObsidianColors.Surface.copy(alpha = 0.85f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Optional RSI (14) Lower Sub-Pane
        if (config.showRsi14) {
            Box(
                modifier = Modifier
                    .weight(0.22f)
                    .fillMaxWidth()
                    .background(ObsidianColors.Surface)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val chartW = (size.width - 140f).coerceAtLeast(100f)
                    val h = size.height
                    val barCount = (endIdx - startIdx).coerceAtLeast(1)
                    val stepX = chartW / barCount.toFloat()

                    val y70 = h * 0.30f
                    val y30 = h * 0.70f
                    drawLine(
                        color = ObsidianColors.LossSell.copy(alpha = 0.45f),
                        start = Offset(0f, y70),
                        end = Offset(chartW, y70),
                        strokeWidth = 1f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                    drawLine(
                        color = ObsidianColors.WinBuy.copy(alpha = 0.45f),
                        start = Offset(0f, y30),
                        end = Offset(chartW, y30),
                        strokeWidth = 1f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )

                    val path = Path()
                    var started = false
                    for (i in startIdx until endIdx) {
                        val v = rsi14.getOrNull(i) ?: continue
                        val x = (i - startIdx + 0.5f) * stepX
                        val y = ((100.0 - v) / 100.0 * h).toFloat().coerceIn(2f, h - 2f)
                        if (!started) {
                            path.moveTo(x, y)
                            started = true
                        } else {
                            path.lineTo(x, y)
                        }
                    }
                    if (started) {
                        drawPath(path = path, color = ObsidianColors.SmcPurple, style = Stroke(width = 2f))
                    }
                    val latestRsi = rsi14.lastOrNull { it != null }
                    drawContext.canvas.nativeCanvas.drawText(
                        "RSI(14) ${latestRsi?.let { "%.1f".format(it) } ?: "--"}",
                        chartW + 10f,
                        h / 2f + 8f,
                        axisTextPaint
                    )
                }
            }
        }
    }
}
