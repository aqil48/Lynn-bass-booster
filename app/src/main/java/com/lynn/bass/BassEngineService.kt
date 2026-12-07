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
        ContextCompat.registerReceiver(this, sessionReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            releaseAll()
            isRunning = false
            statusMessage = "Engine dimatikan"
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

    private fun applyToAllSessions() {
        var successCount = 0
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
        statusMessage = "✅ High-Power Bass DSP Aktif ($currentPreset • $successCount Sesi)"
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
