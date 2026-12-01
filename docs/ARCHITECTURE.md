<div align="center">

# ⚡ Technical Architecture & Python Bridge — Apex Terminal Pro

| [🏠 Overview](../README.md) | [📱 Features & 6 Tabs](FEATURES.md) | [⚡ Architecture & Bridge](ARCHITECTURE.md) | [🧠 SMC & Backtester](SMC_ENGINE.md) | [🚀 Codespaces & APK Guide](CODESPACES_APK.md) | [🌐 Interactive Web Docs](index.html) |
| :---: | :---: | :---: | :---: | :---: | :---: |

</div>

---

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

## 3. Critical Reliability Fixes Implemented

- **No Tick Starvation**: `_ticks_fast()` only acquires `_tick_lock` to snapshot `_latest_ticks`, never waiting on `_api_lock`.
- **Priority & Dynamic Subscriptions**: Prioritizes major Forex/Metals/Crypto symbols on login and dynamically calls `subscribe_symbols([symbol])` inside `_rates()` if missing.
- **Weekend Continuity**: `_compute_lookback_minutes()` fetches `max(period * 1200, 60 * 72)` for intraday and `period * 500` for daily/weekly bars.
- **Low-Latency Execution**: `_trade()` eliminates redundant `load_symbols()` calls.
- **Custom WebTerminal Endpoint**: `connect(server, login, password, url="")` forwards `url=ws_url` cleanly to `MT5WebClient.login()`.

---

<div align="center">

Made with ❤️ by [Tamzid Hossain Patowary](https://facebook.com/TamzidHossainPatowary) | TamzidoX Corporation

</div>
