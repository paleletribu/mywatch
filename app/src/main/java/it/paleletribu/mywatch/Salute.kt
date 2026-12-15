package it.paleletribu.mywatch

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import kotlin.reflect.KClass

class Salute(private val contesto: Context) {
    private val passi = HealthPermission.getReadPermission(StepsRecord::class)
    private val battito = HealthPermission.getReadPermission(HeartRateRecord::class)
    private val sonno = HealthPermission.getReadPermission(SleepSessionRecord::class)
    private val peso = HealthPermission.getReadPermission(WeightRecord::class)
    private val grasso = HealthPermission.getReadPermission(BodyFatRecord::class)

    val richiesti = setOf(passi, battito, sonno, peso, grasso,
        HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY)

    fun disponibile() =
        HealthConnectClient.getSdkStatus(contesto) == HealthConnectClient.SDK_AVAILABLE

    suspend fun leggi(): String {
        val esito = JSONObject()
        // Dati locali: importazioni (Zepp, Huawei...) e pesate dalla bilancia
        val locali = Importatori.totaleArchivio(contesto) > 0 || Bilancia.totale(contesto) > 0
        if (!disponibile() && !locali) return esito.put("stato", "assente").toString()
        return try {
            val client by lazy { HealthConnectClient.getOrCreate(contesto) }
            val dati = if (disponibile()) client.permissionController.getGrantedPermissions() else emptySet()
            if (listOf(passi, battito, sonno, peso, grasso).none { it in dati } && !locali)
                return esito.put("stato", "permessi").toString()

            val oggi = LocalDate.now()
            val giorni = sortedMapOf<String, JSONObject>()

            suspend fun <T : Any> perGiorno(metrica: AggregateMetric<T>, nome: String, valore: (T) -> Any) {
                client.aggregateGroupByPeriod(
                    AggregateGroupByPeriodRequest(
                        metrics = setOf(metrica),
                        timeRangeFilter = TimeRangeFilter.between(
                            oggi.minusDays(29).atStartOfDay(), oggi.plusDays(1).atStartOfDay()),
                        timeRangeSlicer = Period.ofDays(1)
                    )
                ).forEach { gruppo ->
                    val v = gruppo.result[metrica] ?: return@forEach
                    val data = gruppo.startTime.toLocalDate().toString()
                    giorni.getOrPut(data) { JSONObject().put("data", data) }.put(nome, valore(v))
                }
            }

            if (passi in dati) perGiorno(StepsRecord.COUNT_TOTAL, "passi") { it }
            if (battito in dati) perGiorno(HeartRateRecord.BPM_AVG, "battito") { it }
            if (sonno in dati) perGiorno(SleepSessionRecord.SLEEP_DURATION_TOTAL, "sonnoMin") { it.toMinutes() }

            esito.put("stato", "ok")
            esito.put("mancanti", disponibile() && !dati.containsAll(listOf(passi, battito, sonno, peso, grasso)))
            esito.put("oggi", oggi.toString())
            // Storico importato: riempie i giorni che Health Connect non ha
            for ((d, v) in Archivio.giorni(contesto)) {
                val g = giorni.getOrPut(d) { JSONObject().put("data", d) }
                for (k in listOf("passi", "battito", "sonnoMin")) if (!g.has(k) && v.has(k)) g.put(k, v.get(k))
            }
            esito.put("giorni", JSONArray(giorni.values.toList()))
            val pesate = if (peso in dati) tutti(client, WeightRecord::class) else emptyList()
            val unite = (pesate.map {
                voce(it.time, it.weight.inKilograms, it.metadata.dataOrigin.packageName) } +
                Bilancia.voci(contesto) + Archivio.misure(contesto, "peso"))
                .distinctBy { it.getString("data") + "|" + it.getDouble("valore") }
                .sortedBy { it.getString("data") }
            esito.put("pesi", JSONArray(unite))
            val grassi = if (grasso in dati) tutti(client, BodyFatRecord::class) else emptyList()
            esito.put("grasso", JSONArray((grassi.map {
                voce(it.time, it.percentage.value, it.metadata.dataOrigin.packageName) } +
                Archivio.misure(contesto, "grasso"))
                .distinctBy { it.getString("data") + "|" + it.getDouble("valore") }
                .sortedBy { it.getString("data") }))
            esito.toString()
        } catch (errore: Exception) {
            JSONObject().put("stato", "errore").put("dettaglio", errore.message ?: errore.javaClass.name).toString()
        }
    }

    private fun voce(quando: Instant, valore: Double, fonte: String) = JSONObject()
        .put("data", quando.atZone(ZoneId.systemDefault()).toLocalDate().toString())
        .put("valore", Math.round(valore * 10) / 10.0)
        .put("fonte", fonte)

    private suspend fun <T : Record> tutti(client: HealthConnectClient, tipo: KClass<T>): List<T> {
        val lista = mutableListOf<T>()
        var pagina: String? = null
        do {
            val r = client.readRecords(ReadRecordsRequest(
                recordType = tipo,
                timeRangeFilter = TimeRangeFilter.after(Instant.EPOCH),
                pageToken = pagina))
            lista += r.records
            pagina = r.pageToken
        } while (pagina != null)
        return lista
    }
}
