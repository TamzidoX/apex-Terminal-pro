package com.apexterminal.pro

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

object SmcEngine {

    /**
     * Strictly non-repainting SMC analyzer:
     * Evaluates ONLY closed candles (`0 .. candles.size - 2`), completely ignoring the live forming bar.
     */
    fun analyzeClosedCandles(
        candles: List<Candle>,
        timeframe: String,
        targetRR: Double = 2.5
    ): SmcAnalysisResult {
        if (candles.size < 14) {
            return SmcAnalysisResult()
        }
        val closedEnd = candles.size - 2 // Strictly exclude live forming candle at lastIndex
        if (closedEnd < 10) return SmcAnalysisResult()

        val closed = candles.subList(0, closedEnd + 1)
        val swingWindow = 3

        val swingHighIndices = mutableListOf<Int>()
        val swingLowIndices = mutableListOf<Int>()

        for (i in swingWindow..(closed.lastIndex - swingWindow)) {
            val c = closed[i]
            var isHigh = true
            var isLow = true
            for (j in (i - swingWindow)..(i + swingWindow)) {
                if (j == i) continue
                if (closed[j].high >= c.high) isHigh = false
                if (closed[j].low <= c.low) isLow = false
            }
            if (isHigh) swingHighIndices.add(i)
            if (isLow) swingLowIndices.add(i)
        }

        val structures = mutableListOf<SmcStructureMarker>()
        val zones = mutableListOf<SmcZone>()
        val liquidityLevels = mutableListOf<SmcLiquidityLevel>()
        val signals = mutableListOf<SmcSignalBox>()

        // Detect BSL / SSL liquidity levels from recent swing highs & lows
        for (idx in swingHighIndices.takeLast(8)) {
            val level = closed[idx].high
            val swept = (idx + 1..closed.lastIndex).any { closed[it].high > level && closed[it].close <= level }
            liquidityLevels.add(SmcLiquidityLevel(idx, level, "BSL", swept))
        }
        for (idx in swingLowIndices.takeLast(8)) {
            val level = closed[idx].low
            val swept = (idx + 1..closed.lastIndex).any { closed[it].low < level && closed[it].close >= level }
            liquidityLevels.add(SmcLiquidityLevel(idx, level, "SSL", swept))
        }

        // Detect Fair Value Gaps (FVG) on closed 3-candle sequences
        for (i in 2..closed.lastIndex) {
            val c0 = closed[i - 2]
            val c2 = closed[i]
            if (c2.low > c0.high) {
                val mitigated = (i + 1..closed.lastIndex).any { closed[it].low <= c0.high }
                if (!mitigated) {
                    zones.add(
                        SmcZone(
                            startIndex = i - 2,
                            endIndex = closed.lastIndex,
                            topPrice = c2.low,
                            bottomPrice = c0.high,
                            type = "FVG",
                            bullish = true,
                            mitigated = false
                        )
                    )
                }
            } else if (c2.high < c0.low) {
                val mitigated = (i + 1..closed.lastIndex).any { closed[it].high >= c0.low }
                if (!mitigated) {
                    zones.add(
                        SmcZone(
                            startIndex = i - 2,
                            endIndex = closed.lastIndex,
                            topPrice = c0.low,
                            bottomPrice = c2.high,
                            type = "FVG",
                            bullish = false,
                            mitigated = false
                        )
                    )
                }
            }
        }

        var trend = 0 // 1 bullish, -1 bearish
        var lastBrokenHighIdx = -1
        var lastBrokenLowIdx = -1
        val usedSignalBars = HashSet<Int>()

        for (i in (swingWindow * 2)..closed.lastIndex) {
            val bar = closed[i]
            val prevSwingHighIdx = swingHighIndices.lastOrNull { it < i - 1 }
            val prevSwingLowIdx = swingLowIndices.lastOrNull { it < i - 1 }

            if (prevSwingHighIdx != null && prevSwingHighIdx != lastBrokenHighIdx) {
                val shPrice = closed[prevSwingHighIdx].high
                if (bar.close > shPrice) {
                    val markerType = if (trend == -1) "CHoCH" else "BOS"
                    trend = 1
                    lastBrokenHighIdx = prevSwingHighIdx
                    structures.add(SmcStructureMarker(i, shPrice, markerType, bullish = true))

                    // Find unmitigated Bullish Order Block (last bearish candle before impulse)
                    val obIdx = ((prevSwingHighIdx) downTo max(0, prevSwingHighIdx - 6))
                        .firstOrNull { closed[it].close < closed[it].open }
                        ?: max(0, i - 2)
                    val obCandle = closed[obIdx]
                    val obMitigated = (i + 1..closed.lastIndex).any { closed[it].low <= obCandle.low }
                    if (!obMitigated) {
                        zones.add(
                            SmcZone(
                                startIndex = obIdx,
                                endIndex = closed.lastIndex,
                                topPrice = obCandle.high,
                                bottomPrice = obCandle.low,
                                type = "OB",
                                bullish = true,
                                mitigated = false
                            )
                        )
                    }

                    // Generate non-repainting LONG Signal Box on closed candle i
                    if (i !in usedSignalBars) {
                        usedSignalBars.add(i)
                        val slRaw = min(obCandle.low, closed[max(0, i - 1)].low)
                        val risk = max(abs(bar.close - slRaw), bar.close * 0.0005)
                        val sl = bar.close - risk
                        val tp = bar.close + (risk * targetRR)
                        val status = resolveSignalOutcome(closed, i, "LONG", sl, tp)
                        signals.add(
                            SmcSignalBox(
                                id = "${timeframe}_LONG_${bar.time}",
                                barTime = bar.time,
                                barIndex = i,
                                timeframe = timeframe,
                                side = "LONG",
                                entryPrice = bar.close,
                                slPrice = sl,
                                tpPrice = tp,
                                status = status,
                                reason = "Bullish $markerType above swing high with OB support"
                            )
                        )
                    }
                }
            }

            if (prevSwingLowIdx != null && prevSwingLowIdx != lastBrokenLowIdx) {
                val slLevel = closed[prevSwingLowIdx].low
                if (bar.close < slLevel) {
                    val markerType = if (trend == 1) "CHoCH" else "BOS"
                    trend = -1
                    lastBrokenLowIdx = prevSwingLowIdx
                    structures.add(SmcStructureMarker(i, slLevel, markerType, bullish = false))

                    // Find unmitigated Bearish Order Block (last bullish candle before bearish impulse)
                    val obIdx = ((prevSwingLowIdx) downTo max(0, prevSwingLowIdx - 6))
                        .firstOrNull { closed[it].close > closed[it].open }
                        ?: max(0, i - 2)
                    val obCandle = closed[obIdx]
                    val obMitigated = (i + 1..closed.lastIndex).any { closed[it].high >= obCandle.high }
                    if (!obMitigated) {
                        zones.add(
                            SmcZone(
                                startIndex = obIdx,
                                endIndex = closed.lastIndex,
                                topPrice = obCandle.high,
                                bottomPrice = obCandle.low,
                                type = "OB",
                                bullish = false,
                                mitigated = false
                            )
                        )
                    }

                    // Generate non-repainting SHORT Signal Box on closed candle i
                    if (i !in usedSignalBars) {
                        usedSignalBars.add(i)
                        val slRaw = max(obCandle.high, closed[max(0, i - 1)].high)
                        val risk = max(abs(slRaw - bar.close), bar.close * 0.0005)
                        val sl = bar.close + risk
                        val tp = bar.close - (risk * targetRR)
                        val status = resolveSignalOutcome(closed, i, "SHORT", sl, tp)
                        signals.add(
                            SmcSignalBox(
                                id = "${timeframe}_SHORT_${bar.time}",
                                barTime = bar.time,
                                barIndex = i,
                                timeframe = timeframe,
                                side = "SHORT",
                                entryPrice = bar.close,
                                slPrice = sl,
                                tpPrice = tp,
                                status = status,
                                reason = "Bearish $markerType below swing low with OB resistance"
                            )
                        )
                    }
                }
            }
        }

        val biasLabel = when {
            trend > 0 -> "BULLISH"
            trend < 0 -> "BEARISH"
            else -> "NEUTRAL"
        }

        return SmcAnalysisResult(
            structures = structures.takeLast(24),
            zones = zones.takeLast(16),
            liquidityLevels = liquidityLevels.takeLast(12),
            signals = signals.takeLast(15),
            bias = biasLabel
        )
    }

