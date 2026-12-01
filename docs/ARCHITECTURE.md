# Apex Terminal Pro — Technical Architecture & Interactive Diagrams

This document details the threading model, non-blocking MT5 Python bridge, closed-candle SMC state machine, and automatic trade journaling pipeline.

## 1. Lock Separation & Decoupled Sync Loops

```mermaid
sequenceDiagram
    autonumber
    participant UI as Compose Chart
    participant VM as MainViewModel
    participant PY as mt5_bridge.py
    participant MT5 as MT5WebClient (wss://)

    Note over VM,PY: Independent 400ms Tick Loop
    loop Every 400ms
        VM->>PY: ticksFast()
        PY->>PY: Acquire _tick_lock ONLY (skip _api_lock)
        PY-->>VM: Cached _latest_ticks snapshot (<1ms)
        VM->>UI: Update Quote + live forming candle (close/high/low)
    end

    Note over VM,MT5: Independent 3s Account & Rates Loop
    loop Every 3000ms
        VM->>PY: account() + rates(symbol, baseTf)
        PY->>PY: Acquire _api_lock
        PY->>MT5: Fetch account summary + lookback bars (72h+ intraday)
        MT5-->>PY: Candles & positions
        PY-->>VM: JSON payload
        VM->>VM: Aggregate custom TF buckets + Run closed-candle SMC
    end
```

## 2. Non-Repainting SMC & Dynamic Risk Auto-Trade State Machine

```mermaid
flowchart LR
    A["Loaded Candles (0 .. N-1)"] --> B["Slice Strictly Closed Bars (0 .. N-2)"]
    B --> C["Detect Swing Pivots (window=3)"]
    C --> D["BOS / CHoCH + Unmitigated OB + FVG + BSL/SSL"]
    D --> E["Generate Signal Box [TF] at 1:2.5 R:R"]
    E --> F{"Auto-Trade ON &<br/>New Closed Bar?"}
    F -- No --> G["Render Chart Box Only"]
    F -- Yes --> H["Compute Dynamic Lot = Equity * Risk% / SL Dist"]
    H --> I["trade() once per barTime (no load_symbols)"]
```

## 3. Repository Layout

- `android/app/src/main/python/mt5_bridge.py` — Non-blocking Chaquopy bridge + `BuiltinMT5WebClient` fallback
- `android/tests/test_mt5_bridge.py` — Unit tests verifying `url` pass-through, lock non-blocking, priority/dynamic subscriptions, weekend lookback, and trade latency
- `android/app/src/main/java/com/apexterminal/pro/` — Kotlin + Jetpack Compose application (`MainActivity`, `MainViewModel`, `Mt5Repository`, `SmcEngine`, `TimeframeAggregator`, `SavedAccountDetailsStore`, `ApexTerminalChart`, `ToolsAndJournalTabs`, `ApexTerminalApp`)
- `.devcontainer/` — One-click GitHub Codespaces environment with JDK 21, Android SDK 35, Python 3.13, and Copilot
- `.github/workflows/android-apk.yml` — Automated CI unit test & downloadable `app-debug.apk` builder
