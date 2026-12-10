package com.partybox

import fi.iki.elonen.NanoHTTPD
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONObject
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

class RoomServer(private val listener: Listener) {
    interface Listener {
        fun onCount(count: Int)
        fun onError(message: String)
    }

    companion object {
        private const val MAX_TOTAL_PLAYERS = 10
    }

    private val peers = ConcurrentHashMap.newKeySet<WebSocket>()
    private val names = ConcurrentHashMap<WebSocket, String>()
    @Volatile private var stopped = false

    private val tvPage = """<!doctype html>
<html lang="fa"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>PartyBox TV</title>
<style>
*{box-sizing:border-box}body{margin:0;background:#0e1220;color:#fff;font-family:Arial,sans-serif;display:grid;place-items:center;min-height:100vh;text-align:center}
main{width:min(92vw,1000px);padding:32px}h1{font-size:clamp(36px,7vw,72px);margin:0;color:#8db5ff}p{font-size:clamp(18px,3vw,28px);color:#d5def4}
#players{font-size:22px;margin:24px}#feed{display:flex;flex-wrap:wrap;gap:12px;justify-content:center}.pill{background:#26395f;padding:14px 22px;border-radius:18px;font-size:22px}
</style></head><body><main><h1>PARTYBOX</h1><p>اتاق محلی آماده است</p><div id="players">در انتظار اتصال دسته‌ها…</div><div id="feed"></div></main>
<script>
const ws=new WebSocket('ws://'+location.hostname+':8081');
const players=document.getElementById('players'),feed=document.getElementById('feed');
ws.onopen=()=>{players.textContent='اتصال سرور برقرار شد'};
ws.onclose=()=>{players.textContent='اتصال قطع شد؛ صفحه را تازه‌سازی کنید'};
ws.onmessage=e=>{try{const m=JSON.parse(e.data);if(m.type==='players')players.textContent='بازیکنان متصل: '+m.count;
if(m.type==='input'&&m.pressed){const el=document.createElement('span');el.className='pill';el.textContent=m.player+' : '+m.key;feed.prepend(el);while(feed.children.length>8)feed.lastChild.remove()}}catch(_){}};
</script></body></html>"""

    private val controllerPage = """<!doctype html>
<html lang="fa"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>PartyBox Controller</title>
<style>
body{margin:0;background:#10172a;color:white;font:18px Arial;text-align:center;padding:20px}
.pad{display:grid;grid-template-columns:repeat(3,1fr);gap:12px;max-width:420px;margin:25px auto}
.key{padding:28px 8px;background:#29416e;color:white;border:0;border-radius:18px;font-size:24px;touch-action:none}
input{padding:12px;font-size:18px;max-width:80vw}
</style></head><body><h1>دسته PartyBox</h1><input id="name" maxlength="20" placeholder="نام بازیکن" value="Player"><div id="state">در حال اتصال…</div>
<div class="pad"><button class="key" data-k="▲">▲</button><button class="key" data-k="A">A</button><button class="key" data-k="B">B</button><button class="key" data-k="◀">◀</button><button class="key" data-k="▼">▼</button><button class="key" data-k="▶">▶</button><button class="key" data-k="START">START</button></div>
<script>
const state=document.getElementById('state');let ws,retry=null;
function connect(){if(ws&&ws.readyState<=1)return;ws=new WebSocket('ws://'+location.hostname+':8081');
ws.onopen=()=>{state.textContent='متصل';ws.send(JSON.stringify({type:'hello',player:document.getElementById('name').value}))};
ws.onclose=()=>{state.textContent='قطع شد؛ تلاش مجدد…';retry=setTimeout(()=>{ws=null;connect()},1500)};
ws.onerror=()=>{state.textContent='خطا در اتصال'};
}
connect();
document.querySelectorAll('button').forEach(b=>{
 const send=pressed=>{if(ws&&ws.readyState===1)ws.send(JSON.stringify({type:'input',key:b.dataset.k,pressed}))};
 b.addEventListener('pointerdown',e=>{e.preventDefault();b.setPointerCapture(e.pointerId);send(true)});
 ['pointerup','pointercancel','lostpointercapture'].forEach(ev=>b.addEventListener(ev,()=>send(false)));
});
</script></body></html>"""

    private val http = object : NanoHTTPD(8080) {
        override fun serve(session: IHTTPSession): Response {
            val path = session.uri
            return when (path) {
                "/", "/tv" -> newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", tvPage)
                "/controller" -> newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", controllerPage)
                "/health" -> newFixedLengthResponse(Response.Status.OK, "text/plain; charset=utf-8", "PartyBox OK")
                else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain; charset=utf-8", "Not found")
            }
        }
    }

    private val socket = object : WebSocketServer(InetSocketAddress("0.0.0.0", 8081)) {
        override fun onOpen(conn: WebSocket, handshake: ClientHandshake) {
            if (peers.size >= MAX_TOTAL_PLAYERS - 1) {
                conn.close(1008, "Room is full")
                return
            }
            peers.add(conn)
            names[conn] = "Player ${peers.size + 1}"
            sendCount()
            conn.send(JSONObject().put("type", "welcome").toString())
        }

        override fun onClose(conn: WebSocket, code: Int, reason: String, remote: Boolean) {
            peers.remove(conn)
            names.remove(conn)
            sendCount()
        }

        override fun onMessage(conn: WebSocket, message: String) {
            try {
                val packet = JSONObject(message)
                when (packet.optString("type")) {
                    "hello" -> {
                        names[conn] = packet.optString("player", "Player").trim().take(20).ifBlank { "Player" }
                        conn.send(JSONObject().put("type", "hello").toString())
                    }
                    "input" -> {
                        val key = packet.optString("key").take(12)
                        if (key !in setOf("▲", "▼", "◀", "▶", "A", "B", "START")) return
                        val output = JSONObject()
                            .put("type", "input")
                            .put("player", names[conn] ?: "Player")
                            .put("key", key)
                            .put("pressed", packet.optBoolean("pressed", true))
                        broadcast(output.toString())
                    }
                }
            } catch (_: Exception) {
                // Ignore malformed client packets; never terminate the room for one bad message.
            }
        }

        override fun onError(conn: WebSocket?, ex: Exception) {
            if (!stopped) listener.onError(ex.message ?: "WebSocket error")
        }

        override fun onStart() = Unit
    }

    fun start() {
        http.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
        try {
            socket.start()
        } catch (error: Exception) {
            http.stop()
            throw error
        }
    }

    fun hostInput(key: String, pressed: Boolean) {
        if (key !in setOf("▲", "▼", "◀", "▶", "A", "B", "START")) return
        val message = JSONObject().put("type", "input").put("player", "Host")
            .put("key", key).put("pressed", pressed).toString()
        broadcast(message)
    }

    private fun broadcast(message: String) {
        peers.toList().forEach { peer -> if (peer.isOpen) runCatching { peer.send(message) } }
    }

    private fun sendCount() {
        val count = peers.size + 1
        broadcast(JSONObject().put("type", "players").put("count", count).toString())
        listener.onCount(count)
    }

    fun stop() {
        stopped = true
        runCatching { http.stop() }
        runCatching { socket.stop(1000) }
    }
}
