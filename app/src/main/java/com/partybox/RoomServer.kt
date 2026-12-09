package com.partybox

import fi.iki.elonen.NanoHTTPD
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONObject
import java.net.InetSocketAddress

class RoomServer(private val listener:Listener) {
    interface Listener { fun onCount(count:Int); fun onError(message:String) }
    private val peers=linkedSetOf<WebSocket>()
    private val page="""<!doctype html><html lang="fa"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>PartyBox TV</title>
<style>body{margin:0;background:#0e1220;color:white;font:24px Arial;text-align:center;display:grid;place-items:center;min-height:100vh}h1{color:#8db5ff;font-size:64px}.pill{display:inline-block;background:#293d66;padding:16px;margin:8px;border-radius:16px}</style>
<main><h1>PARTYBOX</h1><p>اتاق محلی آماده است</p><div id="count">در انتظار دسته‌ها…</div><div id="events"></div></main>
<script>const c=document.getElementById('count'),e=document.getElementById('events');let w=new WebSocket('ws://'+location.hostname+':8081');w.onopen=()=>c.textContent='اتصال برقرار شد';w.onclose=()=>c.textContent='اتصال قطع شد؛ صفحه را تازه کنید';w.onmessage=x=>{let m=JSON.parse(x.data);if(m.type==='players')c.textContent='بازیکنان: '+m.count;if(m.type==='input'&&m.pressed){let d=document.createElement('span');d.className='pill';d.textContent=m.player+' · '+m.key;e.prepend(d);while(e.children.length>8)e.lastChild.remove()}};</script></html>"""
    private val http=object:NanoHTTPD(8080) {
        override fun serve(session:IHTTPSession)=newFixedLengthResponse(Response.Status.OK,"text/html; charset=utf-8",page)
    }
    private val socket=object:WebSocketServer(InetSocketAddress("0.0.0.0",8081)) {
        override fun onOpen(conn:WebSocket,handshake:ClientHandshake) { synchronized(peers){peers.add(conn); count()} }
        override fun onClose(conn:WebSocket,code:Int,reason:String,remote:Boolean) { synchronized(peers){peers.remove(conn);count()} }
        override fun onMessage(conn:WebSocket,message:String) {
            try {
                val p=JSONObject(message)
                if(p.optString("type")=="input") {
                    val out=JSONObject().put("type","input").put("player",p.optString("player","Player").take(20))
                        .put("key",p.optString("key").take(12)).put("pressed",p.optBoolean("pressed",true))
                    synchronized(peers){peers.toList().forEach{if(it.isOpen)it.send(out.toString())}}
                }
            } catch(_:Exception) {}
        }
        override fun onError(conn:WebSocket?,ex:Exception){listener.onError(ex.message ?: "WebSocket error")}
        override fun onStart() {}
    }
    fun start(){http.start(NanoHTTPD.SOCKET_READ_TIMEOUT,false);socket.start()}
    fun hostInput(key:String,pressed:Boolean){
        val msg=JSONObject().put("type","input").put("player","Host").put("key",key).put("pressed",pressed).toString()
        synchronized(peers){peers.toList().forEach{if(it.isOpen)it.send(msg)}}
    }
    private fun count(){
        val n=peers.size+1
        val msg=JSONObject().put("type","players").put("count",n).toString()
        peers.toList().forEach{if(it.isOpen)it.send(msg)}
        listener.onCount(n)
    }
    fun stop(){try{http.stop()}catch(_:Exception){};try{socket.stop()}catch(_:Exception){}}
}
