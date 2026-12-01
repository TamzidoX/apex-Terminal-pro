package com.apexterminal.pro

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val store = SavedAccountDetailsStore(application.applicationContext)
    private val repository = Mt5Repository()

    private val _uiState = MutableStateFlow(
        TerminalUiState(
            savedAccount = store.loadSavedAccountDetails(),
            customTimeframes = store.loadCustomTimeframes(),
            smcSettings = store.loadSmcSettings(),
            journalEntries = store.loadJournalEntries()
        )
    )
    val uiState: StateFlow<TerminalUiState> = _uiState.asStateFlow()

    private var tickLoopJob: Job? = null
    private var syncLoopJob: Job? = null
    private var last4hBiasFetchMs: Long = 0L
    private var last4hSymbol: String = ""
    private var previousPositions: Map<Long, OpenPosition> = emptyMap()
    private val executedSignalKeys = HashSet<String>()
    private val ticketTimeframeMap = HashMap<Long, String>()

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun openConnectDialog(open: Boolean) {
        _uiState.update { it.copy(showConnectDialog = open) }
    }

    fun searchServers(query: String) {
        if (query.isBlank()) {
            _uiState.update { it.copy(serverSearchResults = emptyList(), isSearchingServers = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingServers = true) }
            when (val res = repository.searchServers(query)) {
                is BridgeResult.Success -> {
                    _uiState.update { it.copy(serverSearchResults = res.data, isSearchingServers = false) }
                }
                is BridgeResult.Failure -> {
                    _uiState.update { it.copy(isSearchingServers = false) }
                }
            }
        }
    }

    fun connect(server: String, login: String, password: String, url: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(connectionState = ConnectionState.Connecting, tradeStatusBanner = null) }
            when (val res = repository.connect(server, login, password, url)) {
                is BridgeResult.Success -> {
                    store.saveConnectionDetails(server, login, url)
                    val syms = res.data.symbols
                    val initialSym = syms.firstOrNull { it.startsWith("EURUSD", true) }
                        ?: syms.firstOrNull()
                        ?: ""
                    _uiState.update {
                        it.copy(
                            connectionState = ConnectionState.Connected(
                                server = res.data.server,
                                login = res.data.login,
                                url = res.data.url
                            ),
                            showConnectDialog = false,
                            savedAccount = store.loadSavedAccountDetails(),
                            symbols = syms,
                            selectedSymbol = initialSym
                        )
                    }
                    startLoops()
                    if (initialSym.isNotEmpty()) {
                        loadActiveChartRates(force4hBias = true)
                    }
                }
                is BridgeResult.Failure -> {
                    _uiState.update {
                        it.copy(connectionState = ConnectionState.Error(res.message, res.errorType))
                    }
                }
            }
        }
    }

    fun disconnect() {
        stopLoops()
        viewModelScope.launch {
            repository.disconnect()
            previousPositions = emptyMap()
            _uiState.update {
                it.copy(
                    connectionState = ConnectionState.Disconnected,
                    symbols = emptyList(),
                    quotes = emptyMap(),
                    candles = emptyList(),
                    accountSummary = AccountSummary(),
                    smcAnalysis = SmcAnalysisResult(),
                    htf4hBias = "NEUTRAL",
                    chartError = null
                )
            }
        }
    }

    private fun startLoops() {
        stopLoops()

        // 400ms decoupled fast tick loop (never blocked by rates/account calls)
        tickLoopJob = viewModelScope.launch {
            while (isActive) {
                refreshTicksFast()
                delay(400L)
            }
        }

        // 3s decoupled account & rates sync loop
        syncLoopJob = viewModelScope.launch {
            while (isActive) {
                syncAccountAndRates()
                delay(3000L)
            }
        }
    }

    private fun stopLoops() {
        tickLoopJob?.cancel()
        syncLoopJob?.cancel()
        tickLoopJob = null
        syncLoopJob = null
    }

    private suspend fun refreshTicksFast() {
        if (_uiState.value.connectionState !is ConnectionState.Connected) return
        val res = repository.ticksFast()
        if (res is BridgeResult.Success && res.data.isNotEmpty()) {
            _uiState.update { state ->
                val mergedQuotes = state.quotes + res.data
                val sym = state.selectedSymbol
                val tick = mergedQuotes[sym]
                val updatedCandles = if (tick != null && tick.bid > 0.0 && state.candles.isNotEmpty()) {
                    val last = state.candles.last()
                    val forming = last.copy(
                        close = tick.bid,
                        high = maxOf(last.high, tick.bid),
                        low = minOf(last.low, tick.bid)
                    )
                    state.candles.dropLast(1) + forming
                } else {
                    state.candles
                }
                state.copy(
                    quotes = mergedQuotes,
                    candles = updatedCandles
                )
            }
        }
    }

    private suspend fun syncAccountAndRates() {
        val state = _uiState.value
        if (state.connectionState !is ConnectionState.Connected) return

        // 1. Account & position sync + closed trade journal detection
        when (val accRes = repository.account()) {
            is BridgeResult.Success -> {
                val taggedPositions = accRes.data.positions.map { pos ->
                    val knownTf = ticketTimeframeMap[pos.ticket] ?: pos.timeframe
                    pos.copy(timeframe = knownTf)
                }
                val summary = accRes.data.copy(positions = taggedPositions)
                detectClosedPositions(taggedPositions)
                _uiState.update { it.copy(accountSummary = summary) }
            }
            is BridgeResult.Failure -> {
                if (accRes.errorType == "auth" || accRes.errorType == "disconnected") {
                    _uiState.update {
                        it.copy(connectionState = ConnectionState.Error(accRes.message, accRes.errorType))
                    }
                    stopLoops()
                    return
                }
            }
        }

        // 2. Active chart rates sync
        if (state.selectedSymbol.isNotEmpty()) {
            loadActiveChartRates(force4hBias = false)
        }

        // 3. History deals sync
        when (val histRes = repository.history(30)) {
            is BridgeResult.Success -> {
                _uiState.update { it.copy(dealHistory = histRes.data) }
            }
            is BridgeResult.Failure -> Unit
        }
    }

    fun selectSymbol(symbol: String, switchToChart: Boolean = false) {
        _uiState.update {
            it.copy(
                selectedSymbol = symbol,
                activeTab = if (switchToChart) AppTab.CHART else it.activeTab,
                scrollOffsetCandles = 0,
                drawings = emptyList(),
                backtestReport = null,
                chartError = null
            )
        }
        if (_uiState.value.connectionState is ConnectionState.Connected) {
            viewModelScope.launch {
                loadActiveChartRates(force4hBias = true)
            }
        }
    }

    fun selectTimeframe(timeframe: String) {
        _uiState.update {
            it.copy(
                activeTimeframe = timeframe,
                scrollOffsetCandles = 0,
                backtestReport = null
            )
        }
        if (_uiState.value.connectionState is ConnectionState.Connected && _uiState.value.selectedSymbol.isNotEmpty()) {
            viewModelScope.launch {
                loadActiveChartRates(force4hBias = false)
            }
        }
    }

    fun addCustomTimeframe(rawInput: String): Boolean {
        val clean = rawInput.trim().lowercase()
        if (!TimeframeAggregator.isValidCustomTimeframe(clean)) return false
        val current = _uiState.value
        if (clean in current.standardTimeframes || clean in current.customTimeframes) {
            selectTimeframe(clean)
            return true
        }
        val updated = (current.customTimeframes + clean).distinct()
        store.saveCustomTimeframes(updated)
        _uiState.update { it.copy(customTimeframes = updated, activeTimeframe = clean) }
        if (current.connectionState is ConnectionState.Connected && current.selectedSymbol.isNotEmpty()) {
            viewModelScope.launch { loadActiveChartRates(force4hBias = false) }
        }
        return true
    }

    private suspend fun loadActiveChartRates(force4hBias: Boolean) {
        val state = _uiState.value
        val symbol = state.selectedSymbol
        val activeTf = state.activeTimeframe
        if (symbol.isEmpty()) return

        if (state.candles.isEmpty()) {
            _uiState.update { it.copy(isLoadingCandles = true, chartError = null) }
        }

        val brokerTf = TimeframeAggregator.resolveBaseBrokerTimeframe(activeTf)
        when (val res = repository.rates(symbol, brokerTf)) {
            is BridgeResult.Success -> {
                val aggregated = TimeframeAggregator.aggregateCandles(res.data, activeTf)
                val smc = SmcEngine.analyzeClosedCandles(aggregated, activeTf, targetRR = 2.5)
                _uiState.update {
                    it.copy(
                        candles = aggregated,
                        smcAnalysis = smc,
                        isLoadingCandles = false,
                        chartError = null
                    )
                }
                maybeExecuteAutoTrade(symbol, activeTf, smc)
            }
            is BridgeResult.Failure -> {
                _uiState.update {
                    it.copy(
                        isLoadingCandles = false,
                        chartError = res.message
                    )
                }
            }
        }

        // Fetch 4H bias ONLY on symbol change or every ~45 seconds
        val nowMs = System.currentTimeMillis()
        if (force4hBias || symbol != last4hSymbol || (nowMs - last4hBiasFetchMs) >= 45_000L) {
            last4hSymbol = symbol
            last4hBiasFetchMs = nowMs
            when (val h4 = repository.rates(symbol, "4h")) {
                is BridgeResult.Success -> {
                    val h4Smc = SmcEngine.analyzeClosedCandles(h4.data, "4h")
                    _uiState.update { it.copy(htf4hBias = h4Smc.bias) }
                }
                is BridgeResult.Failure -> Unit
            }
        }
    }

    private fun maybeExecuteAutoTrade(symbol: String, timeframe: String, smc: SmcAnalysisResult) {
        val state = _uiState.value
        val settings = state.smcSettings
        if (!settings.autoTradeEnabled) return
        if (state.connectionState !is ConnectionState.Connected) return

        val latestSignal = smc.signals.lastOrNull { it.status == "ACTIVE" } ?: return
        // Trigger only if the signal belongs to the most recently closed bar
        val latestClosedIdx = (state.candles.size - 2).coerceAtLeast(0)
        if (latestSignal.barIndex != latestClosedIdx) return

        val signalKey = "${symbol}_${timeframe}_${latestSignal.barTime}_${latestSignal.side}"
        if (!executedSignalKeys.add(signalKey)) return

        val quote = state.quotes[symbol]
        val digits = quote?.digits ?: 5
        val point = quote?.point ?: 0.00001
        val equity = if (state.accountSummary.equity > 0.0) state.accountSummary.equity else state.accountSummary.balance
        val dynamicLot = SmcEngine.computeDynamicLotSize(
            equity = equity,
            riskPercent = settings.autoTradeRiskPercent,
            entryPrice = latestSignal.entryPrice,
            slPrice = latestSignal.slPrice,
            digits = digits,
            point = point
        )

        val side = if (latestSignal.side == "LONG") "buy" else "sell"
        submitMarketTrade(
            symbol = symbol,
            side = side,
            volume = dynamicLot,
            sl = latestSignal.slPrice,
            tp = latestSignal.tpPrice,
            timeframe = timeframe,
            comment = "SMC Auto [TF:$timeframe]"
        )
    }

    fun submitMarketTrade(
        symbol: String,
        side: String,
        volume: Double,
        sl: Double = 0.0,
        tp: Double = 0.0,
        timeframe: String = _uiState.value.activeTimeframe,
        comment: String = ""
    ) {
        viewModelScope.launch {
            val taggedComment = if (comment.contains("[TF:")) comment else "${comment.trim()} [TF:$timeframe]".trim()
            when (
                val res = repository.trade(
                    symbol = symbol,
                    side = side,
                    volume = volume,
                    orderType = "market",
                    sl = sl,
                    tp = tp,
                    comment = taggedComment
                )
            ) {
                is BridgeResult.Success -> {
                    if (res.data > 0L) {
                        ticketTimeframeMap[res.data] = timeframe
                    }
                    _uiState.update {
                        it.copy(tradeStatusBanner = "Executed ${side.uppercase()} $volume $symbol [$timeframe]")
                    }
                    syncAccountAndRates()
                }
                is BridgeResult.Failure -> {
                    _uiState.update {
                        it.copy(tradeStatusBanner = "Order failed: ${res.message}")
                    }
                }
            }
        }
    }

    fun submitCustomOrder(
        symbol: String,
        side: String,
        orderType: String,
        volume: Double,
        price: Double,
        sl: Double,
        tp: Double
    ) {
        val tf = _uiState.value.activeTimeframe
        viewModelScope.launch {
            when (
                val res = repository.trade(
                    symbol = symbol,
                    side = side,
                    volume = volume,
                    orderType = orderType,
                    price = price,
                    sl = sl,
                    tp = tp,
                    comment = "[TF:$tf]"
                )
            ) {
                is BridgeResult.Success -> {
                    if (res.data > 0L) ticketTimeframeMap[res.data] = tf
                    _uiState.update {
                        it.copy(tradeStatusBanner = "Placed ${orderType.uppercase()} ${side.uppercase()} $volume $symbol")
                    }
                    syncAccountAndRates()
                }
                is BridgeResult.Failure -> {
                    _uiState.update { it.copy(tradeStatusBanner = "Order rejected: ${res.message}") }
                }
            }
        }
    }

    fun closePosition(ticket: Long) {
        viewModelScope.launch {
            when (val res = repository.closePosition(ticket)) {
                is BridgeResult.Success -> {
                    _uiState.update { it.copy(tradeStatusBanner = "Closed position #$ticket") }
                    syncAccountAndRates()
                }
                is BridgeResult.Failure -> {
                    _uiState.update { it.copy(tradeStatusBanner = "Close failed: ${res.message}") }
                }
            }
        }
    }

    fun cancelOrder(ticket: Long) {
        viewModelScope.launch {
            when (val res = repository.cancelOrder(ticket)) {
                is BridgeResult.Success -> {
                    _uiState.update { it.copy(tradeStatusBanner = "Cancelled order #$ticket") }
                    syncAccountAndRates()
                }
                is BridgeResult.Failure -> {
                    _uiState.update { it.copy(tradeStatusBanner = "Cancel failed: ${res.message}") }
                }
            }
        }
    }

    fun clearTradeBanner() {
        _uiState.update { it.copy(tradeStatusBanner = null) }
    }

    private fun detectClosedPositions(currentPositions: List<OpenPosition>) {
        val currentMap = currentPositions.associateBy { it.ticket }
        if (previousPositions.isNotEmpty()) {
            val closedTickets = previousPositions.keys - currentMap.keys
            if (closedTickets.isNotEmpty()) {
                val nowSec = System.currentTimeMillis() / 1000L
                val existing = _uiState.value.journalEntries.toMutableList()
                val htfBias = _uiState.value.htf4hBias
                val smcBias = _uiState.value.smcAnalysis.bias

                for (ticket in closedTickets) {
                    val closedPos = previousPositions[ticket] ?: continue
                    val closeTs = nowSec.coerceAtLeast(closedPos.openTime + 1)
                    val durationSec = (closeTs - closedPos.openTime).coerceAtLeast(1L)
                    val durationStr = formatDuration(durationSec)
                    val isWin = closedPos.profit >= 0.0
                    val alignedWithBias = (closedPos.side == "BUY" && (htfBias == "BULLISH" || smcBias == "BULLISH")) ||
                        (closedPos.side == "SELL" && (htfBias == "BEARISH" || smcBias == "BEARISH"))

                    val reason = buildWinLossReason(
                        isWin = isWin,
                        alignedWithBias = alignedWithBias,
                        hadSl = closedPos.sl > 0.0,
                        hadTp = closedPos.tp > 0.0,
                        htfBias = htfBias,
                        tf = closedPos.timeframe
                    )

                    val entry = JournalEntry(
                        id = "${ticket}_$closeTs",
                        ticket = ticket,
                        symbol = closedPos.symbol,
                        timeframe = closedPos.timeframe,
                        side = closedPos.side,
                        volume = closedPos.volume,
                        openTime = closedPos.openTime,
                        closeTime = closeTs,
                        durationFormatted = durationStr,
                        profit = closedPos.profit,
                        openPrice = closedPos.openPrice,
                        closePrice = closedPos.currentPrice,
                        reason = reason
                    )
                    if (existing.none { it.ticket == ticket }) {
                        existing.add(0, entry)
                    }
                }
                store.saveJournalEntries(existing)
                _uiState.update { it.copy(journalEntries = existing) }
            }
        }
        previousPositions = currentMap
    }

    private fun buildWinLossReason(
        isWin: Boolean,
        alignedWithBias: Boolean,
        hadSl: Boolean,
        hadTp: Boolean,
        htfBias: String,
        tf: String
    ): String {
        return if (isWin) {
            when {
                alignedWithBias && hadTp -> "Win: Aligned with $htfBias 4H & [$tf] SMC structure and captured target TP."
                alignedWithBias -> "Win: Executed in direction of $htfBias SMC bias on [$tf]."
                else -> "Win: Counter-trend scalp captured momentum; consider trailing with HTF bias."
            }
        } else {
            when {
                !hadSl -> "Loss: No protective Stop Loss attached; adverse move magnified drawdown."
                !alignedWithBias -> "Loss: Counter-trend entry against $htfBias 4H structure on [$tf]."
                else -> "Loss: Valid $htfBias [$tf] setup stopped out by liquidity sweep or premature entry."
            }
        }
    }

    private fun formatDuration(seconds: Long): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            h > 0 -> "${h}h ${m}m ${s}s"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }

    // --- Chart, Drawings, SMC, Backtest, Journal, Tools Controls ---

    fun updateQuoteSearch(query: String) {
        _uiState.update { it.copy(quoteSearchQuery = query) }
    }

    fun setQuickLot(lot: Double) {
        _uiState.update { it.copy(quickLot = lot.coerceIn(0.01, 100.0)) }
    }

    fun updateChartViewport(visibleCount: Int, scrollOffset: Int) {
        val maxOffset = (_uiState.value.candles.size - 1).coerceAtLeast(0)
        _uiState.update {
            it.copy(
                visibleCandleCount = visibleCount.coerceIn(18, 220),
                scrollOffsetCandles = scrollOffset.coerceIn(0, maxOffset)
            )
        }
    }

    fun jumpChartToBar(barIndex: Int) {
        val total = _uiState.value.candles.size
        if (total == 0) return
        val visible = _uiState.value.visibleCandleCount
        val targetRightEdge = (barIndex + visible / 2).coerceIn(visible.coerceAtMost(total), total)
        val offsetFromRight = (total - targetRightEdge).coerceAtLeast(0)
        _uiState.update { it.copy(scrollOffsetCandles = offsetFromRight) }
    }

    fun updateChartConfig(transform: (ChartIndicatorsConfig) -> ChartIndicatorsConfig) {
        _uiState.update { it.copy(chartConfig = transform(it.chartConfig)) }
    }

    fun selectDrawingTool(tool: DrawingTool) {
        if (tool == DrawingTool.MAGNET) {
            _uiState.update { it.copy(magnetEnabled = !it.magnetEnabled) }
        } else {
            _uiState.update {
                it.copy(
                    activeTool = if (it.activeTool == tool) DrawingTool.NONE else tool,
                    crosshairBarIndex = if (tool == DrawingTool.CROSSHAIR) it.crosshairBarIndex else null,
                    crosshairPrice = if (tool == DrawingTool.CROSSHAIR) it.crosshairPrice else null
                )
            }
        }
    }

    fun updateCrosshair(barIndex: Int?, price: Double?) {
        _uiState.update { it.copy(crosshairBarIndex = barIndex, crosshairPrice = price) }
    }

    fun addDrawing(drawing: ChartDrawing) {
        _uiState.update { it.copy(drawings = it.drawings + drawing) }
    }

    fun undoDrawing() {
        _uiState.update {
            if (it.drawings.isEmpty()) it else it.copy(drawings = it.drawings.dropLast(1))
        }
    }

    fun clearDrawings() {
        _uiState.update { it.copy(drawings = emptyList(), activeTool = DrawingTool.NONE) }
    }

    fun updateSmcSettings(transform: (SmcSettings) -> SmcSettings) {
        _uiState.update { state ->
            val updated = transform(state.smcSettings)
            store.saveSmcSettings(updated)
            state.copy(smcSettings = updated)
        }
    }

    fun runHistoricalBacktest(capital: Double, riskPercent: Double, targetRR: Double) {
        val state = _uiState.value
        val report = SmcEngine.runBacktest(
            candles = state.candles,
            timeframe = state.activeTimeframe,
            initialCapital = capital,
            riskPercent = riskPercent,
            targetRR = targetRR
        )
        _uiState.update { it.copy(backtestReport = report) }
    }

    fun setJournalPeriod(period: JournalPeriod) {
        _uiState.update { it.copy(journalPeriod = period) }
    }

    fun setJournalSubTab(subTab: JournalSubTab) {
        _uiState.update { it.copy(journalSubTab = subTab) }
    }

    fun filterJournalByPeriod(entries: List<JournalEntry>, period: JournalPeriod): List<JournalEntry> {
        val nowSec = System.currentTimeMillis() / 1000L
        val windowSec = when (period) {
            JournalPeriod.DAILY -> 86_400L
            JournalPeriod.WEEKLY -> 7 * 86_400L
            JournalPeriod.MONTHLY -> 30 * 86_400L
            JournalPeriod.YEARLY -> 365 * 86_400L
        }
        return entries.filter { it.closeTime >= nowSec - windowSec }
    }

    fun computeJournalAnalytics(entries: List<JournalEntry>, period: JournalPeriod): JournalAnalyticsSummary {
        val filtered = filterJournalByPeriod(entries, period)
        val wins = filtered.count { it.profit >= 0.0 }
        val losses = filtered.size - wins
        val grossWin = filtered.filter { it.profit >= 0.0 }.sumOf { it.profit }
        val grossLoss = abs(filtered.filter { it.profit < 0.0 }.sumOf { it.profit })
        val net = filtered.sumOf { it.profit }
        val winRate = if (filtered.isNotEmpty()) (wins.toDouble() / filtered.size) * 100.0 else 0.0
        val pf = when {
            grossLoss > 0.0 -> grossWin / grossLoss
            grossWin > 0.0 -> 99.9
            else -> 0.0
        }
        val fmt = SimpleDateFormat("MM/dd", Locale.US)
        val heatmap = filtered
            .groupBy { fmt.format(Date(it.closeTime * 1000L)) }
            .map { (day, list) -> day to list.sumOf { it.profit } }
            .take(14)

        return JournalAnalyticsSummary(
            totalTrades = filtered.size,
            wins = wins,
            losses = losses,
            winRatePct = winRate,
            profitFactor = pf,
            netPnl = net,
            dailyHeatmap = heatmap
        )
    }

    fun generateCoachInsights(entries: List<JournalEntry>, period: JournalPeriod): List<CoachInsight> {
        val filtered = filterJournalByPeriod(entries, period)
        if (filtered.isEmpty()) {
            return listOf(
                CoachInsight(
                    title = "No Closed Trades in ${period.label} Window",
                    issue = "No closed MT5 positions have been recorded for this period yet.",
                    solution = "Execute and close trades while connected so the journal captures duration, timeframe, and outcome diagnostics automatically.",
                    severity = "GOOD"
                )
            )
        }

        val insights = mutableListOf<CoachInsight>()
        val losses = filtered.filter { it.profit < 0.0 }
        val wins = filtered.filter { it.profit >= 0.0 }
        val avgLoss = if (losses.isNotEmpty()) abs(losses.sumOf { it.profit } / losses.size) else 0.0
        val avgWin = if (wins.isNotEmpty()) wins.sumOf { it.profit } / wins.size else 0.0

        if (avgLoss > avgWin && losses.isNotEmpty() && wins.isNotEmpty()) {
            insights.add(
                CoachInsight(
                    title = "Negative Reward-to-Risk Skew",
                    issue = "Average loss ($${"%.2f".format(avgLoss)}) exceeds average win ($${"%.2f".format(avgWin)}) during ${period.label} trading.",
                    solution = "Enforce minimum 1:2 R:R targets using the Long/Short R:R tool or SMC 1:2.5 entry boxes before entering.",
                    severity = "HIGH"
                )
            )
        }

        val counterTrendLosses = losses.count { it.reason.contains("Counter-trend", ignoreCase = true) }
        if (counterTrendLosses >= 2) {
            insights.add(
                CoachInsight(
                    title = "Fighting Higher-Timeframe 4H Bias",
                    issue = "$counterTrendLosses losing trades were entered against the active 4H directional bias.",
                    solution = "Wait for a confirmed closed-candle CHoCH or BOS aligned with the 4H bias badge on the Chart header.",
                    severity = "HIGH"
                )
            )
        }

        val noSlCount = losses.count { it.reason.contains("No protective Stop Loss", ignoreCase = true) }
        if (noSlCount > 0) {
            insights.add(
                CoachInsight(
                    title = "Unprotected Positions Detected",
                    issue = "$noSlCount closed losses lacked an attached Stop Loss.",
                    solution = "Use the Position Size Calculator in Tools or attach SL immediately when opening trades.",
                    severity = "MEDIUM"
                )
            )
        }

        val bestTf = filtered.groupBy { it.timeframe }
            .maxByOrNull { (_, list) -> list.sumOf { it.profit } }
        if (bestTf != null) {
            val tfPnl = bestTf.value.sumOf { it.profit }
            insights.add(
                CoachInsight(
                    title = "Strongest Timeframe: [${bestTf.key}]",
                    issue = "Your [${bestTf.key}] setups produced $${"%.2f".format(tfPnl)} across ${bestTf.value.size} trades.",
                    solution = "Concentrate execution on [${bestTf.key}] during London-NY overlap and review weaker timeframes.",
                    severity = if (tfPnl >= 0.0) "GOOD" else "MEDIUM"
                )
            )
        }

        return insights
    }
}
