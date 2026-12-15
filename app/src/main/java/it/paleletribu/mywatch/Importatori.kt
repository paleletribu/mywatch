package it.paleletribu.mywatch

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

// Importazione da file esportati dalle app degli orologi più conosciuti
// (Huawei Health, Zepp, Samsung Health, Garmin, Fitbit).
// Formati letti: CSV e JSON comuni, anche dentro uno ZIP.
// I dati riconosciuti finiscono in un archivio locale dell'app, con
// deduplica; il file originale viene comunque conservato. Se il formato
// non si riconosce, si archivia e si segnala: nessun dato inventato.
object Importatori {

    data class Esito(
        val fonte: String,
        val riconosciuti: Int,
        val nuovi: Int,
        val duplicati: Int,
        val perTipo: Map<String, Int>,
        val nota: String
    )

    // Sinonimi dei nomi di campo negli export più comuni (inglese/italiano)
    private val campi = mapOf(
        "data" to listOf("date", "data", "day", "giorno", "starttime", "start_time", "start",
            "timestamp", "time", "datetime", "date_time", "inizio", "createdat", "recordtime"),
        "passi" to listOf("steps", "passi", "step_count", "stepcount", "totalsteps", "count"),
        "battito" to listOf("heartrate", "heart_rate", "bpm", "battito", "avgheartrate",
            "averageheartrate", "restingheartrate", "value_bpm"),
        "sonnoMin" to listOf("sleep", "sonno", "sleepduration", "sleep_duration", "durationminutes",
            "minutesasleep", "totalminutesasleep", "sleep_minutes", "durata_sonno"),
        "peso" to listOf("weight", "peso", "weightkg", "weight_kg", "bodyweight"),
        "grasso" to listOf("bodyfat", "body_fat", "bodyfatpercentage", "grasso", "fat", "fatpercentage",
            "fatrate", "bodyfatrate"),
        // Composizione corporea (bilancia Xiaomi / Zepp Life)
        "bmi" to listOf("bmi"),
        "acquaPerc" to listOf("bodywaterrate", "bodywater", "waterrate", "bodywaterpercentage", "acqua"),
        "ossaKg" to listOf("bonemass", "bone_mass", "bone", "ossa"),
        "muscoliPerc" to listOf("musclerate", "muscle_rate", "musclepercentage", "muscoli"),
        "muscoliKg" to listOf("musclemass", "muscle_mass", "skeletalmusclemass"),
        "proteinePerc" to listOf("proteinrate", "protein_rate", "protein", "proteine"),
        "viscerale" to listOf("visceralfat", "visceral_fat", "visceralfatlevel", "viscerale"),
        "metabolismo" to listOf("metabolism", "bmr", "basalmetabolism", "basalmetabolicrate", "metabolismo"),
        "punteggio" to listOf("bodyscore", "body_score", "score"),
        "etaCorpo" to listOf("bodyage", "body_age", "metabolicage", "metabolic_age"),
        "altezza" to listOf("height", "altezza", "heightcm"),
        "distanzaM" to listOf("distance", "distanza", "distancem", "distance_m", "totaldistance"),
        "calorie" to listOf("calories", "calorie", "kcal", "totalcalories", "energy"),
        // Zepp/Mi Fit: sonno diviso in fasi (minuti), si sommano in sonnoMin
        "fasiSonno" to listOf("deepsleeptime", "shallowsleeptime", "remtime", "remsleeptime", "lightsleeptime")
    )

    private fun normalizza(nome: String) = nome.lowercase().replace(Regex("[^a-z0-9_]"), "")

    private fun fonteDa(nomeFile: String, intestazioni: String): String {
        val t = (nomeFile + " " + intestazioni).lowercase()
        return when {
            "huawei" in t -> "Huawei Health"
            "zepp" in t || "amazfit" in t || "mifit" in t || "mi_fit" in t -> "Zepp"
            "samsung" in t || "shealth" in t -> "Samsung Health"
            "garmin" in t -> "Garmin"
            "fitbit" in t -> "Fitbit"
            else -> "Sconosciuta"
        }
    }

    private fun cartella(c: Context) = File(c.filesDir, "importazioni").apply { mkdirs() }
    private fun archivio(c: Context) = File(cartella(c), "archivio.json")

