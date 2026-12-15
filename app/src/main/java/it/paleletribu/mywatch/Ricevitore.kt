package it.paleletribu.mywatch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class Ricevitore : BroadcastReceiver() {
    companion object { const val SUONA = "it.paleletribu.mywatch.SUONA" }

    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            SUONA -> {
                val id = i.getIntExtra("id", 0)
                ContextCompat.startForegroundService(c,
                    Intent(c, SvegliaService::class.java).putExtra("id", id))
                Sveglie.suonata(c, id)
            }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                Sveglie.programmaTutte(c)
                Bilancia.avvia(c)
            }
        }
    }
}
