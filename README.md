<div align="center">

![Apex Terminal Pro Hero Banner](docs/images/hero-banner.jpg)

# Apex Terminal Pro

**Native Android MetaTrader 5 Trading Terminal — Kotlin + Jetpack Compose + Chaquopy Python 3.13**

[![Android Debug APK](https://img.shields.io/badge/Android-SDK%2035%20%7C%20Min%2026%20%7C%20arm64--v8a-089981?style=flat-square)](#build-and-install-apk-via-github-codespaces--copilot)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202025.05.00-2962FF?style=flat-square)](#architecture)
[![Chaquopy Python](https://img.shields.io/badge/Chaquopy-17.2.0%20%7C%20Python%203.13-8B5CF6?style=flat-square)](#non-blocking-mt5-python-bridge)

[Interactive Docs Viewer (`docs/index.html`)](docs/index.html) • [Architecture Deep-Dive](docs/ARCHITECTURE.md) • [Codespaces + Copilot APK Guide](#build-and-install-apk-via-github-codespaces--copilot)

</div>

---

## Overview

**Apex Terminal Pro** (`com.apexterminal.pro`) is a native Android MetaTrader 5 trading terminal built entirely in **Kotlin + Jetpack Compose** with an embedded **Chaquopy Python 3.13** WebTerminal bridge (`android/`). It is designed around **Obsidian Dark** institutional ergonomics (`#0B0E14` canvas, `#131722` surfaces, `#089981` buy/win, `#F23645` sell/loss, `#2962FF` primary, `#8B5CF6` SMC/AI) and **Strict Data Honesty**—never fabricating fake prices, candles, or balances when disconnected.

---

## Visual Showcase

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/images/chart-smc.jpg" alt="Native Compose Chart and Non-Repainting SMC" width="260" /><br/>
      <b>Chart &amp; Non-Repainting SMC</b><br/>
      <sub>Pinch/pan Canvas, Drawing Tools, EMA 20/50/200, RSI(14), OB/FVG/BOS/CHoCH, 1:2.5 Entry Boxes</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/images/journal-analytics.jpg" alt="Automated Trading Journal Analytics and AI Coach" width="260" /><br/>
      <b>Auto Journal &amp; AI Coach</b><br/>
      <sub>Auto-detected trade closures, Duration, Daily/Weekly/Monthly/Yearly Heatmap &amp; Diagnostics</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/images/tools-risk.jpg" alt="Forex Risk Management Calculators and Sessions Clock" width="260" /><br/>
      <b>Risk Tools &amp; Live Sessions</b><br/>
      <sub>Position Size, R:R Breakeven, Drawdown Recovery, Margin, BST/UTC Sessions &amp; Checklist</sub>
    </td>
  </tr>
</table>

---

## Architecture (Interactive Diagram)

```mermaid
flowchart TB
    subgraph UI["Jetpack Compose UI (Obsidian Dark)"]
        Q["Quotes Tab"]
        C["Chart + Drawing Rail"]
        T["Trade Tab"]
        H["History Tab"]
        TL["Tools Tab"]
        J["Journal Tab"]
    end

    subgraph VM["MainViewModel (Decoupled Coroutines)"]
        L1["400ms Fast Tick Loop<br/>updates Bid/Ask & forming candle"]
        L2["3s Sync Loop<br/>rates, positions, closed-trade diff"]
        L3["45s HTF Loop<br/>4H SMC directional bias"]
        ENG["Kotlin Engines<br/>Custom TF Aggregator + Non-Repainting SMC + Backtester"]
    end

    subgraph PY["Chaquopy Python 3.13 Bridge (mt5_bridge.py)"]
        TLOCK["_tick_lock -> _ticks_fast()<br/>Non-blocking cache snapshot"]
        ALOCK["_api_lock -> connect(url), rates(), account(), trade()"]
        CLIENT["MT5WebClient<br/>Offline wheel import -> Pure-Python wss:// fallback"]
    end

    UI --> VM
    L1 --> TLOCK
    L2 --> ALOCK
    L3 --> ALOCK
    TLOCK --> CLIENT
    ALOCK --> CLIENT
```

---

## Key Features

### 1. Non-Blocking MT5 Python Bridge (`android/app/src/main/python/mt5_bridge.py`)
- **Tick Starvation Fix**: `_ticks_fast()` reads `_latest_ticks` under a dedicated `_tick_lock` without ever waiting on `_api_lock`, so 400ms live ticks never freeze behind candle or account syncs.
- **Custom WebTerminal URL Support**: `connect(server, login, password, url="")` forwards `url` to `MT5WebClient.login(int(login), password, url=ws_url)` for brokers requiring custom `wss://` endpoints.
- **Priority & Dynamic Subscriptions**: Prioritizes major Forex/Metals/Crypto symbols (`EURUSD`, `GBPUSD`, `USDJPY`, `XAUUSD`, `BTCUSD`, etc.) on login and dynamically subscribes to any symbol requested via `rates(symbol, timeframe)`.
- **Weekend Continuity & Low-Latency Execution**: Uses generous lookback windows (`max(period * 1200, 60 * 72)` intraday, `period * 500` daily/weekly) and removes redundant `load_symbols()` inside `_trade()`.
- **Offline Wheels**: Built with `python-wheels/*.whl` (`websocket_client`, `certifi`) using `--no-index`. Drop an official `mt5_web_client-*.whl` into `android/app/python-wheels/` and add it to `android/app/build.gradle.kts` if your broker requires binary WebTerminal framing.

### 2. Six Native Compose Tabs
1. **Quotes**: Searchable broker watchlist with live Bid, Ask, Spread; tapping a symbol opens `Chart` and loads candles immediately.
2. **Chart**:
   - Smooth pinch-to-zoom and horizontal pan, right-side price axis, grid lines, and dashed Live Bid/Ask line + tag.
   - Standard timeframes (`1m, 5m, 15m, 30m, 1h, 4h, 1d`) + `+ TF` custom timeframe builder (`2m, 3m, 7m, 10m, 45m, 2h, 6h`) aggregated into exact OHLCV buckets in Kotlin.
   - Candle styles (`Candlesticks`, `Hollow`, `Heikin Ashi`), `EMA 20 / 50 / 200`, and `RSI (14)` lower sub-pane.
   - Interactive Drawing Rail: `Crosshair`, `Magnet (OHLC Snap)`, `Trendline`, `Horizontal Line`, `Fibonacci Retracement`, `Zone Box`, `Long/Short R:R`, `Undo`, `Clear`.
   - **Non-Repainting SMC Analyzer**: Evaluates strictly on closed candles (`0 .. size - 2`) for `BOS`, `CHoCH`, unmitigated `OB`, `FVG`, and `BSL/SSL Liquidity`, plus `LONG/SHORT [TF]` entry boxes (`TP HIT` / `SL HIT` / `ACTIVE`).
   - **SMC Settings**: Independent toggles for Zones, Entry Boxes, and **Dynamic Risk Auto-Trade Execution** (computes lot size from `Equity * Risk% / SL distance`, executed once per closed bar timestamp).
   - **Historical SMC Backtest**: Configurable Capital, Risk %, and Target R:R (`1.5 / 2.0 / 2.5 / 3.0`), Canvas Equity Curve, and clickable trade list that jumps the chart straight to the historical bar.
   - **Bottom Quick Execution Dock**: Lot pills (`0.01`, `0.05`, `0.10`, `0.20`, `0.50`) + live `SELL` / `BUY` buttons.
3. **Trade**: Account summary (`Balance`, `Equity`, `Margin`, `Free Margin`, `Margin Level`, `Floating P/L`), `[TF]`-tagged open positions, pending orders, and New Order dialog.
4. **History**: Live MT5 deal history synced from broker.
5. **Tools**: `Position Size Calculator` (`Apply Lot to Chart`), `Risk:Reward & Breakeven Calculator` (`Pull Live Price`), `Compounding & Consecutive Loss Survival` + `Drawdown Recovery Slider`, `Margin & Leverage Calculator`, `Live Forex Sessions Clock (Asia/Dhaka BST & UTC)` with London–NY Overlap badge, and `Pre-Trade A+ Checklist`.
6. **Journal**: Automatically records closed positions with exact Trade Duration, `[TF]`, Profit/Loss, and auto-generated Win/Loss Reason across `Auto Log`, `Analytics` (`Daily / Weekly / Monthly / Yearly` + Profit Heatmap), and `AI Coach`.

---

## Build and Install APK via GitHub Codespaces + Copilot

### Method A: Auto-Build & Download from GitHub Actions (Easiest — Zero Setup)
Every push to `main` (or manual click) runs `.github/workflows/android-apk.yml`:
1. Open your GitHub repository -> click the **Actions** tab.
2. Select **Build Android Debug APK** (click **Run workflow** if you want to trigger manually).
3. Once green, scroll to **Artifacts** at the bottom and download **`apex-terminal-pro-debug-apk`**.
4. Unzip it to get `app-debug.apk`, transfer to your Android phone (`arm64-v8a`, Android 8.0+), and install!

### Method B: Build Inside GitHub Codespaces Using GitHub Copilot
This repo includes `.devcontainer/devcontainer.json` and `.devcontainer/setup.sh`, which automatically install **JDK 21**, **Android SDK 35**, **Python 3.13**, **GitHub Copilot**, and verify the Python bridge tests.

1. On your GitHub repository page, click **`<> Code`** -> **Codespaces** -> **Create codespace on main**.
2. Wait ~2–3 minutes for `.devcontainer/setup.sh` to finish provisioning Android SDK 35.
3. Open **GitHub Copilot Chat** (`Ctrl+Alt+I`) inside Codespaces and run or ask Copilot:
   - *"Run the MT5 Python unit tests and build the Android debug APK"*
   - Or run directly in the Codespaces terminal:
     ```bash
     python3 -m unittest -v android/tests/test_mt5_bridge.py
     cd android && ./gradlew assembleDebug
     ```
4. **Download the APK from Codespaces**:
   - In the Codespaces left Explorer sidebar, navigate to:
     `android/app/build/outputs/apk/debug/app-debug.apk`
   - Right-click **`app-debug.apk`** -> click **Download...**
5. **Install & Verify on Android**:
   - Copy `app-debug.apk` to your Android device (enable *Install unknown apps* if prompted) and tap to install.
   - Or install via ADB from a connected PC:
     ```bash
     adb install -r app-debug.apk
     ```
   - Open **Apex Terminal Pro**, tap **Connect MT5**, enter your broker server / login / password (and optional `wss://` WebTerminal URL), and verify live ticks, chart pan/zoom, SMC signals, tools, and journaling.

---

## Codespaces ও Copilot দিয়ে APK তৈরি, ডাউনলোড ও ইনস্টল করার গাইড (বাংলা)

1. প্রথমে আপনার পিসি বা GitHub CLI থেকে এই প্রজেক্টটি আপনার GitHub অ্যাকাউন্টের একটি নতুন রিপোজিটরিতে আপলোড করুন:
   ```bash
   git init
   git add .
   git commit -m "Initial commit: Apex Terminal Pro native Android app"
   gh repo create apex-terminal-pro --private --source=. --remote=origin --push
   ```
   *(অথবা GitHub.com-এ নতুন Empty Repository তৈরি করে `git remote add origin <URL>` ও `git push -u origin main` চালান।)*
2. GitHub-এ রিপোজিটরি খুলে **`<> Code` -> `Codespaces` -> `Create codespace on main`** ক্লিক করুন। `.devcontainer` স্বয়ংক্রিয়ভাবে JDK 21, Android SDK 35 ও Python 3.13 সেটআপ করে দেবে।
3. Codespaces-এ **GitHub Copilot Chat** ওপেন করে বলুন: *"Run unit tests and build app-debug.apk"*, অথবা টার্মিনালে চালান:
   ```bash
   python3 -m unittest -v android/tests/test_mt5_bridge.py
   cd android && ./gradlew assembleDebug
   ```
4. বিল্ড সফল হলে বাম দিকের ফাইল এক্সপ্লোরারে `android/app/build/outputs/apk/debug/app-debug.apk` ফাইলে রাইট-ক্লিক করে **Download...** চাপুন (অথবা GitHub-এর **Actions** ট্যাব থেকেও সরাসরি **Artifacts** হিসেবে APK ডাউনলোড করতে পারবেন)।
5. ডাউনলোড করা `app-debug.apk` ফাইলটি আপনার অ্যান্ড্রয়েড ফোনে (`arm64-v8a`, Android 8.0+) ইনস্টল করে **Connect MT5** দিয়ে যাচাই করুন।
