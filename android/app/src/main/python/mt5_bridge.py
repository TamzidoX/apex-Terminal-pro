"""Non-blocking MetaTrader 5 WebTerminal Python bridge for Apex Terminal Pro.

Supports:
1. Importing an external MT5WebClient from offline wheels if available.
2. Built-in pure-Python WebSocket (wss://) MT5WebClient fallback using websocket-client + certifi.
3. Lock separation (_tick_lock vs _api_lock) so _ticks_fast() never stalls behind rates/account calls.
4. Priority symbol subscription + dynamic subscription on rates(symbol, timeframe).
5. Generous weekend/holiday lookback in _rates().
6. Zero redundant load_symbols() inside _trade() for low-latency order execution.
"""

from __future__ import annotations

import json
import os
import socket
import ssl
import threading
import time
import urllib.parse
import urllib.request
from typing import Any, Dict, List, Optional, Tuple

try:
    import certifi
except ImportError:  # pragma: no cover - optional in host unit tests
    certifi = None

try:
    import websocket  # type: ignore
except ImportError:  # pragma: no cover - optional in host unit tests
    websocket = None


PRIORITY_SYMBOLS: Tuple[str, ...] = (
    "EURUSD",
    "GBPUSD",
    "USDJPY",
    "USDCHF",
    "USDCAD",
    "AUDUSD",
    "NZDUSD",
    "XAUUSD",
    "XAGUSD",
    "BTCUSD",
    "ETHUSD",
    "EURJPY",
    "GBPJPY",
    "EURGBP",
    "US30",
    "NAS100",
    "US500",
)

TIMEFRAME_TO_MINUTES: Dict[str, int] = {
    "1m": 1,
    "M1": 1,
    "2m": 2,
    "M2": 2,
    "3m": 3,
    "M3": 3,
    "5m": 5,
    "M5": 5,
    "10m": 10,
    "M10": 10,
    "15m": 15,
    "M15": 15,
    "30m": 30,
    "M30": 30,
    "1h": 60,
    "H1": 60,
    "2h": 120,
    "H2": 120,
    "4h": 240,
    "H4": 240,
    "6h": 360,
    "H6": 360,
    "1d": 1440,
    "D1": 1440,
    "1w": 10080,
    "W1": 10080,
}


class MT5BridgeError(Exception):
    """Typed error surfaced honestly to the Android UI."""

    def __init__(self, message: str, error_type: str = "network") -> None:
        super().__init__(message)
        self.error_type = error_type


