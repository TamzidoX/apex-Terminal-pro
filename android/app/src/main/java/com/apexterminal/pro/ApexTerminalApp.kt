package com.apexterminal.pro

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ApexTerminalApp(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsState()

    var showIndicatorsSheet by remember { mutableStateOf(false) }
    var showSmcSheet by remember { mutableStateOf(false) }
    var showBacktestSheet by remember { mutableStateOf(false) }
    var showCustomTfDialog by remember { mutableStateOf(false) }
    var showNewOrderDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianColors.Background)
            .safeDrawingPadding(),
        containerColor = ObsidianColors.Background,
        topBar = {
            TerminalTopBar(
                state = state,
                onOpenConnect = { viewModel.openConnectDialog(true) },
                onDisconnect = { viewModel.disconnect() }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = ObsidianColors.Surface,
                contentColor = ObsidianColors.TextPrimary
            ) {
                AppTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        AppTab.QUOTES -> Icons.AutoMirrored.Filled.List
                        AppTab.CHART -> Icons.Filled.PlayArrow
                        AppTab.TRADE -> Icons.Filled.Star
                        AppTab.HISTORY -> Icons.Filled.DateRange
                        AppTab.TOOLS -> Icons.Filled.Build
                        AppTab.JOURNAL -> Icons.Filled.Edit
                    }
                    NavigationBarItem(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = tab.label, modifier = Modifier.size(20.dp)) },
                        label = { Text(tab.label, fontSize = 10.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ObsidianColors.Primary,
                            selectedTextColor = ObsidianColors.Primary,
                            unselectedIconColor = ObsidianColors.TextSecondary,
                            unselectedTextColor = ObsidianColors.TextSecondary,
                            indicatorColor = ObsidianColors.Elevated
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                val banner = state.tradeStatusBanner
                if (banner != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianColors.Elevated)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(banner, color = ObsidianColors.TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.clearTradeBanner() }) {
                            Text("Dismiss", fontSize = 11.sp)
                        }
                    }
                }

                when (state.activeTab) {
                    AppTab.QUOTES -> QuotesTab(
                        state = state,
                        onSearchChange = { viewModel.updateQuoteSearch(it) },
                        onSymbolClick = { sym -> viewModel.selectSymbol(sym, switchToChart = true) }
                    )

                    AppTab.CHART -> ChartTab(
                        state = state,
                        viewModel = viewModel,
                        onOpenIndicators = { showIndicatorsSheet = true },
                        onOpenSmc = { showSmcSheet = true },
                        onOpenBacktest = { showBacktestSheet = true },
                        onOpenCustomTf = { showCustomTfDialog = true },
                        onOpenConnect = { viewModel.openConnectDialog(true) }
                    )

                    AppTab.TRADE -> TradeTab(
                        state = state,
                        onClosePosition = { viewModel.closePosition(it) },
                        onCancelOrder = { viewModel.cancelOrder(it) },
                        onOpenNewOrder = { showNewOrderDialog = true }
                    )

                    AppTab.HISTORY -> HistoryTab(
                        deals = state.dealHistory,
                        journalCount = state.journalEntries.size,
                        onOpenJournal = { viewModel.selectTab(AppTab.JOURNAL) }
                    )

                    AppTab.TOOLS -> ToolsTab(
                        state = state,
                        onApplyLotToChart = { lot ->
                            viewModel.setQuickLot(lot)
                            viewModel.selectTab(AppTab.CHART)
                        }
                    )

                    AppTab.JOURNAL -> JournalTab(state = state, viewModel = viewModel)
                }
            }
        }
    }

    if (state.showConnectDialog) {
        TwoStepConnectDialog(
            state = state,
            onDismiss = { viewModel.openConnectDialog(false) },
            onSearchServers = { viewModel.searchServers(it) },
            onConnect = { server, login, password, url ->
                viewModel.connect(server, login, password, url)
            }
        )
    }

    if (showIndicatorsSheet) {
        ChartConfigDialog(
            config = state.chartConfig,
            onUpdate = { viewModel.updateChartConfig(it) },
            onDismiss = { showIndicatorsSheet = false }
        )
    }

    if (showSmcSheet) {
        SmcSettingsDialog(
            settings = state.smcSettings,
            onUpdate = { viewModel.updateSmcSettings(it) },
            onDismiss = { showSmcSheet = false }
        )
    }

    if (showBacktestSheet) {
        BacktestDialog(
            state = state,
            onRunBacktest = { cap, risk, rr -> viewModel.runHistoricalBacktest(cap, risk, rr) },
            onJumpToBar = { barIndex ->
                viewModel.jumpChartToBar(barIndex)
                showBacktestSheet = false
            },
            onDismiss = { showBacktestSheet = false }
        )
    }

    if (showCustomTfDialog) {
        CustomTimeframeDialog(
            onAdd = { tf ->
                val added = viewModel.addCustomTimeframe(tf)
                if (added) showCustomTfDialog = false
                added
            },
            onDismiss = { showCustomTfDialog = false }
        )
    }

    if (showNewOrderDialog) {
        NewOrderDialog(
            state = state,
            onSubmit = { sym, side, orderType, vol, price, sl, tp ->
                viewModel.submitCustomOrder(sym, side, orderType, vol, price, sl, tp)
                showNewOrderDialog = false
            },
            onDismiss = { showNewOrderDialog = false }
        )
    }
}

