package it.paleletribu.mywatch

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

// Lettura diretta della Xiaomi Mi Body Composition Scale 2.
// La bilancia, mentre ti pesi, "trasmette" il peso nei suoi annunci Bluetooth
// (servizio 0x181B): non serve collegarsi né usare l'app Xiaomi. WatchP resta
// in ascolto con una scansione registrata presso Android (PendingIntent), che
// continua anche ad app chiusa e riporta qui solo gli annunci della bilancia.
object Bilancia {
    val SERVIZIO: ParcelUuid = ParcelUuid.fromString("0000181b-0000-1000-8000-00805f9b34fb")
    const val AZIONE = "it.paleletribu.mywatch.BILANCIA"
    private const val PREF = "bilancia"

    fun permessiNecessari(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun permessiOk(c: Context) = permessiNecessari().all {
        c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    private fun intentScansione(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 77, Intent(c, BilanciaRicevitore::class.java).setAction(AZIONE),
        PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0))

    // Registra (o rinnova) l'ascolto. Restituisce una frase di stato.
    @SuppressLint("MissingPermission")
    fun avvia(c: Context): String {
        if (!permessiOk(c)) return "Permesso Bluetooth non concesso."
        val adattatore = c.getSystemService(BluetoothManager::class.java)?.adapter
            ?: return "Questo telefono non ha il Bluetooth."
        if (!adattatore.isEnabled) return "Bluetooth spento: accendilo per ricevere le pesate."
        val scanner = adattatore.bluetoothLeScanner ?: return "Bluetooth non pronto."
        return try {
            val filtro = ScanFilter.Builder()
                .setServiceData(SERVIZIO, ByteArray(0), ByteArray(0)).build()
            val impostazioni = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                .build()
            val pi = intentScansione(c)
            scanner.stopScan(pi)
            val r = scanner.startScan(listOf(filtro), impostazioni, pi)
            if (r == 0) "In ascolto della bilancia." else "Ascolto non avviato (codice $r)."
        } catch (e: Exception) {
            "Ascolto non avviato: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    // Annuncio a 13 byte: [0]=unità, [1]=flag (0x20 peso stabile, 0x80 peso tolto,
    // 0x02 impedenza presente), [2..8]=data/ora della bilancia, [9..10]=impedenza,
    // [11..12]=peso (kg ×200, oppure libbre/catty ×100 secondo l'unità).
    fun elabora(c: Context, d: ByteArray?): Boolean {
        if (d == null || d.size < 13) return false
        val u = d[0].toInt() and 0xff
        val f = d[1].toInt() and 0xff
        if ((f and 0x20) == 0 || (f and 0x80) != 0) return false   // solo pesata stabile
        val grezzo = ((d[12].toInt() and 0xff) shl 8) or (d[11].toInt() and 0xff)
        val kg = when {
            (u and 0x01) != 0 -> grezzo / 100.0 * 0.45359237
            (u and 0x40) != 0 -> grezzo / 100.0 * 0.5
            else -> grezzo / 200.0
        }
        if (kg < 2.0 || kg > 300.0) return false
        val imped = ((d[10].toInt() and 0xff) shl 8) or (d[9].toInt() and 0xff)
        val chiave = d.copyOfRange(2, 9).joinToString("") { "%02x".format(it) } + "-" + grezzo
        synchronized(this) {
            val p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            val lista = JSONArray(p.getString("pesate", "[]"))
            for (i in 0 until lista.length()) if (lista.getJSONObject(i).optString("k") == chiave) return false
            // L'orologio della bilancia può essere sballato: la data è quella del telefono
            lista.put(JSONObject().put("k", chiave).put("t", System.currentTimeMillis())
                .put("kg", Math.round(kg * 10) / 10.0).put("imp", if ((f and 0x02) != 0) imped else 0))
            p.edit().putString("pesate", lista.toString()).apply()
        }
        return true
    }

    private fun lista(c: Context) =
        JSONArray(c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("pesate", "[]"))

    fun totale(c: Context) = lista(c).length()

    fun ultima(c: Context): String {
        val l = lista(c)
        if (l.length() == 0) return "Nessuna pesata ricevuta finora."
        val o = l.getJSONObject(l.length() - 1)
        val quando = Instant.ofEpochMilli(o.getLong("t")).atZone(ZoneId.systemDefault())
        return "%.1f kg il %s alle %02d:%02d".format(o.getDouble("kg"), quando.toLocalDate(),
            quando.hour, quando.minute)
    }

    // Misure del corpo calcolate dall'impedenza di ogni pesata (se il profilo è compilato)
    // Quante pesate ci sono e quante hanno l'impedenza (servono per grasso, acqua, muscoli...)
    fun conteggio(c: Context): JSONObject {
        val l = lista(c); var imp = 0
        for (i in 0 until l.length()) if (l.getJSONObject(i).optInt("imp") > 0) imp++
        return JSONObject().put("pesate", l.length()).put("conImp", imp)
    }

    fun misure(c: Context, tipo: String): List<JSONObject> {
        if (!Profilo.pronto(c)) return emptyList()
        val l = lista(c)
        return (0 until l.length()).mapNotNull {
            val o = l.getJSONObject(it)
            val imp = o.optInt("imp")
            if (imp <= 0) return@mapNotNull null
            val t = o.getLong("t")
            val r = try {
                Composizione.calcola(o.getDouble("kg"), Profilo.altezza(c), Profilo.eta(c, t), imp.toDouble(), Profilo.maschio(c))
            } catch (_: Throwable) { return@mapNotNull null }
            val v = r[tipo] ?: return@mapNotNull null
            JSONObject().put("data", Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate().toString())
                .put("valore", Math.round(v * 10) / 10.0).put("fonte", "bilancia")
        }
    }

    // Pesate in formato Peso dell'app, da unire a quelle di Health Connect
    fun voci(c: Context): List<JSONObject> {
        val l = lista(c)
        return (0 until l.length()).map {
            val o = l.getJSONObject(it)
            JSONObject()
                .put("data", Instant.ofEpochMilli(o.getLong("t"))
                    .atZone(ZoneId.systemDefault()).toLocalDate().toString())
                .put("valore", o.getDouble("kg"))
                .put("fonte", "bilancia")
        }
    }
}

class BilanciaRicevitore : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val risultati: List<ScanResult>? = if (Build.VERSION.SDK_INT >= 33)
            i.getParcelableArrayListExtra(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT, ScanResult::class.java)
        else @Suppress("DEPRECATION")
            i.getParcelableArrayListExtra<ScanResult>(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT)
        risultati?.forEach { Bilancia.elabora(c, it.scanRecord?.getServiceData(Bilancia.SERVIZIO)) }
    }
}