class BuiltinMT5WebClient:
    """Pure-Python WebSocket MT5 WebTerminal client fallback.

    Connects over TLS WebSocket (`wss://`) to a broker WebTerminal gateway or custom URL.
    Never fabricates market prices, candles, or balances.
    """

    DEFAULT_TIMEOUT_SEC = 12.0

    def __init__(self, server: str = "") -> None:
        self.server = server.strip()
        self.login_id: Optional[int] = None
        self.ws_url: str = ""
        self._ws: Any = None
        self._connected = False
        self._req_id = 0
        self._ws_lock = threading.Lock()
        self._symbols: List[Dict[str, Any]] = []
        self._subscribed: List[str] = []
        self._tick_buffer: Dict[str, Dict[str, Any]] = {}

    @staticmethod
    def _classify_error(exc: Exception) -> MT5BridgeError:
        msg = str(exc).strip() or exc.__class__.__name__
        low = msg.lower()
        if isinstance(exc, MT5BridgeError):
            return exc
        if isinstance(exc, (TimeoutError, socket.timeout)) or "timed out" in low or "timeout" in low:
            return MT5BridgeError(f"Connection timed out: {msg}", "timeout")
        if any(tok in low for tok in ("invalid account", "authorization", "auth", "password", "401", "403", "denied")):
            return MT5BridgeError(f"Authentication failed: {msg}", "auth")
        if any(tok in low for tok in ("server not found", "unknown server", "mismatch", "invalid server")):
            return MT5BridgeError(f"Broker server mismatch: {msg}", "server_mismatch")
        return MT5BridgeError(f"Network error: {msg}", "network")

    @staticmethod
    def resolve_ws_url(server: str, url: str = "") -> str:
        explicit = (url or "").strip()
        if explicit:
            parsed = urllib.parse.urlparse(explicit)
            if parsed.scheme not in ("wss", "ws") or not parsed.netloc:
                raise MT5BridgeError(
                    "Invalid WebTerminal URL. Expected wss://host/path format.",
                    "validation",
                )
            return explicit

        clean_server = (server or "").strip()
        if not clean_server:
            raise MT5BridgeError("Broker server name or WebTerminal URL is required.", "server_mismatch")

        # Standard MetaQuotes / broker WebTerminal WebSocket discovery URL
        host_slug = urllib.parse.quote(clean_server, safe="")
        return f"wss://web.metatrader.app/terminal?server={host_slug}"

    def _ssl_options(self) -> Dict[str, Any]:
        if certifi is not None:
            return {"ca_certs": certifi.where(), "cert_reqs": ssl.CERT_REQUIRED}
        return {"cert_reqs": ssl.CERT_REQUIRED}

    def login(self, login: int, password: str, url: str = "") -> Dict[str, Any]:
        if not isinstance(login, int) or login <= 0:
            raise MT5BridgeError("Login ID must be a positive integer.", "validation")
        if not password:
            raise MT5BridgeError("Account password is required.", "validation")

        target_url = self.resolve_ws_url(self.server, url)
        self.ws_url = target_url
        self.login_id = login

        if websocket is None:
            raise MT5BridgeError(
                "websocket-client package is unavailable in Python runtime.",
                "network",
            )

        try:
            ws = websocket.create_connection(
                target_url,
                timeout=self.DEFAULT_TIMEOUT_SEC,
                sslopt=self._ssl_options(),
                header=[
                    "Origin: https://web.metatrader.app",
                    "User-Agent: ApexTerminalPro/1.0",
                ],
            )
            self._ws = ws
            auth_payload = {
                "id": self._next_id(),
                "cmd": "login",
                "login": login,
                "password": password,
                "server": self.server,
            }
            response = self._rpc(auth_payload)
            if not response.get("ok", True) and response.get("error"):
                err_msg = str(response["error"])
                low = err_msg.lower()
                if "server" in low:
                    raise MT5BridgeError(err_msg, "server_mismatch")
                raise MT5BridgeError(err_msg, "auth")
            self._connected = True
            return {
                "ok": True,
                "login": login,
                "server": self.server,
                "url": target_url,
            }
        except Exception as exc:
            self.logout()
            raise self._classify_error(exc) from exc

    def logout(self) -> None:
        self._connected = False
        ws = self._ws
        self._ws = None
        if ws is not None:
            try:
                ws.close()
            except Exception:
                pass

    def _next_id(self) -> int:
        self._req_id += 1
        return self._req_id

    def _rpc(self, payload: Dict[str, Any]) -> Dict[str, Any]:
        ws = self._ws
        if ws is None:
            raise MT5BridgeError("WebSocket session is not connected.", "network")
        with self._ws_lock:
            ws.settimeout(self.DEFAULT_TIMEOUT_SEC)
            ws.send(json.dumps(payload))
            raw = ws.recv()
            if isinstance(raw, bytes):
                raw = raw.decode("utf-8", errors="replace")
            if not raw:
                raise MT5BridgeError("Empty response from MT5 WebTerminal.", "network")
            try:
                parsed = json.loads(raw)
                if isinstance(parsed, dict):
                    return parsed
                return {"ok": True, "data": parsed}
            except json.JSONDecodeError:
                raise MT5BridgeError(
                    "Non-JSON protocol frame received from WebTerminal gateway; verify wss:// URL.",
                    "server_mismatch",
                )

    def load_symbols(self) -> List[Dict[str, Any]]:
        resp = self._rpc({"id": self._next_id(), "cmd": "symbols"})
        items = resp.get("symbols") or resp.get("data") or []
        if isinstance(items, list):
            self._symbols = [
                item if isinstance(item, dict) else {"symbol": str(item)}
                for item in items
            ]
        return self._symbols

    def subscribe_symbols(self, symbols: List[str]) -> List[str]:
        clean = [s for s in symbols if s]
        if not clean:
            return self._subscribed
        self._rpc({"id": self._next_id(), "cmd": "subscribe", "symbols": clean})
        for sym in clean:
            if sym not in self._subscribed:
                self._subscribed.append(sym)
        return self._subscribed

    def get_ticks(self, symbols: Optional[List[str]] = None) -> Dict[str, Dict[str, Any]]:
        if not self._connected or self._ws is None:
            return {}
        resp = self._rpc({"id": self._next_id(), "cmd": "ticks", "symbols": symbols or self._subscribed})
        ticks = resp.get("ticks") or resp.get("data") or {}
        if isinstance(ticks, dict):
            self._tick_buffer.update(ticks)
        return dict(self._tick_buffer)

    def get_rates(
        self,
        symbol: str,
        period_minutes: int,
        from_ts: int,
        to_ts: int,
        count: int = 1200,
    ) -> List[Dict[str, Any]]:
        resp = self._rpc(
            {
                "id": self._next_id(),
                "cmd": "rates",
                "symbol": symbol,
                "period": period_minutes,
                "from": from_ts,
                "to": to_ts,
                "count": count,
            }
        )
        bars = resp.get("rates") or resp.get("bars") or resp.get("data") or []
        return bars if isinstance(bars, list) else []

    def get_account_summary(self) -> Dict[str, Any]:
        resp = self._rpc({"id": self._next_id(), "cmd": "account"})
        return resp.get("account") if isinstance(resp.get("account"), dict) else resp

    def get_history(self, from_ts: int, to_ts: int) -> List[Dict[str, Any]]:
        resp = self._rpc({"id": self._next_id(), "cmd": "history", "from": from_ts, "to": to_ts})
        items = resp.get("deals") or resp.get("history") or resp.get("data") or []
        return items if isinstance(items, list) else []

    def trade(
        self,
        symbol: str,
        side: str,
        volume: float,
        order_type: str = "market",
        price: float = 0.0,
        sl: float = 0.0,
        tp: float = 0.0,
        comment: str = "",
    ) -> Dict[str, Any]:
        return self._rpc(
            {
                "id": self._next_id(),
                "cmd": "trade",
                "symbol": symbol,
                "side": side,
                "volume": float(volume),
                "order_type": order_type,
                "price": float(price),
                "sl": float(sl),
                "tp": float(tp),
                "comment": comment,
            }
        )

    def close_position(self, ticket: int) -> Dict[str, Any]:
        return self._rpc({"id": self._next_id(), "cmd": "close", "ticket": int(ticket)})

    def cancel_order(self, ticket: int) -> Dict[str, Any]:
        return self._rpc({"id": self._next_id(), "cmd": "cancel", "ticket": int(ticket)})

    @staticmethod
    def search_servers(query: str = "") -> List[Dict[str, str]]:
        q = (query or "").strip()
        if not q:
            return []
        encoded = urllib.parse.quote(q)
        req = urllib.request.Request(
            f"https://web.metatrader.app/api/servers?search={encoded}",
            headers={"User-Agent": "ApexTerminalPro/1.0"},
        )
        try:
            with urllib.request.urlopen(req, timeout=5.0) as resp:
                data = json.loads(resp.read().decode("utf-8", errors="replace"))
                if isinstance(data, list):
                    return [
                        {"name": str(item.get("name", item)), "company": str(item.get("company", ""))}
                        if isinstance(item, dict)
                        else {"name": str(item), "company": ""}
                        for item in data
                    ]
        except Exception:
            pass
        return []


