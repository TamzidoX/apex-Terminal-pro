package com.apexterminal.pro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow

@Composable
fun HistoryTab(
    deals: List<DealHistory>,
    journalCount: Int,
    onOpenJournal: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianColors.Background)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Deal History",
                color = ObsidianColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Button(
                onClick = onOpenJournal,
                colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.SmcPurple),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Journal ($journalCount)", fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (deals.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No MT5 deal history available. Connect to a live account to sync closed deals.",
                    color = ObsidianColors.TextSecondary,
                    fontSize = 13.sp
                )
            }
        } else {
            val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(deals, key = { "${it.ticket}_${it.time}" }) { d ->
                    val isWin = d.profit >= 0.0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianColors.Surface, RoundedCornerShape(8.dp))
                            .border(1.dp, ObsidianColors.Border, RoundedCornerShape(8.dp))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                "${d.symbol} • ${d.side} ${d.volume}",
                                color = ObsidianColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(
                                "${fmt.format(Date(d.time * 1000L))} • #${d.ticket}",
                                color = ObsidianColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            "${if (isWin) "+" else ""}${"%.2f".format(d.profit)}",
                            style = TabularNumberStyle.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isWin) ObsidianColors.WinBuy else ObsidianColors.LossSell
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun JournalTab(
    state: TerminalUiState,
    viewModel: MainViewModel
) {
    var selectedEntry by remember { mutableStateOf<JournalEntry?>(null) }
    val filteredEntries = remember(state.journalEntries, state.journalPeriod) {
        viewModel.filterJournalByPeriod(state.journalEntries, state.journalPeriod)
    }
    val analytics = remember(state.journalEntries, state.journalPeriod) {
        viewModel.computeJournalAnalytics(state.journalEntries, state.journalPeriod)
    }
    val insights = remember(state.journalEntries, state.journalPeriod) {
        viewModel.generateCoachInsights(state.journalEntries, state.journalPeriod)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianColors.Background)
            .padding(12.dp)
    ) {
        Text(
            "Automated Trading Journal",
            color = ObsidianColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))

        // Sub-tab selector: Auto Log | Analytics | AI Coach
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            JournalSubTab.entries.forEach { sub ->
                val active = state.journalSubTab == sub
                Box(
                    modifier = Modifier
                        .background(
                            if (active) ObsidianColors.Primary else ObsidianColors.Elevated,
                            RoundedCornerShape(6.dp)
                        )
                        .border(1.dp, ObsidianColors.Border, RoundedCornerShape(6.dp))
                        .clickable { viewModel.setJournalSubTab(sub) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        sub.label,
                        color = if (active) Color.White else ObsidianColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Period selector: Daily | Weekly | Monthly | Yearly
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            JournalPeriod.entries.forEach { period ->
                val active = state.journalPeriod == period
                Box(
                    modifier = Modifier
                        .background(
                            if (active) ObsidianColors.SmcPurple else ObsidianColors.Surface,
                            RoundedCornerShape(6.dp)
                        )
                        .border(1.dp, ObsidianColors.Border, RoundedCornerShape(6.dp))
                        .clickable { viewModel.setJournalPeriod(period) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        period.label,
                        color = if (active) Color.White else ObsidianColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        when (state.journalSubTab) {
            JournalSubTab.AUTO_LOG -> {
                if (filteredEntries.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No closed trades logged for ${state.journalPeriod.label}. Open positions are recorded automatically when closed.",
                            color = ObsidianColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredEntries, key = { it.id }) { entry ->
                            val isWin = entry.profit >= 0.0
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ObsidianColors.Surface, RoundedCornerShape(8.dp))
                                    .border(1.dp, ObsidianColors.Border, RoundedCornerShape(8.dp))
                                    .clickable { selectedEntry = entry }
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${entry.symbol} [${entry.timeframe}] • ${entry.side} ${entry.volume}",
                                        color = ObsidianColors.TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        "${if (isWin) "+" else ""}${"%.2f".format(entry.profit)}",
                                        style = TabularNumberStyle.copy(
                                            color = if (isWin) ObsidianColors.WinBuy else ObsidianColors.LossSell,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Duration: ${entry.durationFormatted}",
                                    color = ObsidianColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                                Text(
                                    entry.reason,
                                    color = ObsidianColors.TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }

            JournalSubTab.ANALYTICS -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricCard(
                            label = "Win Rate",
                            value = "${"%.1f".format(analytics.winRatePct)}%",
                            valueColor = ObsidianColors.WinBuy,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = "Profit Factor",
                            value = "${"%.2f".format(analytics.profitFactor)}",
                            valueColor = ObsidianColors.Primary,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = "Net P&L",
                            value = "${if (analytics.netPnl >= 0) "+" else ""}${"%.2f".format(analytics.netPnl)}",
                            valueColor = if (analytics.netPnl >= 0) ObsidianColors.WinBuy else ObsidianColors.LossSell,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianColors.Surface, RoundedCornerShape(8.dp))
                            .border(1.dp, ObsidianColors.Border, RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            "Daily Profit Heatmap (${state.journalPeriod.label})",
                            color = ObsidianColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        if (analytics.dailyHeatmap.isEmpty()) {
                            Text("No closed trade days in range.", color = ObsidianColors.TextSecondary, fontSize = 12.sp)
                        } else {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                analytics.dailyHeatmap.forEach { (day, pnl) ->
                                    val cellColor = when {
                                        pnl > 0 -> ObsidianColors.WinBuy.copy(alpha = 0.25f)
                                        pnl < 0 -> ObsidianColors.LossSell.copy(alpha = 0.25f)
                                        else -> ObsidianColors.Elevated
                                    }
                                    Column(
                                        modifier = Modifier
                                            .background(cellColor, RoundedCornerShape(6.dp))
                                            .border(1.dp, ObsidianColors.Border, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(day, color = ObsidianColors.TextSecondary, fontSize = 10.sp)
                                        Text(
                                            "${if (pnl >= 0) "+" else ""}${"%.1f".format(pnl)}",
                                            style = TabularNumberStyle.copy(
                                                color = if (pnl >= 0) ObsidianColors.WinBuy else ObsidianColors.LossSell,
                                                fontSize = 11.sp
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            JournalSubTab.AI_COACH -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(insights) { item ->
                        val accent = when (item.severity) {
                            "HIGH" -> ObsidianColors.LossSell
                            "MEDIUM" -> ObsidianColors.WarningAmber
                            else -> ObsidianColors.WinBuy
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianColors.Surface, RoundedCornerShape(8.dp))
                                .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .padding(12.dp)
                        ) {
                            Text(item.title, color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Spacer(Modifier.height(4.dp))
                            Text("Issue: ${item.issue}", color = ObsidianColors.TextPrimary, fontSize = 12.sp)
                            Spacer(Modifier.height(4.dp))
                            Text("Action: ${item.solution}", color = ObsidianColors.TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    val detail = selectedEntry
    if (detail != null) {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        AlertDialog(
            onDismissRequest = { selectedEntry = null },
            containerColor = ObsidianColors.Surface,
            title = {
                Text("${detail.symbol} [${detail.timeframe}] #${detail.ticket}", color = ObsidianColors.TextPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Side: ${detail.side} • Lot: ${detail.volume}", color = ObsidianColors.TextPrimary, fontSize = 13.sp)
                    Text("Open: ${fmt.format(Date(detail.openTime * 1000L))}", color = ObsidianColors.TextSecondary, fontSize = 12.sp)
                    Text("Close: ${fmt.format(Date(detail.closeTime * 1000L))}", color = ObsidianColors.TextSecondary, fontSize = 12.sp)
                    Text("Duration: ${detail.durationFormatted}", color = ObsidianColors.TextPrimary, fontSize = 12.sp)
                    Text(
                        "P&L: ${if (detail.profit >= 0) "+" else ""}${"%.2f".format(detail.profit)}",
                        color = if (detail.profit >= 0) ObsidianColors.WinBuy else ObsidianColors.LossSell,
                        fontWeight = FontWeight.Bold
                    )
                    HorizontalDivider(color = ObsidianColors.Border)
                    Text(detail.reason, color = ObsidianColors.TextPrimary, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedEntry = null }) { Text("Close") }
            }
        )
    }
}

@Composable
fun ToolsTab(
    state: TerminalUiState,
    onApplyLotToChart: (Double) -> Unit
) {
    val activeQuote = state.quotes[state.selectedSymbol]

    // Position Size state
    var accountBalanceStr by remember(state.accountSummary.balance) {
        mutableStateOf(
            if (state.accountSummary.balance > 0) "%.2f".format(state.accountSummary.balance) else "10000"
        )
    }
    var riskPctStr by remember { mutableStateOf("1.0") }
    var slPipsStr by remember { mutableStateOf("20") }
    var pipValueStr by remember { mutableStateOf("10.0") }

    // R:R & Breakeven state
    var entryPriceStr by remember { mutableStateOf(activeQuote?.bid?.let { "%.5f".format(it) } ?: "1.08500") }
    var stopLossStr by remember { mutableStateOf(activeQuote?.bid?.let { "%.5f".format(it - 0.0020) } ?: "1.08300") }
    var takeProfitStr by remember { mutableStateOf(activeQuote?.bid?.let { "%.5f".format(it + 0.0050) } ?: "1.09000") }

    // Compounding & Drawdown state
    var compStartStr by remember { mutableStateOf("1000") }
    var compMonthlyGainStr by remember { mutableStateOf("8") }
    var drawdownSlider by remember { mutableFloatStateOf(20f) }

    // Margin & Leverage state
    var marginLotStr by remember { mutableStateOf("0.10") }
    var leverageStr by remember { mutableStateOf("100") }
    var contractPriceStr by remember { mutableStateOf(activeQuote?.ask?.takeIf { it > 0 }?.let { "%.5f".format(it) } ?: "1.08500") }

    // Live clock state (updates every second)
    var nowMillis by remember { mutableDoubleStateOf(System.currentTimeMillis().toDouble()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis().toDouble()
            delay(1000L)
        }
    }

    val checklistItems = remember {
        listOf(
            "Aligned with 4H / HTF Market Structure",
            "Liquidity Sweep (BSL/SSL) Confirmed",
            "Clean Unmitigated OB or FVG Entry",
            "Minimum 1:2.0 Risk:Reward Ratio",
            "Position Size <= Max Daily Risk %"
        )
    }
    val checkedState = remember { mutableStateListOf(false, false, false, false, false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Risk & Money Management Tools",
            color = ObsidianColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        // 1. Live Forex Sessions Clock (Asia/Dhaka BST & UTC) + Overlap Badge
        ToolsCard(title = "Live Forex Sessions Clock (BST & UTC)") {
            val dateNow = Date(nowMillis.toLong())
            val utcFmt = SimpleDateFormat("HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            val bstFmt = SimpleDateFormat("HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Dhaka") }
            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { time = dateNow }
            val utcHour = utcCal.get(Calendar.HOUR_OF_DAY)
            val overlapActive = utcHour in 12..15

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("UTC: ${utcFmt.format(dateNow)}", style = TabularNumberStyle.copy(fontSize = 14.sp))
                    Text("Dhaka (BST): ${bstFmt.format(dateNow)}", style = TabularNumberStyle.copy(fontSize = 14.sp))
                }
                Box(
                    modifier = Modifier
                        .background(
                            if (overlapActive) ObsidianColors.WinBuy else ObsidianColors.Elevated,
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        if (overlapActive) "London-NY Overlap ACTIVE" else "London-NY Overlap: 12-16 UTC",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SessionPill("Sydney", utcHour >= 21 || utcHour < 6)
                SessionPill("Tokyo", utcHour in 0..8)
                SessionPill("London", utcHour in 7..15)
                SessionPill("New York", utcHour in 12..20)
            }
        }

        // 2. Position Size & Risk Calculator
        ToolsCard(title = "Position Size & Risk Calculator") {
            val bal = accountBalanceStr.toDoubleOrNull() ?: 0.0
            val risk = riskPctStr.toDoubleOrNull() ?: 1.0
            val slPips = (slPipsStr.toDoubleOrNull() ?: 20.0).coerceAtLeast(0.1)
            val pipVal = (pipValueStr.toDoubleOrNull() ?: 10.0).coerceAtLeast(0.1)
            val riskUsd = bal * (risk / 100.0)
            val lot = (floor((riskUsd / (slPips * pipVal)) * 100.0) / 100.0).coerceAtLeast(0.01)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = accountBalanceStr,
                    onValueChange = { accountBalanceStr = it },
                    label = { Text("Balance ($)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = riskPctStr,
                    onValueChange = { riskPctStr = it },
                    label = { Text("Risk (%)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = slPipsStr,
                    onValueChange = { slPipsStr = it },
                    label = { Text("Stop Loss (pips)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = pipValueStr,
                    onValueChange = { pipValueStr = it },
                    label = { Text("$/pip (1.0 lot)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "Recommended Lot: ${"%.2f".format(lot)}",
                        style = TabularNumberStyle.copy(color = ObsidianColors.WinBuy, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        "Risk Amount: $${"%.2f".format(riskUsd)}",
                        color = ObsidianColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
                Button(
                    onClick = { onApplyLotToChart(lot) },
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.Primary)
                ) {
                    Text("Apply Lot to Chart", fontSize = 12.sp)
                }
            }
        }

        // 3. Risk:Reward & Breakeven Win Rate Calculator
        ToolsCard(title = "Risk:Reward & Breakeven Win Rate") {
            val e = entryPriceStr.toDoubleOrNull() ?: 0.0
            val sl = stopLossStr.toDoubleOrNull() ?: 0.0
            val tp = takeProfitStr.toDoubleOrNull() ?: 0.0
            val riskDist = abs(e - sl)
            val rewardDist = abs(tp - e)
            val rr = if (riskDist > 0) rewardDist / riskDist else 0.0
            val breakevenWr = if (rr > 0) (1.0 / (1.0 + rr)) * 100.0 else 100.0

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = entryPriceStr,
                    onValueChange = { entryPriceStr = it },
                    label = { Text("Entry") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = stopLossStr,
                    onValueChange = { stopLossStr = it },
                    label = { Text("SL") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = takeProfitStr,
                    onValueChange = { takeProfitStr = it },
                    label = { Text("TP") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("R:R Ratio: 1 : ${"%.2f".format(rr)}", style = TabularNumberStyle.copy(fontSize = 14.sp))
                    Text("Breakeven Win Rate: ${"%.1f".format(breakevenWr)}%", color = ObsidianColors.TextSecondary, fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        if (activeQuote != null && activeQuote.bid > 0.0) {
                            val d = activeQuote.digits
                            val step = activeQuote.point * 200.0
                            entryPriceStr = SmcEngine.formatPrice(activeQuote.bid, d)
                            stopLossStr = SmcEngine.formatPrice(activeQuote.bid - step, d)
                            takeProfitStr = SmcEngine.formatPrice(activeQuote.bid + step * 2.5, d)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.Elevated)
                ) {
                    Text("Pull Live Price", fontSize = 12.sp)
                }
            }
        }

        // 4. Compounding & Consecutive Loss Survival + Drawdown Recovery Slider
        ToolsCard(title = "Compounding, Loss Survival & Drawdown Recovery") {
            val startCap = compStartStr.toDoubleOrNull() ?: 1000.0
            val monthlyRate = (compMonthlyGainStr.toDoubleOrNull() ?: 8.0) / 100.0
            val riskFrac = ((riskPctStr.toDoubleOrNull() ?: 1.0) / 100.0).coerceIn(0.001, 0.5)
            val ddPct = drawdownSlider.toDouble().coerceIn(1.0, 90.0)
            val recoveryNeededPct = (ddPct / (100.0 - ddPct)) * 100.0

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = compStartStr,
                    onValueChange = { compStartStr = it },
                    label = { Text("Start Capital ($)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = compMonthlyGainStr,
                    onValueChange = { compMonthlyGainStr = it },
                    label = { Text("Monthly Gain (%)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
            Text(
                "12-Month Compounded: $${"%.2f".format(startCap * (1.0 + monthlyRate).pow(12.0))}",
                style = TabularNumberStyle.copy(color = ObsidianColors.WinBuy, fontSize = 13.sp)
            )
            Text(
                "Consecutive ${"%.1f".format(riskFrac * 100)}% Loss Survival (5 / 10 / 15 losses): " +
                    "$${"%.0f".format(startCap * (1 - riskFrac).pow(5))} / " +
                    "$${"%.0f".format(startCap * (1 - riskFrac).pow(10))} / " +
                    "$${"%.0f".format(startCap * (1 - riskFrac).pow(15))}",
                color = ObsidianColors.TextSecondary,
                fontSize = 11.sp
            )
            Text(
                "Drawdown: ${"%.0f".format(ddPct)}% -> Gain Needed to Recover: +${"%.1f".format(recoveryNeededPct)}%",
                style = TabularNumberStyle.copy(color = ObsidianColors.WarningAmber, fontSize = 12.sp)
            )
            Slider(
                value = drawdownSlider,
                onValueChange = { drawdownSlider = it },
                valueRange = 5f..80f,
                colors = SliderDefaults.colors(
                    thumbColor = ObsidianColors.Primary,
                    activeTrackColor = ObsidianColors.LossSell
                )
            )
        }

        // 5. Margin & Leverage Calculator
        ToolsCard(title = "Margin & Leverage Calculator") {
            val lot = marginLotStr.toDoubleOrNull() ?: 0.10
            val lev = (leverageStr.toDoubleOrNull() ?: 100.0).coerceAtLeast(1.0)
            val price = contractPriceStr.toDoubleOrNull() ?: 1.085
            val requiredMargin = (lot * 100_000.0 * price) / lev

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = marginLotStr,
                    onValueChange = { marginLotStr = it },
                    label = { Text("Lot") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = leverageStr,
                    onValueChange = { leverageStr = it },
                    label = { Text("Leverage (1:X)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = contractPriceStr,
                    onValueChange = { contractPriceStr = it },
                    label = { Text("Price") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
            Text(
                "Required Margin (100k contract): $${"%.2f".format(requiredMargin)}",
                style = TabularNumberStyle.copy(color = ObsidianColors.Primary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            )
        }

        // 6. Pre-Trade A+ Setup Checklist
        ToolsCard(title = "Pre-Trade A+ Setup Checklist") {
            val score = checkedState.count { it }
            checklistItems.forEachIndexed { idx, label ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { checkedState[idx] = !checkedState[idx] },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checkedState[idx],
                        onCheckedChange = { checkedState[idx] = it }
                    )
                    Text(label, color = ObsidianColors.TextPrimary, fontSize = 12.sp)
                }
            }
            Text(
                if (score == checklistItems.size) "A+ Setup Confirmed (5/5) — Cleared for Execution"
                else "Readiness Score: $score / ${checklistItems.size}",
                color = if (score == checklistItems.size) ObsidianColors.WinBuy else ObsidianColors.WarningAmber,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun ToolsCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianColors.Surface, RoundedCornerShape(10.dp))
            .border(1.dp, ObsidianColors.Border, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = ObsidianColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        content()
    }
}

@Composable
private fun SessionPill(name: String, open: Boolean) {
    Box(
        modifier = Modifier
            .background(
                if (open) ObsidianColors.WinBuy.copy(alpha = 0.22f) else ObsidianColors.Elevated,
                RoundedCornerShape(6.dp)
            )
            .border(
                1.dp,
                if (open) ObsidianColors.WinBuy else ObsidianColors.Border,
                RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            "$name: ${if (open) "OPEN" else "CLOSED"}",
            color = if (open) ObsidianColors.WinBuy else ObsidianColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun MetricCard(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(ObsidianColors.Surface, RoundedCornerShape(8.dp))
            .border(1.dp, ObsidianColors.Border, RoundedCornerShape(8.dp))
            .padding(10.dp)
    ) {
        Text(label, color = ObsidianColors.TextSecondary, fontSize = 11.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            style = TabularNumberStyle.copy(color = valueColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
fun EquityCurveCanvas(equityCurve: List<Double>, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .background(ObsidianColors.Background, RoundedCornerShape(6.dp))
            .border(1.dp, ObsidianColors.Border, RoundedCornerShape(6.dp))
            .padding(8.dp)
    ) {
        if (equityCurve.size < 2) return@Canvas
        val minV = equityCurve.minOrNull() ?: 0.0
        val maxV = equityCurve.maxOrNull() ?: 1.0
        val span = (maxV - minV).coerceAtLeast(1e-6)
        val path = Path()
        equityCurve.forEachIndexed { idx, v ->
            val x = (idx.toFloat() / (equityCurve.size - 1)) * size.width
            val y = (size.height - ((v - minV) / span) * size.height).toFloat()
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val color = if (equityCurve.last() >= equityCurve.first()) ObsidianColors.WinBuy else ObsidianColors.LossSell
        drawPath(path = path, color = color, style = Stroke(width = 3f))
    }
}
