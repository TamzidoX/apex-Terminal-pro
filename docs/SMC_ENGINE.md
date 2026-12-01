<div align="center">

# 🧠 Non-Repainting SMC Engine & Backtester

| [🏠 Overview](../README.md) | [📱 Features & 6 Tabs](FEATURES.md) | [⚡ Architecture & Bridge](ARCHITECTURE.md) | [🧠 SMC & Backtester](SMC_ENGINE.md) | [🚀 Codespaces & APK Guide](CODESPACES_APK.md) | [🌐 Interactive Web Docs](index.html) |
| :---: | :---: | :---: | :---: | :---: | :---: |

</div>

---

## Strict Non-Repainting Guarantee

In `SmcEngine.kt`, `analyzeClosedCandles()` slices the candle list to `0 .. candles.size - 2`, completely excluding the live forming bar (`candles.lastIndex`). Because structural breaks and order blocks are evaluated **only after a candle closes**:
- Historical signals and live signals are **100% identical**—they never disappear or shift mid-candle.
- Live auto-trade execution checks `latestSignal.barIndex == candles.size - 2` and deduplicates using `${symbol}_${timeframe}_${barTime}_${side}` so each confirmed bar triggers at most once.

## Detected Institutional Concepts

| Signal / Zone | Detection Logic | Chart Rendering |
| :--- | :--- | :--- |
| **BOS / CHoCH** | Swing pivots (`window = 3`) broken by closed-candle `close` | Horizontal structural line + `BOS` / `CHoCH` label |
| **Order Blocks (OB)** | Last opposing candle prior to an impulsive BOS/CHoCH | Unmitigated Bull/Bear shaded zone |
| **Fair Value Gaps (FVG)** | 3-candle price imbalance (`c2.low > c0.high` or `c2.high < c0.low`) | Unmitigated purple/amber shaded zone |
| **Liquidity (BSL / SSL)** | Recent swing highs/lows with sweep detection | Dashed liquidity level markers |
| **Entry Signal Boxes** | Confirmed closed-candle entry with SL & `1:2.5` TP | TradingView-style green TP / red SL box tagged `LONG [15m]` / `SHORT [1H]` + `TP HIT` / `SL HIT` / `ACTIVE` |

## Dynamic Risk-Based Auto-Trade Lot Formula

Inside **SMC Settings**, enabling **Auto-Trade Execution** reveals a configurable **Risk % per Signal** input. When a confirmed live closed-candle signal fires, `SmcEngine.computeDynamicLotSize()` computes:

```text
riskAmount = accountEquity * (riskPercent / 100.0)
slPips     = abs(entryPrice - slPrice) / pipSize
lotSize    = floor((riskAmount / (slPips * pipValuePerLot)) * 100) / 100
```

The computed lot is clamped safely (`0.01 .. 5.00`) and sent via `submitMarketTrade(...)` with exact SL and TP levels.

## Historical SMC Backtester

1. Tap **Backtest** on the Chart toolbar.
2. Configure **Capital ($)**, **Risk (%)**, and **Target R:R** (`1.5`, `2.0`, `2.5`, or `3.0`).
3. Review **Net Return %**, **Win Rate %**, **Profit Factor**, **Max Drawdown %**, **Final Equity**, and the native Canvas **Equity Curve**.
4. Tap any `[Timeframe]`-tagged trade in the result list to jump the main Chart straight to that historical candle index.

---

<div align="center">

Made with ❤️ by [Tamzid Hossain Patowary](https://facebook.com/TamzidHossainPatowary) | TamzidoX Corporation

</div>