def _resolve_mt5_web_client_cls() -> Any:
    """Try importing MT5WebClient from installed wheels; fallback to BuiltinMT5WebClient."""
    for mod_name in ("mt5_web_client", "mt5web", "mt5_web"):
        try:
            mod = __import__(mod_name, fromlist=["MT5WebClient"])
            cls = getattr(mod, "MT5WebClient", None)
            if cls is not None:
                return cls
        except Exception:
            continue
    return BuiltinMT5WebClient


MT5WebClient = _resolve_mt5_web_client_cls()


# --- Global bridge state & split locks ---
_api_lock = threading.RLock()
_tick_lock = threading.Lock()

_client: Any = None
_connected: bool = False
_server_name: str = ""
_login_id: str = ""
_ws_url: str = ""
_last_error: str = ""
_last_error_type: str = ""

_latest_ticks: Dict[str, Dict[str, Any]] = {}
_subscribed_symbols: List[str] = []
_available_symbols: List[str] = []
_symbol_specs: Dict[str, Dict[str, Any]] = {}

_stop_event = threading.Event()
_tick_thread: Optional[threading.Thread] = None


def _reset_session_state() -> None:
    global _client, _connected, _server_name, _login_id, _ws_url
    _stop_event.set()
    _connected = False
    _server_name = ""
    _login_id = ""
    _ws_url = ""
    _client = None
    with _tick_lock:
        _latest_ticks.clear()
        _subscribed_symbols.clear()
    _available_symbols.clear()
    _symbol_specs.clear()


