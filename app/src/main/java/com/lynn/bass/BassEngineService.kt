package com.lynn.bass

import android.app.*
import android.content.Intent
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.IBinder

class BassEngineService : Service() {

    companion object {
        const val ACTION_UPDATE = "com.lynn.bass.UPDATE"
        const val ACTION_STOP = "com.lynn.bass.STOP"
        var isRunning = false
        var currentBass = 850
        var currentSubGain = 12f
        var currentLoudness = 350
        var currentPreset = "ROG Sub-Bass"
        var statusMessage = "Siap dinyalakan"
    }

    private var bassBoost: BassBoost? = null
    private var equalizer: Equalizer? = null
    private var loudness: LoudnessEnhancer? = null
    private var dynamics: DynamicsProcessing? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            releaseEffects()
            isRunning = false
            statusMessage = "Engine dimatikan"
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        currentBass = intent?.getIntExtra("bass", currentBass) ?: currentBass
        currentSubGain = intent?.getFloatExtra("subGain", currentSubGain) ?: currentSubGain
        currentLoudness = intent?.getIntExtra("loudness", currentLoudness) ?: currentLoudness
        currentPreset = intent?.getStringExtra("preset") ?: currentPreset

        startForegroundNotif()
        applyGamingAudioDsp()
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
            .setContentTitle("🎧 LynnBass Gaming DSP Aktif")
            .setContentText("Preset: $currentPreset • Sub-Bass +${currentSubGain.toInt()}dB")
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentIntent(pi)
            .build()
        startForeground(48, notif)
    }

    private fun applyGamingAudioDsp() {
        try {
            // Session 0 = Global Output Mix (mempengaruhi semua pemutar musik, YouTube, & game)
            if (bassBoost == null) {
                bassBoost = BassBoost(100, 0).apply { enabled = true }
            }
            bassBoost?.apply {
                if (strengthSupported) setStrength(currentBass.coerceIn(0, 1000).toShort())
                enabled = true
            }

            if (loudness == null) {
                loudness = LoudnessEnhancer(0).apply { enabled = true }
            }
            loudness?.apply {
                setTargetGain(currentLoudness.coerceIn(0, 1000))
                enabled = true
            }

            if (equalizer == null) {
                equalizer = Equalizer(100, 0).apply { enabled = true }
            }
            equalizer?.let { eq ->
                val bands = eq.numberOfBands.toInt()
                val minLvl = eq.bandLevelRange[0]
                val maxLvl = eq.bandLevelRange[1]
                for (b in 0 until bands) {
                    val freqHz = eq.getCenterFreq(b.toShort()) / 1000
                    val ratio = when {
                        freqHz <= 120 -> (currentSubGain / 15f).coerceIn(0f, 1f) // Sub & Punch Bass maksimal
                        freqHz <= 400 -> (currentSubGain / 25f).coerceIn(0f, 0.6f) // Warm Low-Mid
                        freqHz in 1000..3500 -> 0.25f // Jaga vokal tetap jernih
                        else -> 0.45f // Clarity treble ala ROG
                    }
                    val target = (maxLvl * ratio).toInt().coerceIn(minLvl.toInt(), maxLvl.toInt())
                    eq.setBandLevel(b.toShort(), target.toShort())
                }
                eq.enabled = true
            }

            // DynamicsProcessing: Multi-band Sub-Bass + Anti-Clipping Limiter khas HP Gaming
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                dynamics?.release()
                val cfg = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2, true, 5, true, 5, true, 5, true
                ).build()
                dynamics = DynamicsProcessing(100, 0, cfg).apply {
                    val freqs = floatArrayOf(55f, 120f, 500f, 2500f, 10000f)
                    val gains = floatArrayOf(
                        currentSubGain,
                        currentSubGain * 0.75f,
                        -1.5f,
                        2.5f,
                        4.0f
                    )
                    for (ch in 0 until 2) {
                        for (band in 0 until 5) {
                            val eqBand = getPreEqBandByChannelIndex(ch, band)
                            eqBand.isEnabled = true
                            eqBand.cutoffFrequency = freqs[band]
                            eqBand.gain = gains[band]
                        }
                        val limiter = getLimiterByChannelIndex(ch)
                        limiter.isEnabled = true
                        limiter.threshold = -1.5f
                        limiter.ratio = 10f
                        limiter.attackTime = 2f
                        limiter.releaseTime = 60f
                        limiter.postGain = 2.0f
                    }
                    enabled = true
                }
            }
            statusMessage = "✅ Gaming DSP Aktif ($currentPreset)"
        } catch (e: Exception) {
            statusMessage = "⚠️ DSP Terbatas di ROM ini: ${e.message?.take(60)}"
        }
    }

    private fun releaseEffects() {
        try { bassBoost?.release() } catch (_: Exception) {}
        try { equalizer?.release() } catch (_: Exception) {}
        try { loudness?.release() } catch (_: Exception) {}
        try { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) dynamics?.release() } catch (_: Exception) {}
        bassBoost = null; equalizer = null; loudness = null; dynamics = null
    }

    override fun onDestroy() {
        releaseEffects()
        isRunning = false
        super.onDestroy()
    }
}
