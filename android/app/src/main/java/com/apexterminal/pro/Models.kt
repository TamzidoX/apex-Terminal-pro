package com.apexterminal.pro

enum class AppTab(val label: String) {
    QUOTES("Quotes"),
    CHART("Chart"),
    TRADE("Trade"),
    HISTORY("History"),
    TOOLS("Tools"),
    JOURNAL("Journal")
}

enum class CandleStyle(val label: String) {
    CANDLESTICKS("Candlesticks"),
    HOLLOW("Hollow"),
    HEIKIN_ASHI("Heikin Ashi")
}

enum class DrawingTool(val label: String) {
    NONE("Pointer"),
    CROSSHAIR("Crosshair"),
    MAGNET("Magnet"),
    TRENDLINE("Trendline"),
    HORIZONTAL_LINE("H-Line"),
    FIBONACCI("Fib"),
    ZONE_BOX("Zone"),
    LONG_RR("Long R:R"),
    SHORT_RR("Short R:R")
}

enum class JournalPeriod(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly")
}

enum class JournalSubTab(val label: String) {
    AUTO_LOG("Auto Log"),
    ANALYTICS("Analytics"),
    AI_COACH("AI Coach")
}

data class Candle(
    val time: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double = 0.0
)

data class SymbolQuote(
    val symbol: String,
    val bid: Double,
    val ask: Double,
    val spread: Double,
    val digits: Int = 5,
    val point: Double = 0.00001,
    val time: Long = 0L
)

data class ServerEntry(
    val name: String,
    val company: String = ""
)

data class OpenPosition(
    val ticket: Long,
    val symbol: String,
    val side: String,
    val volume: Double,
    val openPrice: Double,
    val currentPrice: Double,
    val sl: Double,
    val tp: Double,
    val profit: Double,
    val openTime: Long,
    val comment: String = "",
    val timeframe: String = "15m"
)

data class PendingOrder(
    val ticket: Long,
    val symbol: String,
    val side: String,
    val orderType: String,
    val volume: Double,
    val price: Double,
    val sl: Double,
    val tp: Double,
    val time: Long,
    val comment: String = ""
)

data class DealHistory(
    val ticket: Long,
    val symbol: String,
    val side: String,
    val volume: Double,
    val price: Double,
    val profit: Double,
    val time: Long,
    val comment: String = ""
)

data class AccountSummary(
    val balance: Double = 0.0,
    val equity: Double = 0.0,
    val margin: Double = 0.0,
    val freeMargin: Double = 0.0,
    val marginLevel: Double = 0.0,
    val floatingProfit: Double = 0.0,
    val positions: List<OpenPosition> = emptyList(),
    val orders: List<PendingOrder> = emptyList()
)

data class ChartDrawing(
    val id: Long,
    val tool: DrawingTool,
    val startIndex: Int,
    val startPrice: Double,
    val endIndex: Int,
    val endPrice: Double
)

data class ChartIndicatorsConfig(
    val candleStyle: CandleStyle = CandleStyle.CANDLESTICKS,
    val showEma20: Boolean = true,
    val showEma50: Boolean = false,
    val showEma200: Boolean = false,
    val showRsi14: Boolean = false,
    val showGridLines: Boolean = true
)

data class SmcSettings(
    val showStructureAndZones: Boolean = true,
    val showEntryBoxes: Boolean = true,
    val autoTradeEnabled: Boolean = false,
    val autoTradeRiskPercent: Double = 1.0
)

data class SmcStructureMarker(
    val index: Int,
    val price: Double,
    val type: String, // "BOS" or "CHoCH"
    val bullish: Boolean
)

data class SmcZone(
    val startIndex: Int,
    val endIndex: Int,
    val topPrice: Double,
    val bottomPrice: Double,
    val type: String, // "OB" or "FVG"
    val bullish: Boolean,
    val mitigated: Boolean
)

data class SmcLiquidityLevel(
    val startIndex: Int,
    val price: Double,
    val type: String, // "BSL" or "SSL"
    val swept: Boolean
)

data class SmcSignalBox(
    val id: String,
    val barTime: Long,
    val barIndex: Int,
    val timeframe: String,
    val side: String, // "LONG" or "SHORT"
    val entryPrice: Double,
    val slPrice: Double,
    val tpPrice: Double,
    val status: String, // "ACTIVE", "TP HIT", "SL HIT"
    val reason: String
)