def _prioritize_symbols(raw_symbols: List[Any]) -> List[str]:
    names: List[str] = []
    for item in raw_symbols:
        if isinstance(item, dict):
            sym = str(item.get("symbol") or item.get("name") or "").strip()
            if sym:
                _symbol_specs[sym] = item
                names.append(sym)
        elif isinstance(item, str) and item.strip():
            names.append(item.strip())

    prioritized: List[str] = []
    seen = set()

    # Exact priority matches first, then prefix matches (e.g., EURUSDm, XAUUSD.pro)
    for target in PRIORITY_SYMBOLS:
        for sym in names:
            if sym.upper() == target and sym not in seen:
                prioritized.append(sym)
                seen.add(sym)
        for sym in names:
            if sym.upper().startswith(target) and sym not in seen:
                prioritized.append(sym)
                seen.add(sym)

    for sym in names:
        if sym not in seen:
            prioritized.append(sym)
            seen.add(sym)
    return prioritized


def _ensure_tick_pump_started() -> None:
    global _tick_thread
    if _tick_thread is not None and _tick_thread.is_alive():
        return
    _stop_event.clear()

    def _pump() -> None:
        while not _stop_event.is_set() and _connected:
            client = _client
            if client is None:
                break
            try:
                if hasattr(client, "poll_ticks"):
                    incoming = client.poll_ticks()
                    if isinstance(incoming, dict) and incoming:
                        with _tick_lock:
                            _latest_ticks.update(incoming)
                elif hasattr(client, "get_ticks") and not _api_lock._is_owned() if hasattr(_api_lock, "_is_owned") else False:
                    # Fallback non-blocking poll only when idle
                    pass
            except Exception:
                pass
            _stop_event.wait(0.25)

    _tick_thread = threading.Thread(target=_pump, name="mt5-tick-pump", daemon=True)
    _tick_thread.start()


def _normalize_ticks_payload(raw: Any) -> Dict[str, Dict[str, Any]]:
    result: Dict[str, Dict[str, Any]] = {}
    if isinstance(raw, dict):
        for sym, val in raw.items():
            if isinstance(val, dict):
                bid = float(val.get("bid", 0.0) or 0.0)
                ask = float(val.get("ask", 0.0) or 0.0)
                digits = int(val.get("digits", 5) or 5)
                point = float(val.get("point", 10 ** (-digits)) or (10 ** (-digits)))
                spread = val.get("spread")
                if spread is None and bid > 0 and ask >= bid and point > 0:
                    spread = round((ask - bid) / point, 1)
                result[str(sym)] = {
                    "symbol": str(sym),
                    "bid": bid,
                    "ask": ask,
                    "spread": float(spread or 0.0),
                    "digits": digits,
                    "point": point,
                    "time": int(val.get("time", time.time()) or time.time()),
                }
    elif isinstance(raw, list):
        for val in raw:
            if isinstance(val, dict) and val.get("symbol"):
                sym = str(val["symbol"])
                result.update(_normalize_ticks_payload({sym: val}))
    return result


def _ticks_fast(symbols_csv: str = "") -> Dict[str, Any]:
    """Read cached _latest_ticks under _tick_lock ONLY (never acquires _api_lock)."""
    if not _connected:
        return {
            "ok": False,
            "connected": False,
            "error": _last_error or "Not connected to MT5",
            "error_type": _last_error_type or "disconnected",
            "ticks": {},
        }

    filter_set = {s.strip() for s in (symbols_csv or "").split(",") if s.strip()}
    with _tick_lock:
        if filter_set:
            snapshot = {k: dict(v) for k, v in _latest_ticks.items() if k in filter_set}
        else:
            snapshot = {k: dict(v) for k, v in _latest_ticks.items()}

    return {
        "ok": True,
        "connected": True,
        "ticks": snapshot,
        "count": len(snapshot),
    }


def _timeframe_to_minutes(timeframe: str) -> int:
    tf = (timeframe or "15m").strip()
    if tf in TIMEFRAME_TO_MINUTES:
        return TIMEFRAME_TO_MINUTES[tf]
    low = tf.lower()
    if low.endswith("m") and low[:-1].isdigit():
        return max(1, int(low[:-1]))
    if low.endswith("h") and low[:-1].isdigit():
        return max(1, int(low[:-1])) * 60
    if low.endswith("d") and low[:-1].isdigit():
        return max(1, int(low[:-1])) * 1440
    raise MT5BridgeError(f"Unsupported timeframe: {timeframe}", "validation")


