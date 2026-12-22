package it.paleletribu.mywatch

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings

// Chiude le app in background e aiuta a risparmiare batteria.
// Android consente di chiudere solo i processi in background (non quelli in primo
// piano, né il sistema): è lo stesso gesto del tasto «chiudi tutto».
object Pulizia {
    private fun libera(c: Context): Long {
        val m = ActivityManager.MemoryInfo()
        c.getSystemService(ActivityManager::class.java).getMemoryInfo(m)
        return m.availMem / (1024 * 1024)
    }

    fun chiudi(c: Context, esito: (String) -> Unit) {
        val prima = libera(c)
        val am = c.getSystemService(ActivityManager::class.java)
        var n = 0
        for (a in c.packageManager.getInstalledApplications(0)) {
            if (a.packageName == c.packageName) continue
            val sistema = a.flags and ApplicationInfo.FLAG_SYSTEM != 0 &&
                a.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP == 0
            if (sistema) continue
            try { am.killBackgroundProcesses(a.packageName); n++ } catch (_: Throwable) { }
        }
        esito("Chiusura di $n app in background…")
        Handler(Looper.getMainLooper()).postDelayed({
            val dopo = libera(c)
            esito("Fatto. Memoria libera: $prima → $dopo MB. Le app di sistema e quelle in primo piano restano aperte.")
        }, 1500)
    }

    fun risparmio(a: Activity, esito: (String) -> Unit) {
        val liv = a.getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val attivo = a.getSystemService(PowerManager::class.java).isPowerSaveMode
        esito("Batteria $liv%. Risparmio energetico: " + (if (attivo) "acceso" else "spento") + ".")
        try {
            a.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
        } catch (e: Throwable) {
            esito("Batteria $liv%. Risparmio energetico: " + (if (attivo) "acceso" else "spento") +
                ". Su questo orologio la pagina non si apre da qui: cerca «Risparmio energetico» nelle Impostazioni.")
        }
    }

    // Un solo tasto: chiude le app in background, libera memoria e dice come sta la batteria.
    fun ottimizza(a: Activity, esito: (String) -> Unit) {
        val prima = libera(a)
        val liv = a.getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val saver = a.getSystemService(PowerManager::class.java).isPowerSaveMode
        esito("Ottimizzo…")
        chiudi(a) { }
        Handler(Looper.getMainLooper()).postDelayed({
            val dopo = libera(a)
            val consiglio = when {
                liv <= 20 && !saver -> " Batteria bassa: accendi il Risparmio energetico."
                saver -> " Risparmio energetico acceso."
                else -> ""
            }
            esito("Fatto. Memoria libera $prima → $dopo MB. Batteria $liv%.$consiglio")
        }, 2000)
    }
}
