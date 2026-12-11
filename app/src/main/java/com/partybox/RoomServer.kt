package com.partybox

import fi.iki.elonen.NanoHTTPD
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Inet4Address
import java.net.NetworkInterface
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

:root{--pb-glow:#789fff}.wrap{width:min(94vw,1600px);padding:clamp(24px,3vw,52px)}body{background:radial-gradient(ellipse at 12% 0%,#243b694d,transparent 34%),radial-gradient(ellipse at 90% 15%,#5940a52b,transparent 30%),linear-gradient(145deg,#0b1220,#0d1526 55%,#090f1c)}
.brand{letter-spacing:2px;color:#dce8ff}.hero{max-width:none;padding:clamp(28px,4vw,56px) 0 24px}.hero h1{font-size:clamp(40px,5.5vw,78px);letter-spacing:-1px}.stats .stat{background:linear-gradient(145deg,#192943,#111c30);border-color:#2c4264;border-radius:18px}.tile{border-radius:24px;background:linear-gradient(145deg,#1b2b45,#111c30);border-color:#2a3d5e;box-shadow:0 12px 30px #0003}.games .game{min-height:clamp(190px,18vw,250px);transition:transform .18s,border-color .18s,box-shadow .18s}.games .game:hover,.games .game:focus-visible{transform:translateY(-5px);border-color:#789fff;box-shadow:0 18px 38px #0006,0 0 0 3px #789fff30;outline:none}
.joinCard{display:grid;grid-template-columns:1fr auto;align-items:center;gap:24px;margin:8px 0 26px;padding:clamp(22px,2.4vw,34px);border:1px solid #3a4f75;border-radius:28px;background:linear-gradient(145deg,#1c2d4a,#111b30);box-shadow:0 22px 60px #0005}.joinCard h2{font-size:clamp(22px,2vw,30px);margin:0 0 8px}.joinCard p{color:#aab9d1;font-size:clamp(13px,1.1vw,16px);line-height:1.8;margin:0}.joinUrl{direction:ltr;text-align:left;color:#dce8ff!important;font-weight:800;margin-top:12px!important;overflow-wrap:anywhere}.qrTv{width:clamp(145px,15vw,210px);aspect-ratio:1;padding:8px;background:#fff;border-radius:18px;box-shadow:0 12px 34px #0006}.qrTv img{width:100%;height:100%;display:block}
@media(max-width:650px){.joinCard{grid-template-columns:1fr;text-align:center}.qrTv{margin:auto}.joinUrl{text-align:center}}@media(prefers-reduced-motion:reduce){*,*:before,*:after{animation:none!important;transition:none!important}}
</style></head><body><div class="wrap">
<header><div><div class="brand">PARTYBOX</div><div class="tag">کنسول بازی گروهی شما</div></div><div id="state" class="status">در حال اتصال به اتاق…</div></header>
<section class="hero"><div class="eyebrow">TV CONSOLE · LOCAL PARTY</div><h1>شب بازی شروع می‌شود.</h1><p>گوشی‌ها را به دسته تبدیل کنید، بازیکن‌ها را دور هم جمع کنید و بازی را روی صفحهٔ بزرگ تجربه کنید.</p>
<div class="stats"><div class="stat"><strong id="players">۱</strong><span>بازیکن در اتاق</span></div><div class="stat"><strong>۱۰</strong><span>ظرفیت کل اتاق</span></div><div class="stat"><strong>LAN</strong><span>شبکهٔ محلی</span></div></div></section>
<section class="joinCard"><div><h2>به بازی ملحق شو</h2><p>با دوربین گوشی کد QR را اسکن کن تا صفحهٔ دسته باز شود. نامت را وارد کن و آمادهٔ رقابت شو.</p><p id="tvJoinUrl" class="joinUrl"></p></div><div class="qrTv"><img src="/qr.svg" alt="کد QR اتصال بازیکنان"></div></section>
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
document.getElementById('tvJoinUrl').textContent='http://'+location.hostname+':8080/controller';
const ws=new WebSocket('ws://'+location.hostname+':8081');
ws.onopen=()=>{state.textContent='● اتاق متصل است';state.classList.add('ok');ws.send(JSON.stringify({type:'hello',role:'tv',player:'TV'}))};
ws.onclose=()=>{state.textContent='اتصال قطع شد · در حال تلاش مجدد';state.classList.remove('ok');setTimeout(()=>location.reload(),2500)};
ws.onmessage=e=>{try{const m=JSON.parse(e.data);if(m.type==='players'){players.textContent=m.count;playerNames.textContent=m.count>1?'بازیکنان به اتاق متصل‌اند.':'فعلاً فقط میزبان در اتاق است.'}
if(m.type==='input'){window.dispatchEvent(new CustomEvent('partyboxinput',{detail:m}));if(m.pressed){if(m.key!=='JOYSTICK')gameInput(m.player||'Player',m.key);const empty=feed.querySelector('.empty');if(empty)empty.remove();const el=document.createElement('span');el.className='pill';el.textContent=m.player+' · '+(m.key==='JOYSTICK'?'جویستیک '+Number(m.x||0).toFixed(2)+', '+Number(m.y||0).toFixed(2):m.key);feed.prepend(el);while(feed.children.length>10)feed.lastChild.remove()}}}catch(_){}};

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
<html lang="fa" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no,viewport-fit=cover"><meta name="theme-color" content="#080e1c"><title>PartyBox Controller</title>
<style>
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}html,body{margin:0;width:100%;height:100%;overflow:hidden;background:#080e1c;color:#f5f7fc;font-family:system-ui,Arial;touch-action:none;user-select:none}
body{display:flex;flex-direction:column;padding:env(safe-area-inset-top) 2.2vw env(safe-area-inset-bottom);min-height:100dvh}
.top{height:clamp(34px,7vh,54px);display:flex;align-items:center;justify-content:space-between;flex:none}.brand{font-weight:900;letter-spacing:1px;font-size:clamp(14px,2.2vh,20px);color:#f5f7fc}.status{font-size:clamp(10px,1.6vh,13px);color:#aebbd0}
main{width:100%;max-width:1500px;margin:auto;flex:1;min-height:0;display:grid;grid-template-columns:1fr 1.65fr 1fr;grid-template-rows:1fr auto;align-items:center;gap:1.2vw 2vw;padding:1vh 0}
.shoulders{grid-column:1/4;grid-row:1;align-self:start;display:flex;justify-content:space-between;gap:2vw;pointer-events:none}
.key{border:1px solid #425a7d;color:#f8fbff;font-weight:850;box-shadow:inset 0 1px 0 #ffffff20,0 5px 15px #0006;touch-action:none;display:flex;align-items:center;justify-content:center;background:linear-gradient(145deg,#243650,#14233b);user-select:none}
.shoulders .key{pointer-events:auto;width:14%;height:clamp(34px,8vh,62px);border-radius:999px;font-size:clamp(14px,2.6vh,22px)}
.joystick{grid-column:1;grid-row:1;align-self:center;justify-self:center;width:min(25vw,42vh);height:min(25vw,42vh);max-width:360px;max-height:360px;min-width:150px;min-height:150px;position:relative;margin-top:3vh;border-radius:50%;border:2px solid #526b91;background:radial-gradient(circle at 38% 30%,#293e5e,#142139 68%,#0d1729);box-shadow:0 0 0 8px #17253c,0 18px 38px #0008,inset 0 4px 18px #0009;touch-action:none;user-select:none;overflow:hidden}.joystick:before{content:"";position:absolute;inset:13%;border-radius:50%;border:1px dashed #8ca5ca55;background:radial-gradient(circle,#7895c51a 1px,transparent 2px);background-size:12px 12px;pointer-events:none}.joyRing{position:absolute;inset:26%;border:1px solid #91a9ce35;border-radius:50%;pointer-events:none}.joyKnob{position:absolute;left:50%;top:50%;width:38%;height:38%;transform:translate(-50%,-50%);border-radius:50%;background:radial-gradient(circle at 35% 28%,#91b9ff,#426ca8 58%,#203b64);border:2px solid #a8c8ff88;box-shadow:0 9px 20px #0009,inset 0 3px 8px #ffffff55;pointer-events:none;transition:left .16s ease-out,top .16s ease-out,filter .12s}.joystick.active .joyKnob{transition:none;filter:brightness(1.18);box-shadow:0 0 0 7px #79aaff20,0 9px 20px #0009,inset 0 3px 8px #ffffff55}.joyHint{position:absolute;left:0;right:0;bottom:9%;text-align:center;color:#a9bddb;font-size:clamp(10px,1.5vh,13px);font-weight:750;letter-spacing:1px;pointer-events:none}
.touchArea{grid-column:2;grid-row:1;align-self:center;justify-self:center;width:100%;height:min(48vh,330px);min-height:130px;border-radius:34px;border:3px solid #354968;background:radial-gradient(ellipse at 50% 30%,#202e48,#121d31 75%);box-shadow:0 0 0 5px #111c30,0 0 28px #29466b55,inset 0 2px 16px #0008;position:relative;touch-action:none;overflow:hidden}
.touchArea:before{content:"";position:absolute;inset:12px;border-radius:22px;background-image:radial-gradient(#7e91ad35 1px,transparent 1.5px);background-size:9px 9px;opacity:.65;pointer-events:none}
.touchArea:after{content:"";position:absolute;top:15px;left:calc(50% - 24px);width:48px;height:5px;border-radius:9px;background:#62759080;box-shadow:0 8px 0 -1px #62759055;pointer-events:none}
.touchLabel{position:absolute;bottom:12px;left:0;right:0;text-align:center;font-size:clamp(11px,1.8vh,15px);font-weight:800;color:#dce7f8;pointer-events:none}.touchSub{display:block;font-weight:400;color:#9eacc2;margin-top:4px}
.actions{grid-column:3;grid-row:1;align-self:center;justify-self:center;width:min(23vw,40vh);height:min(23vw,40vh);max-width:350px;max-height:350px;position:relative;margin-top:3vh}
.face{position:absolute;width:37%;height:37%;border-radius:28%;font-size:clamp(20px,5vh,42px);border:2px solid #ffffff30}
.y{top:0;left:31.5%;background:#c7830d}.x{left:0;top:31.5%;background:#2863c6}.b{right:0;top:31.5%;background:#c51f3d}.a{bottom:0;left:31.5%;background:#07895e}
.utility{grid-column:2;grid-row:2;display:flex;justify-content:center;gap:2vw;align-self:end}
.utility .key{min-width:clamp(90px,12vw,150px);height:clamp(32px,6vh,48px);border-radius:999px;font-size:clamp(11px,1.8vh,16px)}
.key.down,.key:active{transform:translateY(2px) scale(.97);filter:brightness(1.25);box-shadow:inset 0 3px 8px #0007}
@media(orientation:portrait){main{grid-template-columns:1fr 1fr;grid-template-rows:auto 1fr auto auto;gap:10px;padding:4px 0}.shoulders{grid-column:1/3;grid-row:1}.joystick{grid-column:1;grid-row:2;width:min(42vw,25vh);height:min(42vw,25vh);min-width:125px;min-height:125px}.actions{grid-column:2;grid-row:2;width:min(42vw,25vh);height:min(42vw,25vh)}.touchArea{grid-column:1/3;grid-row:3;height:15vh;min-height:90px;width:88%}.utility{grid-column:1/3;grid-row:4}.shoulders .key{width:28%;height:38px}}
:root{color-scheme:dark}body{background:radial-gradient(ellipse at 50% -20%,#263d68,transparent 55%),#0b1220}.key{box-shadow:inset 0 1px 0 #ffffff20,0 6px 16px #0007;transition:transform .08s,filter .08s}.key:active,.key.down{transform:translateY(2px) scale(.96);filter:brightness(1.3)}.touchArea{border:2px solid #425a7e;box-shadow:0 0 0 5px #111c30,0 0 30px #547dbb30,inset 0 2px 16px #0008}.nameBox{display:flex;align-items:center;gap:6px}.nameBox input{width:clamp(90px,13vw,150px);background:#111d31;border:1px solid #354b6c;border-radius:10px;padding:8px 10px;color:#fff;font:inherit;font-size:12px}.nameBox button{background:#233a5d;color:#fff;border:1px solid #48648e;border-radius:10px;padding:8px 11px;font-size:11px;font-weight:800}@media(max-width:430px){.nameBox input{width:76px}.nameBox button{padding:7px}}</style></head><body>
<header class="top"><div class="brand">PARTYBOX</div><div class="nameBox"><input id="playerName" maxlength="20" value="Player" aria-label="نام بازیکن"><button id="saveName">ثبت نام</button></div><div id="state" class="status">در حال اتصال…</div></header>
<main>
<div class="shoulders"><button class="key" data-k="L1">L1</button><button class="key" data-k="R1">R1</button></div>
<div id="joystick" class="joystick" role="application" aria-label="جویستیک آنالوگ"><div class="joyRing"></div><div id="joyKnob" class="joyKnob"></div><div class="joyHint">ANALOG STICK</div></div>
<div id="touchpad" class="touchArea"><div class="touchLabel">TOUCHPAD / تاچ‌پد<span class="touchSub">برای کنترل، لمس و حرکت دهید</span></div></div>
<div class="actions"><button class="key face y" data-k="Y">Y</button><button class="key face x" data-k="X">X</button><button class="key face b" data-k="B">B</button><button class="key face a" data-k="A">A</button></div>
<div class="utility"><button class="key" data-k="SELECT">SELECT</button><button class="key" data-k="START">START</button></div>
</main>
<script>
const state=document.getElementById('state');let ws=null,retry=null,held=new Set();
function send(key,pressed,extra={}){if(ws&&ws.readyState===1)ws.send(JSON.stringify({type:'input',key,pressed,...extra}));}
function releaseAll(){for(const k of held)send(k,false);held.clear();document.querySelectorAll('.key.down').forEach(b=>b.classList.remove('down'))}
function hello(){if(ws&&ws.readyState===1)ws.send(JSON.stringify({type:'hello',role:'controller',player:document.getElementById('playerName').value.trim()||'Player'}))}
document.getElementById('saveName').addEventListener('click',hello);
function connect(){if(ws&&(ws.readyState===0||ws.readyState===1))return;ws=new WebSocket('ws://'+location.hostname+':8081');ws.onopen=()=>{state.textContent='● متصل';hello()};ws.onclose=()=>{state.textContent='اتصال مجدد…';releaseAll();ws=null;clearTimeout(retry);retry=setTimeout(connect,1200)};ws.onerror=()=>state.textContent='خطای اتصال'}
document.querySelectorAll('[data-k]').forEach(btn=>{const key=btn.dataset.k;btn.addEventListener('pointerdown',e=>{e.preventDefault();try{btn.setPointerCapture(e.pointerId)}catch(_){}if(!held.has(key)){held.add(key);btn.classList.add('down');send(key,true);if(navigator.vibrate)navigator.vibrate(10)}});const up=()=>{if(held.has(key)){held.delete(key);btn.classList.remove('down');send(key,false)}};['pointerup','pointercancel','lostpointercapture'].forEach(ev=>btn.addEventListener(ev,up))});
const stick=document.getElementById('joystick'),knob=document.getElementById('joyKnob');let stickPointer=null,joyX=0,joyY=0;
function joystickPoint(e){const r=stick.getBoundingClientRect(),cx=r.left+r.width/2,cy=r.top+r.height/2,dx=e.clientX-cx,dy=e.clientY-cy,radius=Math.max(1,Math.min(r.width,r.height)*.34),len=Math.hypot(dx,dy),scale=len>radius?radius/len:1,px=dx*scale,py=dy*scale;joyX=Math.max(-1,Math.min(1,px/radius));joyY=Math.max(-1,Math.min(1,py/radius));knob.style.left=(50+px/r.width*100)+'%';knob.style.top=(50+py/r.height*100)+'%';return {x:Number(joyX.toFixed(3)),y:Number(joyY.toFixed(3))}}
function resetJoystick(){knob.style.left='50%';knob.style.top='50%';stick.classList.remove('active');joyX=0;joyY=0}
stick.addEventListener('pointerdown',e=>{e.preventDefault();if(stickPointer!==null)return;stickPointer=e.pointerId;try{stick.setPointerCapture(e.pointerId)}catch(_){}stick.classList.add('active');const p=joystickPoint(e);send('JOYSTICK',true,{x:p.x,y:p.y,phase:'start'});if(navigator.vibrate)navigator.vibrate(8)});
stick.addEventListener('pointermove',e=>{if(stickPointer!==e.pointerId)return;e.preventDefault();const p=joystickPoint(e);send('JOYSTICK',true,{x:p.x,y:p.y,phase:'move'})});
function endJoystick(e){if(stickPointer!==e.pointerId)return;send('JOYSTICK',false,{x:0,y:0,phase:'end'});stickPointer=null;resetJoystick()}
['pointerup','pointercancel','lostpointercapture'].forEach(ev=>stick.addEventListener(ev,endJoystick));
const pad=document.getElementById('touchpad');let padPointer=null,lastX=0,lastY=0;
pad.addEventListener('pointerdown',e=>{e.preventDefault();padPointer=e.pointerId;try{pad.setPointerCapture(e.pointerId)}catch(_){}const r=pad.getBoundingClientRect();lastX=(e.clientX-r.left)/r.width;lastY=(e.clientY-r.top)/r.height;send('TOUCHPAD',true,{phase:'start',x:lastX,y:lastY,dx:0,dy:0})});
pad.addEventListener('pointermove',e=>{if(padPointer!==e.pointerId)return;e.preventDefault();const r=pad.getBoundingClientRect(),x=(e.clientX-r.left)/r.width,y=(e.clientY-r.top)/r.height,dx=x-lastX,dy=y-lastY;lastX=x;lastY=y;send('TOUCHPAD',true,{phase:'move',x,y,dx,dy})});
function endPad(e){if(padPointer!==e.pointerId)return;send('TOUCHPAD',false,{phase:'end',x:lastX,y:lastY,dx:0,dy:0});padPointer=null}
['pointerup','pointercancel','lostpointercapture'].forEach(ev=>pad.addEventListener(ev,endPad));
window.addEventListener('blur',releaseAll);document.addEventListener('visibilitychange',()=>{if(document.hidden)releaseAll()});connect();
</script></body></html>"""

    private val http = object : NanoHTTPD(8080) {
        override fun serve(session: IHTTPSession): Response {
            val path = session.uri
            return when (path) {
                "/", "/tv" -> newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", tvPage)
                "/controller" -> newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", controllerPage)
                "/qr.svg" -> newFixedLengthResponse(Response.Status.OK, "image/svg+xml; charset=utf-8", qrSvg())
                "/health" -> newFixedLengthResponse(Response.Status.OK, "text/plain; charset=utf-8", "PartyBox OK")
                else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain; charset=utf-8", "Not found")
            }
        }
    }

    private fun qrSvg(): String {
        val interfaces = NetworkInterface.getNetworkInterfaces()
            ?: return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 1 1\"></svg>"
        val candidates = mutableListOf<Pair<Int, String>>()
        while (interfaces.hasMoreElements()) {
            val network = interfaces.nextElement()
            if (!network.isUp || network.isLoopback) continue
            val addresses = network.inetAddresses
            while (addresses.hasMoreElements()) {
                val address = addresses.nextElement()
                if (address is Inet4Address && !address.isLoopbackAddress && address.isSiteLocalAddress) {
                    val n = network.name.lowercase()
                    val priority = if (n.contains("wlan") || n.contains("ap")) 0 else if (n.contains("eth")) 1 else 2
                    candidates.add(priority to address.hostAddress.orEmpty())
                }
            }
        }
        val ip = candidates.sortedBy { it.first }.firstOrNull()?.second ?: "127.0.0.1"
        val url = "http://" + ip + ":8080/controller"
        val matrix = com.google.zxing.MultiFormatWriter().encode(url, com.google.zxing.BarcodeFormat.QR_CODE, 33, 33,
            mapOf(com.google.zxing.EncodeHintType.MARGIN to 1))
        val size = matrix.width
        val path = StringBuilder()
        for (y in 0 until size) {
            var x = 0
            while (x < size) {
                if (matrix[x, y]) {
                    val start = x
                    while (x < size && matrix[x, y]) x++
                    path.append("M").append(start).append(" ").append(y).append("h").append(x-start).append("v1h-").append(x-start).append("z")
                } else x++
            }
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + size + " " + size + "\" shape-rendering=\"crispEdges\"><rect width=\"100%\" height=\"100%\" fill=\"white\"/><path d=\"" + path + "\" fill=\"#081326\"/></svg>"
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
                        if (key !in setOf("UP", "DOWN", "LEFT", "RIGHT", "A", "B", "X", "Y", "L1", "R1", "START", "SELECT", "TOUCHPAD", "JOYSTICK")) return
                        val output = JSONObject()
                            .put("type", "input")
                            .put("player", names[conn] ?: "Player")
                            .put("key", key)
                            .put("pressed", packet.optBoolean("pressed", true))
                        if (key == "TOUCHPAD") {
                            output.put("phase", packet.optString("phase", "move"))
                                .put("x", packet.optDouble("x", 0.0))
                                .put("y", packet.optDouble("y", 0.0))
                                .put("dx", packet.optDouble("dx", 0.0))
                                .put("dy", packet.optDouble("dy", 0.0))
                        } else if (key == "JOYSTICK") {
                            output.put("phase", packet.optString("phase", "move"))
                                .put("x", packet.optDouble("x", 0.0).coerceIn(-1.0, 1.0))
                                .put("y", packet.optDouble("y", 0.0).coerceIn(-1.0, 1.0))
                        }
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

    fun hostTouchpad(phase: String, x: Float, y: Float, dx: Float, dy: Float) {
        val message = JSONObject().put("type", "input").put("player", "Host")
            .put("key", "TOUCHPAD").put("pressed", phase != "end")
            .put("phase", phase).put("x", x.toDouble()).put("y", y.toDouble())
            .put("dx", dx.toDouble()).put("dy", dy.toDouble()).toString()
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
