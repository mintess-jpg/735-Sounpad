package az.mintess.soundpad735

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.slider.Slider
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import java.io.File
import java.net.NetworkInterface
import java.util.Locale
import kotlin.math.max
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    companion object {
        private const val PREFS = "fifa"
        private const val K_DEVICE = "device_key"
        private const val K_LOOP = "loop"
        private const val K_BOOST = "boost_db"
        private const val DEFAULT_BOOST_DB = 10
        private const val DEFAULT_USAGE = "ALARM" // hər açılışda ALARM

        // Safe zone: ekran kənarlarından boşluq (ekran ölçüsünün faizi).
        // Status bar / sistem zolaqlarının hündürlüyü üstünə əlavə olunur,
        // yuxarı və aşağı boşluq HƏMİŞƏ bərabərdir.
        // Kənarlar kəsilirsə bu rəqəmləri artırın (məs. 0.07f).
        private const val SAFE_V = 0.012f
        private const val SAFE_H = 0.025f
    }

    private lateinit var audio: AudioManager
    private lateinit var prefs: SharedPreferences
    private lateinit var soundsDir: File

    private lateinit var outer: FrameLayout
    private lateinit var root: LinearLayout
    private lateinit var nowPlaying: TextView
    private lateinit var stopBtn: MaterialButton
    private lateinit var progress: LinearProgressIndicator
    private lateinit var deviceDropdown: MaterialAutoCompleteTextView
    private lateinit var usageGroup: ChipGroup
    private lateinit var boostSlider: Slider
    private lateinit var boostValue: TextView
    private lateinit var loopSwitch: MaterialSwitch
    private lateinit var serverSwitch: MaterialSwitch
    private lateinit var serverUrl: TextView
    private lateinit var pinText: TextView
    private lateinit var serverStatus: TextView
    private lateinit var soundsTitle: TextView
    private lateinit var emptyText: TextView
    private lateinit var listBox: LinearLayout

    private var insetL = 0
    private var insetT = 0
    private var insetR = 0
    private var insetB = 0

    private var devices: List<AudioDeviceInfo> = emptyList()
    private var selectedDevice = 0 // 0 = avtomatik
    private var player: BoostPlayer? = null
    private var playingFile: File? = null
    private var server: UploadServer? = null
    private val favorites by lazy { prefs.getStringSet("stars", emptySet())!!.toMutableSet() }
    private fun sounds() = soundsDir.listFiles()?.filter { it.isFile }?.sortedWith(
        compareBy<File> { prefs.getInt("order:"+it.name,Int.MAX_VALUE) }.thenBy { it.name !in favorites }.thenBy { it.name.lowercase() }) ?: emptyList()

    private fun toggleStar(name: String) {
        if (!favorites.add(name)) favorites.remove(name)
        prefs.edit().putStringSet("stars", favorites.toSet()).apply()
        refreshList()
    }

    private fun remote(cmd: String, name: String): String {
        val file = sounds().firstOrNull { it.name == name }
        when (cmd) {
            "/stop" -> stopPlayback()
            "/play" -> file?.let { play(it) }
            "/star" -> file?.let { toggleStar(it.name) }
            "/uploaded" -> refreshList()
        }
        val arr = org.json.JSONArray()
        for (f in sounds()) arr.put(org.json.JSONObject().put("name", f.name).put("label",title(f)).put("star", f.name in favorites))
        return org.json.JSONObject().put("files", arr).put("playing", playingFile?.name ?: "").toString()
    }

    private val usages = linkedMapOf(
        "ALARM" to AudioAttributes.USAGE_ALARM,
        "MEDIA" to AudioAttributes.USAGE_MEDIA,
        "NOTIFICATION" to AudioAttributes.USAGE_NOTIFICATION,
        "NAVIGATION" to AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE,
        "ASSISTANT" to AudioAttributes.USAGE_ASSISTANT,
        "GAME" to AudioAttributes.USAGE_GAME
    )
    private var usageName = DEFAULT_USAGE

    override fun attachBaseContext(base:Context)=super.attachBaseContext(az.mintess.audio.Ui.context(base,true))
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        soundsDir = File(filesDir, "sounds").also { it.mkdirs() }
        theme.applyStyle(listOf(R.style.Mint735,R.style.Amber735,R.style.Ice735,R.style.Mono735)[prefs.getInt("theme",0)],true)
        setContentView(R.layout.activity_main)
        bindViews()
        setupSafeZone()
        wire()
        initTools()
        az.mintess.audio.Updates.bind(this,findViewById(R.id.updates))
        refreshDevices()
        showPage(0)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshList()
        outer.post { applySafeZone() }
    }

    // ---------- UI ----------

    private fun bindViews() {
        outer = findViewById(R.id.outer)
        root = findViewById(R.id.root)
        nowPlaying = findViewById(R.id.nowPlaying)
        stopBtn = findViewById(R.id.stopBtn)
        progress = findViewById(R.id.progress)
        deviceDropdown = findViewById(R.id.deviceDropdown)
        usageGroup = findViewById(R.id.usageGroup)
        boostSlider = findViewById(R.id.boostSlider)
        boostValue = findViewById(R.id.boostValue)
        loopSwitch = findViewById(R.id.loopSwitch)
        serverSwitch = findViewById(R.id.serverSwitch)
        serverUrl = findViewById(R.id.serverUrl)
        pinText = findViewById(R.id.pinText)
        serverStatus = findViewById(R.id.serverStatus)
        soundsTitle = findViewById(R.id.soundsTitle)
        emptyText = findViewById(R.id.emptyText)
        listBox = findViewById(R.id.listBox)
    }

    /** Sistem zolaqlarını (status bar və s.) öyrənib məzmunu ortaya yığır. */
    private fun setupSafeZone() {
        ViewCompat.setOnApplyWindowInsetsListener(outer) { _, insets ->
            val b = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            insetL = b.left; insetT = b.top; insetR = b.right; insetB = b.bottom
            applySafeZone()
            insets
        }
        outer.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or_, ob ->
            if (r - l != or_ - ol || b - t != ob - ot) outer.post { applySafeZone() }
        }
    }

    private fun applySafeZone() {
        val w = outer.width
        val h = outer.height
        if (w == 0 || h == 0) return
        // Yuxarı və aşağı eyni: ən böyük sistem zolağı + faiz boşluğu
        val v = max(insetT, insetB) + (h * SAFE_V).toInt()
        val s = max(insetL, insetR) + (w * SAFE_H).toInt()
        val lp = root.layoutParams as FrameLayout.LayoutParams
        if (lp.topMargin == v && lp.bottomMargin == v && lp.leftMargin == s && lp.rightMargin == s) return
        lp.width = FrameLayout.LayoutParams.MATCH_PARENT
        lp.height = FrameLayout.LayoutParams.MATCH_PARENT
        lp.setMargins(s, v, s, v)
        root.layoutParams = lp
    }

    private var pageIndex = 0
    private var editing = false
    private val tabs by lazy { listOf(R.id.tab0, R.id.tab1, R.id.tab2, R.id.tab3).map { findViewById<MaterialButton>(it) } }

    private fun showPage(index: Int) {
        pageIndex = index
        editing = false
        tabs.forEachIndexed { i, tab ->
            tab.isSelected = index == i
            tab.setTextColor(if (i == index) accent else getColor(R.color.dim))
            tab.backgroundTintList = android.content.res.ColorStateList.valueOf(
                if (i == index) wash else getColor(R.color.ink))
        }
        findViewById<View>(R.id.deck).visibility = if (index < 2) View.VISIBLE else View.GONE
        findViewById<View>(R.id.mix).visibility = if (index == 2) View.VISIBLE else View.GONE
        findViewById<View>(R.id.phone).visibility = if (index == 3) View.VISIBLE else View.GONE
        findViewById<ScrollView>(R.id.contentScroll).scrollTo(0, 0)
        if (index < 2) refreshList()
    }

    private fun wire() {
        tabs.forEachIndexed { i, tab -> tab.setOnClickListener { showPage(i) } }
        findViewById<MaterialButton>(R.id.edit).setOnClickListener {
            editing = !editing
            refreshList()
        }
        findViewById<View>(R.id.addFiles).setOnClickListener {
            if (pageIndex == 1) showPage(0)
            else {
                showPage(3)
                serverSwitch.isChecked = true
            }
        }
        // Səs rejimi — hər açılışda ALARM
        usageName = DEFAULT_USAGE
        for (i in 0 until usageGroup.childCount) {
            val c = usageGroup.getChildAt(i) as? Chip ?: continue
            c.isChecked = c.tag == usageName
        }
        usageGroup.setOnCheckedStateChangeListener { group, ids ->
            val chip = ids.firstOrNull()?.let { group.findViewById<Chip>(it) }
                ?: return@setOnCheckedStateChangeListener
            usageName = chip.tag as String
            updateNowPlaying()
        }

        // Boost (yadda qalır)
        val savedBoost = prefs.getInt(K_BOOST, DEFAULT_BOOST_DB).coerceIn(0, 30)
        boostSlider.value = savedBoost.toFloat()
        boostValue.text = boostText(savedBoost)
        boostSlider.setLabelFormatter { boostText(it.toInt()) }
        boostSlider.addOnChangeListener { _, v, _ ->
            val db = v.toInt()
            boostValue.text = boostText(db)
            prefs.edit().putInt(K_BOOST, db).apply()
            player?.setBoostDb(adjusted(v))
        }

        // Loop (yadda qalır)
        loopSwitch.isChecked = prefs.getBoolean(K_LOOP, false)
        loopSwitch.setOnCheckedChangeListener { _, on ->
            prefs.edit().putBoolean(K_LOOP, on).apply()
            player?.looping = on
        }

        // Çıxış (yadda qalır)
        deviceDropdown.setOnItemClickListener { _, _, pos, _ ->
            selectedDevice = pos
            prefs.edit().putString(K_DEVICE, if (pos == 0) "" else keyOf(devices[pos - 1])).apply()
        }
        findViewById<MaterialButton>(R.id.refreshBtn).setOnClickListener {
            refreshDevices()
            toast(getString(R.string.updated)+" ("+devices.size+")")
        }

        stopBtn.setOnClickListener { stopPlayback() }
        serverSwitch.setOnCheckedChangeListener { _, on -> setServer(on) }
        updateNowPlaying()
    }

    private fun boostText(db: Int) = if (db <= 0) getString(R.string.off) else "+$db dB"

    private fun toast(msg: String) {
        Snackbar.make(root, msg, Snackbar.LENGTH_LONG).show()
    }

    // ---------- Çıxış cihazları ----------

    private fun typeName(t: Int): String = when (t) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> getString(R.string.out_speaker)
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> getString(R.string.out_ear)
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> getString(R.string.out_phones)
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> getString(R.string.out_headset)
        AudioDeviceInfo.TYPE_USB_DEVICE -> getString(R.string.out_usb)
        AudioDeviceInfo.TYPE_USB_HEADSET -> getString(R.string.out_usb_headset)
        AudioDeviceInfo.TYPE_LINE_ANALOG -> getString(R.string.out_line)
        AudioDeviceInfo.TYPE_AUX_LINE -> getString(R.string.out_aux)
        AudioDeviceInfo.TYPE_BUS -> getString(R.string.out_bus)
        AudioDeviceInfo.TYPE_TELEPHONY -> getString(R.string.out_call)
        else -> getString(R.string.out_other,t)
    }

    private fun addrOf(d: AudioDeviceInfo) = if (Build.VERSION.SDK_INT >= 28) d.address ?: "" else ""

    private fun keyOf(d: AudioDeviceInfo) = "${d.type}|${d.productName}|${addrOf(d)}"

    private fun refreshDevices() {
        devices = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        val names = mutableListOf(getString(R.string.automatic))
        names += devices.map { d ->
            val addr = addrOf(d)
            "${d.productName} · ${typeName(d.type)} · ID ${d.id}" + (if (addr.isNotEmpty()) " · $addr" else "")
        }
        deviceDropdown.setSimpleItems(names.toTypedArray())
        val savedKey = prefs.getString(K_DEVICE, "") ?: ""
        selectedDevice = if (savedKey.isEmpty()) 0
        else devices.indexOfFirst { keyOf(it) == savedKey }.let { if (it >= 0) it + 1 else 0 }
        deviceDropdown.setText(names[selectedDevice], false)
    }

    // ---------- Səs siyahısı ----------

    private fun sizeText(bytes: Long): String =
        if (bytes >= 1024 * 1024) String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
        else "${(bytes / 1024).coerceAtLeast(1)} KB"

    private fun refreshList() {
        if(held!=null)return
        listBox.removeAllViews()
        val all = sounds()
        if(all.isEmpty()) editing=false
        all.forEach { analyze(it) }
        val starred = pageIndex == 1
        val files = if (starred) all.filter { it.name in favorites } else all
        soundsTitle.text = (if (starred) getString(R.string.fav_header) else getString(R.string.sounds_header)) + "   /   " + files.size
        findViewById<MaterialButton>(R.id.edit).apply {
            visibility = if (files.isEmpty()) View.INVISIBLE else View.VISIBLE
            text = if (editing) getString(R.string.done) else getString(R.string.edit)
            this@MainActivity.findViewById<TextView>(R.id.editHelp).visibility=if(editing)View.VISIBLE else View.GONE
        }
        findViewById<View>(R.id.emptyPanel).visibility = if (files.isEmpty()) View.VISIBLE else View.GONE
        emptyText.text = if (starred) getString(R.string.no_favs) else getString(R.string.first)
        findViewById<TextView>(R.id.emptyHint).text = if (starred)
            getString(R.string.star_hint) else getString(R.string.send_hint)
        findViewById<MaterialButton>(R.id.addFiles).text = when {
            starred -> getString(R.string.see_sounds)
            server?.running == true -> getString(R.string.show_qr)
            else -> getString(R.string.connect)
        }
        val inflater = LayoutInflater.from(this)
        val density = resources.displayMetrics.density
        val widthDp = resources.configuration.screenWidthDp
        val cellDp = resources.getDimension(R.dimen.car_grid_width) / density
        val minColumns = when { widthDp >= 600 -> 3; widthDp >= 408 -> 2; else -> 1 }
        val count = (widthDp / cellDp).toInt().coerceIn(minColumns, 6)
        var row = LinearLayout(this)
        val gap = (5 * density).toInt()
        for ((index, f) in files.withIndex()) {
            if (index % count == 0) {
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                listBox.addView(row, LinearLayout.LayoutParams(-1, -2))
                row.weightSum = count.toFloat()
            }
            val item = inflater.inflate(R.layout.item_sound, listBox, false) as MaterialCardView
            val isPlaying = player != null && playingFile?.absolutePath == f.absolutePath
            val padTone=tones.getOrNull(prefs.getInt("color:"+f.name,0)-1)?:accent
            val symbol=symbols[prefs.getInt("icon:"+f.name,0)]
            item.findViewById<TextView>(R.id.name).text = (symbol+" "+title(f)).trim()
            item.findViewById<TextView>(R.id.number).setTextColor(padTone)
            item.findViewById<ImageView>(R.id.icon).setColorFilter(padTone)
            if(prefs.getInt("color:"+f.name,0)>0)item.strokeColor=padTone
            item.findViewById<TextView>(R.id.number).text = if (isPlaying) getString(R.string.playing) else (index + 1).toString().padStart(2, '0')
            item.findViewById<View>(R.id.star).visibility = if (editing) View.GONE else View.VISIBLE
            item.findViewById<View>(R.id.del).visibility = if (editing) View.VISIBLE else View.GONE
            item.findViewById<TextView>(R.id.meta).text =
                f.extension.uppercase() + "  ·  " + sizeText(f.length())
            item.findViewById<ImageView>(R.id.icon)
                .setImageResource(if (isPlaying) R.drawable.ic_stop else R.drawable.ic_play)
            if (isPlaying) {
                item.strokeColor = padTone
                item.strokeWidth = (2 * density).toInt()
                item.setCardBackgroundColor(androidx.core.graphics.ColorUtils.blendARGB(getColor(R.color.ink),padTone,0.18f))
            }
            item.findViewById<ImageView>(R.id.star).apply {
                val fav = f.name in favorites
                setImageResource(if (fav) R.drawable.star_on else R.drawable.star_off)
                contentDescription = if (fav) getString(R.string.unstar) else getString(R.string.star)
                setOnClickListener { toggleStar(f.name) }
            }
            wirePad(item,f)
            item.findViewById<MaterialButton>(R.id.del).setOnClickListener {
                MaterialAlertDialogBuilder(this)
                    .setTitle(getString(R.string.confirm_delete))
                    .setMessage(title(f))
                    .setNegativeButton(getString(R.string.cancel), null)
                    .setPositiveButton(getString(R.string.delete)) { _, _ ->
                        if (playingFile?.absolutePath == f.absolutePath) stopPlayback()
                        if (f.delete()) {
                            val editor=prefs.edit()
                            listOf("level2:","order:","label:","color:","icon:").forEach{editor.remove(it+f.name)}
                            editor.apply()
                            if(f.name in favorites)toggleStar(f.name)
                            hideOverlay()
                        }
                        refreshList()
                    }
                    .show()
            }
            val lp = item.layoutParams as LinearLayout.LayoutParams
            lp.width = 0
            lp.weight = 1f
            lp.setMargins(gap, gap, gap, gap)
            row.addView(item, lp)
        }
    }

    // ---------- Oxutma ----------

    private fun play(f: File, hold:Boolean=false) {
        if(!hold) held=null
        stopPlayback(refresh = false)
        val usage = usages[usageName] ?: AudioAttributes.USAGE_ALARM
        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val dev = if (selectedDevice > 0) devices.getOrNull(selectedDevice - 1) else null
        lateinit var p: BoostPlayer
        p = BoostPlayer(
            file = f,
            attributes = attrs,
            device = dev,
            looping = hold || loopSwitch.isChecked,
            boostDb = adjusted(boostSlider.value,f),
            onProgress = { pos, dur ->
                if (player === p && dur > 0) {
                    progress.setProgressCompat(((pos % dur) * 1000 / dur).toInt(), true)
                    if (!p.routedOk) toastOnce(getString(R.string.route_error))
                }
            },
            onFinished = { err ->
                if (player === p) {
                    if (err != null) toast(getString(when(err) {
                        "NO_AUDIO" -> R.string.audio_missing
                        "CHANNELS" -> R.string.audio_channels
                        else -> R.string.read_error
                    }))
                    stopPlayback()
                }
            }
        )
        player = p
        playingFile = f
        routeWarned = false
        p.start()
        progress.setProgressCompat(0, false)
        progress.visibility = View.VISIBLE
        updateNowPlaying()
        refreshList()
    }

    private var routeWarned = false
    private fun toastOnce(msg: String) {
        if (!routeWarned) { routeWarned = true; toast(msg) }
    }

    private fun stopPlayback(refresh: Boolean = true) {
        if(refresh)held=null
        val p = player
        player = null
        playingFile = null
        p?.stop()
        progress.visibility = View.INVISIBLE
        updateNowPlaying()
        if (refresh && p != null) refreshList()
    }

    private fun updateNowPlaying() {
        val f = playingFile
        val mode=usageGroup.findViewWithTag<Chip>(usageName)?.text ?: usageName
        nowPlaying.text = if (f != null && player != null) "▶ ${title(f)}  ·  $mode" else getString(R.string.ready)+"  ·  "+mode
        stopBtn.isEnabled = player != null
        stopBtn.backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(if (player == null) R.color.alarm else R.color.danger))
        val tone = getColor(if (player == null) R.color.danger else R.color.ink)
        stopBtn.setTextColor(tone)
        stopBtn.iconTint = android.content.res.ColorStateList.valueOf(tone)
    }

    // ---------- Server ----------

    private fun setServer(on: Boolean) {
        if (on) {
            if (server?.running == true) return
            try {
                val pin = (100000 + java.security.SecureRandom().nextInt(900000)).toString()
                val page = assets.open("remote.html").bufferedReader().use { it.readText() }
                    .replace("#62e6cd",String.format(Locale.US,"#%06x", accent and 0xffffff))
                    .replace("#133632",String.format(Locale.US,"#%06x", wash and 0xffffff))
                lateinit var active: UploadServer
                val logo = resources.openRawResource(R.drawable.logo).use { it.readBytes() }
                active = UploadServer(soundsDir, pin, page, logo) { cmd, name ->
                    val task = java.util.concurrent.FutureTask<String> {
                        check(server === active && active.running)
                        remote(cmd, name)
                    }
                    runOnUiThread(task)
                    try { task.get(3, java.util.concurrent.TimeUnit.SECONDS) }
                    finally { task.cancel(false) }
                }
                server = active
                server!!.start(8080)
                serverUrl.text = "http://${localIp()}:8080"
                serverUrl.visibility = View.VISIBLE
                pinText.text = "PIN: $pin"
                pinText.visibility = View.VISIBLE
                val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
                    "${serverUrl.text}/#$pin", com.google.zxing.BarcodeFormat.QR_CODE, 420, 420)
                val pixels = IntArray(420 * 420) { if (matrix[it % 420, it / 420]) -16777216 else -1 }
                findViewById<ImageView>(R.id.qr).apply {
                    setImageBitmap(android.graphics.Bitmap.createBitmap(pixels, 420, 420, android.graphics.Bitmap.Config.ARGB_8888))
                    visibility = View.VISIBLE
                }
                serverStatus.text = getString(R.string.scan_browser)
            } catch (e: Exception) {
                server?.stop()
                server = null
                serverStatus.text = getString(R.string.server_error)
                serverSwitch.isChecked = false
            }
        } else {
            server?.stop()
            server = null
            findViewById<ImageView>(R.id.qr).visibility = View.GONE
            serverUrl.visibility = View.GONE
            pinText.visibility = View.GONE
            serverStatus.text = getString(R.string.server_off)
        }
    }

    private fun localIp(): String {
        try {
            for (ni in NetworkInterface.getNetworkInterfaces()) {
                if (ni.isLoopback || !ni.isUp) continue
                for (a in ni.inetAddresses) {
                    val h = a.hostAddress ?: continue
                    if (a.isSiteLocalAddress && !h.contains(':') && !ni.name.startsWith("rmnet")) return h
                }
            }
        } catch (_: Exception) {}
        return "?.?.?.?"
    }

    private var receiver: Receiver? = null
    private var receiverMessage = ""
    private val background = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val analyzing = mutableSetOf<String>()
    private val tones = listOf(0xFF62E6CD,0xFFFFBF66,0xFF86CEFF,0xFFE8EDF2).map { it.toInt() }
    private val themes get() = arrayOf(getString(R.string.dark_mint),getString(R.string.amber),getString(R.string.ice_blue),getString(R.string.mono_theme))
    private val symbols = arrayOf("", "◆", "●", "♫", "▲", "✦", "■")
    private val accent get() = tones[prefs.getInt("theme",0)]
    private val wash get() = androidx.core.graphics.ColorUtils.blendARGB(getColor(R.color.ink),accent,0.16f)
    private fun defaultTitle(f:File) = SignalPack.label(f,this) ?: f.nameWithoutExtension
    private fun title(f:File) = prefs.getString("label:"+f.name,null) ?: defaultTitle(f)
    private fun tint(v:MaterialButton) { v.setTextColor(accent) }

    private fun initTools() {
        findViewById<MaterialButton>(R.id.language).apply {
            text=az.mintess.audio.Ui.label(this@MainActivity)
            setOnClickListener { az.mintess.audio.Ui.choose(this@MainActivity) }
        }
        tint(findViewById(R.id.edit))
        tint(findViewById(R.id.packs))
        tint(findViewById(R.id.refreshBtn))
        progress.setIndicatorColor(accent)
        boostValue.setTextColor(accent)
        boostSlider.trackActiveTintList=android.content.res.ColorStateList.valueOf(accent)
        boostSlider.thumbTintList=android.content.res.ColorStateList.valueOf(accent)
        for (id in listOf(R.id.addFiles,R.id.pairPhone,R.id.themeBtn,R.id.floatBtn)) {
            findViewById<MaterialButton>(id).backgroundTintList=android.content.res.ColorStateList.valueOf(accent)
        }
        findViewById<MaterialButton>(R.id.themeBtn).apply {
            text=getString(R.string.theme)+" · "+themes[prefs.getInt("theme",0)]
            setOnClickListener {
                MaterialAlertDialogBuilder(this@MainActivity).setTitle(getString(R.string.theme)).setItems(themes){_,i->
                    prefs.edit().putInt("theme",i).apply()
                    recreate()
                }.show()
            }
        }
        fun toggle(id:Int,key:String,fn:(Boolean)->Unit){
            findViewById<MaterialSwitch>(id).apply {
                isChecked=prefs.getBoolean(key,false)
                setOnCheckedChangeListener{_,on->prefs.edit().putBoolean(key,on).apply();fn(on)}
            }
        }
        toggle(R.id.hold,"hold"){stopPlayback()}
        toggle(R.id.balance,"balance"){
            player?.setBoostDb(adjusted(boostSlider.value))
            refreshList()
        }
        toggle(R.id.sharing,"receiving"){startReceiver(it)}
        findViewById<View>(R.id.pairPhone).setOnClickListener {
            val r=receiver
            if(r==null || r.id.isBlank()) toast(getString(R.string.enable))
            else {
                r.invite()
                receiverMessage=""
                displayPair()
                it.postDelayed({ if(receiver===r && r.expired()) displayPair() },181000)
            }
        }
        findViewById<View>(R.id.revoke).setOnClickListener {
            getSharedPreferences("share",0).edit().remove("token").apply()
            receiver?.revoke()
            receiverMessage=""
            displayPair()
        }
        findViewById<View>(R.id.packs).setOnClickListener { packs() }
        findViewById<View>(R.id.floatBtn).setOnClickListener { overlay() }
        if(prefs.getBoolean("receiving",false)) startReceiver(true) else displayPair()
    }

    private fun displayPair(){
        val r=receiver
        findViewById<View>(R.id.shareDetails).visibility=if(r==null) View.GONE else View.VISIBLE
        val view=findViewById<ImageView>(R.id.shareQr)
        val status=findViewById<TextView>(R.id.shareState)
        view.visibility=View.GONE
        status.text=when {
            receiverMessage.isNotEmpty()->receiverMessage
            r==null -> getString(R.string.disabled)
            r.id.isEmpty() -> getString(R.string.preparing)
            r.code.isEmpty() || r.expired() -> if(r.paired) getString(R.string.paired) else getString(R.string.new_code)
            else -> {
                val ip=localIp()
                if(ip.contains('?')) return run { status.text=getString(R.string.wifi) }
                val url="share735://pair?ip="+ip+"&id="+r.id+"&code="+r.code
                val q=com.google.zxing.qrcode.QRCodeWriter().encode(url,com.google.zxing.BarcodeFormat.QR_CODE,500,500)
                val pixels=IntArray(250000){if(q[it%500,it/500]) -16777216 else -1}
                view.setImageBitmap(android.graphics.Bitmap.createBitmap(pixels,500,500,android.graphics.Bitmap.Config.ARGB_8888))
                view.visibility=View.VISIBLE
                "IP  "+ip+"\n"+getString(R.string.device_id)+"  "+r.id.take(12)+"\n"+getString(R.string.code)+"  "+r.code+"  ·  "+getString(R.string.minutes)
            }
        }
    }

    private fun startReceiver(on:Boolean){
        receiver?.close()
        receiver=null
        receiverMessage=""
        if(on){
            lateinit var r:Receiver
            r=Receiver(this,soundsDir){
                runOnUiThread {
                    if(receiver===r){displayPair();refreshList()}
                }
            }
            receiver=r
            r.start { _->runOnUiThread {
                if(receiver===r){receiverMessage=getString(R.string.receiver_error);displayPair()}
            }}
        }
        displayPair()
    }

    private fun editPad(f:File){
        val box=LinearLayout(this).apply {orientation=LinearLayout.VERTICAL;setPadding(40,8,40,8)}
        val name=android.widget.EditText(this).apply {setText(title(f));hint=getString(R.string.pad_name);isSingleLine=true}
        box.addView(name)
        fun picker(values:Array<String>,key:String):android.widget.Spinner {
            val spinner=android.widget.Spinner(this)
            spinner.adapter=android.widget.ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,values)
            spinner.setSelection(prefs.getInt(key+f.name,0))
            box.addView(spinner,-1,(52*resources.displayMetrics.density).toInt())
            return spinner
        }
        val icon=picker(symbols.copyOf().apply{this[0]=getString(R.string.no_icon)},"icon:")
        val color=picker(arrayOf(getString(R.string.theme_color),getString(R.string.mint),getString(R.string.amber),getString(R.string.blue),getString(R.string.white)),"color:")
        MaterialAlertDialogBuilder(this).setTitle(getString(R.string.edit_pad))
            .setView(ScrollView(this).apply{addView(box)})
            .setNeutralButton(getString(R.string.trim)){_,_->cut(f)}
            .setPositiveButton(getString(R.string.save)){_,_->
                val custom=name.text.toString().trim().take(60).takeIf { it.isNotEmpty() && it!=defaultTitle(f) }
                prefs.edit().putString("label:"+f.name,custom)
                    .putInt("icon:"+f.name,icon.selectedItemPosition)
                    .putInt("color:"+f.name,color.selectedItemPosition).apply()
                refreshList()
            }.setNegativeButton(getString(R.string.cancel),null).show()
    }

    private fun cut(f:File){
        val meta=android.media.MediaMetadataRetriever()
        val ms=try {
            meta.setDataSource(f.path)
            meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L
        }catch(_:Exception){0L}finally{runCatching{meta.release()}}
        if(ms<2){toast(getString(R.string.duration));return}
        val container=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(40,12,40,12)}
        val caption=TextView(this).apply{textSize=17f}
        container.addView(caption)
        val slider=com.google.android.material.slider.RangeSlider(this).apply{
            valueFrom=0f;valueTo=ms/1000f;values=listOf(0f,valueTo)
            setLabelFormatter{String.format(Locale.US,"%.2f s",it)}
        }
        fun show(){caption.text=String.format(Locale.US,"%.2f – %.2f "+getString(R.string.seconds),slider.values[0],slider.values[1])}
        slider.addOnChangeListener{_,_,_->show()}
        show()
        container.addView(slider)
        MaterialAlertDialogBuilder(this).setTitle(getString(R.string.trim)).setView(container)
            .setNegativeButton(getString(R.string.cancel),null).setPositiveButton(getString(R.string.copy)){_,_->
                val a=(slider.values[0]*1000).toLong()
                val b=(slider.values[1]*1000).toLong()
                if(b<=a){toast(getString(R.string.range));return@setPositiveButton}
                toast(getString(R.string.trimming))
                background.execute {
                    val result=runCatching {
                        val tmp=File.createTempFile("cut",".wav",filesDir)
                        try{
                            az.mintess.audio.AudioFiles.decode(f,tmp,a,b)
                            val target=File(soundsDir,f.nameWithoutExtension.take(45)+" - "+System.currentTimeMillis()+".wav")
                            check(tmp.renameTo(target))
                        }finally{tmp.delete()}
                    }
                    runOnUiThread {if(!isDestroyed){refreshList();toast(if(result.isSuccess)getString(R.string.trimmed) else getString(R.string.trim_failed))}}
                }
            }.show()
    }

    private fun adjusted(value:Float,f:File?=playingFile):Float {
        if(f==null || !prefs.getBoolean("balance",false))return value
        return (value + prefs.getFloat("level2:"+f.name,0f)).coerceIn(0f,30f)
    }
    private fun analyze(f:File){
        val key="level2:"+f.name
        if(!prefs.getBoolean("balance",false)||prefs.contains(key)||!analyzing.add(key))return
        background.execute {
            val level=runCatching {
                val rms=az.mintess.audio.AudioFiles.decode(f,null)
                if(rms<0.0001)0f else (20*kotlin.math.log10(0.23/rms)).toFloat().coerceIn(-3f,12f)
            }.getOrNull()
            runOnUiThread {
                analyzing.remove(key)
                if(!isDestroyed && level!=null && f.exists()){
                    prefs.edit().putFloat(key,level).apply()
                    if(playingFile==f)player?.setBoostDb(adjusted(boostSlider.value))
                }
            }
        }
    }
    private var floating:LinearLayout?=null
    private fun hideOverlay(){
        floating?.let { runCatching { windowManager.removeView(it) } }
        floating=null
    }
    private fun overlay(){
        if(floating!=null){hideOverlay();return}
        if(!android.provider.Settings.canDrawOverlays(this)){
            runCatching {
                startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,android.net.Uri.parse("package:"+packageName)))
            }
            toast(getString(R.string.permit))
            return
        }
        val files=sounds().sortedByDescending { it.name in favorites }.take(3)
        if(files.isEmpty()){toast(getString(R.string.add_first));return}
        val bar=LinearLayout(this).apply { setBackgroundColor(getColor(R.color.panel)) }
        val type=if(Build.VERSION.SDK_INT>=26) android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else android.view.WindowManager.LayoutParams.TYPE_PHONE
        val lp=android.view.WindowManager.LayoutParams(-2,-2,type,
            android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,android.graphics.PixelFormat.TRANSLUCENT)
        lp.gravity=android.view.Gravity.TOP or android.view.Gravity.START
        lp.y=100
        val unit=(52*resources.displayMetrics.density).toInt()
        fun key(label:String,desc:String,color:Int,fn:()->Unit):TextView{
            val v=TextView(this).apply {
                text=label; textSize=17f;contentDescription=desc
                gravity=android.view.Gravity.CENTER
                setTextColor(color);setOnClickListener{fn()}
            }
            bar.addView(v,unit,unit)
            return v
        }
        var dx=0f;var dy=0f
        key("⠿",getString(R.string.move),accent){}.setOnTouchListener{_,event->
            when(event.actionMasked){
                0->{dx=event.rawX-lp.x;dy=event.rawY-lp.y}
                2->{lp.x=(event.rawX-dx).toInt();lp.y=(event.rawY-dy).toInt();windowManager.updateViewLayout(bar,lp)}
            }
            true
        }
        files.forEachIndexed{i,f->
            key((i+1).toString(),title(f),accent){if(f.exists())play(f)}
        }
        key("■",getString(R.string.stop_one),getColor(R.color.danger)){stopPlayback()}
        key("×",getString(R.string.close),getColor(R.color.paper)){stopPlayback();hideOverlay()}
        runCatching{windowManager.addView(bar,lp);floating=bar}.onFailure{toast(getString(R.string.window_error))}
    }

    private fun packs(){
        val groups=arrayOf(getString(R.string.short_sounds),getString(R.string.fx))
        MaterialAlertDialogBuilder(this).setTitle(getString(R.string.pack_title)).setItems(groups){_,i->
            background.execute {
                val result=runCatching { SignalPack.install(i,soundsDir) }
                runOnUiThread {
                    if(!isDestroyed){
                        showPage(0)
                        toast(result.fold({if(it==0)getString(R.string.installed) else getString(R.string.count_added)+" · "+it},{getString(R.string.pack_error)}))
                    }
                }
            }
        }.show()
    }

    private var held:View?=null
    private fun wirePad(item:View,f:File){
        item.setOnClickListener {
            if(editing)editPad(f) else if(isPlayingFile(f))stopPlayback() else play(f)
        }
        if(editing){
            item.setOnLongClickListener{
                it.startDragAndDrop(android.content.ClipData.newPlainText("pad",f.name),View.DragShadowBuilder(it),f,0)
            }
            item.setOnDragListener { v,event ->
                val from=event.localState as? File
                if(from==null)false else {
                    when(event.action){
                        android.view.DragEvent.ACTION_DRAG_ENTERED->v.alpha=0.55f
                        android.view.DragEvent.ACTION_DRAG_EXITED,android.view.DragEvent.ACTION_DRAG_ENDED->v.alpha=1f
                        android.view.DragEvent.ACTION_DROP->{
                            val list=sounds().toMutableList()
                            val target=list.indexOf(f)
                            if(target>=0 && list.remove(from)){
                                list.add(target,from)
                                val update=prefs.edit()
                                list.forEachIndexed{i,file->update.putInt("order:"+file.name,i)}
                                update.apply()
                                root.post{refreshList()}
                            }
                        }
                    }
                    true
                }
            }
        }else if(prefs.getBoolean("hold",false)){
            item.setOnTouchListener { v,e ->
                when(e.actionMasked){
                    android.view.MotionEvent.ACTION_DOWN->{
                        held=v
                        v.isPressed=true
                        play(f,true)
                    }
                    android.view.MotionEvent.ACTION_UP,android.view.MotionEvent.ACTION_CANCEL->{
                        v.isPressed=false
                        if(held===v){held=null;stopPlayback()}
                    }
                }
                true
            }
        }
    }
    private fun isPlayingFile(f:File)=player!=null && playingFile==f
    override fun onPause(){
        if(held!=null){held=null;stopPlayback()}
        super.onPause()
    }


    override fun onDestroy() {
        receiver?.close()
        receiver=null
        background.shutdownNow()
        hideOverlay()
        stopPlayback(refresh = false)
        server?.stop()
        super.onDestroy()
    }
}