    fun leggiArchivio(c: Context): JSONArray = try {
        if (archivio(c).exists()) JSONArray(archivio(c).readText()) else JSONArray()
    } catch (_: Exception) { JSONArray() }

    fun totaleArchivio(c: Context): Int = try {
        if (archivio(c).exists()) JSONArray(archivio(c).readText()).length() else 0
    } catch (_: Exception) { 0 }

    fun importa(c: Context, nomeFile: String, contenuto: ByteArray): Esito {
        // Conserva sempre l'originale, riconosciuto o no
        val originali = File(cartella(c), "originali").apply { mkdirs() }
        val pulito = nomeFile.replace(Regex("[^A-Za-z0-9._-]"), "_")
        File(originali, "${System.currentTimeMillis()}-$pulito").writeBytes(contenuto)

        val testi = mutableListOf<Pair<String, String>>() // nome dentro lo zip -> testo
        if (nomeFile.lowercase().endsWith(".zip") ||
            (contenuto.size > 2 && contenuto[0] == 'P'.code.toByte() && contenuto[1] == 'K'.code.toByte())) {
            ZipInputStream(ByteArrayInputStream(contenuto)).use { zip ->
                var voce = zip.nextEntry
                while (voce != null) {
                    val n = voce.name.lowercase()
                    if (!voce.isDirectory && (n.endsWith(".csv") || n.endsWith(".json") || n.endsWith(".txt"))) {
                        testi += voce.name to zip.readBytes().toString(Charsets.UTF_8)
                    }
                    voce = zip.nextEntry
                }
            }
        } else {
            testi += nomeFile to contenuto.toString(Charsets.UTF_8)
        }

        val registri = mutableListOf<JSONObject>()
        var fonte = "Sconosciuta"
        for ((nome, testo) in testi) {
            // I file «al minuto» (passi per minuto) ripeterebbero i totali giornalieri
            if ("minute" in nome.lowercase()) continue
            val righe = when {
                testo.trimStart().startsWith("{") || testo.trimStart().startsWith("[") -> daJson(testo)
                else -> daCsv(testo)
            }
            if (righe.isNotEmpty()) {
                val f = fonteDa("$nomeFile $nome", righe.first().keys().asSequence().joinToString(" "))
                if (fonte == "Sconosciuta") fonte = f
                registri += righe.map { it.put("fonte", if (f != "Sconosciuta") f else fonte) }
            }
        }

        // Battito a campioni (migliaia di righe): si tiene la media di ogni giorno
        val soloBattito = registri.filter { r ->
            r.has("battito") && campi.keys.none { it != "data" && it != "fasiSonno" && it != "battito" && r.has(it) } }
        if (soloBattito.size > 1) {
            registri.removeAll(soloBattito.toSet())
            soloBattito.groupBy { (it.optString("fonte")) + "|" + (Archivio.giorno(it.optString("data")) ?: it.optString("data")) }
                .values.forEach { g ->
                    registri += JSONObject().put("data", Archivio.giorno(g[0].optString("data")) ?: g[0].optString("data"))
                        .put("battito", Math.round(g.sumOf { it.getDouble("battito") } / g.size * 10) / 10.0)
                        .put("fonte", g[0].optString("fonte"))
                }
        }

        if (registri.isEmpty()) {
            return Esito(fonte, 0, 0, 0, emptyMap(),
                "Formato non riconosciuto: file archiviato senza importare dati. " +
                "Servono CSV/JSON con colonne come data, passi, battito, sonno, peso.")
        }

        // Deduplica: stessa fonte+data+valori = stesso registro
        val esistenti = try {
            if (archivio(c).exists()) JSONArray(archivio(c).readText()) else JSONArray()
        } catch (_: Exception) { JSONArray() }
        val visti = mutableSetOf<String>()
        for (i in 0 until esistenti.length()) visti += esistenti.getJSONObject(i).optString("id")
        var nuovi = 0
        var duplicati = 0
        val perTipo = mutableMapOf<String, Int>()
        for (r in registri) {
            for (tipo in campi.keys) if (tipo != "data" && r.has(tipo))
                perTipo[tipo] = (perTipo[tipo] ?: 0) + 1
            val id = impronta(r.toString())
            if (id in visti) { duplicati++; continue }
            visti += id
            esistenti.put(r.put("id", id))
            nuovi++
        }
        archivio(c).writeText(esistenti.toString())
        return Esito(fonte, registri.size, nuovi, duplicati, perTipo,
            "Archivio locale: ${esistenti.length()} registri in tutto.")
    }

