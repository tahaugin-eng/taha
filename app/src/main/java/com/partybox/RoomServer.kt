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
<html lang="fa" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"><meta name="theme-color" content="#090d18"><title>PartyBox Gamepad</title>
<style>
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}html,body{margin:0;width:100%;height:100%;overflow:hidden;background:radial-gradient(ellipse at 50% 0%,#1b2b4a,#090d18 72%);color:#f4f7ff;font-family:system-ui,Arial;touch-action:none;user-select:none}
body{display:flex;flex-direction:column;padding:env(safe-area-inset-top) 14px env(safe-area-inset-bottom);min-height:100dvh}
.top{height:54px;display:flex;align-items:center;justify-content:space-between;gap:8px}.brand{font-weight:900;letter-spacing:2px;color:#a9c8ff;font-size:16px}.status{font-size:12px;color:#ffcf70;background:#202b40;border-radius:20px;padding:7px 12px}.status.ok{color:#7dffbd}
.profile{display:flex;gap:8px;align-items:center;margin:2px auto 8px;width:min(100%,520px)}input{min-width:0;flex:1;background:#151f31;border:1px solid #334563;border-radius:12px;color:white;padding:10px 12px;font-size:14px;outline:none}
main{width:min(100%,680px);margin:auto;display:flex;flex-direction:column;gap:clamp(12px,3vh,28px);flex:1;justify-content:center;padding-bottom:10px}
.shoulders{display:flex;justify-content:space-between;gap:14px}.shoulders .key{width:30%;height:42px;border-radius:13px;font-size:13px}
.deck{display:grid;grid-template-columns:1fr 1fr;align-items:center;gap:clamp(10px,4vw,36px)}
.dpad{width:min(43vw,230px);height:min(43vw,230px);max-width:230px;max-height:230px;position:relative;margin:auto}
.key{border:0;color:#f8fbff;font-weight:900;box-shadow:inset 0 1px 0 #ffffff26,0 6px 16px #0006;touch-action:none;display:flex;align-items:center;justify-content:center}
.dir{position:absolute;background:linear-gradient(145deg,#344967,#1c2a42);border:1px solid #526989;font-size:clamp(22px,6vw,34px);width:34%;height:34%;border-radius:13px}
.up{top:0;left:33%}.down{bottom:0;left:33%}.left{left:0;top:33%}.right{right:0;top:33%}.center{position:absolute;left:35%;top:35%;width:30%;height:30%;background:#172338;border-radius:50%;border:1px solid #334b6e}
.actions{width:min(43vw,230px);height:min(43vw,230px);max-width:230px;max-height:230px;position:relative;margin:auto}
.face{position:absolute;width:39%;height:39%;border-radius:50%;font-size:clamp(18px,5vw,28px);border:2px solid #ffffff30}
.y{top:0;left:30%;background:linear-gradient(145deg,#f3bd46,#a96817)}.x{left:0;top:30%;background:linear-gradient(145deg,#5b9cff,#2456b0)}.b{right:0;top:30%;background:linear-gradient(145deg,#ff6d79,#a92243)}.a{bottom:0;left:30%;background:linear-gradient(145deg,#5be0a3,#16865e)}
.utility{display:flex;justify-content:center;gap:18px}.utility .key{min-width:94px;height:40px;border-radius:14px;background:linear-gradient(145deg,#394a66,#1b2940);font-size:12px;letter-spacing:1px}
.key.down,.key:active{transform:translateY(3px) scale(.96);filter:brightness(1.25);box-shadow:inset 0 3px 8px #0007}
.hint{text-align:center;color:#7286a6;font-size:11px;margin-top:3px}
@media (max-height:560px){.top{height:38px}.profile{margin-bottom:2px}main{gap:8px}.dpad,.actions{width:min(34vh,190px);height:min(34vh,190px)}.shoulders .key{height:32px}.utility .key{height:32px}}
</style></head><body>
<header class="top"><div class="brand">PARTYBOX <span style="color:#fff">/ GAMEPAD</span></div><div id="state" class="status">در حال اتصال…</div></header>
<div class="profile"><input id="name" maxlength="20" aria-label="نام بازیکن" placeholder="نام بازیکن" value="Player"><span style="font-size:11px;color:#8da2c3">بازیکن</span></div>
<main>
<div class="shoulders"><button class="key" data-k="L1">L1</button><button class="key" data-k="R1">R1</button></div>
<div class="deck">
<div class="dpad"><button class="key dir up" data-k="UP">▲</button><button class="key dir left" data-k="LEFT">◀</button><div class="center"></div><button class="key dir right" data-k="RIGHT">▶</button><button class="key dir down" data-k="DOWN">▼</button></div>
<div class="actions"><button class="key face y" data-k="Y">Y</button><button class="key face x" data-k="X">X</button><button class="key face b" data-k="B">B</button><button class="key face a" data-k="A">A</button></div>
</div>
<div class="utility"><button class="key" data-k="SELECT">SELECT</button><button class="key" data-k="START">START</button></div>
<div class="hint">برای حرکت و ضربه، دکمه‌ها را نگه دار؛ با رها کردن انگشت، ورودی آزاد می‌شود.</div>
</main>
<script>
const state=document.getElementById('state'),nameBox=document.getElementById('name');let ws=null,retry=null,held=new Set();
function send(key,pressed){if(ws&&ws.readyState===1)ws.send(JSON.stringify({type:'input',key,pressed}));}
function releaseAll(){for(const k of held)send(k,false);held.clear();document.querySelectorAll('.key.down').forEach(b=>b.classList.remove('down'))}
function connect(){if(ws&&(ws.readyState===0||ws.readyState===1))return;ws=new WebSocket('ws://'+location.hostname+':8081');
ws.onopen=()=>{state.textContent='متصل';state.classList.add('ok');ws.send(JSON.stringify({type:'hello',player:nameBox.value}))};
ws.onclose=()=>{state.textContent='اتصال مجدد…';state.classList.remove('ok');releaseAll();ws=null;clearTimeout(retry);retry=setTimeout(connect,1200)};
ws.onerror=()=>{state.textContent='خطای اتصال';state.classList.remove('ok')};
}
nameBox.addEventListener('change',()=>{if(ws&&ws.readyState===1)ws.send(JSON.stringify({type:'hello',player:nameBox.value}))});
document.querySelectorAll('[data-k]').forEach(btn=>{const key=btn.dataset.k;
btn.addEventListener('pointerdown',e=>{e.preventDefault();try{btn.setPointerCapture(e.pointerId)}catch(_){}if(!held.has(key)){held.add(key);btn.classList.add('down');send(key,true);if(navigator.vibrate)navigator.vibrate(12)}});
const up=()=>{if(held.has(key)){held.delete(key);btn.classList.remove('down');send(key,false)}};
['pointerup','pointercancel','lostpointercapture'].forEach(ev=>btn.addEventListener(ev,up));
});
window.addEventListener('blur',releaseAll);document.addEventListener('visibilitychange',()=>{if(document.hidden)releaseAll()});connect();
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
                        if (key !in setOf("UP", "DOWN", "LEFT", "RIGHT", "A", "B", "X", "Y", "L1", "R1", "START", "SELECT")) return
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
        if (key !in setOf("UP", "DOWN", "LEFT", "RIGHT", "A", "B", "X", "Y", "L1", "R1", "START", "SELECT")) return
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
