package com.lynn.bass

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvBassVal: TextView
    private lateinit var tvSubVal: TextView
    private lateinit var tvLoudVal: TextView
    private lateinit var sbBass: SeekBar
    private lateinit var sbSub: SeekBar
    private lateinit var sbLoud: SeekBar
    private lateinit var btnPower: Button
    private lateinit var btnTestBeat: Button
    private var selectedPreset = "Daily Smooth"
    @Volatile private var isPlayingBeat = false
    private val uiHandler = Handler(Looper.getMainLooper())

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
            text = "🌸 ROG x SAKURA AUDIO ENGINE • PRO EDITION"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FF75A8"))
            setPadding(24, 10, 24, 10)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A1329"))
                cornerRadius = 40f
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
            text = "Daily Smooth, MOBA Arena, & High-Power Sub-Bass DSP"
            textSize = 13f
            setTextColor(Color.parseColor("#D9B8C8"))
            setPadding(0, 0, 0, 28)
        }

        val cardPreset = makeCard()
        cardPreset.addView(makeLabel("🎮 Pilih Mode Audio (8 Preset)"))

        val presets = listOf(
            "Daily Smooth",
            "MOBA Arena",
            "ROG Sub-Bass",
            "JKT48 Live Concert",
            "Extreme Headphone",
            "FPS Footstep",
            "iPhone 18 Pro Headset",
            "Deep Sub-Bass Headset"
        )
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

        presets.chunked(2).forEachIndexed { rowIdx, rowItems ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (rowIdx > 0) topMargin = 14 }
            }
            rowItems.forEachIndexed { colIdx, name ->
                val b = Button(this).apply {
                    text = name
                    textSize = 12f
                    isAllCaps = false
                    setTypeface(null, Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(0, 106, 1f).apply {
                        if (colIdx == 0 && rowItems.size > 1) rightMargin = 14
                    }
                    setOnClickListener {
                        selectedPreset = name
                        when (name) {
                            "Daily Smooth" -> { sbBass.progress = 420; sbSub.progress = 5; sbLoud.progress = 260 }
                            "MOBA Arena" -> { sbBass.progress = 550; sbSub.progress = 8; sbLoud.progress = 420 }
                            "ROG Sub-Bass" -> { sbBass.progress = 920; sbSub.progress = 14; sbLoud.progress = 650 }
                            "JKT48 Live Concert" -> { sbBass.progress = 680; sbSub.progress = 11; sbLoud.progress = 520 }
                            "Extreme Headphone" -> { sbBass.progress = 1000; sbSub.progress = 15; sbLoud.progress = 750 }
                            "FPS Footstep" -> { sbBass.progress = 350; sbSub.progress = 3; sbLoud.progress = 800 }
                            "iPhone 18 Pro Headset" -> { sbBass.progress = 780; sbSub.progress = 12; sbLoud.progress = 560 }
                            "Deep Sub-Bass Headset" -> { sbBass.progress = 940; sbSub.progress = 15; sbLoud.progress = 640 }
                        }
                            "MOBA Arena" -> { sbBass.progress = 550; sbSub.progress = 8; sbLoud.progress = 420 }
                            "ROG Sub-Bass" -> { sbBass.progress = 920; sbSub.progress = 14; sbLoud.progress = 650 }
                            "JKT48 Live Concert" -> { sbBass.progress = 680; sbSub.progress = 11; sbLoud.progress = 520 }
                            "Extreme Headphone" -> { sbBass.progress = 1000; sbSub.progress = 15; sbLoud.progress = 750 }
                            "FPS Footstep" -> { sbBass.progress = 350; sbSub.progress = 3; sbLoud.progress = 800 }
                            "iPhone 18 Pro Headset",
            "Deep Sub-Bass Headset" -> { sbBass.progress = 760; sbSub.progress = 11; sbLoud.progress = 580 }
                        }
                        refreshPresetButtons()
                        if (BassEngineService.isRunning) syncServiceState()
                    }
                }
                presetBtns.add(b)
                row.addView(b)
            }
            cardPreset.addView(row)
        }
        refreshPresetButtons()

        val cardSliders = makeCard().apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = 22
        }

        tvBassVal = makeLabel("🔊 Bass Boost Punch: 42%")
        sbBass = makeSeekBar(1000, 420) { p ->
            tvBassVal.text = "🔊 Bass Boost Punch: ${p / 10}%"
            if (BassEngineService.isRunning) pushServiceUpdate()
        }

        tvSubVal = makeLabel("💥 Sub-Bass Punch (60–250Hz): +5 dB")
        sbSub = makeSeekBar(15, 5) { p ->
            tvSubVal.text = "💥 Sub-Bass Punch (60–250Hz): +$p dB"
            if (BassEngineService.isRunning) pushServiceUpdate()
        }

        tvLoudVal = makeLabel("⚡ Pre-Amp & Loudness Boost: +3.0 dB")
        sbLoud = makeSeekBar(800, 150) { p ->
            tvLoudVal.text = "⚡ Pre-Amp & Loudness Boost: +${String.format("%.1f", (p * 2) / 100f)} dB"
            if (BassEngineService.isRunning) pushServiceUpdate()
        }

        cardSliders.addView(tvBassVal)
        cardSliders.addView(sbBass)
        cardSliders.addView(tvSubVal)
        cardSliders.addView(sbSub)
        cardSliders.addView(tvLoudVal)
        cardSliders.addView(sbLoud)

        tvStatus = TextView(this).apply {
            text = "Status: ${BassEngineService.statusMessage}"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FF9EC2"))
            setPadding(0, 24, 0, 18)
        }

        btnPower = Button(this).apply {
            text = if (BassEngineService.isRunning) "🛑 MATIKAN GAMING BASS ENGINE" else "🔥 NYALAKAN GAMING BASS ENGINE"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 132)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF2E78"))
                cornerRadius = 34f
            }
            setOnClickListener {
                if (!BassEngineService.isRunning) {
                    pushServiceUpdate()
                    text = "🛑 MATIKAN GAMING BASS ENGINE"
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#8E1C46"))
                        cornerRadius = 34f
                    }
                    uiHandler.postDelayed({ tvStatus.text = "Status: ${BassEngineService.statusMessage}" }, 350)
                } else {
                    val stopIntent = Intent(this@MainActivity, BassEngineService::class.java).apply {
                        action = BassEngineService.ACTION_STOP
                    }
                    startService(stopIntent)
                    text = "🔥 NYALAKAN GAMING BASS ENGINE"
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#FF2E78"))
                        cornerRadius = 34f
                    }
                    tvStatus.text = "Status: Engine dimatikan"
                }
            }
        }

        btnTestBeat = Button(this).apply {
            text = "🥁 TES BEAT SUB-BASS SEKARANG (BEFORE / AFTER)"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FFD1E3"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 118).apply { topMargin = 16 }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A1329"))
                cornerRadius = 30f
                setStroke(2, Color.parseColor("#FF4D8D"))
            }
            setOnClickListener {
                if (!isPlayingBeat) startSubBassBeatTest() else stopSubBassBeatTest()
            }
        }

        box.addView(badge)
        box.addView(title)
        box.addView(subTitle)
        box.addView(cardPreset)
        box.addView(cardSliders)
        box.addView(tvStatus)
        box.addView(btnPower)
        box.addView(btnTestBeat)
        root.addView(box)
        setContentView(root)
    }

    private fun startSubBassBeatTest() {
        isPlayingBeat = true
        btnTestBeat.text = "⏹️ HENTIKAN TES BEAT BASS"
        Thread {
            val sr = 44100
            val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val fmt = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sr)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            val track = AudioTrack(
                attrs,
                fmt,
                minBuf * 2,
                AudioTrack.MODE_STREAM,
                AudioManager.AUDIO_SESSION_ID_GENERATE
            )

            val sid = track.audioSessionId
            runOnUiThread {
                pushServiceUpdate(sid)
                uiHandler.postDelayed({ tvStatus.text = "Status: ${BassEngineService.statusMessage}" }, 300)
            }

            track.play()
            val beatSamples = sr / 2
            val buf = ShortArray(beatSamples)
            while (isPlayingBeat) {
                for (i in 0 until beatSamples) {
                    val t = i.toDouble() / sr
                    val freq = 52.0 + 95.0 * exp(-t * 28.0)
                    val env = exp(-t * 4.5)
                    val sample = (sin(2.0 * PI * freq * t) * env * 22000.0).toInt().coerceIn(-32767, 32767)
                    buf[i] = sample.toShort()
                }
                track.write(buf, 0, buf.size)
            }
            try {
                track.stop()
                track.release()
            } catch (_: Exception) {
            }
        }.start()
    }

    private fun stopSubBassBeatTest() {
        isPlayingBeat = false
        btnTestBeat.text = "🥁 TES BEAT SUB-BASS SEKARANG (BEFORE / AFTER)"
    }

    private fun pushServiceUpdate(extraSid: Int = -1) {
        val intent = Intent(this, BassEngineService::class.java).apply {
            action = BassEngineService.ACTION_UPDATE
            putExtra("bass", sbBass.progress)
            putExtra("subGain", sbSub.progress.toFloat())
            putExtra("loudness", sbLoud.progress)
            putExtra("preset", selectedPreset)
            if (extraSid > 0) putExtra("testSessionId", extraSid)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
    }

    private fun makeCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(32, 30, 32, 32)
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#1E0F21"))
            cornerRadius = 32f
            setStroke(2, Color.parseColor("#3D1C3E"))
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }

    private fun makeLabel(txt: String) = TextView(this).apply {
        text = txt
        textSize = 13f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor("#FFE3EE"))
        setPadding(0, 12, 0, 10)
    }

    private fun makeSeekBar(maxVal: Int, initVal: Int, onChange: (Int) -> Unit) = SeekBar(this).apply {
        max = maxVal
        progress = initVal
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { onChange(p) }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
    }

    override fun onDestroy() {
        stopSubBassBeatTest()
        super.onDestroy()
    }
}
