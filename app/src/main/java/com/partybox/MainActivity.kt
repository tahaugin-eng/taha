package com.partybox

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.widget.*
import android.widget.GridLayout
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import java.net.Inet4Address
import java.net.NetworkInterface

class MainActivity : Activity(), RoomServer.Listener {
    private lateinit var status: TextView
    private lateinit var players: TextView
    private lateinit var server: RoomServer
    private var serverStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
            setBackgroundColor(Color.rgb(14, 18, 32))
        }
        fun label(value: String, size: Float) = TextView(this).apply {
            text = value
            textSize = size
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(8, 10, 8, 10)
        }

        root.addView(label("PARTYBOX", 30f))
        root.addView(label("میزبان بازی محلی", 18f))
        status = label("در حال راه‌اندازی…", 16f)
        root.addView(status)

        val ip = findLocalIp()
        val baseUrl = ip?.let { "http://$it:8080" }
        val qr = ImageView(this)
        if (baseUrl != null) {
            qr.setImageBitmap(qrBitmap("$baseUrl/controller"))
        }
        root.addView(qr, LinearLayout.LayoutParams(260, 260))
        root.addView(label(
            if (baseUrl == null) "شبکه پیدا نشد؛ هات‌اسپات را روشن کنید و دوباره برنامه را باز کنید."
            else "آدرس تلویزیون:\n$baseUrl\nQR برای اتصال دسته دوستان است.",
            16f
        ))

        root.addView(label("دستهٔ میزبان (بازیکن اول)", 20f))
        val pad = GridLayout(this).apply {
            columnCount = 3
            rowCount = 4
            alignmentMode = GridLayout.ALIGN_BOUNDS
            useDefaultMargins = true
        }
        val hostKeys = listOf(
            "LEFT" to "◀", "UP" to "▲", "RIGHT" to "▶",
            "SELECT" to "SELECT", "DOWN" to "▼", "START" to "START",
            "X" to "X", "Y" to "Y", "A" to "A", "B" to "B"
        )
        hostKeys.forEach { (key, caption) ->
            val button = Button(this).apply {
                text = caption
                textSize = if (caption.length > 1) 11f else 20f
                setOnTouchListener { _, event ->
                    if (!serverStarted) return@setOnTouchListener true
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> server.hostInput(key, true)
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> server.hostInput(key, false)
                    }
                    true
                }
            }
            val params = GridLayout.LayoutParams().apply {
                width = if (caption.length > 1) 112 else 88
                height = 68
                setMargins(4, 4, 4, 4)
            }
            pad.addView(button, params)
        }
        root.addView(pad)
        players = label("بازیکنان متصل: 1 (میزبان)", 16f)
        root.addView(players)
        setContentView(ScrollView(this).apply { addView(root) })

        try {
            server = RoomServer(this)
            server.start()
            serverStarted = true
            status.text = "سرور فعال است"
        } catch (error: Exception) {
            status.text = "خطا در راه‌اندازی سرور: ${error.localizedMessage ?: error.javaClass.simpleName}"
            if (::server.isInitialized) server.stop()
        }
    }

    private fun qrBitmap(value: String): Bitmap {
        val matrix = MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, 400, 400)
        return Bitmap.createBitmap(400, 400, Bitmap.Config.RGB_565).also { bitmap ->
            for (x in 0 until 400) for (y in 0 until 400) {
                bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
    }

    private fun findLocalIp(): String? {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
        val candidates = mutableListOf<Pair<Int, String>>()
        while (interfaces.hasMoreElements()) {
            val network = interfaces.nextElement()
            if (!network.isUp || network.isLoopback) continue
            val addresses = network.inetAddresses
            while (addresses.hasMoreElements()) {
                val address = addresses.nextElement()
                if (address is Inet4Address && !address.isLoopbackAddress && address.isSiteLocalAddress) {
                    val name = network.name.lowercase()
                    val priority = when {
                        name.contains("wlan") || name.contains("ap") -> 0
                        name.contains("eth") -> 1
                        else -> 2
                    }
                    candidates.add(priority to address.hostAddress.orEmpty())
                }
            }
        }
        return candidates.sortedBy { it.first }.firstOrNull()?.second
    }

    override fun onCount(count: Int) {
        runOnUiThread { players.text = "بازیکنان متصل: $count (شامل میزبان)" }
    }

    override fun onError(message: String) {
        runOnUiThread { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
    }

    override fun onDestroy() {
        if (serverStarted && ::server.isInitialized) server.stop()
        super.onDestroy()
    }
}
