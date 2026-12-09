package com.partybox

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import java.net.Inet4Address
import java.net.NetworkInterface

class MainActivity : Activity(), RoomServer.Listener {
    private lateinit var status: TextView
    private lateinit var players: TextView
    private lateinit var server: RoomServer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24); setBackgroundColor(Color.rgb(14,18,32))
        }
        fun label(s: String, size: Float) = TextView(this).apply {
            text=s; textSize=size; gravity=Gravity.CENTER; setTextColor(Color.WHITE); setPadding(8,10,8,10)
        }
        root.addView(label("PARTYBOX", 30f))
        root.addView(label("میزبان بازی محلی", 18f))
        status=label("در حال راه‌اندازی…",16f); root.addView(status)
        val ip = findLocalIp() ?: "127.0.0.1"
        val url = "http://$ip:8080"
        val joinUrl = "$url/controller"
        val qr=ImageView(this).apply { setImageBitmap(qrBitmap(joinUrl)) }
        root.addView(qr, LinearLayout.LayoutParams(260,260))
        root.addView(label("آدرس تلویزیون و دوستان:\n$url",16f))
        root.addView(label("گوشی میزبان نیز دسته بازیکن اول است",15f))
        val pad=LinearLayout(this).apply { gravity=Gravity.CENTER }
        listOf("◀","▲","▼","▶","A","B").forEach { key ->
            val b=Button(this).apply { text=key; setOnClickListener { server.hostInput(key,true) } }
            pad.addView(b)
        }
        root.addView(pad)
        players=label("بازیکنان متصل: 1 (میزبان)",16f); root.addView(players)
        setContentView(ScrollView(this).apply { addView(root) })
        try { server=RoomServer(this); server.start(); status.text="سرور فعال است" }
        catch (e: Exception) { status.text="خطا در راه‌اندازی: ${e.message}" }
    }

    private fun qrBitmap(value:String): Bitmap {
        val m=MultiFormatWriter().encode(value,BarcodeFormat.QR_CODE,400,400)
        return Bitmap.createBitmap(400,400,Bitmap.Config.RGB_565).also { b ->
            for(x in 0 until 400) for(y in 0 until 400) b.setPixel(x,y,if(m[x,y]) Color.BLACK else Color.WHITE)
        }
    }
    private fun findLocalIp():String? {
        val all=NetworkInterface.getNetworkInterfaces() ?: return null
        for(n in all) { val a=n.inetAddresses; while(a.hasMoreElements()) {
            val ip=a.nextElement()
            if(!ip.isLoopbackAddress && ip is Inet4Address && ip.isSiteLocalAddress) return ip.hostAddress
        } }
        return null
    }
    override fun onCount(count:Int) { runOnUiThread { players.text="بازیکنان متصل: $count (شامل میزبان)" } }
    override fun onError(message:String) { runOnUiThread { Toast.makeText(this,message,Toast.LENGTH_LONG).show() } }
    override fun onDestroy() { if(::server.isInitialized) server.stop(); super.onDestroy() }
}