data class SmcAnalysisResult(
    val structures: List<SmcStructureMarker> = emptyList(),
    val zones: List<SmcZone> = emptyList(),
    val liquidityLevels: List<SmcLiquidityLevel> = emptyList(),
    val signals: List<SmcSignalBox> = emptyList(),
    val bias: String = "NEUTRAL"
)

data class BacktestTrade(
    val barIndex: Int,
    val barTime: Long,
    val timeframe: String,
    val side: String,
    val entryPrice: Double,
    val slPrice: Double,
    val tpPrice: Double,
    val exitPrice: Double,
    val outcome: String, // "WIN" or "LOSS"
    val rMultiple: Double,
    val pnl: Double,
    val equityAfter: Double,
    val reason: String
)

data class BacktestReport(
    val initialCapital: Double,
    val riskPercent: Double,
    val targetRR: Double,
    val finalEquity: Double,
    val netReturnPct: Double,
    val winRatePct: Double,
    val profitFactor: Double,
    val maxDrawdownPct: Double,
    val totalTrades: Int,
    val equityCurve: List<Double>,
    val trades: List<BacktestTrade>
)

data class JournalEntry(
    val id: String,
    val ticket: Long,
    val symbol: String,
    val timeframe: String,
    val side: String,
    val volume: Double,
    val openTime: Long,
    val closeTime: Long,
    val durationFormatted: String,
    val profit: Double,
    val openPrice: Double,
    val closePrice: Double,
    val reason: String
)

data class CoachInsight(
    val title: String,
    val issue: String,
    val solution: String,
    val severity: String // "HIGH", "MEDIUM", "GOOD"
)

data class JournalAnalyticsSummary(
    val totalTrades: Int,
    val wins: Int,
    val losses: Int,
    val winRatePct: Double,
    val profitFactor: Double,
    val netPnl: Double,
    val dailyHeatmap: List<Pair<String, Double>>
)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(val server: String, val login: String, val url: String) : ConnectionState
    data class Error(val message: String, val errorType: String) : ConnectionState
}

data class SavedAccountDetails(
    val recentServers: List<String> = emptyList(),
    val lastServer: String = "",
    val lastLogin: String = "",
    val lastWsUrl: String = ""
)

data class TerminalUiState(
    val activeTab: AppTab = AppTab.CHART,
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val showConnectDialog: Boolean = false,
    val savedAccount: SavedAccountDetails = SavedAccountDetails(),
    val serverSearchResults: List<ServerEntry> = emptyList(),
    val isSearchingServers: Boolean = false,
    val symbols: List<String> = emptyList(),
    val quotes: Map<String, SymbolQuote> = emptyMap(),
    val quoteSearchQuery: String = "",
    val selectedSymbol: String = "",
    val activeTimeframe: String = "15m",
    val standardTimeframes: List<String> = listOf("1m", "5m", "15m", "30m", "1h", "4h", "1d"),
    val customTimeframes: List<String> = emptyList(),
    val candles: List<Candle> = emptyList(),
    val isLoadingCandles: Boolean = false,
    val chartError: String? = null,
    val htf4hBias: String = "NEUTRAL",
    val visibleCandleCount: Int = 72,
    val scrollOffsetCandles: Int = 0,
    val chartConfig: ChartIndicatorsConfig = ChartIndicatorsConfig(),
    val activeTool: DrawingTool = DrawingTool.NONE,
    val magnetEnabled: Boolean = false,
    val crosshairBarIndex: Int? = null,
    val crosshairPrice: Double? = null,
    val drawings: List<ChartDrawing> = emptyList(),
    val smcSettings: SmcSettings = SmcSettings(),
    val smcAnalysis: SmcAnalysisResult = SmcAnalysisResult(),
    val backtestReport: BacktestReport? = null,
    val quickLot: Double = 0.01,
    val accountSummary: AccountSummary = AccountSummary(),
    val dealHistory: List<DealHistory> = emptyList(),
    val journalEntries: List<JournalEntry> = emptyList(),
    val journalPeriod: JournalPeriod = JournalPeriod.WEEKLY,
    val journalSubTab: JournalSubTab = JournalSubTab.AUTO_LOG,
    val tradeStatusBanner: String? = null
)
