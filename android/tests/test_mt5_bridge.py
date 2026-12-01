import json
import os
import sys
import threading
import time
import unittest
from unittest.mock import patch

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "python")))
import mt5_bridge  # noqa: E402


class FakeMT5WebClient:
    def __init__(self, server=""):
        self.server = server
        self.login_calls = []
        self.load_symbols_calls = 0
        self.subscribed_batches = []
        self.rates_calls = []
        self.trade_calls = []
        self.slow_rates_event = threading.Event()
        self.allow_rates_finish = threading.Event()
        self.allow_rates_finish.set()
        self.symbols_data = [
            {"symbol": "AUS200", "digits": 1},
            {"symbol": "XAUUSD", "digits": 2},
            {"symbol": "EURUSD", "digits": 5},
            {"symbol": "BTCUSD", "digits": 2},
            {"symbol": "USDJPY", "digits": 3},
            {"symbol": "NZDCAD", "digits": 5},
        ]
        self.ticks_data = {
            "EURUSD": {"bid": 1.08500, "ask": 1.08512, "digits": 5, "point": 0.00001},
            "XAUUSD": {"bid": 2650.10, "ask": 2650.45, "digits": 2, "point": 0.01},
        }

    def login(self, login, password, url=""):
        self.login_calls.append((login, password, url))
        if password == "bad":
            raise mt5_bridge.MT5BridgeError("Invalid account credentials", "auth")
        return {"ok": True}

    def logout(self):
        pass

    def load_symbols(self):
        self.load_symbols_calls += 1
        return list(self.symbols_data)

    def subscribe_symbols(self, symbols):
        self.subscribed_batches.append(list(symbols))
        return list(symbols)

    def get_ticks(self, symbols=None):
        return dict(self.ticks_data)

    def get_rates(self, symbol, period_minutes, from_ts, to_ts):
        self.rates_calls.append((symbol, period_minutes, from_ts, to_ts))
        self.slow_rates_event.set()
        self.allow_rates_finish.wait(timeout=3.0)
        return [
            {
                "time": to_ts - 900,
                "open": 1.0840,
                "high": 1.0855,
                "low": 1.0835,
                "close": 1.0850,
                "volume": 140,
            }
        ]

    def get_account_summary(self):
        return {
            "balance": 10000.0,
            "equity": 10125.0,
            "margin": 200.0,
            "free_margin": 9925.0,
            "margin_level": 5062.5,
            "profit": 125.0,
            "positions": [],
            "orders": [],
        }

    def trade(self, symbol, side, volume, order_type="market", price=0.0, sl=0.0, tp=0.0, comment=""):
        self.trade_calls.append(
            {
                "symbol": symbol,
                "side": side,
                "volume": volume,
                "order_type": order_type,
                "price": price,
                "sl": sl,
                "tp": tp,
                "comment": comment,
            }
        )
        return {"ok": True, "ticket": 998877}

    @staticmethod
    def search_servers(query=""):
        return [{"name": "DemoBroker-Live", "company": "DemoBroker"}] if "demo" in query.lower() else []