    private fun resolveSignalOutcome(
        closed: List<Candle>,
        entryIndex: Int,
        side: String,
        sl: Double,
        tp: Double
    ): String {
        for (j in (entryIndex + 1)..closed.lastIndex) {
            val bar = closed[j]
            if (side == "LONG") {
                if (bar.low <= sl) return "SL HIT"
                if (bar.high >= tp) return "TP HIT"
            } else {
                if (bar.high >= sl) return "SL HIT"
                if (bar.low <= tp) return "TP HIT"
            }
        }
        return "ACTIVE"
    }

    fun runBacktest(
        candles: List<Candle>,
        timeframe: String,
        initialCapital: Double,
        riskPercent: Double,
        targetRR: Double
    ): BacktestReport {
        val analysis = analyzeClosedCandles(candles, timeframe, targetRR)
        val closedEnd = (candles.size - 2).coerceAtLeast(0)
        val closed = if (candles.size >= 2) candles.subList(0, closedEnd + 1) else emptyList()

        var equity = initialCapital.coerceAtLeast(100.0)
        var peakEquity = equity
        var maxDdPct = 0.0
        var grossProfit = 0.0
        var grossLoss = 0.0
        var wins = 0

        val equityCurve = mutableListOf(equity)
        val trades = mutableListOf<BacktestTrade>()

        for (sig in analysis.signals) {
            if (sig.status == "ACTIVE") continue
            val isWin = sig.status == "TP HIT"
            val riskAmount = equity * (riskPercent.coerceIn(0.1, 20.0) / 100.0)
            val pnl = if (isWin) riskAmount * targetRR else -riskAmount
            val rMult = if (isWin) targetRR else -1.0
            equity += pnl
            if (isWin) {
                wins++
                grossProfit += pnl
            } else {
                grossLoss += abs(pnl)
            }
            if (equity > peakEquity) peakEquity = equity
            val dd = if (peakEquity > 0.0) ((peakEquity - equity) / peakEquity) * 100.0 else 0.0
            if (dd > maxDdPct) maxDdPct = dd
            equityCurve.add(equity)

            val exitPrice = if (isWin) sig.tpPrice else sig.slPrice
            val entryBarTime = closed.getOrNull(sig.barIndex)?.time ?: sig.barTime
            trades.add(
                BacktestTrade(
                    barIndex = sig.barIndex,
                    barTime = entryBarTime,
                    timeframe = timeframe,
                    side = sig.side,
                    entryPrice = sig.entryPrice,
                    slPrice = sig.slPrice,
                    tpPrice = sig.tpPrice,
                    exitPrice = exitPrice,
                    outcome = if (isWin) "WIN" else "LOSS",
                    rMultiple = rMult,
                    pnl = pnl,
                    equityAfter = equity,
                    reason = sig.reason
                )
            )
        }

        val total = trades.size
        val netReturnPct = if (initialCapital > 0.0) ((equity - initialCapital) / initialCapital) * 100.0 else 0.0
        val winRatePct = if (total > 0) (wins.toDouble() / total) * 100.0 else 0.0
        val profitFactor = when {
            grossLoss > 0.0 -> grossProfit / grossLoss
            grossProfit > 0.0 -> 99.9
            else -> 0.0
        }

        return BacktestReport(
            initialCapital = initialCapital,
            riskPercent = riskPercent,
            targetRR = targetRR,
            finalEquity = equity,
            netReturnPct = netReturnPct,
            winRatePct = winRatePct,
            profitFactor = profitFactor,
            maxDrawdownPct = maxDdPct,
            totalTrades = total,
            equityCurve = equityCurve,
            trades = trades.reversed()
        )
    }

