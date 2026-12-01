<div align="center">

<img src="docs/images/hero-banner.jpg" alt="Apex Terminal Pro Illustrative Banner" width="100%" />

# APEX TERMINAL PRO

**Institutional Native Android MetaTrader 5 Terminal — Kotlin • Jetpack Compose • Chaquopy Python 3.13**

[![Android SDK](https://img.shields.io/badge/Android-SDK%2035%20%7C%20Min%2026%20%7C%20arm64--v8a-089981?style=for-the-badge)](docs/CODESPACES_APK.md)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202025.05.00-2962FF?style=for-the-badge)](docs/FEATURES.md)
[![Chaquopy](https://img.shields.io/badge/Chaquopy-17.2.0%20%7C%20Python%203.13-8B5CF6?style=for-the-badge)](docs/ARCHITECTURE.md)
[![Tests](https://img.shields.io/badge/MT5%20Bridge%20Tests-8%2F8%20Passing-089981?style=for-the-badge)](android/tests/test_mt5_bridge.py)

---

### Multi-Page Documentation Portal

| [🏠 Overview](README.md) | [📱 Features & 6 Tabs](docs/FEATURES.md) | [⚡ Architecture & Bridge](docs/ARCHITECTURE.md) | [🧠 SMC & Backtester](docs/SMC_ENGINE.md) | [🚀 Codespaces & APK Guide](docs/CODESPACES_APK.md) | [🌐 Interactive Web Docs](docs/index.html) |
| :---: | :---: | :---: | :---: | :---: | :---: |

---

> ### ⚡ 1-Click Automatic APK Build, Direct Download & Live Website Open
>
> | Action | How It Works Inside This GitHub Repository |
> | :--- | :--- |
> | **1. Auto-Build APK (1-Click)** | Every push to `main` automatically runs [`.github/workflows/android-apk.yml`](.github/workflows/android-apk.yml). You can also trigger it anytime in 1 click via **Actions → Build & Release Android Debug APK → Run workflow**. |
> | **2. Direct Download `app-debug.apk`** | Once the workflow finishes (~3–4 min), open **Releases → `latest-apk` → `app-debug.apk`** on the right sidebar of this repo to download the installable `arm64-v8a` APK directly (no ZIP extraction needed!), or grab it from **Actions → Artifacts → `apex-terminal-pro-debug-apk`**. |
> | **3. Live Open (Interactive Docs Site)** | Enable **Settings → Pages → Source: `GitHub Actions`** once; [`.github/workflows/deploy-pages.yml`](.github/workflows/deploy-pages.yml) deploys [`docs/index.html`](docs/index.html) live at `https://<YOUR_USERNAME>.github.io/apex-terminal-pro/`. |
> | **4. Live Open (Android App)** | *Note:* Web browsers cannot execute native `.apk` binaries directly—download `app-debug.apk` from **Releases** onto your Android 8.0+ phone and tap **Install** to launch **Apex Terminal Pro** live, or launch **Codespaces** (`.devcontainer/`) to build/run via `adb install -r app-debug.apk`. |

> **বাংলায় সংক্ষেপে (১-ক্লিকে অটো APK বিল্ড, ডাউনলোড ও লাইভ ওপেন):**
> - **১-ক্লিক অটো APK বিল্ড ও ডাউনলোড:** রিপোজিটরির **Actions → Build & Release Android Debug APK → Run workflow** চাপুন (অথবা প্রতি push-এ অটো বিল্ড হবে)। বিল্ড শেষ হলে রিপোজিটরির ডান পাশের **Releases → `latest-apk` → `app-debug.apk`**-এ ক্লিক করলেই সরাসরি ইনস্টলযোগ্য `.apk` ডাউনলোড হয়ে যাবে।
> - **সরাসরি Live Website ওপেন:** রিপোজিটরির **Settings → Pages → Source: `GitHub Actions`** সিলেক্ট করলে `docs/index.html` লাইভ ওয়েবসাইট (`https://<YOUR_USERNAME>.github.io/apex-terminal-pro/`) হিসেবে ওপেন হবে। আর আসল অ্যান্ড্রয়েড অ্যাপটি লাইভ চালাতে **Releases** থেকে `app-debug.apk` ডাউনলোড করে ফোনে ইনস্টল করুন।

</div>

---

## Why Apex Terminal Pro?

**Apex Terminal Pro** (`com.apexterminal.pro`) is a native Android MetaTrader 5 trading terminal engineered with **Kotlin + Jetpack Compose** and an embedded **Chaquopy Python 3.13** WebTerminal bridge (`android/`). Built on an **Obsidian Dark** institutional palette (`#0B0E14` canvas, `#131722` surfaces, `#089981` win/buy, `#F23645` loss/sell, `#2962FF` primary, `#8B5CF6` SMC/AI), it delivers sub-second tick updates, non-repainting Smart Money Concepts (SMC) execution, historical backtesting, automatic trade journaling, and pro risk calculators—without WebViews or fabricated market data.

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>⚡ Zero-Lag Real-Time Sync</h3>
      <ul>
        <li><b>Split-Lock Python Bridge:</b> <code>_ticks_fast()</code> reads cached quotes under <code>_tick_lock</code> without waiting on blocking <code>_api_lock</code> candle/account calls.</li>
        <li><b>Decoupled Coroutine Loops:</b> 400ms live tick stream animates the forming candle smoothly while a separate 3s loop syncs account/rates and a 45s loop updates 4H bias.</li>
        <li><b>Weekend Chart Continuity:</b> Generous lookback windows (<code>72h+</code> intraday, <code>500d</code> daily/weekly) keep charts populated across market closures.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>🧠 Strict Data Honesty &amp; SMC</h3>
      <ul>
        <li><b>Zero Fake Data:</b> Disconnected sessions never generate synthetic prices, candles, or balances; real auth, server mismatch, timeout, and network errors surface clearly.</li>
        <li><b>Non-Repainting SMC:</b> Evaluates strictly on closed candles (<code>0 .. size - 2</code>) for <code>BOS</code>, <code>CHoCH</code>, <code>OB</code>, <code>FVG</code>, and <code>BSL/SSL</code>.</li>
        <li><b>Dynamic-Risk Auto-Trade:</b> Automatically computes position lot size from live Equity, configured <code>Risk %</code>, and exact Entry-to-SL distance.</li>
      </ul>
    </td>
  </tr>
</table>

---

## Illustrative UI Preview

> *Note: The images below are illustrative UI concept previews styled to match Apex Terminal Pro's Obsidian Dark theme and feature set. Build and install `app-debug.apk` on an Android device (`arm64-v8a`) to capture live device screenshots.*

<table>
  <tr>
    <td align="center" width="33%" valign="top">
      <img src="docs/images/chart-smc.jpg" alt="Chart and Non-Repainting SMC Preview" width="260" /><br/>
      <b><a href="docs/FEATURES.md#2-interactive-native-compose-chart">Chart &amp; Non-Repainting SMC</a></b><br/>
      <sub>Pinch/pan Canvas, Drawing Tools Rail, EMA 20/50/200, RSI(14), OB/FVG/BOS/CHoCH, 1:2.5 Entry Boxes &amp; Backtester</sub>
    </td>
    <td align="center" width="33%" valign="top">
      <img src="docs/images/journal-analytics.jpg" alt="Automated Journal and AI Coach Preview" width="260" /><br/>
      <b><a href="docs/FEATURES.md#6-automated-trading-journal">Auto Journal &amp; AI Coach</a></b><br/>
      <sub>Closed-trade auto detection, Duration, Daily/Weekly/Monthly/Yearly Profit Heatmap &amp; AI Diagnostics</sub>
    </td>
    <td align="center" width="33%" valign="top">
      <img src="docs/images/tools-risk.jpg" alt="Risk Tools and Forex Sessions Preview" width="260" /><br/>
      <b><a href="docs/FEATURES.md#5-risk--money-management-tools">Risk Tools &amp; Live Sessions</a></b><br/>
      <sub>Position Size, R:R Breakeven, Drawdown Recovery Slider, Margin, BST/UTC Sessions &amp; A+ Checklist</sub>
    </td>
  </tr>
</table>

---

## Interactive System Overview

```mermaid
flowchart TB
    subgraph UI["Native Jetpack Compose UI (6 Tabs)"]
        Q["Quotes"] --> C["Chart + Drawing Rail"]
        C --> T["Trade"]
        T --> H["History"]
        H --> J["Journal + AI Coach"]
        TL["Tools"] -. "Apply Lot / Pull Price" .-> C
    end

    subgraph VM["MainViewModel (Kotlin Coroutines)"]
        L1["400ms Tick Loop"]
        L2["3s Account & Rates Loop"]
        L3["45s 4H Bias Loop"]
        SMC["Closed-Candle SMC + Custom TF Aggregator"]
    end

    subgraph PY["Chaquopy Python 3.13 Bridge"]
        TLOCK["_tick_lock -> _ticks_fast()"]
        ALOCK["_api_lock -> connect(url), rates(), account(), trade()"]
        CLI["MT5WebClient (Wheel -> Pure-Python wss:// Fallback)"]
    end

    UI --> VM
    L1 --> TLOCK
    L2 --> ALOCK
    L3 --> ALOCK
    TLOCK --> CLI
    ALOCK --> CLI
```

---

## Interactive Quick-Expand Reference

<details>
<summary><b>1. Tech Stack &amp; Gradle Configuration</b></summary>

| Component | Specification |
| :--- | :--- |
| **Package ID** | `com.apexterminal.pro` |
| **Android SDK** | `compileSdk = 35`, `minSdk = 26`, `targetSdk = 35`, ABI `arm64-v8a` |
| **Languages &amp; UI** | Java 21, Kotlin `2.1.10`, Jetpack Compose BOM `2025.05.00` |
| **Python Bridge** | Chaquopy `17.2.0` (Python `3.13`), offline wheels (`--no-index` in `android/app/python-wheels/`) |
| **Unit Tests** | `python3 -m unittest -v android/tests/test_mt5_bridge.py` (`8/8` passing) |

</details>

<details>
<summary><b>2. Six Native Tabs Summary (Explore Full Details in <a href="docs/FEATURES.md">docs/FEATURES.md</a>)</b></summary>

1. **Quotes**: Searchable live broker symbols with Bid, Ask, and Spread; tap any row to jump directly to `Chart`.
2. **Chart**: Pinch-to-zoom, horizontal pan, right-side price axis, live dashed Bid/Ask line, `+ TF` custom interval aggregator, Candle styles (`Candlesticks`, `Hollow`, `Heikin Ashi`), `EMA 20/50/200`, `RSI (14)`, 9-tool Drawing Rail, Non-Repainting SMC overlay & Settings, Historical Backtest Sheet, and Quick Execution Dock.
3. **Trade**: Account Summary (`Balance`, `Equity`, `Margin`, `Free Margin`, `Margin Level`, `Floating P/L`), `[TF]`-tagged Open Positions, Pending Orders, and New Order modal.
4. **History**: Live MT5 deal history synced from broker.
5. **Tools**: Position Size (`Apply Lot to Chart`), R:R & Breakeven (`Pull Live Price`), Compounding & Consecutive Loss Survival + Drawdown Recovery Slider, Margin & Leverage, Live Forex Sessions Clock (`Asia/Dhaka BST` & `UTC` + London–NY Overlap), and Pre-Trade A+ Checklist.
6. **Journal**: Auto-detects closed positions between polls with exact Duration, `[TF]`, P&L, and auto-generated Win/Loss Reason across `Auto Log`, `Analytics`, and `AI Coach`.

</details>

<details>
<summary><b>3. Build, Download &amp; Install APK with GitHub Codespaces + Copilot (<a href="docs/CODESPACES_APK.md">Full Guide</a>)</b></summary>

1. Open this repository on GitHub -> **`<> Code` -> `Codespaces` -> `Create codespace on main`**.
2. Wait ~2–3 minutes while `.devcontainer/setup.sh` installs **JDK 21**, **Android SDK 35**, **Python 3.13**, and **GitHub Copilot**.
3. Ask **GitHub Copilot Chat** (`Ctrl+Alt+I`) or run in terminal:
   ```bash
   python3 -m unittest -v android/tests/test_mt5_bridge.py
   cd android && ./gradlew assembleDebug
   ```
4. Right-click `android/app/build/outputs/apk/debug/app-debug.apk` in the Explorer -> **Download...** (or download `apex-terminal-pro-debug-apk` from the **Actions** tab!).
5. Install `app-debug.apk` on your Android (`arm64-v8a`, Android 8.0+) device and connect your MT5 account.

</details>

---

## Documentation Pages

- 📱 **[Features & 6-Tab User Guide](docs/FEATURES.md)** — Complete walkthrough of every tab, gesture, calculator, and setting.
- ⚡ **[System Architecture & Python Bridge](docs/ARCHITECTURE.md)** — Lock separation, coroutine loops, and MT5 WebTerminal protocol handling.
- 🧠 **[Non-Repainting SMC Engine & Backtester](docs/SMC_ENGINE.md)** — Closed-candle rules, dynamic risk lot formula, and historical backtesting.
- 🚀 **[GitHub Codespaces + Copilot APK Guide](docs/CODESPACES_APK.md)** — Step-by-step instructions (English + বাংলা) to build, download, install, and verify the APK.
- 🌐 **[Official Interactive Multi-Page Website (`docs/index.html`)](docs/index.html)** — Responsive GitHub Pages site with interactive explorer and build checklist.

---

<div align="center">

Made with ❤️ by [Tamzid Hossain Patowary](https://facebook.com/TamzidHossainPatowary) | TamzidoX Corporation

</div>
