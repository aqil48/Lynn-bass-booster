package com.lynn.bass

import android.app.*
import android.content.*
import android.media.audiofx.*
import android.os.Build
import android.os.IBinder

class BassEngineService : Service() {

    companion object {
        const val ACTION_UPDATE = "com.lynn.bass.UPDATE"
        const val ACTION_STOP = "com.lynn.bass.STOP"
        var isRunning = false
        var currentBass = 900
        var currentSubGain = 14f
        var currentLoudness = 500
        var currentPreset = "ROG Sub-Bass"
        var statusMessage = "Siap dinyalakan"
        val activeSessions = LinkedHashSet<Int>().apply { add(0) }
    }

    private data class SessionFx(
        var bass: BassBoost? = null,
        var eq: Equalizer? = null,
        var loud: LoudnessEnhancer? = null
    )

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
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(sessionReceiver, filter, RECEIVER_EXPORTED)
        } else {
            registerReceiver(sessionReceiver, filter)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            releaseAll()
            isRunning = false
            statusMessage = "Engine dimatikan"
            stopForeground(STOP_FOREGROUND_REMOVE)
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
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = Notification.Builder(this, chId)
            .setContentTitle("🎧 LynnBass DSP Aktif (${activeSessions.size} Sesi)")
            .setContentText("$currentPreset • Bass ${currentBass / 10}% • +${currentSubGain.toInt()}dB")
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentIntent(pi)
            .build()
        startForeground(48, notif)
    }

    private fun applyToAllSessions() {
        var successCount = 0
        var lastError = ""
        for (sid in activeSessions.toList()) {
            try {
                val fx = fxMap.getOrPut(sid) { SessionFx() }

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
                    for (b in 0 until bands) {
                        val freqHz = eq.getCenterFreq(b.toShort()) / 1000
                        // Fokus 60Hz - 250Hz supaya tembus di speaker HP maupun headset!
                        val lvl = when {
                            freqHz <= 100 -> maxLvl
                            freqHz <= 260 -> (maxLvl * 0.85).toInt()
                            freqHz <= 600 -> (minLvl * 0.25).toInt() // Cut boxy mid biar bass terasa dalam
                            freqHz in 1000..4000 -> (maxLvl * 0.30).toInt()
                            else -> (maxLvl * 0.50).toInt()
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
            } catch (e: Exception) {
                lastError = e.message?.take(50) ?: "Blocked"
            }
        }
        statusMessage = if (successCount > 0) {
            "✅ DSP Aktif di $successCount Sesi Audio ($currentPreset)"
        } else {
            "⚠️ Sistem blokir Session 0 ($lastError) — Klik Tes Beat di bawah!"
        }
    }

    private fun releaseSession(sid: Int) {
        fxMap.remove(sid)?.let {
            try { it.bass?.release() } catch (_: Exception) {}
            try { it.eq?.release() } catch (_: Exception) {}
            try { it.loud?.release() } catch (_: Exception) {}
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
