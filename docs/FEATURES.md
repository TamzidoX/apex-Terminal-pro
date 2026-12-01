<div align="center">

# 📱 Features & 6-Tab Guide — Apex Terminal Pro

| [🏠 Overview](../README.md) | [📱 Features & 6 Tabs](FEATURES.md) | [⚡ Architecture & Bridge](ARCHITECTURE.md) | [🧠 SMC & Backtester](SMC_ENGINE.md) | [🚀 Codespaces & APK Guide](CODESPACES_APK.md) | [🌐 Interactive Web Docs](index.html) |
| :---: | :---: | :---: | :---: | :---: | :---: |

</div>

---

## 2-Step Broker Connection (`SavedAccountDetailsStore`)

1. **Step 1 — Broker Server**: Search broker servers via `search_servers()`, select from saved recent servers, or enter a custom server name.
2. **Step 2 — Credentials & Endpoint**: Enter Account Login ID, session-only Password (never saved to disk), and optional **WebTerminal URL (`wss://...`)**. Real authentication, server mismatch, timeout, and network errors display clearly inline.

---

## 1. Quotes Tab
- Searchable live broker symbol watchlist showing **Bid**, **Ask**, and **Spread**.
- Tapping any symbol immediately switches to the **Chart** tab, auto-subscribes if needed, and loads historical candles.

## 2. Interactive Native Compose Chart
- **Touch Gestures**: Pinch-to-zoom (adjusting visible bar density from `18` to `220` candles) and horizontal pan powered by `detectTransformGestures` + `rememberUpdatedState` for continuous, jitter-free scrolling.
- **Overlays & Indicators Sheet**:
  - Candle styles: **Candlesticks**, **Hollow**, and **Heikin Ashi**.
  - Moving averages: **EMA 20**, **EMA 50**, and **EMA 200**.
  - Lower sub-pane: **RSI (14)** with 70/30 reference bands.
  - Toggleable **Grid Lines**, right-side price axis labels, and dashed **Live Bid/Ask Price Line + Price Tag**.
- **Timeframes & Custom Builder**: `1m, 5m, 15m, 30m, 1h, 4h, 1d` plus `+ TF` dialog supporting custom intervals (`2m, 3m, 7m, 10m, 45m, 2h, 6h`) aggregated into exact OHLCV epoch buckets in Kotlin (`TimeframeAggregator.kt`).
- **Interactive Drawing Tools Rail**: `Crosshair`, `Magnet (OHLC Snap)`, `Trendline`, `Horizontal Line`, `Fibonacci Retracement`, `Zone Box`, `Long R:R`, `Short R:R`, `Undo`, and `Clear`—all anchored to `(candleIndex, price)` coordinates.
- **Quick Execution Dock**: Instant lot pills (`0.01`, `0.05`, `0.10`, `0.20`, `0.50`) + `SELL` (Bid) and `BUY` (Ask) market buttons.

<div align="center">
  <img src="images/chart-smc.jpg" alt="Chart and SMC Illustrative Preview" width="280" /><br/>
  <sub><i>Illustrative UI Preview — Native Compose Chart with Drawing Rail, RSI(14), and SMC Signal Box</i></sub>
</div>

## 3. Trade Tab
- **Account Summary Card**: Real-time `Balance`, `Equity`, `Margin`, `Free Margin`, `Margin Level`, and `Floating P/L`.
- **Open Positions & Pending Orders**: Tagged with originating `[Timeframe]` badge, live P&L, one-tap `Close` / `Cancel`, and a **New Order** dialog (`Market`, `Limit`, `Stop` with `SL`/`TP`).

## 4. History Tab
- Syncs live MT5 deal history (`ticket`, `symbol`, `side`, `volume`, `timestamp`, `profit`) and provides a direct jump button to the Automated Trading Journal.

## 5. Risk & Money Management Tools
- **Position Size & Risk Calculator**: Computes recommended lot size and dollar risk with one-tap **Apply Lot to Chart**.
- **Risk:Reward & Breakeven Win Rate Calculator**: Computes R:R ratio and minimum win rate needed to break even, with **Pull Live Price**.
- **Compounding & Consecutive Loss Survival + Drawdown Recovery Slider**: Models 12-month compounding, 5/10/15-loss survival capital, and required recovery gain %.
- **Margin & Leverage Calculator**: Calculates required margin for any lot, leverage (`1:X`), and entry price.
- **Live Forex Sessions Clock (Asia/Dhaka BST & UTC)**: Displays live dual clocks, Sydney/Tokyo/London/NY status pills, **London–NY Overlap** badge, and interactive **Pre-Trade A+ Setup Checklist**.

<div align="center">
  <img src="images/tools-risk.jpg" alt="Risk Tools Illustrative Preview" width="280" /><br/>
  <sub><i>Illustrative UI Preview — Live Forex Sessions Clock, Position Size Calculator, and Drawdown Recovery</i></sub>
</div>

## 6. Automated Trading Journal
- **Auto Log**: Diffs open position tickets between 3s syncs; when a trade closes, automatically records Symbol, `[Timeframe]`, Side, Volume, Open/Close Time, Exact **Trade Duration**, Profit/Loss, and an Auto-Generated Win/Loss Reason. Tap any entry for full breakdown.
- **Analytics**: Filter by **Daily / Weekly / Monthly / Yearly** to inspect Win Rate, Profit Factor, Net P&L, and Daily Profit Heatmap.
- **AI Coach**: Detects negative R:R skew, counter-trend 4H entries, unprotected positions, and top-performing timeframes across each period.

<div align="center">
  <img src="images/journal-analytics.jpg" alt="Journal Analytics Illustrative Preview" width="280" /><br/>
  <sub><i>Illustrative UI Preview — Journal Analytics, Daily Profit Heatmap, and AI Coach Diagnostics</i></sub>
</div>

---

<div align="center">

Made with ❤️ by [Tamzid Hossain Patowary](https://facebook.com/TamzidHossainPatowary) | TamzidoX Corporation

</div>
