package com.partybox

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.content.res.Configuration
import android.view.WindowManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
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
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var roomUrl: String? = null
    private lateinit var scroll: ScrollView
    private lateinit var homeSection: View
    private lateinit var connectSection: View
    private lateinit var gamepadSection: View

    private val bg = Color.rgb(11, 18, 32)
    private val panel = Color.rgb(17, 28, 48)
    private val panel2 = Color.rgb(23, 36, 59)
    private val blue = Color.rgb(108, 156, 255)
    private val white = Color.rgb(244, 247, 255)
    private val muted = Color.rgb(158, 175, 202)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        renderForOrientation()
        startRoom()
    }

    private fun renderForOrientation() {
        if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) buildGamepadOnly()
        else { window.decorView.systemUiVisibility = 0; buildDashboard() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        renderForOrientation()
    }

    private fun buildGamepadOnly() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(18), dp(10), dp(18), dp(10)); setBackgroundColor(bg) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(text("PARTYBOX", 16f, white, true), LinearLayout.LayoutParams(0, dp(34), 1f))
        header.addView(text("دستهٔ میزبان • بازیکن ۱", 12f, muted))
        root.addView(header)
        val shoulder = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        shoulder.addView(padButton("L1", "L1"), LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(8) })
        shoulder.addView(padButton("R1", "R1"), LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(8) })
        root.addView(shoulder)
        val middle = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val dpad = GridLayout(this).apply { columnCount = 3; rowCount = 3 }
        val directions = listOf("" to "", "▲" to "UP", "" to "", "◀" to "LEFT", "" to "", "▶" to "RIGHT", "" to "", "▼" to "DOWN")
        directions.forEach { (label, key) ->
            val view: View = if (key.isEmpty()) View(this@MainActivity) else padButton(label, key)
            dpad.addView(view, GridLayout.LayoutParams().apply { width = dp(62); height = dp(62); setMargins(dp(3), dp(3), dp(3), dp(3)) })
        }
        middle.addView(dpad, LinearLayout.LayoutParams(0, -2, 1f))
        val touchpad = TextView(this).apply {
            text = "TOUCHPAD / تاچ‌پد\n\nبرای کنترل، لمس و حرکت دهید"
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(white)
            background = rounded(panel2, 26)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnTouchListener { view, event ->
                val w = view.width.coerceAtLeast(1).toFloat()
                val h = view.height.coerceAtLeast(1).toFloat()
                val x = (event.x / w).coerceIn(0f, 1f)
                val y = (event.y / h).coerceIn(0f, 1f)
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { view.parent.requestDisallowInterceptTouchEvent(true); server.hostTouchpad("start", x, y, 0f, 0f) }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.x - lastTouchX) / w
                        val dy = (event.y - lastTouchY) / h
                        server.hostTouchpad("move", x, y, dx, dy)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> server.hostTouchpad("end", x, y, 0f, 0f)
                }
                lastTouchX = event.x
                lastTouchY = event.y
                true
            }
        }
        middle.addView(touchpad, LinearLayout.LayoutParams(0, dp(170), 1.65f).apply { setMargins(dp(10), 0, dp(10), 0) })
        val face = GridLayout(this).apply { columnCount = 2; rowCount = 2 }
        listOf("Y", "X", "B", "A").forEach { key ->
            val color = when (key) { "A" -> Color.rgb(25,143,99); "B" -> Color.rgb(181,48,69); "X" -> Color.rgb(45,99,185); else -> Color.rgb(180,119,26) }
            face.addView(padButton(key, key, color), GridLayout.LayoutParams().apply { width = dp(64); height = dp(64); setMargins(dp(4), dp(4), dp(4), dp(4)) })
        }
        middle.addView(face, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(middle, LinearLayout.LayoutParams(-1, 0, 1f))
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        bottom.addView(padButton("SELECT", "SELECT"), LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(8) })
        bottom.addView(padButton("START", "START"), LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(8) })
        root.addView(bottom)
        setContentView(root)
    }

    private fun padButton(label: String, key: String, color: Int = panel2): Button = Button(this).apply {
        text = label; textSize = if (label.length > 1) 11f else 20f; setTextColor(white); isAllCaps = false
        background = rounded(color, 18); setPadding(0, 0, 0, 0); stateListAnimator = null
        setOnTouchListener { _, event ->
            if (!serverStarted) return@setOnTouchListener true
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> server.hostInput(key, true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> server.hostInput(key, false)
            }
            true
        }
    }

    private fun buildDashboard() {
        scroll = ScrollView(this).apply { setBackgroundColor(bg); clipToPadding = false }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(28))
        }
        scroll.addView(root)
        setContentView(scroll)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = TextView(this).apply {
            text = "PARTYBOX"
            textSize = 27f
            letterSpacing = .16f
            setTextColor(white)
            setTypeface(null, Typeface.BOLD)
        }
        header.addView(brand, LinearLayout.LayoutParams(0, dp(44), 1f))
        status = TextView(this).apply {
            text = "●  در حال آماده‌سازی"
            textSize = 12f
            setTextColor(Color.rgb(255, 207, 112))
            background = rounded(panel2, 22)
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        header.addView(status)
        root.addView(header)

        val subtitle = text("کنسول بازی گروهی در شبکهٔ محلی", 14f, muted)
        subtitle.setPadding(0, 0, 0, dp(18))
        root.addView(subtitle)

        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; background = rounded(panel, 18); setPadding(dp(5), dp(5), dp(5), dp(5)) }
        val navHome = navButton("خانه")
        val navConnect = navButton("اتصال بازیکنان")
        val navPad = navButton("دستهٔ میزبان")
        listOf(navHome, navConnect, navPad).forEach { nav.addView(it, LinearLayout.LayoutParams(0, dp(42), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }) }
        root.addView(nav)
        navHome.setOnClickListener { scrollTo(homeSection) }
        navConnect.setOnClickListener { scrollTo(connectSection) }
        navPad.setOnClickListener { scrollTo(gamepadSection) }

        homeSection = section(root)
        val hero = card()
        hero.addView(text("سلام! آمادهٔ بازی هستید؟", 22f, white, true))
        hero.addView(text("گوشی شما میزبان اتاق است؛ تلویزیون بازی را نمایش می‌دهد و موبایل دوستان به دسته تبدیل می‌شود.", 14f, muted).apply { setPadding(0, dp(8), 0, dp(14)) })
        val quick = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val tvButton = actionButton("نمای تلویزیون", blue)
        val joinButton = actionButton("دعوت بازیکن", Color.rgb(40, 57, 86))
        quick.addView(tvButton, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) })
        quick.addView(joinButton, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
        hero.addView(quick)
        tvButton.setOnClickListener { copyText(roomUrl?.let { "$it/tv" } ?: "آدرس شبکه در دسترس نیست") }
        joinButton.setOnClickListener { scrollTo(connectSection) }
        root.addView(hero)

        connectSection = section(root)
        root.addView(sectionTitle("اتصال به اتاق", "دوست‌ها با اسکن QR به‌عنوان بازیکن وارد شوند"))
        val connectCard = card()
        val qr = ImageView(this).apply {
            setBackgroundColor(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val ip = findLocalIp()
        roomUrl = ip?.let { "http://$it:8080" }
        if (roomUrl != null) qr.setImageBitmap(qrBitmap("$roomUrl/controller"))
        connectCard.addView(qr, LinearLayout.LayoutParams(dp(190), dp(190)).apply { gravity = Gravity.CENTER; bottomMargin = dp(12) })
        connectCard.addView(text("اسکن کنید تا گوشی به دسته تبدیل شود", 15f, white, true).apply { gravity = Gravity.CENTER })
        connectCard.addView(text(roomUrl?.let { "آدرس تلویزیون: $it" } ?: "شبکه پیدا نشد؛ هات‌اسپات یا Wi‑Fi را بررسی کنید.", 13f, muted).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(12)) })
        val copy = actionButton("کپی آدرس تلویزیون", Color.rgb(40, 57, 86))
        connectCard.addView(copy, LinearLayout.LayoutParams(-1, dp(44)))
        copy.setOnClickListener { copyText(roomUrl ?: "آدرس شبکه در دسترس نیست") }
        root.addView(connectCard)

        connectCard.addView(text("حداکثر ۱۰ بازیکن با احتساب میزبان", 12f, muted).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0) })
        players = text("بازیکنان متصل: ۱ (میزبان)", 15f, Color.rgb(125, 255, 189), true)
        val playerCard = card()
        playerCard.addView(players)
        root.addView(playerCard)

        gamepadSection = section(root)
        root.addView(sectionTitle("دستهٔ میزبان", "کنترلر لمسی برای بازیکن اول"))
        val padCard = card()
        val shoulders = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        shoulders.addView(gameKey("L1", "L1"), LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(8) })
        shoulders.addView(gameKey("R1", "R1"), LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(8) })
        padCard.addView(shoulders)
        val decks = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(12)) }
        val dpad = GridLayout(this).apply { columnCount = 3; rowCount = 3; useDefaultMargins = true }
        val dirs = listOf(" " to "", "▲" to "UP", " " to "", "◀" to "LEFT", "●" to "", "▶" to "RIGHT", " " to "", "▼" to "DOWN", " " to "")
        dirs.forEach { (caption, key) ->
            val b = if (key.isEmpty()) TextView(this) else gameKey(caption, key)
            val lp = GridLayout.LayoutParams().apply { width = dp(54); height = dp(54); setMargins(dp(2), dp(2), dp(2), dp(2)) }
            dpad.addView(b, lp)
        }
        decks.addView(dpad)
        val faces = GridLayout(this).apply { columnCount = 2; rowCount = 2; useDefaultMargins = true }
        listOf("Y", "X", "B", "A").forEach { key ->
            val b = gameKey(key, key).apply {
                background = rounded(when (key) { "A" -> Color.rgb(25, 143, 99); "B" -> Color.rgb(181, 48, 69); "X" -> Color.rgb(45, 99, 185); else -> Color.rgb(180, 119, 26) }, 28)
                textSize = 20f
            }
            faces.addView(b, GridLayout.LayoutParams().apply { width = dp(56); height = dp(56); setMargins(dp(3), dp(3), dp(3), dp(3)) })
        }
        decks.addView(faces)
        padCard.addView(decks)
        val utility = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        utility.addView(gameKey("SELECT", "SELECT"), LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(6) })
        utility.addView(gameKey("START", "START"), LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(6) })
        padCard.addView(utility)
        root.addView(padCard)

        root.addView(text("PartyBox  •  بازی گروهی در شبکهٔ محلی", 11f, muted).apply { gravity = Gravity.CENTER; setPadding(0, dp(22), 0, 0) })
    }

    private fun section(parent: LinearLayout): View {
        val anchor = View(this)
        parent.addView(anchor, LinearLayout.LayoutParams(1, dp(12)))
        return anchor
    }

    private fun sectionTitle(title: String, description: String): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(2), dp(14), dp(2), dp(8)) }
        box.addView(text(title, 19f, white, true))
        box.addView(text(description, 12f, muted).apply { setPadding(0, dp(4), 0, 0) })
        return box
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(panel, 24)
        setPadding(dp(18), dp(18), dp(18), dp(18))
        elevation = dp(5).toFloat()
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun navButton(label: String) = TextView(this).apply {
        text = label
        textSize = 12f
        gravity = Gravity.CENTER
        setTextColor(white)
        background = rounded(panel2, 14)
        setPadding(dp(5), 0, dp(5), 0)
    }

    private fun actionButton(label: String, color: Int) = TextView(this).apply {
        text = label
        textSize = 13f
        gravity = Gravity.CENTER
        setTextColor(white)
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(color, 14)
        isClickable = true
        isFocusable = true
    }

    private fun gameKey(caption: String, key: String) = Button(this).apply {
        text = caption
        textSize = if (caption.length > 1) 11f else 18f
        setTextColor(white)
        isAllCaps = false
        background = rounded(panel2, 16)
        setPadding(0, 0, 0, 0)
        setOnTouchListener { _, event ->
            if (!serverStarted) return@setOnTouchListener true
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> server.hostInput(key, true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> server.hostInput(key, false)
            }
            true
        }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun scrollTo(view: View) {
        scroll.post { scroll.smoothScrollTo(0, view.top) }
    }

    private fun copyText(value: String) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("PartyBox address", value))
        Toast.makeText(this, "آدرس کپی شد", Toast.LENGTH_SHORT).show()
    }

    private fun startRoom() {
        try {
            server = RoomServer(this)
            server.start()
            serverStarted = true
            if (::status.isInitialized) {
                status.text = "●  اتاق فعال است"
                status.setTextColor(Color.rgb(125, 255, 189))
            }
        } catch (error: Exception) {
            if (::status.isInitialized) {
                status.text = "●  خطا در راه‌اندازی"
                status.setTextColor(Color.rgb(255, 125, 135))
            }
            Toast.makeText(this, error.localizedMessage ?: "Server error", Toast.LENGTH_LONG).show()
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
        runOnUiThread { if (::players.isInitialized) players.text = "بازیکنان متصل: $count (شامل میزبان)" }
    }

    override fun onError(message: String) {
        runOnUiThread { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
    }

    override fun onDestroy() {
        if (serverStarted && ::server.isInitialized) server.stop()
        super.onDestroy()
    }
}