    /**
     * Computes dynamic lot size from live account equity, configured risk percentage,
     * and exact Entry-to-StopLoss distance.
     */
    fun computeDynamicLotSize(
        equity: Double,
        riskPercent: Double,
        entryPrice: Double,
        slPrice: Double,
        digits: Int = 5,
        point: Double = 0.00001
    ): Double {
        if (equity <= 0.0) return 0.01
        val slDist = abs(entryPrice - slPrice)
        if (slDist <= 0.0) return 0.01

        val pipSize = if (digits == 3 || digits == 5) point * 10.0 else point.coerceAtLeast(0.01)
        val slPips = (slDist / pipSize).coerceAtLeast(1.0)
        // Approximate $10/pip per standard 1.00 lot on USD-quoted pairs; scaled conservatively for metals/crypto
        val pipValuePerStandardLot = when {
            entryPrice > 500.0 -> 1.0
            digits == 3 -> 7.0
            else -> 10.0
        }
        val riskAmount = equity * (riskPercent.coerceIn(0.1, 10.0) / 100.0)
        val rawLot = riskAmount / (slPips * pipValuePerStandardLot)
        val stepped = floor(rawLot * 100.0) / 100.0
        return stepped.coerceIn(0.01, 5.0)
    }

    fun formatPrice(price: Double, digits: Int): String {
        val d = digits.coerceIn(0, 6)
        return "%.${d}f".format(price)
    }
}
