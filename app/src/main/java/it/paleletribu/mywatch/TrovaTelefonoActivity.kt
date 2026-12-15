package it.paleletribu.mywatch

import android.app.Activity
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.VideoView

// Schermata "trova telefono": schermo acceso anche da bloccato, video del
// vetro opaco a tutto schermo in loop, volume alto (ripristinato dopo),
// vibrazione. Si ferma col pulsante "Trovato! Ferma".
// Ogni passo è protetto a parte: se uno fallisce gli altri partono lo stesso,
// l'errore si legge sullo schermo e, se il video non va, suona la sveglia
// di sistema. Se l'app dovesse comunque chiudersi, l'errore viene salvato e
// compare in cima allo schermo alla prova successiva.
class TrovaTelefonoActivity : Activity() {
    private var video: VideoView? = null
    private var avviso: TextView? = null
    private var suonoDiRiserva: MediaPlayer? = null
    private var volumePrima = -1
    private var vecchioGestore: Thread.UncaughtExceptionHandler? = null
    private var inChiusura = false
    private val errori = StringBuilder()

    override fun onCreate(stato: Bundle?) {
        super.onCreate(stato)
        proteggi("gestore errori") { installaGestoreErrori() }
        proteggi("finestra") { preparaFinestra() }
        if (!proteggi("schermata") { costruisciSchermata() }) schermataDiEmergenza()
        proteggi("errore precedente") { mostraErroreSalvato() }
        proteggi("volume") { alzaVolume() }
        proteggi("vibrazione") { faiVibrare() }
        if (!proteggi("video") { avviaVideo() }) avviaSuonoDiRiserva()
    }

    // Esegue un passo senza mai lasciar uscire un'eccezione
    private fun proteggi(passo: String, blocco: () -> Unit): Boolean =
        try { blocco(); true } catch (t: Throwable) {
            segnala(passo, t.javaClass.simpleName + ": " + t.message); false
        }

    private fun segnala(passo: String, testo: String) {
        try {
            Log.e("MyWatch", "TrovaTelefono $passo: $testo")
            errori.append(passo).append(" -> ").append(testo).append('\n')
            avviso?.let { it.text = "Errore:\n$errori"; it.visibility = View.VISIBLE }
        } catch (_: Throwable) { }
    }

    private fun installaGestoreErrori() {
        vecchioGestore = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { filo, e ->
            try {
                getSharedPreferences("trova_telefono", Context.MODE_PRIVATE).edit()
                    .putString("ultimo_errore", Log.getStackTraceString(e).take(900)).commit()
            } catch (_: Throwable) { }
            vecchioGestore?.uncaughtException(filo, e)
        }
    }

    private fun mostraErroreSalvato() {
        val prefs = getSharedPreferences("trova_telefono", Context.MODE_PRIVATE)
        val e = prefs.getString("ultimo_errore", null) ?: return
        prefs.edit().remove("ultimo_errore").apply()
        segnala("chiusura precedente", e)
    }

    private fun preparaFinestra() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun costruisciSchermata() {
        val pagina = FrameLayout(this).apply { setBackgroundColor(0xFFFFFFFF.toInt()) }
        val v = VideoView(this)
        video = v
        pagina.addView(v, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
        val msg = TextView(this).apply {
            setTextColor(0xFF000000.toInt())
            textSize = 12f
            setPadding(24, 48, 24, 24)
            visibility = View.GONE
        }
        pagina.addView(msg, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        val ferma = Button(this).apply {
            text = "Trovato! Ferma"
            textSize = 20f
            setOnClickListener { finish() }
        }
        pagina.addView(ferma, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = 64 })
        setContentView(pagina)
        avviso = msg
        if (errori.isNotEmpty()) { msg.text = "Errore:\n$errori"; msg.visibility = View.VISIBLE }
    }

    // Schermata minima se non si riesce nemmeno a costruire quella normale
    private fun schermataDiEmergenza() {
        try {
            val colonna = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(0xFFFFFFFF.toInt())
                setPadding(32, 64, 32, 32)
            }
            colonna.addView(TextView(this).apply {
                text = "Errore:\n$errori"
                setTextColor(0xFF000000.toInt())
                textSize = 14f
            })
            colonna.addView(Button(this).apply {
                text = "Trovato! Ferma"
                setOnClickListener { finish() }
            })
            setContentView(colonna)
        } catch (_: Throwable) {
            finish()
        }
    }

    private fun alzaVolume() {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        volumePrima = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        audio.setStreamVolume(AudioManager.STREAM_ALARM,
            audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
    }

    private fun faiVibrare() {
        getSystemService(Vibrator::class.java)
            ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 400, 800), 0))
    }

    private fun avviaVideo() {
        val v = video ?: throw IllegalStateException("schermata video non creata")
        // Suona come una sveglia: si sente anche col telefono in silenzioso
        v.setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build())
        v.setOnPreparedListener { lettore ->
            if (!proteggi("video (avvio)") {
                lettore.isLooping = true
                lettore.setVolume(1f, 1f)
                if (!inChiusura) v.start()
            }) avviaSuonoDiRiserva()
        }
        v.setOnErrorListener { _, what, extra ->
            segnala("video", "MediaPlayer errore $what/$extra")
            avviaSuonoDiRiserva()
            true
        }
        v.setVideoURI(Uri.parse("android.resource://$packageName/${R.raw.trova_telefono}"))
    }

    // Se il video non parte suona la sveglia di sistema
    private fun avviaSuonoDiRiserva() {
        if (suonoDiRiserva != null || inChiusura) return
        proteggi("suono di riserva") {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val mp = MediaPlayer()
            suonoDiRiserva = mp
            mp.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build())
            mp.setDataSource(this, uri)
            mp.isLooping = true
            mp.setOnPreparedListener { p -> try { p.start() } catch (_: Throwable) { } }
            mp.prepareAsync()
        }
    }

    override fun onDestroy() {
        inChiusura = true
        try { video?.stopPlayback() } catch (_: Throwable) { }
        try { suonoDiRiserva?.release() } catch (_: Throwable) { }
        suonoDiRiserva = null
        try { getSystemService(Vibrator::class.java)?.cancel() } catch (_: Throwable) { }
        if (volumePrima >= 0) {
            try {
                (getSystemService(Context.AUDIO_SERVICE) as AudioManager)
                    .setStreamVolume(AudioManager.STREAM_ALARM, volumePrima, 0)
            } catch (_: Throwable) { }
        }
        try { Thread.setDefaultUncaughtExceptionHandler(vecchioGestore) } catch (_: Throwable) { }
        super.onDestroy()
    }
}
