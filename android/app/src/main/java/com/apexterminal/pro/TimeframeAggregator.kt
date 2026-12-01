package com.apexterminal.pro

import kotlin.math.abs

object TimeframeAggregator {

    private val nativeBrokerTimeframes = setOf("1m", "5m", "15m", "30m", "1h", "4h", "1d")

    fun parseMinutes(timeframe: String): Int {
        val tf = timeframe.trim().lowercase()
        return when {
            tf.endsWith("m") -> tf.dropLast(1).toIntOrNull()?.coerceAtLeast(1) ?: 15
            tf.endsWith("h") -> (tf.dropLast(1).toIntOrNull()?.coerceAtLeast(1) ?: 1) * 60
            tf.endsWith("d") -> (tf.dropLast(1).toIntOrNull()?.coerceAtLeast(1) ?: 1) * 1440
            tf.endsWith("w") -> (tf.dropLast(1).toIntOrNull()?.coerceAtLeast(1) ?: 1) * 10080
            else -> 15
        }
    }

    fun isValidCustomTimeframe(input: String): Boolean {
        val tf = input.trim().lowercase()
        if (tf.length < 2) return false
        val unit = tf.last()
        val value = tf.dropLast(1).toIntOrNull() ?: return false
        return when (unit) {
            'm' -> value in 1..720
            'h' -> value in 1..24
            'd' -> value in 1..7
            else -> false
        }
    }

    fun resolveBaseBrokerTimeframe(requestedTf: String): String {
        val tf = requestedTf.trim().lowercase()
        if (tf in nativeBrokerTimeframes) return tf
        val mins = parseMinutes(tf)
        return when {
            mins >= 1440 -> "1d"
            mins >= 60 && mins % 60 == 0 -> "1h"
            else -> "1m"
        }
    }

    fun aggregateCandles(baseCandles: List<Candle>, targetTimeframe: String): List<Candle> {
        if (baseCandles.isEmpty()) return emptyList()
        val tf = targetTimeframe.trim().lowercase()
        if (tf in nativeBrokerTimeframes) return baseCandles

        val targetSeconds = parseMinutes(tf) * 60L
        if (targetSeconds <= 60L) return baseCandles

        val sorted = baseCandles.sortedBy { it.time }
        val result = mutableListOf<Candle>()
        var currentBucket = -1L
        var open = 0.0
        var high = 0.0
        var low = 0.0
        var close = 0.0
        var volume = 0.0

        for (bar in sorted) {
            val bucket = (bar.time / targetSeconds) * targetSeconds
            if (bucket != currentBucket) {
                if (currentBucket >= 0L) {
                    result.add(Candle(currentBucket, open, high, low, close, volume))
                }
                currentBucket = bucket
                open = bar.open
                high = bar.high
                low = bar.low
                close = bar.close
                volume = bar.volume
            } else {
                if (bar.high > high) high = bar.high
                if (bar.low < low) low = bar.low
                close = bar.close
                volume += bar.volume
            }
        }
        if (currentBucket >= 0L) {
            result.add(Candle(currentBucket, open, high, low, close, volume))
        }
        return result
    }

    fun toHeikinAshi(candles: List<Candle>): List<Candle> {
        if (candles.isEmpty()) return emptyList()
        val out = ArrayList<Candle>(candles.size)
        for (i in candles.indices) {
            val c = candles[i]
            val haClose = (c.open + c.high + c.low + c.close) / 4.0
            val haOpen = if (i == 0) (c.open + c.close) / 2.0 else (out[i - 1].open + out[i - 1].close) / 2.0
            val haHigh = maxOf(c.high, haOpen, haClose)
            val haLow = minOf(c.low, haOpen, haClose)
            out.add(Candle(c.time, haOpen, haHigh, haLow, haClose, c.volume))
        }
        return out
    }

    fun computeEma(candles: List<Candle>, period: Int): List<Double?> {
        if (candles.size < period || period <= 0) return List(candles.size) { null }
        val out = MutableList<Double?>(candles.size) { null }
        var sum = 0.0
        for (i in 0 until period) {
            sum += candles[i].close
        }
        var ema = sum / period
        out[period - 1] = ema
        val k = 2.0 / (period + 1.0)
        for (i in period until candles.size) {
            ema = candles[i].close * k + ema * (1.0 - k)
            out[i] = ema
        }
        return out
    }

    fun computeRsi(candles: List<Candle>, period: Int = 14): List<Double?> {
        if (candles.size <= period) return List(candles.size) { null }
        val out = MutableList<Double?>(candles.size) { null }
        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1..period) {
            val delta = candles[i].close - candles[i - 1].close
            if (delta >= 0) avgGain += delta else avgLoss += abs(delta)
        }
        avgGain /= period
        avgLoss /= period
        out[period] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        for (i in (period + 1) until candles.size) {
            val delta = candles[i].close - candles[i - 1].close
            val gain = if (delta > 0) delta else 0.0
            val loss = if (delta < 0) -delta else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
            out[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return out
    }
}
