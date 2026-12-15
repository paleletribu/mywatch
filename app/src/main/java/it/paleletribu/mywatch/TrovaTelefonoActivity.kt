package it.paleletribu.mywatch

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.VideoView

// Schermata "trova telefono": schermo acceso anche da bloccato, video del
// vetro opaco a tutto schermo in loop, volume alto (ripristinato dopo),
// vibrazione. Si ferma col pulsante "Trovato! Ferma".
class TrovaTelefonoActivity : Activity() {
    private var video: VideoView? = null
    private var volumePrima = -1

    override fun onCreate(stato: Bundle?) {
        super.onCreate(stato)
        try { avvia() } catch (e: Exception) {
            val t = android.widget.TextView(this)
            t.text = "Errore video: " + e.javaClass.simpleName + " " + e.message
            t.textSize = 18f; setContentView(t)
        }
    }

    private fun avvia() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val pagina = FrameLayout(this).apply { setBackgroundColor(0xFFFFFFFF.toInt()) }
        val v = VideoView(this)
        video = v
        pagina.addView(v, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
        val ferma = Button(this).apply {
            text = "Trovato! Ferma"
            textSize = 20f
            setOnClickListener { finish() }
        }
        pagina.addView(ferma, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = 64 })
        setContentView(pagina)

        try {
            val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            volumePrima = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC,
                audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
        } catch (_: Exception) { }

        v.setVideoURI(Uri.parse("android.resource://$packageName/${R.raw.trova_telefono}"))
        v.setOnPreparedListener { lettore ->
            lettore.isLooping = true
            lettore.setVolume(1f, 1f)
            v.start()
        }
        v.setOnErrorListener { _, _, _ -> true }

        try {
            getSystemService(Vibrator::class.java)
                ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 400, 800), 0))
        } catch (_: Exception) { }
    }

    override fun onDestroy() {
        try { video?.stopPlayback() } catch (_: Exception) { }
        try { getSystemService(Vibrator::class.java)?.cancel() } catch (_: Exception) { }
        if (volumePrima >= 0) {
            try {
                (getSystemService(Context.AUDIO_SERVICE) as AudioManager)
                    .setStreamVolume(AudioManager.STREAM_MUSIC, volumePrima, 0)
            } catch (_: Exception) { }
        }
        super.onDestroy()
    }
}
