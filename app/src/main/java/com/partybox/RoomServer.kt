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
    private val roles = ConcurrentHashMap<WebSocket, String>()
    @Volatile private var stopped = false

    private val tvPage = """<!doctype html>
<html lang="fa" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="theme-color" content="#090e1b"><title>PartyBox | TV</title>
<style>
*{box-sizing:border-box}html,body{margin:0;min-height:100%;background:#090e1b;color:#f4f7ff;font-family:system-ui,Arial,sans-serif}body{min-height:100vh;background:radial-gradient(ellipse at 75% -10%,#243b64 0,transparent 42%),linear-gradient(145deg,#0b1220,#090e1b 65%)}.wrap{width:min(94vw,1500px);margin:auto;padding:clamp(22px,4vw,58px)}header{display:flex;align-items:center;justify-content:space-between;gap:24px;border-bottom:1px solid #ffffff16;padding-bottom:24px}.brand{font-size:clamp(22px,3vw,34px);font-weight:950;letter-spacing:3px;color:#a9c8ff}.tag{color:#9aabc8;font-size:clamp(12px,1.3vw,17px)}.status{border:1px solid #344765;background:#18263c;padding:10px 18px;border-radius:30px;color:#ffcf70;font-size:clamp(12px,1.2vw,16px)}.status.ok{color:#7dffbd;border-color:#28664f}.hero{padding:clamp(32px,6vw,82px) 0 34px;max-width:980px}.eyebrow{color:#8fb4ff;font-size:14px;letter-spacing:2px;font-weight:800}.hero h1{font-size:clamp(36px,6vw,76px);line-height:1.15;margin:15px 0}.hero p{color:#aab8d1;font-size:clamp(16px,2vw,23px);line-height:1.8;margin:0;max-width:850px}.stats{display:flex;gap:14px;flex-wrap:wrap;margin-top:30px}.stat{background:#17243a;border:1px solid #2a3c59;border-radius:18px;padding:15px 22px;min-width:170px}.stat strong{display:block;font-size:clamp(24px,3vw,34px);color:#fff}.stat span{color:#91a5c5;font-size:13px}.sectionhead{display:flex;align-items:end;justify-content:space-between;gap:20px;margin:32px 0 16px}.sectionhead h2{font-size:clamp(21px,2.4vw,30px);margin:0}.sectionhead p{color:#8296b8;margin:0;font-size:14px}.grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:16px}.tile{min-height:170px;border:1px solid #2a3c59;border-radius:22px;background:linear-gradient(145deg,#1b2b45,#111c2f);padding:24px;display:flex;flex-direction:column;justify-content:space-between}.tile .icon{font-size:30px}.tile h3{margin:14px 0 6px;font-size:20px}.tile p{margin:0;color:#91a5c5;font-size:14px;line-height:1.7}.tile.featured{background:linear-gradient(135deg,#203e6b,#17243a);border-color:#45689b}.feed{display:flex;flex-wrap:wrap;gap:10px;min-height:44px}.pill{background:#26395f;border:1px solid #405b83;padding:10px 16px;border-radius:14px;font-size:15px}.empty{color:#8296b8;background:#111c2e;border:1px dashed #344765;padding:20px;border-radius:16px;line-height:1.8}.games .game{cursor:pointer;text-align:right;color:#f4f7ff;font:inherit}.games .game:focus{outline:3px solid #8fb4ff}.games .game:nth-child(2){background:linear-gradient(145deg,#50305d,#1c203c)}.games .game:nth-child(3){background:linear-gradient(145deg,#15534f,#122a39)}#gamePanel{gap:12px}.foot{margin-top:42px;padding-top:18px;border-top:1px solid #ffffff16;color:#647895;font-size:12px;display:flex;justify-content:space-between;gap:12px;flex-wrap:wrap}
@media(max-width:850px){.grid{grid-template-columns:1fr 1fr}}@media(max-width:560px){header{align-items:flex-start;flex-direction:column}.grid{grid-template-columns:1fr}.stat{flex:1}.hero{padding-top:35px}}
</style></head><body><div class="wrap">
<header><div><div class="brand">PARTYBOX</div><div class="tag">کنسول بازی گروهی شما</div></div><div id="state" class="status">در حال اتصال به اتاق…</div></header>
<section class="hero"><div class="eyebrow">TV CONSOLE · LOCAL PARTY</div><h1>شب بازی شروع می‌شود.</h1><p>گوشی‌ها را به دسته تبدیل کنید، بازیکن‌ها را دور هم جمع کنید و بازی را روی صفحهٔ بزرگ تجربه کنید.</p>
<div class="stats"><div class="stat"><strong id="players">۱</strong><span>بازیکن در اتاق</span></div><div class="stat"><strong>۱۰</strong><span>ظرفیت کل اتاق</span></div><div class="stat"><strong>LAN</strong><span>شبکهٔ محلی</span></div></div></section>
<div class="sectionhead"><div><h2>منوی اصلی</h2><p>با کنترل تلویزیون یا ریموت بین بخش‌ها حرکت کنید.</p></div></div>
<div class="sectionhead"><div><h2>کتابخانهٔ بازی‌ها</h2><p>یک بازی انتخاب کن و با دستهٔ موبایل رقابت کن.</p></div></div>
<section class="grid games">
<button class="tile featured game" data-game="tap"><div class="icon">⚡</div><div><h3>ضربهٔ نهایی</h3><p>دکمه‌های رنگی را سریع بزن؛ اولین بازیکن با ۱۵ ضربه برنده است.</p><b>۲ تا ۱۰ نفر · سرعتی</b></div></button>
<button class="tile game" data-game="reaction"><div class="icon">🟢</div><div><h3>واکنش سریع</h3><p>منتظر چراغ سبز بمان؛ اولین نفری که A را بزند برنده می‌شود.</p><b>۲ تا ۱۰ نفر · واکنشی</b></div></button>
<button class="tile game" data-game="direction"><div class="icon">🧭</div><div><h3>جهت‌یاب</h3><p>جهت خواسته‌شده را با D-pad بزن و ۸ امتیاز بگیر.</p><b>۲ تا ۱۰ نفر · مهارتی</b></div></button>
</section>
<section id="gamePanel" class="tile" style="display:none;margin-top:18px;text-align:center">
<button id="backLibrary" style="align-self:flex-start;background:#26395f;color:white;border:0;border-radius:12px;padding:10px 16px">بازگشت به کتابخانه</button>
<div id="gameIcon" style="font-size:64px">⚡</div><h2 id="gameTitle">بازی</h2><p id="gameMessage">برای شروع آماده‌ای؟</p>
<div id="gameScores" class="feed"></div><button id="gameStart" style="background:#dce9ff;color:#12213a;border:0;border-radius:12px;padding:13px 24px;font-weight:900">شروع مسابقه</button>
</section>
<section class="tile" style="margin-top:18px"><h3>بازیکنان اتاق</h3><p id="playerNames">در انتظار پیوستن بازیکنان…</p></section>
<div class="sectionhead"><div><h2>فعالیت کنترلرها</h2><p>ورودی‌های اخیر بازیکنان</p></div></div><div id="feed" class="feed"><div class="empty">وقتی بازیکنی دکمه‌ای را فشار دهد، رویداد آن اینجا دیده می‌شود.</div></div>
<footer class="foot"><span>PARTYBOX · TV DISPLAY</span><span>برای خروج، این صفحه را ببندید.</span></footer>
</div>
<script>
const state=document.getElementById('state'),players=document.getElementById('players'),playerNames=document.getElementById('playerNames'),feed=document.getElementById('feed');
const ws=new WebSocket('ws://'+location.hostname+':8081');
ws.onopen=()=>{state.textContent='● اتاق متصل است';state.classList.add('ok');ws.send(JSON.stringify({type:'hello',role:'tv',player:'TV'}))};
ws.onclose=()=>{state.textContent='اتصال قطع شد · در حال تلاش مجدد';state.classList.remove('ok');setTimeout(()=>location.reload(),2500)};
ws.onmessage=e=>{try{const m=JSON.parse(e.data);if(m.type==='players'){players.textContent=m.count;playerNames.textContent=m.count>1?'بازیکنان به اتاق متصل‌اند.':'فعلاً فقط میزبان در اتاق است.'}
if(m.type==='input'&&m.pressed){gameInput(m.player||'Player',m.key);const empty=feed.querySelector('.empty');if(empty)empty.remove();const el=document.createElement('span');el.className='pill';el.textContent=m.player+' · '+m.key;feed.prepend(el);while(feed.children.length>10)feed.lastChild.remove()}}catch(_){}};

let activeGame='',playing=false,scoreMap={},goTime=0,targetDir='',gameTimer=null;
const gamePanel=document.getElementById('gamePanel'),gameIcon=document.getElementById('gameIcon'),gameTitle=document.getElementById('gameTitle'),gameMessage=document.getElementById('gameMessage'),gameScores=document.getElementById('gameScores');
function openGame(g){activeGame=g;playing=false;scoreMap={};gamePanel.style.display='flex';gamePanel.style.flexDirection='column';gamePanel.scrollIntoView({behavior:'smooth'});const c={tap:['ضربهٔ نهایی','⚡','A/B/X/Y را سریع بزن؛ اولین بازیکن با ۱۵ ضربه برنده است.'],reaction:['واکنش سریع','🟢','شروع را بزن و تا چراغ سبز صبر کن؛ بعد A را فشار بده.'],direction:['جهت‌یاب','🧭','جهت نشان‌داده‌شده را با D-pad بزن؛ ۸ پاسخ درست برای برد.']}[g];gameTitle.textContent=c[0];gameIcon.textContent=c[1];gameMessage.textContent=c[2];gameScores.textContent='';document.getElementById('gameStart').textContent='شروع مسابقه'}
function beginGame(){clearTimeout(gameTimer);playing=true;scoreMap={};gameScores.textContent='';document.getElementById('gameStart').textContent='شروع دوباره';if(activeGame==='tap'){gameIcon.textContent='۱۵';gameMessage.textContent='شروع! هر دکمهٔ رنگی یک امتیاز.'}if(activeGame==='reaction'){gameIcon.textContent='…';gameMessage.textContent='آماده باش… هنوز نزن!';goTime=0;gameTimer=setTimeout(()=>{if(playing){goTime=Date.now();gameIcon.textContent='🟢';gameMessage.textContent='حالا! A را بزن!'}},1800+Math.random()*2800)}if(activeGame==='direction'){targetDir=['UP','DOWN','LEFT','RIGHT'][Math.floor(Math.random()*4)];showDirection()}}
function showDirection(){gameIcon.textContent={UP:'⬆️',DOWN:'⬇️',LEFT:'⬅️',RIGHT:'➡️'}[targetDir];gameMessage.textContent='جهت درست را فشار بده؛ ۸ امتیاز برای برد.'}
function drawScores(){gameScores.innerHTML='';Object.keys(scoreMap).forEach(n=>{const el=document.createElement('span');el.className='pill';el.textContent=n+' · '+(scoreMap[n].time?scoreMap[n].time+' ms':scoreMap[n].early?'خطا':scoreMap[n].score);gameScores.append(el)})}
function finishGame(msg){if(!playing)return;playing=false;clearTimeout(gameTimer);gameIcon.textContent='🏆';gameMessage.textContent=msg}
function gameInput(n,k){if(!playing)return;if(activeGame==='tap'&&['A','B','X','Y'].includes(k)){scoreMap[n]??={score:0};scoreMap[n].score++;drawScores();if(scoreMap[n].score>=15)finishGame(n+' برنده شد! 🏆')}else if(activeGame==='reaction'&&k==='A'){if(!goTime){scoreMap[n]={early:true};drawScores();gameMessage.textContent=n+' زود زد؛ منتظر چراغ سبز بمان!'}else{scoreMap[n]={time:Date.now()-goTime};drawScores();finishGame(n+' برنده شد · '+scoreMap[n].time+' ms')}}else if(activeGame==='direction'&&['UP','DOWN','LEFT','RIGHT'].includes(k)&&k===targetDir){scoreMap[n]??={score:0};scoreMap[n].score++;drawScores();if(scoreMap[n].score>=8)finishGame(n+' برنده شد! 🏆');else{targetDir=['UP','DOWN','LEFT','RIGHT'].filter(x=>x!==targetDir)[Math.floor(Math.random()*3)];showDirection()}}}
document.querySelectorAll('[data-game]').forEach(b=>b.addEventListener('click',()=>openGame(b.dataset.game)));
document.getElementById('backLibrary').onclick=()=>{playing=false;clearTimeout(gameTimer);gamePanel.style.display='none'};
document.getElementById('gameStart').onclick=beginGame;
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
            peers.add(conn)
            names[conn] = "Player"
            roles[conn] = "pending"
            conn.send(JSONObject().put("type", "welcome").toString())
        }

        override fun onClose(conn: WebSocket, code: Int, reason: String, remote: Boolean) {
            peers.remove(conn)
            names.remove(conn)
            roles.remove(conn)
            sendCount()
        }

        override fun onMessage(conn: WebSocket, message: String) {
            try {
                val packet = JSONObject(message)
                when (packet.optString("type")) {
                    "hello" -> {
                        val role = packet.optString("role", "controller")
                        if (role == "controller" && roles[conn] != "controller" && roles.values.count { it == "controller" } >= MAX_TOTAL_PLAYERS - 1) {
                            conn.close(1008, "Room is full")
                            return
                        }
                        roles[conn] = if (role == "tv") "tv" else "controller"
                        names[conn] = packet.optString("player", "Player").trim().take(20).ifBlank { "Player" }
                        sendCount()
                        conn.send(JSONObject().put("type", "hello").toString())
                    }
                    "input" -> {
                        if (roles[conn] != "controller") return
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
        val count = roles.values.count { it == "controller" } + 1
        broadcast(JSONObject().put("type", "players").put("count", count).toString())
        listener.onCount(count)
    }

    fun stop() {
        stopped = true
        runCatching { http.stop() }
        runCatching { socket.stop(1000) }
    }
}