@Composable
private fun TerminalTopBar(
    state: TerminalUiState,
    onOpenConnect: () -> Unit,
    onDisconnect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianColors.Surface)
            .border(1.dp, ObsidianColors.Border)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                "APEX TERMINAL PRO",
                color = ObsidianColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                letterSpacing = 0.8.sp
            )
            when (val conn = state.connectionState) {
                is ConnectionState.Connected -> {
                    Text(
                        "${conn.server} • #${conn.login} • Eq: $${"%.2f".format(state.accountSummary.equity)}",
                        style = TabularNumberStyle.copy(color = ObsidianColors.WinBuy, fontSize = 11.sp)
                    )
                }
                is ConnectionState.Connecting -> {
                    Text("Connecting to MT5 WebTerminal...", color = ObsidianColors.Primary, fontSize = 11.sp)
                }
                is ConnectionState.Error -> {
                    Text(
                        "${conn.errorType.uppercase()}: ${conn.message}",
                        color = ObsidianColors.LossSell,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
                ConnectionState.Disconnected -> {
                    Text("Disconnected — No live MT5 session", color = ObsidianColors.TextSecondary, fontSize = 11.sp)
                }
            }
        }

        if (state.connectionState is ConnectionState.Connected) {
            OutlinedButton(
                onClick = onDisconnect,
                shape = RoundedCornerShape(6.dp)
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Disconnect", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Disconnect", fontSize = 11.sp)
            }
        } else {
            Button(
                onClick = onOpenConnect,
                colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.Primary),
                shape = RoundedCornerShape(6.dp)
            ) {
                Icon(Icons.Filled.Check, contentDescription = "Connect", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Connect MT5", fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun TwoStepConnectDialog(
    state: TerminalUiState,
    onDismiss: () -> Unit,
    onSearchServers: (String) -> Unit,
    onConnect: (String, String, String, String) -> Unit
) {
    var step by remember { mutableStateOf(1) }
    var serverQuery by remember { mutableStateOf(state.savedAccount.lastServer) }
    var selectedServer by remember { mutableStateOf(state.savedAccount.lastServer) }
    var loginId by remember { mutableStateOf(state.savedAccount.lastLogin) }
    var password by remember { mutableStateOf("") } // Session-only, never stored
    var wsUrl by remember { mutableStateOf(state.savedAccount.lastWsUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianColors.Surface,
        title = {
            Text(
                if (step == 1) "Connect MT5 (Step 1/2): Broker Server"
                else "Connect MT5 (Step 2/2): Account Credentials",
                color = ObsidianColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.connectionState is ConnectionState.Error) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianColors.LossSell.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                            .border(1.dp, ObsidianColors.LossSell, RoundedCornerShape(6.dp))
                            .padding(8.dp)
                    ) {
                        Text(
                            "${state.connectionState.errorType.uppercase()}: ${state.connectionState.message}",
                            color = ObsidianColors.LossSell,
                            fontSize = 12.sp
                        )
                    }
                }

                if (step == 1) {
                    OutlinedTextField(
                        value = serverQuery,
                        onValueChange = {
                            serverQuery = it
                            selectedServer = it
                            onSearchServers(it)
                        },
                        label = { Text("Search or Enter Broker Server") },
                        trailingIcon = {
                            if (state.isSearchingServers) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Search, contentDescription = null)
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (state.savedAccount.recentServers.isNotEmpty()) {
                        Text("Recent Servers", color = ObsidianColors.TextSecondary, fontSize = 11.sp)
                        state.savedAccount.recentServers.forEach { srv ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ObsidianColors.Elevated, RoundedCornerShape(6.dp))
                                    .clickable {
                                        selectedServer = srv
                                        serverQuery = srv
                                        step = 2
                                    }
                                    .padding(10.dp)
                            ) {
                                Text(srv, color = ObsidianColors.TextPrimary, fontSize = 13.sp)
                            }
                        }
                    }

                    if (state.serverSearchResults.isNotEmpty()) {
                        Text("Broker Matches", color = ObsidianColors.TextSecondary, fontSize = 11.sp)
                        state.serverSearchResults.take(8).forEach { srv ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ObsidianColors.Elevated, RoundedCornerShape(6.dp))
                                    .clickable {
                                        selectedServer = srv.name
                                        serverQuery = srv.name
                                        step = 2
                                    }
                                    .padding(10.dp)
                            ) {
                                Text(srv.name, color = ObsidianColors.TextPrimary, fontSize = 13.sp)
                                if (srv.company.isNotEmpty()) {
                                    Text(srv.company, color = ObsidianColors.TextSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        "Server: ${selectedServer.ifBlank { "(Custom WebTerminal URL)" }}",
                        color = ObsidianColors.Primary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = loginId,
                        onValueChange = { loginId = it },
                        label = { Text("Account Login ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password (Session-only, never stored)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = wsUrl,
                        onValueChange = { wsUrl = it },
                        label = { Text("Optional WebTerminal URL (wss://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (step == 1) {
                Button(
                    onClick = { step = 2 },
                    enabled = selectedServer.isNotBlank() || serverQuery.isNotBlank()
                ) {
                    Text("Next")
                }
            } else {
                Button(
                    onClick = {
                        onConnect(selectedServer.ifBlank { serverQuery }, loginId, password, wsUrl)
                    },
                    enabled = state.connectionState !is ConnectionState.Connecting
                ) {
                    Text(if (state.connectionState is ConnectionState.Connecting) "Connecting..." else "Login")
                }
            }
        },
        dismissButton = {
            if (step == 2) {
                TextButton(onClick = { step = 1 }) { Text("Back") }
            } else {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
private fun QuotesTab(
    state: TerminalUiState,
    onSearchChange: (String) -> Unit,
    onSymbolClick: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianColors.Background)
            .padding(12.dp)
    ) {
        OutlinedTextField(
            value = state.quoteSearchQuery,
            onValueChange = onSearchChange,
            label = { Text("Search broker symbols...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))

        if (state.connectionState !is ConnectionState.Connected) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Connect to an MT5 broker to stream real-time Bid, Ask, and Spread quotes.",
                    color = ObsidianColors.TextSecondary,
                    fontSize = 13.sp
                )
            }
            return
        }

        val filtered = remember(state.symbols, state.quotes, state.quoteSearchQuery) {
            val all = (state.symbols + state.quotes.keys).distinct()
            val q = state.quoteSearchQuery.trim()
            if (q.isEmpty()) all else all.filter { it.contains(q, ignoreCase = true) }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filtered, key = { it }) { sym ->
                val quote = state.quotes[sym]
                val digits = quote?.digits ?: 5
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianColors.Surface, RoundedCornerShape(8.dp))
                        .border(1.dp, ObsidianColors.Border, RoundedCornerShape(8.dp))
                        .clickable { onSymbolClick(sym) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(sym, color = ObsidianColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Spread: ${quote?.let { "%.1f".format(it.spread) } ?: "--"}",
                            color = ObsidianColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text("BID", color = ObsidianColors.TextSecondary, fontSize = 10.sp)
                            Text(
                                quote?.takeIf { it.bid > 0 }?.let { SmcEngine.formatPrice(it.bid, digits) } ?: "--",
                                style = TabularNumberStyle.copy(color = ObsidianColors.LossSell, fontSize = 13.sp)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("ASK", color = ObsidianColors.TextSecondary, fontSize = 10.sp)
                            Text(
                                quote?.takeIf { it.ask > 0 }?.let { SmcEngine.formatPrice(it.ask, digits) } ?: "--",
                                style = TabularNumberStyle.copy(color = ObsidianColors.WinBuy, fontSize = 13.sp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartTab(
    state: TerminalUiState,
    viewModel: MainViewModel,
    onOpenIndicators: () -> Unit,
    onOpenSmc: () -> Unit,
    onOpenBacktest: () -> Unit,
    onOpenCustomTf: () -> Unit,
    onOpenConnect: () -> Unit
) {
    val quote = state.quotes[state.selectedSymbol]
    val digits = quote?.digits ?: 5

    Column(modifier = Modifier.fillMaxSize().background(ObsidianColors.Background)) {
        // 1. Symbol + 4H Bias + Indicators / SMC / Backtest Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianColors.Surface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    state.selectedSymbol.ifBlank { "No Symbol" },
                    color = ObsidianColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Box(
                    modifier = Modifier
                        .background(
                            when (state.htf4hBias) {
                                "BULLISH" -> ObsidianColors.WinBuy.copy(alpha = 0.22f)
                                "BEARISH" -> ObsidianColors.LossSell.copy(alpha = 0.22f)
                                else -> ObsidianColors.Elevated
                            },
                            RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        "4H:${state.htf4hBias}",
                        color = when (state.htf4hBias) {
                            "BULLISH" -> ObsidianColors.WinBuy
                            "BEARISH" -> ObsidianColors.LossSell
                            else -> ObsidianColors.TextSecondary
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ToolbarActionChip("Indicators", Icons.Filled.Settings, onOpenIndicators)
                ToolbarActionChip("SMC", Icons.Filled.Info, onOpenSmc, accent = ObsidianColors.SmcPurple)
                ToolbarActionChip("Backtest", Icons.Filled.PlayArrow, onOpenBacktest, accent = ObsidianColors.Primary)
            }
        }

        // 2. Timeframes + Custom + TF Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianColors.Surface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            (state.standardTimeframes + state.customTimeframes).forEach { tf ->
                val selected = state.activeTimeframe == tf
                Box(
                    modifier = Modifier
                        .background(
                            if (selected) ObsidianColors.Primary else ObsidianColors.Elevated,
                            RoundedCornerShape(4.dp)
                        )
                        .clickable { viewModel.selectTimeframe(tf) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        tf,
                        color = if (selected) Color.White else ObsidianColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Box(
                modifier = Modifier
                    .background(ObsidianColors.SmcPurple.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                    .border(1.dp, ObsidianColors.SmcPurple, RoundedCornerShape(4.dp))
                    .clickable(onClick = onOpenCustomTf)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("+ TF", color = ObsidianColors.SmcPurple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 3. Chart Area + Left Interactive Drawing Tools Rail
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.connectionState !is ConnectionState.Connected) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Connect your MT5 account to stream live prices & charts.",
                        color = ObsidianColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onOpenConnect,
                        colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.Primary)
                    ) {
                        Text("Connect MT5 Server")
                    }
                }
            } else {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Drawing Tools Rail
                    Column(
                        modifier = Modifier
                            .width(56.dp)
                            .fillMaxHeight()
                            .background(ObsidianColors.Surface)
                            .border(1.dp, ObsidianColors.Border)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 4.dp, horizontal = 3.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val railTools = listOf(
                            DrawingTool.CROSSHAIR to "Cross",
                            DrawingTool.MAGNET to "Mag",
                            DrawingTool.TRENDLINE to "Trend",
                            DrawingTool.HORIZONTAL_LINE to "HLine",
                            DrawingTool.FIBONACCI to "Fib",
                            DrawingTool.ZONE_BOX to "Zone",
                            DrawingTool.LONG_RR to "L-RR",
                            DrawingTool.SHORT_RR to "S-RR"
                        )
                        railTools.forEach { (tool, shortName) ->
                            val active = if (tool == DrawingTool.MAGNET) state.magnetEnabled else state.activeTool == tool
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (active) ObsidianColors.Primary else ObsidianColors.Elevated,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .clickable { viewModel.selectDrawingTool(tool) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    shortName,
                                    color = if (active) Color.White else ObsidianColors.TextSecondary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianColors.Elevated, RoundedCornerShape(4.dp))
                                .clickable { viewModel.undoDrawing() }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Undo", color = ObsidianColors.TextSecondary, fontSize = 9.sp)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianColors.LossSell.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                                .clickable { viewModel.clearDrawings() }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Clear", color = ObsidianColors.LossSell, fontSize = 9.sp)
                        }
                    }

                    // Main Native Compose Canvas Chart
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        ApexTerminalChart(
                            candles = state.candles,
                            quote = quote,
                            timeframe = state.activeTimeframe,
                            visibleCount = state.visibleCandleCount,
                            scrollOffset = state.scrollOffsetCandles,
                            config = state.chartConfig,
                            activeTool = state.activeTool,
                            magnetEnabled = state.magnetEnabled,
                            crosshairIndex = state.crosshairBarIndex,
                            crosshairPrice = state.crosshairPrice,
                            drawings = state.drawings,
                            smcSettings = state.smcSettings,
                            smcAnalysis = state.smcAnalysis,
                            onViewportChange = { vis, off -> viewModel.updateChartViewport(vis, off) },
                            onCrosshairMove = { idx, p -> viewModel.updateCrosshair(idx, p) },
                            onAddDrawing = { viewModel.addDrawing(it) },
                            modifier = Modifier.fillMaxSize()
                        )

                        if (state.isLoadingCandles) {
                            CircularProgressIndicator(
                                modifier = Modifier.align(Alignment.Center),
                                color = ObsidianColors.Primary
                            )
                        }
                        val chartErr = state.chartError
                        if (chartErr != null) {
                            Text(
                                chartErr,
                                color = ObsidianColors.LossSell,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(8.dp)
                                    .background(ObsidianColors.Surface, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // 4. Bottom Quick Execution Dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianColors.Surface)
                .border(1.dp, ObsidianColors.Border)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Lot:", color = ObsidianColors.TextSecondary, fontSize = 11.sp)
                listOf(0.01, 0.05, 0.10, 0.20, 0.50).forEach { lot ->
                    val selected = state.quickLot == lot
                    Box(
                        modifier = Modifier
                            .background(
                                if (selected) ObsidianColors.Primary else ObsidianColors.Elevated,
                                RoundedCornerShape(4.dp)
                            )
                            .clickable { viewModel.setQuickLot(lot) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "%.2f".format(lot),
                            style = TabularNumberStyle.copy(
                                color = if (selected) Color.White else ObsidianColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val connected = state.connectionState is ConnectionState.Connected && state.selectedSymbol.isNotEmpty()
                Button(
                    onClick = { viewModel.submitMarketTrade(state.selectedSymbol, "sell", state.quickLot) },
                    enabled = connected,
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.LossSell),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "SELL ${quote?.takeIf { it.bid > 0 }?.let { SmcEngine.formatPrice(it.bid, digits) } ?: "--"}",
                        style = TabularNumberStyle.copy(color = Color.White, fontWeight = FontWeight.Bold)
                    )
                }
                Button(
                    onClick = { viewModel.submitMarketTrade(state.selectedSymbol, "buy", state.quickLot) },
                    enabled = connected,
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.WinBuy),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "BUY ${quote?.takeIf { it.ask > 0 }?.let { SmcEngine.formatPrice(it.ask, digits) } ?: "--"}",
                        style = TabularNumberStyle.copy(color = Color.White, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolbarActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    accent: Color = ObsidianColors.TextPrimary
) {
    Row(
        modifier = Modifier
            .background(ObsidianColors.Elevated, RoundedCornerShape(5.dp))
            .border(1.dp, ObsidianColors.Border, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(13.dp))
        Text(label, color = accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TradeTab(
    state: TerminalUiState,
    onClosePosition: (Long) -> Unit,
    onCancelOrder: (Long) -> Unit,
    onOpenNewOrder: () -> Unit
) {
    val acc = state.accountSummary
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianColors.Background)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Account & Positions", color = ObsidianColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Button(
                onClick = onOpenNewOrder,
                enabled = state.connectionState is ConnectionState.Connected,
                colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.Primary)
            ) {
                Text("New Order", fontSize = 12.sp)
            }
        }

        // Account Summary Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianColors.Surface, RoundedCornerShape(10.dp))
                .border(1.dp, ObsidianColors.Border, RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AccountRow("Balance", "$${"%.2f".format(acc.balance)}")
            AccountRow("Equity", "$${"%.2f".format(acc.equity)}")
            AccountRow("Margin", "$${"%.2f".format(acc.margin)}")
            AccountRow("Free Margin", "$${"%.2f".format(acc.freeMargin)}")
            AccountRow("Margin Level", "${"%.1f".format(acc.marginLevel)}%")
            AccountRow(
                "Floating P/L",
                "${if (acc.floatingProfit >= 0) "+" else ""}${"%.2f".format(acc.floatingProfit)}",
                color = if (acc.floatingProfit >= 0) ObsidianColors.WinBuy else ObsidianColors.LossSell
            )
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (acc.positions.isNotEmpty()) {
                item {
                    Text("Open Positions (${acc.positions.size})", color = ObsidianColors.TextSecondary, fontSize = 12.sp)
                }
                items(acc.positions, key = { it.ticket }) { pos ->
                    val isWin = pos.profit >= 0.0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianColors.Surface, RoundedCornerShape(8.dp))
                            .border(1.dp, ObsidianColors.Border, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                "${pos.symbol} [${pos.timeframe}] • ${pos.side} ${pos.volume}",
                                color = ObsidianColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                "Open ${pos.openPrice} -> ${pos.currentPrice}",
                                style = TabularNumberStyle.copy(color = ObsidianColors.TextSecondary, fontSize = 11.sp)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "${if (isWin) "+" else ""}${"%.2f".format(pos.profit)}",
                                style = TabularNumberStyle.copy(
                                    color = if (isWin) ObsidianColors.WinBuy else ObsidianColors.LossSell,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            OutlinedButton(onClick = { onClosePosition(pos.ticket) }) {
                                Text("Close", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            if (acc.orders.isNotEmpty()) {
                item {
                    Text("Pending Orders (${acc.orders.size})", color = ObsidianColors.TextSecondary, fontSize = 12.sp)
                }
                items(acc.orders, key = { it.ticket }) { ord ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianColors.Surface, RoundedCornerShape(8.dp))
                            .border(1.dp, ObsidianColors.Border, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                "${ord.symbol} • ${ord.orderType} ${ord.side} ${ord.volume}",
                                color = ObsidianColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text("Price: ${ord.price} | SL: ${ord.sl} | TP: ${ord.tp}", color = ObsidianColors.TextSecondary, fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = { onCancelOrder(ord.ticket) }) {
                            Text("Cancel", fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountRow(label: String, value: String, color: Color = ObsidianColors.TextPrimary) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = ObsidianColors.TextSecondary, fontSize = 12.sp)
        Text(value, style = TabularNumberStyle.copy(color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun ChartConfigDialog(
    config: ChartIndicatorsConfig,
    onUpdate: ((ChartIndicatorsConfig) -> ChartIndicatorsConfig) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianColors.Surface,
        title = { Text("Chart Configuration & Indicators", color = ObsidianColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Candle Style", color = ObsidianColors.TextSecondary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CandleStyle.entries.forEach { style ->
                        val active = config.candleStyle == style
                        Box(
                            modifier = Modifier
                                .background(
                                    if (active) ObsidianColors.Primary else ObsidianColors.Elevated,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { onUpdate { it.copy(candleStyle = style) } }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(style.label, color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
                HorizontalDivider(color = ObsidianColors.Border)
                CheckRow("EMA 20", config.showEma20) { v -> onUpdate { it.copy(showEma20 = v) } }
                CheckRow("EMA 50", config.showEma50) { v -> onUpdate { it.copy(showEma50 = v) } }
                CheckRow("EMA 200", config.showEma200) { v -> onUpdate { it.copy(showEma200 = v) } }
                CheckRow("RSI (14) Sub-Pane", config.showRsi14) { v -> onUpdate { it.copy(showRsi14 = v) } }
                CheckRow("Grid Lines", config.showGridLines) { v -> onUpdate { it.copy(showGridLines = v) } }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = ObsidianColors.TextPrimary, fontSize = 13.sp)
        Checkbox(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SmcSettingsDialog(
    settings: SmcSettings,
    onUpdate: ((SmcSettings) -> SmcSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var riskText by remember(settings.autoTradeRiskPercent) {
        mutableStateOf("%.1f".format(settings.autoTradeRiskPercent))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianColors.Surface,
        title = { Text("SMC Analyzer & Auto-Trade", color = ObsidianColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Evaluates strictly on closed candles (0 .. size-2) so signals never repaint.",
                    color = ObsidianColors.TextSecondary,
                    fontSize = 11.sp
                )
                SwitchRow("SMC Structure & Zones (BOS/CHoCH/OB/FVG/Liq)", settings.showStructureAndZones) { v ->
                    onUpdate { it.copy(showStructureAndZones = v) }
                }
                SwitchRow("SMC Entry Signal Boxes (1:2.5 R:R)", settings.showEntryBoxes) { v ->
                    onUpdate { it.copy(showEntryBoxes = v) }
                }
                SwitchRow("Auto-Trade Execution (Dynamic Risk Lot)", settings.autoTradeEnabled) { v ->
                    onUpdate { it.copy(autoTradeEnabled = v) }
                }
                if (settings.autoTradeEnabled) {
                    OutlinedTextField(
                        value = riskText,
                        onValueChange = { txt ->
                            riskText = txt
                            txt.toDoubleOrNull()?.let { parsed ->
                                onUpdate { it.copy(autoTradeRiskPercent = parsed.coerceIn(0.1, 10.0)) }
                            }
                        },
                        label = { Text("Auto-Trade Risk % per Signal") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = ObsidianColors.TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun BacktestDialog(
    state: TerminalUiState,
    onRunBacktest: (Double, Double, Double) -> Unit,
    onJumpToBar: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var capitalStr by remember { mutableStateOf("10000") }
    var riskStr by remember { mutableStateOf("1.0") }
    var selectedRr by remember { mutableDoubleStateOf(2.5) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianColors.Surface,
        title = {
            Text(
                "SMC Backtest: ${state.selectedSymbol} [${state.activeTimeframe}]",
                color = ObsidianColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = capitalStr,
                        onValueChange = { capitalStr = it },
                        label = { Text("Capital ($)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = riskStr,
                        onValueChange = { riskStr = it },
                        label = { Text("Risk (%)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                Text("Target R:R", color = ObsidianColors.TextSecondary, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1.5, 2.0, 2.5, 3.0).forEach { rr ->
                        val active = selectedRr == rr
                        Box(
                            modifier = Modifier
                                .background(
                                    if (active) ObsidianColors.Primary else ObsidianColors.Elevated,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { selectedRr = rr }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("1:$rr", color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
                Button(
                    onClick = {
                        onRunBacktest(
                            capitalStr.toDoubleOrNull() ?: 10000.0,
                            riskStr.toDoubleOrNull() ?: 1.0,
                            selectedRr
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.SmcPurple)
                ) {
                    Text("Run Non-Repainting Backtest (${state.candles.size} bars)")
                }

                val report = state.backtestReport
                if (report != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MetricCard(
                            "Net Return",
                            "${"%.1f".format(report.netReturnPct)}%",
                            if (report.netReturnPct >= 0) ObsidianColors.WinBuy else ObsidianColors.LossSell,
                            Modifier.weight(1f)
                        )
                        MetricCard(
                            "Win Rate",
                            "${"%.1f".format(report.winRatePct)}%",
                            ObsidianColors.Primary,
                            Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MetricCard("Profit Factor", "${"%.2f".format(report.profitFactor)}", ObsidianColors.WinBuy, Modifier.weight(1f))
                        MetricCard("Max DD", "${"%.1f".format(report.maxDrawdownPct)}%", ObsidianColors.LossSell, Modifier.weight(1f))
                    }
                    Text(
                        "Final Equity: $${"%.2f".format(report.finalEquity)} (${report.totalTrades} closed trades)",
                        style = TabularNumberStyle.copy(color = ObsidianColors.TextPrimary, fontSize = 12.sp)
                    )
                    EquityCurveCanvas(
                        equityCurve = report.equityCurve,
                        modifier = Modifier.fillMaxWidth().height(90.dp)
                    )
                    report.trades.take(25).forEach { tr ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianColors.Elevated, RoundedCornerShape(6.dp))
                                .clickable { onJumpToBar(tr.barIndex) }
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${tr.side} [${tr.timeframe}] • Bar #${tr.barIndex}",
                                color = ObsidianColors.TextPrimary,
                                fontSize = 11.sp
                            )
                            Text(
                                "${tr.outcome} (${if (tr.pnl >= 0) "+" else ""}${"%.2f".format(tr.pnl)})",
                                style = TabularNumberStyle.copy(
                                    color = if (tr.outcome == "WIN") ObsidianColors.WinBuy else ObsidianColors.LossSell,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun CustomTimeframeDialog(
    onAdd: (String) -> Boolean,
    onDismiss: () -> Unit
) {
    var tfInput by remember { mutableStateOf("2m") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianColors.Surface,
        title = { Text("Add Custom Timeframe", color = ObsidianColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Examples: 2m, 3m, 7m, 10m, 45m, 2h, 6h", color = ObsidianColors.TextSecondary, fontSize = 12.sp)
                OutlinedTextField(
                    value = tfInput,
                    onValueChange = {
                        tfInput = it
                        errorMsg = null
                    },
                    label = { Text("Interval") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = ObsidianColors.LossSell, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!onAdd(tfInput)) {
                        errorMsg = "Invalid format. Use e.g. 2m, 10m, 2h, 6h."
                    }
                }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun NewOrderDialog(
    state: TerminalUiState,
    onSubmit: (String, String, String, Double, Double, Double, Double) -> Unit,
    onDismiss: () -> Unit
) {
    var side by remember { mutableStateOf("buy") }
    var orderType by remember { mutableStateOf("market") }
    var volumeStr by remember { mutableStateOf("%.2f".format(state.quickLot)) }
    var priceStr by remember {
        mutableStateOf(state.quotes[state.selectedSymbol]?.ask?.takeIf { it > 0 }?.toString() ?: "0.0")
    }
    var slStr by remember { mutableStateOf("0.0") }
    var tpStr by remember { mutableStateOf("0.0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianColors.Surface,
        title = { Text("New Order: ${state.selectedSymbol}", color = ObsidianColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("buy", "sell").forEach { s ->
                        val active = side == s
                        Button(
                            onClick = { side = s },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (active) {
                                    if (s == "buy") ObsidianColors.WinBuy else ObsidianColors.LossSell
                                } else ObsidianColors.Elevated
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(s.uppercase())
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("market", "limit", "stop").forEach { t ->
                        val active = orderType == t
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (active) ObsidianColors.Primary else ObsidianColors.Elevated,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { orderType = t }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(t.uppercase(), color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
                OutlinedTextField(
                    value = volumeStr,
                    onValueChange = { volumeStr = it },
                    label = { Text("Volume (Lots)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (orderType != "market") {
                    OutlinedTextField(
                        value = priceStr,
                        onValueChange = { priceStr = it },
                        label = { Text("Trigger Price") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = slStr,
                        onValueChange = { slStr = it },
                        label = { Text("Stop Loss") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tpStr,
                        onValueChange = { tpStr = it },
                        label = { Text("Take Profit") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        state.selectedSymbol,
                        side,
                        orderType,
                        volumeStr.toDoubleOrNull() ?: 0.01,
                        priceStr.toDoubleOrNull() ?: 0.0,
                        slStr.toDoubleOrNull() ?: 0.0,
                        tpStr.toDoubleOrNull() ?: 0.0
                    )
                }
            ) {
                Text("Submit Order")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
