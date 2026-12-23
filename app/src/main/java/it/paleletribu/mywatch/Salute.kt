package it.paleletribu.mywatch

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.BodyWaterMassRecord
import androidx.health.connect.client.records.BoneMassRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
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

    // Altre misure del corpo che Zepp scrive in Health Connect
    private val magra = HealthPermission.getReadPermission(LeanBodyMassRecord::class)
    private val ossa = HealthPermission.getReadPermission(BoneMassRecord::class)
    private val acqua = HealthPermission.getReadPermission(BodyWaterMassRecord::class)
    private val metabolismo = HealthPermission.getReadPermission(BasalMetabolicRateRecord::class)
    private val altezza = HealthPermission.getReadPermission(HeightRecord::class)
    private val corpo = listOf(magra, ossa, acqua, metabolismo, altezza)

    val richiesti = setOf(passi, battito, sonno, peso, grasso,
        HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY, TemperaturaPelle.PERMESSO) + corpo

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
                            oggi.minusDays(1094).atStartOfDay(), oggi.plusDays(1).atStartOfDay()),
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

            if (TemperaturaPelle.PERMESSO in dati) {
                val (tp, assoluta) = TemperaturaPelle.perGiorno(client)
                for ((d, v) in tp) giorni.getOrPut(d) { JSONObject().put("data", d) }.put("tempPelle", Math.round(v * 100) / 100.0)
                esito.put("tempAssoluta", assoluta)
            }
            esito.put("stato", "ok")
            esito.put("mancanti", disponibile() && !dati.containsAll(listOf(passi, battito, sonno, peso, grasso) + corpo))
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
                Archivio.misure(contesto, "grasso") + Bilancia.misure(contesto, "grasso"))
                .distinctBy { it.getString("data") + "|" + it.getDouble("valore") }
                .sortedBy { it.getString("data") }))

            // Tutte le altre misure di Zepp: da Health Connect e dall'esportazione importata.
            // Ogni lettura è protetta a parte: se una manca le altre restano.
            suspend fun <T : Record> lista(permesso: String, tipo: KClass<T>): List<T> =
                if (permesso in dati) try { tutti(client, tipo) } catch (_: Exception) { emptyList() }
                else emptyList()
            val corpoJson = JSONObject()
            fun aggiungi(nome: String, voci: List<JSONObject>) {
                val u = voci.distinctBy { it.getString("data") + "|" + it.getDouble("valore") }
                    .sortedBy { it.getString("data") }
                if (u.isNotEmpty()) corpoJson.put(nome, JSONArray(u))
            }
            aggiungi("magraKg", lista(magra, LeanBodyMassRecord::class).map {
                voce(it.time, it.mass.inKilograms, it.metadata.dataOrigin.packageName) })
            aggiungi("acquaKg", lista(acqua, BodyWaterMassRecord::class).map {
                voce(it.time, it.mass.inKilograms, it.metadata.dataOrigin.packageName) })
            aggiungi("ossaKg", lista(ossa, BoneMassRecord::class).map {
                voce(it.time, it.mass.inKilograms, it.metadata.dataOrigin.packageName) } +
                Archivio.misure(contesto, "ossaKg"))
            aggiungi("metabolismo", lista(metabolismo, BasalMetabolicRateRecord::class).map {
                voce(it.time, it.basalMetabolicRate.inKilocaloriesPerDay, it.metadata.dataOrigin.packageName) } +
                Archivio.misure(contesto, "metabolismo"))
            aggiungi("altezza", lista(altezza, HeightRecord::class).map {
                voce(it.time, it.height.inMeters * 100, it.metadata.dataOrigin.packageName) } +
                Archivio.misure(contesto, "altezza"))
            for (k in listOf("bmi", "acquaPerc", "muscoliPerc", "muscoliKg", "proteinePerc",
                "viscerale", "punteggio", "etaCorpo")) aggiungi(k, Archivio.misure(contesto, k))
            // Misure calcolate dalla bilancia (impedenza), unite alle altre
            for (k in listOf("magraKg", "acquaKg", "ossaKg", "metabolismo", "bmi", "acquaPerc", "muscoliPerc",
                "muscoliKg", "proteinePerc", "viscerale", "etaCorpo")) {
                val extra = Bilancia.misure(contesto, k)
                if (extra.isEmpty()) continue
                val prima = corpoJson.optJSONArray(k)
                val tutti = mutableListOf<JSONObject>()
                if (prima != null) for (i in 0 until prima.length()) tutti += prima.getJSONObject(i)
                corpoJson.remove(k); aggiungi(k, tutti + extra)
            }
            esito.put("corpo", corpoJson)
            esito.put("bilancia", Bilancia.conteggio(contesto))
            esito.put("profilo", Profilo.json(contesto) ?: JSONObject.NULL)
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