    private fun impronta(testo: String): String =
        MessageDigest.getInstance("SHA-256").digest(testo.toByteArray())
            .joinToString("") { "%02x".format(it) }.take(24)

    // Da una riga grezza (nome campo -> valore) al registro normalizzato;
    // null se non c'è nessun dato salute riconoscibile
    private fun normalizzaRiga(grezza: Map<String, String>): JSONObject? {
        val perNome = grezza.entries.associate { normalizza(it.key) to it.value.trim() }
        val r = JSONObject()
        for ((tipo, sinonimi) in campi) {
            val valore = sinonimi.firstNotNullOfOrNull { perNome[it]?.takeIf { v -> v.isNotBlank() } }
                ?: continue
            if (tipo == "data") r.put("data", valore.take(19))
            else if (tipo == "fasiSonno") continue
            else valore.replace(',', '.').toDoubleOrNull()?.let { r.put(tipo, it) }
        }
        // Sonno a fasi: somma di profondo + leggero + REM
        if (!r.has("sonnoMin")) {
            val fasi = campi.getValue("fasiSonno").mapNotNull { perNome[it]?.replace(',', '.')?.toDoubleOrNull() }
            if (fasi.isNotEmpty() && fasi.sum() > 0) r.put("sonnoMin", fasi.sum())
        }
        r.remove("fasiSonno")
        val haDati = campi.keys.any { it != "data" && it != "fasiSonno" && r.has(it) }
        return if (haDati) r else null
    }

    private fun daCsv(testo: String): List<JSONObject> {
        val righe = testo.lines().filter { it.isNotBlank() }
        if (righe.size < 2) return emptyList()
        // Alcuni export (Samsung) hanno una prima riga di intestazione extra
        var inizio = 0
        val separatori = listOf(';', ',', '\t')
        fun separatore(riga: String) = separatori.maxByOrNull { s -> riga.count { it == s } } ?: ','
        var sep = separatore(righe[0])
        var colonne = spezza(righe[0], sep)
        if (colonne.none { normalizza(it) in campi.values.flatten() } && righe.size > 2) {
            inizio = 1
            sep = separatore(righe[1])
            colonne = spezza(righe[1], sep)
        }
        return righe.drop(inizio + 1).mapNotNull { riga ->
            val valori = spezza(riga, sep)
            normalizzaRiga(colonne.indices.associate { colonne[it] to (valori.getOrNull(it) ?: "") })
        }
    }

    // Spezza una riga CSV rispettando le virgolette
    private fun spezza(riga: String, sep: Char): List<String> {
        val parti = mutableListOf<String>()
        val corrente = StringBuilder()
        var virgolette = false
        for (ch in riga) {
            when {
                ch == '"' -> virgolette = !virgolette
                ch == sep && !virgolette -> { parti += corrente.toString(); corrente.clear() }
                else -> corrente.append(ch)
            }
        }
        parti += corrente.toString()
        return parti.map { it.trim().trim('"') }
    }

    private fun daJson(testo: String): List<JSONObject> {
        val radice = try {
            if (testo.trimStart().startsWith("[")) JSONArray(testo) else JSONObject(testo)
        } catch (_: Exception) { return emptyList() }
        val oggetti = mutableListOf<JSONObject>()
        fun cerca(v: Any?) {
            when (v) {
                is JSONArray -> for (i in 0 until v.length()) cerca(v.opt(i))
                is JSONObject -> {
                    val chiavi = v.keys().asSequence().toList()
                    if (chiavi.any { normalizza(it) in campi.values.flatten() }) oggetti += v
                    else chiavi.forEach { cerca(v.opt(it)) }
                }
            }
        }
        cerca(radice)
        return oggetti.mapNotNull { o ->
            normalizzaRiga(o.keys().asSequence().associateWith { o.opt(it)?.toString() ?: "" })
        }
    }
}