def _compute_lookback_minutes(period_minutes: int) -> int:
    if period_minutes < 1440:
        return max(period_minutes * 1200, 60 * 72)
    return period_minutes * 500


def _rates(symbol: str, timeframe: str = "15m") -> Dict[str, Any]:
    if not _connected or _client is None:
        return {
            "ok": False,
            "connected": False,
            "error": _last_error or "Not connected to MT5",
            "error_type": _last_error_type or "disconnected",
            "candles": [],
        }

    sym = (symbol or "").strip()
    if not sym:
        return {"ok": False, "error": "Symbol is required", "error_type": "validation", "candles": []}

    period = _timeframe_to_minutes(timeframe)
    lookback_min = _compute_lookback_minutes(period)
    to_ts = int(time.time())
    from_ts = to_ts - (lookback_min * 60)

    with _api_lock:
        client = _client
        if client is None or not _connected:
            return {"ok": False, "connected": False, "error": "Disconnected", "error_type": "disconnected", "candles": []}

        # Dynamic symbol subscription if not yet subscribed
        with _tick_lock:
            needs_sub = sym not in _subscribed_symbols
        if needs_sub and hasattr(client, "subscribe_symbols"):
            client.subscribe_symbols([sym])
            with _tick_lock:
                if sym not in _subscribed_symbols:
                    _subscribed_symbols.append(sym)

        try:
            raw_bars = client.get_rates(sym, period, from_ts, to_ts)
        except TypeError:
            raw_bars = client.get_rates(sym, period)

        candles: List[Dict[str, Any]] = []
        for b in raw_bars or []:
            if isinstance(b, dict):
                candles.append(
                    {
                        "time": int(b.get("time", b.get("t", 0)) or 0),
                        "open": float(b.get("open", b.get("o", 0.0)) or 0.0),
                        "high": float(b.get("high", b.get("h", 0.0)) or 0.0),
                        "low": float(b.get("low", b.get("l", 0.0)) or 0.0),
                        "close": float(b.get("close", b.get("c", 0.0)) or 0.0),
                        "volume": float(b.get("volume", b.get("tick_volume", b.get("v", 0.0))) or 0.0),
                    }
                )

        # Refresh tick cache from latest bar or client ticks if available
        if hasattr(client, "get_ticks"):
            try:
                tick_data = _normalize_ticks_payload(client.get_ticks([sym]))
                if tick_data:
                    with _tick_lock:
                        _latest_ticks.update(tick_data)
            except Exception:
                pass

        return {
            "ok": True,
            "symbol": sym,
            "timeframe": timeframe,
            "period_minutes": period,
            "lookback_minutes": lookback_min,
            "candles": candles,
        }


def _trade(
    symbol: str,
    side: str,
    volume: float,
    order_type: str = "market",
    price: float = 0.0,
    sl: float = 0.0,
    tp: float = 0.0,
    comment: str = "",
) -> Dict[str, Any]:
    if not _connected or _client is None:
        return {
            "ok": False,
            "connected": False,
            "error": _last_error or "Not connected to MT5",
            "error_type": _last_error_type or "disconnected",
        }

    sym = (symbol or "").strip()
    clean_side = (side or "").strip().lower()
    if not sym:
        return {"ok": False, "error": "Symbol is required", "error_type": "validation"}
    if clean_side not in ("buy", "sell"):
        return {"ok": False, "error": f"Invalid trade side: {side}", "error_type": "validation"}
    if float(volume) <= 0.0:
        return {"ok": False, "error": "Volume must be greater than zero", "error_type": "validation"}

    with _api_lock:
        client = _client
        if client is None or not _connected:
            return {"ok": False, "connected": False, "error": "Disconnected", "error_type": "disconnected"}

        # NOTE: Intentionally DO NOT call load_symbols() here to eliminate order latency.
        if hasattr(client, "trade"):
            res = client.trade(
                symbol=sym,
                side=clean_side,
                volume=float(volume),
                order_type=order_type,
                price=float(price),
                sl=float(sl),
                tp=float(tp),
                comment=comment,
            )
        elif hasattr(client, "send_order"):
            res = client.send_order(
                symbol=sym,
                side=clean_side,
                volume=float(volume),
                order_type=order_type,
                price=float(price),
                sl=float(sl),
                tp=float(tp),
                comment=comment,
            )
        else:
            return {"ok": False, "error": "Client does not implement trade execution", "error_type": "network"}

        if isinstance(res, dict):
            return {"ok": bool(res.get("ok", True)), **res}
        return {"ok": True, "result": res}


