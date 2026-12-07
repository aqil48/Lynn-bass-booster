package com.lynn.bass

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvBassVal: TextView
    private lateinit var tvSubVal: TextView
    private lateinit var tvLoudVal: TextView
    private lateinit var sbBass: SeekBar
    private lateinit var sbSub: SeekBar
    private lateinit var sbLoud: SeekBar
    private lateinit var btnPower: Button
    private var selectedPreset = "ROG Sub-Bass"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
        }

        val root = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#120914")) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 52, 44, 60)
        }

        val badge = TextView(this).apply {
            text = "🌸 ROG x SAKURA AUDIO ENGINE • GLOBAL DSP"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FF75A8"))
            setPadding(24, 10, 24, 10)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A1329")); cornerRadius = 40f
                setStroke(2, Color.parseColor("#FF4D8D"))
            }
        }

        val title = TextView(this).apply {
            text = "LynnBass Gaming"
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, 18, 0, 4)
        }

        val subTitle = TextView(this).apply {
            text = "Sub-Bass Booster + Anti-Clipping Limiter untuk Semua Aplikasi & Game"
            textSize = 13f
            setTextColor(Color.parseColor("#D9B8C8"))
            setPadding(0, 0, 0, 28)
        }

        // Card Preset Cepat
        val cardPreset = makeCard()
        cardPreset.addView(makeLabel("🎮 Pilih Mode Audio Gaming"))

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 14 }
        }

        val presets = listOf("ROG Sub-Bass", "JKT48 Live Concert", "Extreme Headphone", "FPS Footstep")
        val presetBtns = mutableListOf<Button>()

        fun refreshPresetButtons() {
            presetBtns.forEach { b ->
                val active = b.text.toString() == selectedPreset
                b.setTextColor(if (active) Color.WHITE else Color.parseColor("#F3C6D8"))
                b.background = GradientDrawable().apply {
                    setColor(if (active) Color.parseColor("#FF4D8D") else Color.parseColor("#281429"))
                    cornerRadius = 24f
                    setStroke(2, if (active) Color.parseColor("#FF9EC2") else Color.parseColor("#4B2347"))
                }
            }
        }

        presets.forEachIndexed { i, name ->
            val b = Button(this).apply {
                text = name
                textSize = 12f
                isAllCaps = false
                setTypeface(null, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, 108, 1f).apply {
                    if (i % 2 == 0) rightMargin = 12
                }
                setOnClickListener {
                    selectedPreset = name
                    when (name) {
                        "ROG Sub-Bass" -> { sbBass.progress = 880; sbSub.progress = 13; sbLoud.progress = 380 }
                        "JKT48 Live Concert" -> { sbBass.progress = 780; sbSub.progress = 11; sbLoud.progress = 450 }
                        "Extreme Headphone" -> { sbBass.progress = 1000; sbSub.progress = 15; sbLoud.progress = 520 }
                        "FPS Footstep" -> { sbBass.progress = 620; sbSub.progress = 8; sbLoud.progress = 600 }
                    }
                    refreshPresetButtons()
                    if (BassEngineService.isRunning) pushServiceUpdate()
                }
            }
            presetBtns.add(b)
            if (i < 2) row1.addView(b) else row2.addView(b)
        }
        cardPreset.addView(row1)
        cardPreset.addView(row2)
        refreshPresetButtons()

        // Card Slider Manual
        val cardSliders = makeCard().apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = 22
        }

        tvBassVal = makeLabel("🔊 Bass Boost Punch: 88%")
        sbBass = makeSeekBar(1000, 880) { p ->
            tvBassVal.text = "🔊 Bass Boost Punch: ${p / 10}%"
            if (BassEngineService.isRunning) pushServiceUpdate()
        }

        tvSubVal = makeLabel("💥 Sub-Bass Gaming (32–60Hz): +13 dB")
        sbSub = makeSeekBar(15, 13) { p ->
            tvSubVal.text = "💥 Sub-Bass Gaming (32–60Hz): +$p dB"
            if (BassEngineService.isRunning) pushServiceUpdate()
        }

        tvLoudVal = makeLabel("⚡ Clarity & Loudness Enhancer: +3.8 dB")
        sbLoud = makeSeekBar(800, 380) { p ->
            tvLoudVal.text = "⚡ Clarity & Loudness Enhancer: +${String.format("%.1f", p / 100f)} dB"
            if (BassEngineService.isRunning) pushServiceUpdate()
        }

        cardSliders.addView(tvBassVal); cardSliders.addView(sbBass)
        cardSliders.addView(tvSubVal); cardSliders.addView(sbSub)
        cardSliders.addView(tvLoudVal); cardSliders.addView(sbLoud)

        tvStatus = TextView(this).apply {
            text = "Status: ${BassEngineService.statusMessage}"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FF9EC2"))
            setPadding(0, 28, 0, 20)
        }

        btnPower = Button(this).apply {
            text = if (BassEngineService.isRunning) "🛑 MATIKAN GAMING BASS ENGINE" else "🔥 NYALAKAN GAMING BASS ENGINE"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 136)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF2E78")); cornerRadius = 34f
            }
            setOnClickListener {
                if (!BassEngineService.isRunning) {
                    pushServiceUpdate()
                    text = "🛑 MATIKAN GAMING BASS ENGINE"
                    background = GradientDrawable().apply { setColor(Color.parseColor("#8E1C46")); cornerRadius = 34f }
                    tvStatus.text = "Status: ✅ Gaming DSP Aktif ($selectedPreset)"
                } else {
                    val stopIntent = Intent(this@MainActivity, BassEngineService::class.java).apply {
                        action = BassEngineService.ACTION_STOP
                    }
                    startService(stopIntent)
                    text = "🔥 NYALAKAN GAMING BASS ENGINE"
                    background = GradientDrawable().apply { setColor(Color.parseColor("#FF2E78")); cornerRadius = 34f }
                    tvStatus.text = "Status: Engine dimatikan"
                }
            }
        }

        box.addView(badge); box.addView(title); box.addView(subTitle)
        box.addView(cardPreset); box.addView(cardSliders)
        box.addView(tvStatus); box.addView(btnPower)
        root.addView(box)
        setContentView(root)
    }

    private fun pushServiceUpdate() {
        val intent = Intent(this, BassEngineService::class.java).apply {
            action = BassEngineService.ACTION_UPDATE
            putExtra("bass", sbBass.progress)
            putExtra("subGain", sbSub.progress.toFloat())
            putExtra("loudness", sbLoud.progress)
            putExtra("preset", selectedPreset)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
    }

    private fun makeCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(32, 30, 32, 32)
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#1E0F21")); cornerRadius = 32f
            setStroke(2, Color.parseColor("#3D1C3E"))
        }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    private fun makeLabel(txt: String) = TextView(this).apply {
        text = txt; textSize = 13f; setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor("#FFE3EE"))
        setPadding(0, 12, 0, 10)
    }

    private fun makeSeekBar(maxVal: Int, initVal: Int, onChange: (Int) -> Unit) = SeekBar(this).apply {
        max = maxVal; progress = initVal
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { onChange(p) }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
    }
}
