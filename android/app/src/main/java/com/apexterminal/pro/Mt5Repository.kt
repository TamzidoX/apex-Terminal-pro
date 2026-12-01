package com.apexterminal.pro

import com.chaquo.python.Python
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed interface BridgeResult<out T> {
    data class Success<T>(val data: T) : BridgeResult<T>
    data class Failure(val message: String, val errorType: String) : BridgeResult<Nothing>
}

data class ConnectResponse(
    val server: String,
    val login: String,
    val url: String,
    val symbols: List<String>
)

class Mt5Repository {

    private fun bridge() = Python.getInstance().getModule("mt5_bridge")

    suspend fun searchServers(query: String): BridgeResult<List<ServerEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = bridge().callAttr("search_servers", query).toString()
            val json = JSONObject(raw)
            if (!json.optBoolean("ok", false)) {
                return@withContext BridgeResult.Failure(
                    json.optString("error", "Failed to search servers"),
                    json.optString("error_type", "network")
                )
            }
            val arr = json.optJSONArray("servers") ?: JSONArray()
            val list = mutableListOf<ServerEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i)
                if (obj != null) {
                    list.add(ServerEntry(obj.optString("name"), obj.optString("company")))
                } else {
                    val name = arr.optString(i).trim()
                    if (name.isNotEmpty()) list.add(ServerEntry(name))
                }
            }
            BridgeResult.Success(list)
        }.getOrElse {
            BridgeResult.Failure(it.message ?: "Server search error", "network")
        }
    }

    suspend fun connect(
        server: String,
        login: String,
        password: String,
        url: String = ""
    ): BridgeResult<ConnectResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = bridge().callAttr("connect", server, login, password, url).toString()
            val json = JSONObject(raw)
            if (!json.optBoolean("ok", false)) {
                return@withContext BridgeResult.Failure(
                    json.optString("error", "Connection failed"),
                    json.optString("error_type", "network")
                )
            }
            val symArr = json.optJSONArray("symbols") ?: JSONArray()
            val syms = mutableListOf<String>()
            for (i in 0 until symArr.length()) {
                val s = symArr.optString(i).trim()
                if (s.isNotEmpty()) syms.add(s)
            }
            BridgeResult.Success(
                ConnectResponse(
                    server = json.optString("server", server),
                    login = json.optString("login", login),
                    url = json.optString("url", url),
                    symbols = syms
                )
            )
        }.getOrElse {
            BridgeResult.Failure(it.message ?: "Bridge invocation failed", "network")
        }
    }

    suspend fun disconnect(): Unit = withContext(Dispatchers.IO) {
        runCatching { bridge().callAttr("disconnect") }
    }

    suspend fun ticksFast(symbolsCsv: String = ""): BridgeResult<Map<String, SymbolQuote>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = bridge().callAttr("ticks", symbolsCsv).toString()
                val json = JSONObject(raw)
                if (!json.optBoolean("ok", false)) {
                    return@withContext BridgeResult.Failure(
                        json.optString("error", "Disconnected"),
                        json.optString("error_type", "disconnected")
                    )
                }
                val ticksObj = json.optJSONObject("ticks") ?: JSONObject()
                val map = mutableMapOf<String, SymbolQuote>()
                val keys = ticksObj.keys()
                while (keys.hasNext()) {
                    val sym = keys.next()
                    val t = ticksObj.optJSONObject(sym) ?: continue
                    map[sym] = SymbolQuote(
                        symbol = sym,
                        bid = t.optDouble("bid", 0.0),
                        ask = t.optDouble("ask", 0.0),
                        spread = t.optDouble("spread", 0.0),
                        digits = t.optInt("digits", 5),
                        point = t.optDouble("point", 0.00001),
                        time = t.optLong("time", 0L)
                    )
                }
                BridgeResult.Success(map)
            }.getOrElse {
                BridgeResult.Failure(it.message ?: "Tick fetch error", "network")
            }
        }

    suspend fun rates(symbol: String, timeframe: String): BridgeResult<List<Candle>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = bridge().callAttr("rates", symbol, timeframe).toString()
                val json = JSONObject(raw)
                if (!json.optBoolean("ok", false)) {
                    return@withContext BridgeResult.Failure(
                        json.optString("error", "Failed to load rates"),
                        json.optString("error_type", "network")
                    )
                }
                val arr = json.optJSONArray("candles") ?: JSONArray()
                val list = ArrayList<Candle>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    list.add(
                        Candle(
                            time = obj.optLong("time"),
                            open = obj.optDouble("open"),
                            high = obj.optDouble("high"),
                            low = obj.optDouble("low"),
                            close = obj.optDouble("close"),
                            volume = obj.optDouble("volume", 0.0)
                        )
                    )
                }
                BridgeResult.Success(list)
            }.getOrElse {
                BridgeResult.Failure(it.message ?: "Rates fetch error", "network")
            }
        }

    suspend fun account(): BridgeResult<AccountSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = bridge().callAttr("account").toString()
            val json = JSONObject(raw)
            if (!json.optBoolean("ok", false)) {
                return@withContext BridgeResult.Failure(
                    json.optString("error", "Account sync failed"),
                    json.optString("error_type", "network")
                )
            }
            val posArr = json.optJSONArray("positions") ?: JSONArray()
            val positions = mutableListOf<OpenPosition>()
            for (i in 0 until posArr.length()) {
                val p = posArr.optJSONObject(i) ?: continue
                val comment = p.optString("comment", "")
                val tfFromComment = Regex("\\[TF:([^\\]]+)]").find(comment)?.groupValues?.getOrNull(1) ?: "15m"
                positions.add(
                    OpenPosition(
                        ticket = p.optLong("ticket"),
                        symbol = p.optString("symbol"),
                        side = p.optString("side", p.optString("type", "BUY")).uppercase(),
                        volume = p.optDouble("volume"),
                        openPrice = p.optDouble("open_price", p.optDouble("price_open")),
                        currentPrice = p.optDouble("current_price", p.optDouble("price_current")),
                        sl = p.optDouble("sl", 0.0),
                        tp = p.optDouble("tp", 0.0),
                        profit = p.optDouble("profit", 0.0),
                        openTime = p.optLong("time", p.optLong("open_time", 0L)),
                        comment = comment,
                        timeframe = tfFromComment
                    )
                )
            }

            val ordArr = json.optJSONArray("orders") ?: JSONArray()
            val orders = mutableListOf<PendingOrder>()
            for (i in 0 until ordArr.length()) {
                val o = ordArr.optJSONObject(i) ?: continue
                orders.add(
                    PendingOrder(
                        ticket = o.optLong("ticket"),
                        symbol = o.optString("symbol"),
                        side = o.optString("side", "BUY").uppercase(),
                        orderType = o.optString("order_type", o.optString("type", "LIMIT")),
                        volume = o.optDouble("volume"),
                        price = o.optDouble("price", o.optDouble("price_open")),
                        sl = o.optDouble("sl", 0.0),
                        tp = o.optDouble("tp", 0.0),
                        time = o.optLong("time", 0L),
                        comment = o.optString("comment", "")
                    )
                )
            }

            BridgeResult.Success(
                AccountSummary(
                    balance = json.optDouble("balance", 0.0),
                    equity = json.optDouble("equity", 0.0),
                    margin = json.optDouble("margin", 0.0),
                    freeMargin = json.optDouble("free_margin", 0.0),
                    marginLevel = json.optDouble("margin_level", 0.0),
                    floatingProfit = json.optDouble("profit", json.optDouble("floating_profit", 0.0)),
                    positions = positions,
                    orders = orders
                )
            )
        }.getOrElse {
            BridgeResult.Failure(it.message ?: "Account parse error", "network")
        }
    }

    suspend fun history(days: Int = 30): BridgeResult<List<DealHistory>> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = bridge().callAttr("history", days).toString()
            val json = JSONObject(raw)
            if (!json.optBoolean("ok", false)) {
                return@withContext BridgeResult.Failure(
                    json.optString("error", "History fetch failed"),
                    json.optString("error_type", "network")
                )
            }
            val arr = json.optJSONArray("deals") ?: JSONArray()
            val list = mutableListOf<DealHistory>()
            for (i in 0 until arr.length()) {
                val d = arr.optJSONObject(i) ?: continue
                list.add(
                    DealHistory(
                        ticket = d.optLong("ticket"),
                        symbol = d.optString("symbol"),
                        side = d.optString("side", "BUY").uppercase(),
                        volume = d.optDouble("volume"),
                        price = d.optDouble("price"),
                        profit = d.optDouble("profit"),
                        time = d.optLong("time"),
                        comment = d.optString("comment", "")
                    )
                )
            }
            BridgeResult.Success(list.sortedByDescending { it.time })
        }.getOrElse {
            BridgeResult.Failure(it.message ?: "History error", "network")
        }
    }

    suspend fun trade(
        symbol: String,
        side: String,
        volume: Double,
        orderType: String = "market",
        price: Double = 0.0,
        sl: Double = 0.0,
        tp: Double = 0.0,
        comment: String = ""
    ): BridgeResult<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = bridge().callAttr(
                "trade",
                symbol,
                side,
                volume,
                orderType,
                price,
                sl,
                tp,
                comment
            ).toString()
            val json = JSONObject(raw)
            if (!json.optBoolean("ok", false)) {
                return@withContext BridgeResult.Failure(
                    json.optString("error", "Order rejected"),
                    json.optString("error_type", "network")
                )
            }
            BridgeResult.Success(json.optLong("ticket", 0L))
        }.getOrElse {
            BridgeResult.Failure(it.message ?: "Trade execution failed", "network")
        }
    }

    suspend fun closePosition(ticket: Long): BridgeResult<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = bridge().callAttr("close_position", ticket).toString()
            val json = JSONObject(raw)
            if (!json.optBoolean("ok", false)) {
                return@withContext BridgeResult.Failure(
                    json.optString("error", "Failed to close position"),
                    json.optString("error_type", "network")
                )
            }
            BridgeResult.Success(Unit)
        }.getOrElse {
            BridgeResult.Failure(it.message ?: "Close position error", "network")
        }
    }

    suspend fun cancelOrder(ticket: Long): BridgeResult<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = bridge().callAttr("cancel_order", ticket).toString()
            val json = JSONObject(raw)
            if (!json.optBoolean("ok", false)) {
                return@withContext BridgeResult.Failure(
                    json.optString("error", "Failed to cancel order"),
                    json.optString("error_type", "network")
                )
            }
            BridgeResult.Success(Unit)
        }.getOrElse {
            BridgeResult.Failure(it.message ?: "Cancel order error", "network")
        }
    }
}