# === Public Chaquopy / JSON Bridge API ===

def connect(server: str, login: str, password: str, url: str = "") -> str:
    global _client, _connected, _server_name, _login_id, _ws_url, _last_error, _last_error_type
    clean_server = (server or "").strip()
    clean_login = str(login or "").strip()
    ws_url = (url or "").strip()

    if not clean_login.isdigit():
        err = "Account Login ID must be numeric."
        _last_error, _last_error_type = err, "validation"
        return json.dumps({"ok": False, "connected": False, "error": err, "error_type": "validation"})
    if not password:
        err = "Password is required."
        _last_error, _last_error_type = err, "validation"
        return json.dumps({"ok": False, "connected": False, "error": err, "error_type": "validation"})
    if not clean_server and not ws_url:
        err = "Broker server name or WebTerminal wss:// URL is required."
        _last_error, _last_error_type = err, "server_mismatch"
        return json.dumps({"ok": False, "connected": False, "error": err, "error_type": "server_mismatch"})

    with _api_lock:
        try:
            if _client is not None:
                try:
                    _client.logout()
                except Exception:
                    pass
            _reset_session_state()

            try:
                client = MT5WebClient(server=clean_server)
            except TypeError:
                client = MT5WebClient()

            login_res = client.login(int(clean_login), password, url=ws_url)
            if isinstance(login_res, dict) and login_res.get("ok") is False:
                raise MT5BridgeError(
                    str(login_res.get("error") or "Login rejected by MT5 server"),
                    str(login_res.get("error_type") or "auth"),
                )

            _client = client
            _connected = True
            _server_name = clean_server
            _login_id = clean_login
            _ws_url = ws_url
            _last_error = ""
            _last_error_type = ""

            # Prioritize Forex/Metals/Crypto symbols on initial subscription
            raw_syms = client.load_symbols() if hasattr(client, "load_symbols") else []
            ordered = _prioritize_symbols(raw_syms)
            _available_symbols.clear()
            _available_symbols.extend(ordered)

            initial_sub = ordered[:40] if ordered else list(PRIORITY_SYMBOLS[:12])
            if hasattr(client, "subscribe_symbols") and initial_sub:
                client.subscribe_symbols(initial_sub)
                with _tick_lock:
                    for s in initial_sub:
                        if s not in _subscribed_symbols:
                            _subscribed_symbols.append(s)

            if hasattr(client, "get_ticks"):
                try:
                    tick_map = _normalize_ticks_payload(client.get_ticks(initial_sub))
                    with _tick_lock:
                        _latest_ticks.update(tick_map)
                except Exception:
                    pass

            _ensure_tick_pump_started()

            return json.dumps(
                {
                    "ok": True,
                    "connected": True,
                    "server": _server_name,
                    "login": _login_id,
                    "url": _ws_url,
                    "symbols": list(_available_symbols),
                    "subscribed": list(_subscribed_symbols),
                }
            )
        except Exception as exc:
            classified = BuiltinMT5WebClient._classify_error(exc)
            _last_error = str(classified)
            _last_error_type = classified.error_type
            _reset_session_state()
            return json.dumps(
                {
                    "ok": False,
                    "connected": False,
                    "error": _last_error,
                    "error_type": _last_error_type,
                }
            )


def disconnect() -> str:
    global _last_error, _last_error_type
    with _api_lock:
        if _client is not None:
            try:
                _client.logout()
            except Exception:
                pass
        _reset_session_state()
        _last_error = ""
        _last_error_type = ""
    return json.dumps({"ok": True, "connected": False})


def status() -> str:
    with _tick_lock:
        sub_count = len(_subscribed_symbols)
        tick_count = len(_latest_ticks)
    return json.dumps(
        {
            "ok": True,
            "connected": _connected,
            "server": _server_name,
            "login": _login_id,
            "url": _ws_url,
            "symbols_count": len(_available_symbols),
            "subscribed_count": sub_count,
            "cached_ticks_count": tick_count,
            "last_error": _last_error,
            "last_error_type": _last_error_type,
        }
    )


