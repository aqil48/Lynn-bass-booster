package com.lynn.bass

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.audiofx.AudioEffect
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat

class BassEngineService : Service() {

    companion object {
        const val ACTION_UPDATE = "com.lynn.bass.UPDATE"
        const val ACTION_STOP = "com.lynn.bass.STOP"
        var isRunning = false
        var currentBass = 920
        var currentSubGain = 14f
        var currentLoudness = 550
        var currentPreset = "ROG Sub-Bass"
        var val modeTag = if (headsetOn) "🎧 Headset DSP" else "📱 Speaker DSP"
        val engineTag = if (dpCount > 0) "32-Bit MBC+EQ" else "Standard"
        statusMessage = "✅ $modeTag [$engineTag] • $currentPreset ($successCount Sesi)"
        val activeSessions = LinkedHashSet<Int>().apply { add(0) }
    }

    private data class SessionFx(
        var bass: BassBoost? = null,
        var eq: Equalizer? = null,
        var loud: LoudnessEnhancer? = null
    , var dp: DynamicsProcessing? = null)

    private val fxMap = HashMap<Int, SessionFx>()

    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val sid = intent?.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1) ?: -1
            if (sid <= 0) return
            when (intent?.action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                    activeSessions.add(sid)
                    if (isRunning) applyToAllSessions()
                }
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                    activeSessions.remove(sid)
                    releaseSession(sid)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        ContextCompat.registerReceiver(this, sessionReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            releaseAll()
            isRunning = false
            val modeTag = if (headsetOn) "🎧 Headset DSP" else "📱 Speaker DSP"
        val engineTag = if (dpCount > 0) "32-Bit MBC+EQ" else "Standard"
        statusMessage = "✅ $modeTag [$engineTag] • $currentPreset ($successCount Sesi)"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            stopSelf()
            return START_NOT_STICKY
        }

        val testSid = intent?.getIntExtra("testSessionId", -1) ?: -1
        if (testSid > 0) activeSessions.add(testSid)

        currentBass = intent?.getIntExtra("bass", currentBass) ?: currentBass
        currentSubGain = intent?.getFloatExtra("subGain", currentSubGain) ?: currentSubGain
        currentLoudness = intent?.getIntExtra("loudness", currentLoudness) ?: currentLoudness
        currentPreset = intent?.getStringExtra("preset") ?: currentPreset

        startForegroundNotif()
        applyToAllSessions()
        isRunning = true
        return START_STICKY
    }

    private fun startForegroundNotif() {
        val chId = "lynn_bass_dsp"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(chId, "LynnBass Gaming DSP", NotificationManager.IMPORTANCE_LOW)
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(ch)
        }
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, chId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notif = builder
            .setContentTitle("🎧 LynnBass DSP Aktif (High Power)")
            .setContentText("$currentPreset • Bass ${currentBass / 10}% • Pre-Amp +${(currentLoudness * 2) / 100}dB")
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentIntent(pi)
            .build()
        startForeground(48, notif)
    }

        private fun isHeadsetConnected(): Boolean {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return devices.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
    }

    private fun applyHeadsetDynamics(fx: SessionFx, sid: Int, headsetActive: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return try {
            val freqs = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
            if (fx.dp == null) {
                val cfg = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    true, freqs.size,
                    true, 3,
                    false, 0,
                    true
                ).build()
                fx.dp = DynamicsProcessing(1000, sid, cfg)
            }
            val dp = fx.dp ?: return false
            val bassNorm = (currentBass.coerceIn(0, 1000) / 1000f)
            val subBoost = currentSubGain.coerceIn(0f, 15f)
            val isIphoneHeadset = currentPreset.contains("iPhone 18 Pro")
            val isDeepHeadset = currentPreset.contains("Deep Sub-Bass")

            // Kurva 10-band: Sub-bass dalam (31-62Hz), Warm Punch bulat (125-250Hz), cut boxy (500Hz), clarity spatial (4-16kHz)
            val gains = when {
                isIphoneHeadset -> floatArrayOf(
                    4.5f + subBoost * 0.45f,   // 31 Hz: Deep sub-bass empuk
                    6.0f + bassNorm * 5.5f,    // 62 Hz: Round bass body
                    5.2f + bassNorm * 4.5f,    // 125 Hz: Warm punchy bass
                    2.2f + bassNorm * 1.8f,    // 250 Hz: Warmth tanpa mendem
                    -2.4f,                     // 500 Hz: Bersihkan frekuensi kotak/kaleng
                    0.8f,                      // 1 kHz: Vokal jernih
                    2.6f,                      // 2 kHz: Presence & detail
                    3.8f,                      // 4 kHz: Footstep & artikulasi
                    4.5f,                      // 8 kHz: Spatial air
                    5.0f                       // 16 kHz: Flagship sparkle
                )
                isDeepHeadset -> floatArrayOf(
                    7.5f + subBoost * 0.55f,
                    8.5f + bassNorm * 6.0f,
                    6.5f + bassNorm * 4.5f,
                    2.5f + bassNorm * 1.5f,
                    -3.0f,
                    0.5f,
                    2.0f,
                    3.2f,
                    3.8f,
                    4.2f
                )
                else -> floatArrayOf(
                    3.5f + subBoost * 0.4f,
                    4.5f + bassNorm * 5.0f,
                    4.0f + bassNorm * 4.0f,
                    1.5f + bassNorm * 1.5f,
                    -1.8f,
                    1.0f,
                    2.2f,
                    3.0f,
                    3.2f,
                    3.5f
                )
            }

            val scale = if (headsetActive) 1.0f else 0.72f
            val preEq = DynamicsProcessing.Eq(true, true, freqs.size)
            for (i in freqs.indices) {
                preEq.setBand(i, DynamicsProcessing.EqBand(true, freqs[i], gains[i] * scale))
            }
            dp.setPreEqAllChannelsTo(preEq)

            // Multiband Compressor 3-Band (Low <160Hz, Mid 160-2500Hz, High >2500Hz) untuk bass padat & bulat
            val mbc = DynamicsProcessing.Mbc(true, true, 3)
            mbc.setBand(0, DynamicsProcessing.MbcBand(true, 160f, 12f, 45f, 3.2f, -18f, 4f, -65f, 3.5f, 0f, if (headsetActive) 3.8f else 2.0f))
            mbc.setBand(1, DynamicsProcessing.MbcBand(true, 2500f, 15f, 60f, 2.2f, -16f, 3f, -65f, 2.5f, 0f, 1.2f))
            mbc.setBand(2, DynamicsProcessing.MbcBand(true, 20000f, 10f, 40f, 2.0f, -15f, 3f, -65f, 2.5f, 0f, 1.8f))
            dp.setMbcAllChannelsTo(mbc)

            // Limiter pelindung driver headset (-0.5 dB ceiling, anti clipping/pecah)
            val preGainDb = ((currentLoudness / 1000f) * 5.5f).coerceIn(0f, 6.0f)
            dp.setInputGainbyChannel(0, preGainDb)
            dp.setInputGainbyChannel(1, preGainDb)
            dp.setLimiterAllChannelsTo(
                DynamicsProcessing.Limiter(true, true, 0, 2.0f, 45f, 4.0f, -0.5f, 0f)
            )
            dp.enabled = true
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun applyToAllSessions() {
        var successCount = 0
        var dpCount = 0
        val headsetOn = isHeadsetConnected()
        for (sid in activeSessions.toList()) {
            try {
                val fx = fxMap.getOrPut(sid) { SessionFx() }

                if (applyHeadsetDynamics(fx, sid, headsetOn)) dpCount++
                if (fx.bass == null) fx.bass = BassBoost(1000, sid)
                fx.bass?.apply {
                    if (strengthSupported) setStrength(currentBass.coerceIn(0, 1000).toShort())
                    enabled = true
                }

                if (fx.eq == null) fx.eq = Equalizer(1000, sid)
                fx.eq?.let { eq ->
                    val bands = eq.numberOfBands.toInt()
                    val minLvl = eq.bandLevelRange[0].toInt()
                    val maxLvl = eq.bandLevelRange[1].toInt()
                    val bassFactor = (currentSubGain / 15f).coerceIn(0.3f, 1f)
                    for (b in 0 until bands) {
                        val freqHz = eq.getCenterFreq(b.toShort()) / 1000
                        val lvl = when {
                            freqHz <= 120 -> (maxLvl * bassFactor).toInt()
                            freqHz <= 280 -> (maxLvl * bassFactor * 0.85).toInt()
                            freqHz <= 800 -> (maxLvl * 0.25).toInt()
                            freqHz in 1000..4000 -> (maxLvl * 0.45).toInt()
                            else -> (maxLvl * 0.65).toInt()
                        }
                        eq.setBandLevel(b.toShort(), lvl.coerceIn(minLvl, maxLvl).toShort())
                    }
                    eq.enabled = true
                }

                if (fx.loud == null) fx.loud = LoudnessEnhancer(sid)
                fx.loud?.apply {
                    setTargetGain((currentLoudness * 2).coerceIn(0, 1600))
                    enabled = true
                }
                successCount++
            } catch (_: Exception) {
            }
        }
        val modeTag = if (headsetOn) "🎧 Headset DSP" else "📱 Speaker DSP"
        val engineTag = if (dpCount > 0) "32-Bit MBC+EQ" else "Standard"
        statusMessage = "✅ $modeTag [$engineTag] • $currentPreset ($successCount Sesi)"
    }

    private fun releaseSession(sid: Int) {
        fxMap.remove(sid)?.let {
            try { it.bass?.release() } catch (_: Exception) {}
            try { it.eq?.release() } catch (_: Exception) {}
            try { it.loud?.release() } catch (_: Exception) {}
            try { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.dp?.release() } catch (_: Exception) {}
        }
    }

    private fun releaseAll() {
        fxMap.keys.toList().forEach { releaseSession(it) }
    }

    override fun onDestroy() {
        try { unregisterReceiver(sessionReceiver) } catch (_: Exception) {}
        releaseAll()
        isRunning = false
        super.onDestroy()
    }
}
