package it.paleletribu.mywatch

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.PowerManager

// Suona sul canale "sveglia", quindi si sente anche col telefono silenzioso
object Suono {
    private var lettore: MediaPlayer? = null

    private fun scelte(c: Context) = c.getSharedPreferences("suono", Context.MODE_PRIVATE)

    fun nomeTrova(c: Context): String = scelte(c).getString("nome", null) ?: "Suono della sveglia"

    fun scegliTrova(c: Context, uri: Uri, nome: String) =
        scelte(c).edit().putString("uri", uri.toString()).putString("nome", nome).apply()

    fun trova(c: Context): Uri = scelte(c).getString("uri", null)?.let(Uri::parse) ?: sveglia()

    fun sveglia(): Uri = RingtoneManager.getActualDefaultRingtoneUri(null, RingtoneManager.TYPE_ALARM)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)

    fun parti(c: Context, uri: Uri) {
        ferma()
        lettore = apri(c, uri) ?: apri(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
    }

    private fun apri(c: Context, uri: Uri): MediaPlayer? {
        val p = MediaPlayer()
        return try {
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            p.setWakeMode(c.applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            p.setDataSource(c.applicationContext, uri)
            p.isLooping = true
            p.prepare()
            p.start()
            p
        } catch (_: Exception) {
            p.release()
            null
        }
    }

    fun ferma() {
        lettore?.release()
        lettore = null
    }
}