class TestMT5Bridge(unittest.TestCase):
    def setUp(self):
        mt5_bridge.disconnect()

    def tearDown(self):
        mt5_bridge.disconnect()

    def test_disconnected_honesty(self):
        res = json.loads(mt5_bridge.ticks())
        self.assertFalse(res["ok"])
        self.assertFalse(res["connected"])
        self.assertEqual(res["ticks"], {})

        acc = json.loads(mt5_bridge.account())
        self.assertFalse(acc["ok"])

        rts = json.loads(mt5_bridge.rates("EURUSD", "15m"))
        self.assertFalse(rts["ok"])
        self.assertEqual(rts["candles"], [])

    def test_connect_passes_optional_url_and_prioritizes_majors(self):
        created = []

        def factory(server=""):
            inst = FakeMT5WebClient(server=server)
            created.append(inst)
            return inst

        with patch.object(mt5_bridge, "MT5WebClient", side_effect=factory):
            resp = json.loads(
                mt5_bridge.connect(
                    "MyBroker-Server",
                    "123456",
                    "secret123",
                    url="wss://mt5.mybroker.com/ws",
                )
            )

        self.assertTrue(resp["ok"])
        self.assertTrue(resp["connected"])
        self.assertEqual(resp["url"], "wss://mt5.mybroker.com/ws")
        client = created[0]
        self.assertEqual(client.login_calls, [(123456, "secret123", "wss://mt5.mybroker.com/ws")])

        # Priority symbols EURUSD, USDJPY, XAUUSD, BTCUSD must appear before AUS200 / NZDCAD
        sub_list = client.subscribed_batches[0]
        self.assertLess(sub_list.index("EURUSD"), sub_list.index("AUS200"))
        self.assertLess(sub_list.index("XAUUSD"), sub_list.index("NZDCAD"))

    def test_connect_default_empty_url(self):
        created = []

        def factory(server=""):
            inst = FakeMT5WebClient(server=server)
            created.append(inst)
            return inst

        with patch.object(mt5_bridge, "MT5WebClient", side_effect=factory):
            resp = json.loads(mt5_bridge.connect("Standard-Server", "654321", "pass"))

        self.assertTrue(resp["ok"])
        self.assertEqual(created[0].login_calls, [(654321, "pass", "")])

    def test_ticks_fast_never_blocks_on_api_lock(self):
        created = []

        def factory(server=""):
            inst = FakeMT5WebClient(server=server)
            created.append(inst)
            return inst

        with patch.object(mt5_bridge, "MT5WebClient", side_effect=factory):
            mt5_bridge.connect("Standard-Server", "1001", "pw")
            client = created[0]
            client.allow_rates_finish.clear()

            rates_result = {}

            def run_slow_rates():
                rates_result["data"] = json.loads(mt5_bridge.rates("EURUSD", "15m"))

            t = threading.Thread(target=run_slow_rates)
            t.start()
            self.assertTrue(client.slow_rates_event.wait(timeout=2.0), "rates() should enter get_rates")

            # While _api_lock is held inside get_rates(), _ticks_fast() must return almost instantly
            start = time.perf_counter()
            fast_res = mt5_bridge._ticks_fast("EURUSD")
            elapsed = time.perf_counter() - start

            self.assertTrue(fast_res["ok"])
            self.assertIn("EURUSD", fast_res["ticks"])
            self.assertLess(elapsed, 0.1, f"_ticks_fast blocked for {elapsed:.3f}s")

            client.allow_rates_finish.set()
            t.join(timeout=2.0)
            self.assertTrue(rates_result["data"]["ok"])

    def test_dynamic_symbol_subscription_and_weekend_lookback(self):
        created = []

        def factory(server=""):
            inst = FakeMT5WebClient(server=server)
            inst.symbols_data = [{"symbol": "EURUSD"}]
            created.append(inst)
            return inst

        with patch.object(mt5_bridge, "MT5WebClient", side_effect=factory):
            mt5_bridge.connect("Standard-Server", "1001", "pw")
            client = created[0]

            # Request a symbol not in initial _subscribed_symbols
            rts_1m = json.loads(mt5_bridge.rates("GBPNZD", "1m"))
            self.assertTrue(rts_1m["ok"])
            self.assertIn(["GBPNZD"], client.subscribed_batches)
            # Weekend lookback for 1m: max(1 * 1200, 60 * 72) = 4320 minutes (72h)
            self.assertGreaterEqual(rts_1m["lookback_minutes"], 60 * 72)

            rts_1d = json.loads(mt5_bridge.rates("GBPNZD", "1d"))
            self.assertTrue(rts_1d["ok"])
            self.assertGreaterEqual(rts_1d["lookback_minutes"], 1440 * 500)

    def test_trade_does_not_call_redundant_load_symbols(self):
        created = []

        def factory(server=""):
            inst = FakeMT5WebClient(server=server)
            created.append(inst)
            return inst

        with patch.object(mt5_bridge, "MT5WebClient", side_effect=factory):
            mt5_bridge.connect("Standard-Server", "1001", "pw")
            client = created[0]
            calls_after_connect = client.load_symbols_calls

            trade_res = json.loads(mt5_bridge.trade("EURUSD", "buy", 0.10, sl=1.0800, tp=1.0950))
            self.assertTrue(trade_res["ok"])
            self.assertEqual(client.load_symbols_calls, calls_after_connect)
            self.assertEqual(len(client.trade_calls), 1)
            self.assertEqual(client.trade_calls[0]["symbol"], "EURUSD")

    def test_auth_error_surfaces_honestly(self):
        def factory(server=""):
            return FakeMT5WebClient(server=server)

        with patch.object(mt5_bridge, "MT5WebClient", side_effect=factory):
            res = json.loads(mt5_bridge.connect("Demo-Server", "1001", "bad"))
        self.assertFalse(res["ok"])
        self.assertFalse(res["connected"])
        self.assertEqual(res["error_type"], "auth")
        self.assertIn("Invalid account", res["error"])

    def test_search_servers_and_status(self):
        with patch.object(mt5_bridge, "MT5WebClient", FakeMT5WebClient):
            res = json.loads(mt5_bridge.search_servers("Demo"))
            self.assertTrue(res["ok"])
            self.assertEqual(res["servers"][0]["name"], "DemoBroker-Live")
            st = json.loads(mt5_bridge.status())
            self.assertTrue(st["ok"])
            self.assertFalse(st["connected"])


if __name__ == "__main__":
    unittest.main()
