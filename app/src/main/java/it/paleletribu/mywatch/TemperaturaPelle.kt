package it.paleletribu.mywatch

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.SkinTemperatureRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.ZoneId

// Temperatura della pelle del polso da Health Connect (se l'app dell'orologio la scrive).
// Ogni misura è la base + la variazione; se manca la base resta solo la variazione.
object TemperaturaPelle {
    const val PERMESSO = "android.permission.health.READ_SKIN_TEMPERATURE"

    // Media per giorno: data -> gradi (assoluti) oppure variazione
    suspend fun perGiorno(client: HealthConnectClient): Pair<Map<String, Double>, Boolean> {
        val somme = HashMap<String, DoubleArray>()
        var assoluta = false
        try {
            var pagina: String? = null
            do {
                val r = client.readRecords(ReadRecordsRequest(
                    recordType = SkinTemperatureRecord::class,
                    timeRangeFilter = TimeRangeFilter.after(Instant.EPOCH),
                    pageToken = pagina))
                for (rec in r.records) {
                    val base = rec.baseline?.inCelsius
                    if (base != null) assoluta = true
                    for (d in rec.deltas) {
                        val v = (base ?: 0.0) + d.delta.inCelsius
                        val giorno = d.time.atZone(ZoneId.systemDefault()).toLocalDate().toString()
                        val a = somme.getOrPut(giorno) { DoubleArray(2) }
                        a[0] += v; a[1] += 1.0
                    }
                }
                pagina = r.pageToken
            } while (pagina != null)
        } catch (_: Throwable) { }
        return somme.mapValues { it.value[0] / it.value[1] } to assoluta
    }
}