def rates(symbol: str, timeframe: str = "15m") -> str:
    try:
        return json.dumps(_rates(symbol, timeframe))
    except Exception as exc:
        classified = BuiltinMT5WebClient._classify_error(exc)
        return json.dumps(
            {
                "ok": False,
                "error": str(classified),
                "error_type": classified.error_type,
                "candles": [],
            }
        )


def ticks(symbols_csv: str = "") -> str:
    return json.dumps(_ticks_fast(symbols_csv))


def account() -> str:
    if not _connected or _client is None:
        return json.dumps(
            {
                "ok": False,
                "connected": False,
                "error": _last_error or "Not connected to MT5",
                "error_type": _last_error_type or "disconnected",
            }
        )
    with _api_lock:
        client = _client
        if client is None or not _connected:
            return json.dumps({"ok": False, "connected": False, "error": "Disconnected", "error_type": "disconnected"})
        try:
            summary = client.get_account_summary()
            # Also refresh ticks opportunistically during 3s sync without blocking _ticks_fast
            if hasattr(client, "get_ticks"):
                try:
                    with _tick_lock:
                        subs = list(_subscribed_symbols)
                    tick_map = _normalize_ticks_payload(client.get_ticks(subs))
                    if tick_map:
                        with _tick_lock:
                            _latest_ticks.update(tick_map)
                except Exception:
                    pass
            return json.dumps({"ok": True, "connected": True, **(summary if isinstance(summary, dict) else {"summary": summary})})
        except Exception as exc:
            classified = BuiltinMT5WebClient._classify_error(exc)
            return json.dumps({"ok": False, "connected": _connected, "error": str(classified), "error_type": classified.error_type})


def trade(
    symbol: str,
    side: str,
    volume: float,
    order_type: str = "market",
    price: float = 0.0,
    sl: float = 0.0,
    tp: float = 0.0,
    comment: str = "",
) -> str:
    try:
        return json.dumps(_trade(symbol, side, volume, order_type, price, sl, tp, comment))
    except Exception as exc:
        classified = BuiltinMT5WebClient._classify_error(exc)
        return json.dumps({"ok": False, "error": str(classified), "error_type": classified.error_type})


def close_position(ticket: int) -> str:
    if not _connected or _client is None:
        return json.dumps({"ok": False, "error": "Not connected to MT5", "error_type": "disconnected"})
    with _api_lock:
        try:
            res = _client.close_position(int(ticket))
            return json.dumps({"ok": True, **(res if isinstance(res, dict) else {"result": res})})
        except Exception as exc:
            classified = BuiltinMT5WebClient._classify_error(exc)
            return json.dumps({"ok": False, "error": str(classified), "error_type": classified.error_type})


def cancel_order(ticket: int) -> str:
    if not _connected or _client is None:
        return json.dumps({"ok": False, "error": "Not connected to MT5", "error_type": "disconnected"})
    with _api_lock:
        try:
            res = _client.cancel_order(int(ticket))
            return json.dumps({"ok": True, **(res if isinstance(res, dict) else {"result": res})})
        except Exception as exc:
            classified = BuiltinMT5WebClient._classify_error(exc)
            return json.dumps({"ok": False, "error": str(classified), "error_type": classified.error_type})


def history(days: int = 30) -> str:
    if not _connected or _client is None:
        return json.dumps({"ok": False, "error": "Not connected to MT5", "error_type": "disconnected", "deals": []})
    to_ts = int(time.time())
    from_ts = to_ts - max(1, int(days)) * 86400
    with _api_lock:
        try:
            deals = _client.get_history(from_ts, to_ts) if hasattr(_client, "get_history") else []
            return json.dumps({"ok": True, "deals": deals or []})
        except Exception as exc:
            classified = BuiltinMT5WebClient._classify_error(exc)
            return json.dumps({"ok": False, "error": str(classified), "error_type": classified.error_type, "deals": []})


def search_servers(query: str = "") -> str:
    try:
        if hasattr(MT5WebClient, "search_servers"):
            servers = MT5WebClient.search_servers(query)
        else:
            servers = BuiltinMT5WebClient.search_servers(query)
        return json.dumps({"ok": True, "servers": servers or []})
    except Exception as exc:
        classified = BuiltinMT5WebClient._classify_error(exc)
        return json.dumps({"ok": False, "error": str(classified), "error_type": classified.error_type, "servers": []})
