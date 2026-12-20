package it.paleletribu.mywatch

// Composizione del corpo dalla pesata con impedenza (bilancia Xiaomi Mi Body Composition Scale 2).
// Formule aperte, controllate su un rapporto di Zepp Life: sono stime, possono differire di poco.
object Composizione {
    private fun tra(v: Double, a: Double, b: Double) = minOf(b, maxOf(a, v))

    fun calcola(peso: Double, altezza: Double, eta: Int, imp: Double, maschio: Boolean): Map<String, Double> {
        val h = altezza; val w = peso; val e = eta.toDouble()
        val lbm = (h * 9.058 / 100) * (h / 100) + w * 0.32 + 12.226 - imp * 0.0068 - e * 0.0542

        var bmr = if (maschio) 877.8 + w * 14.916 - h * 0.726 - e * 8.976
                  else 864.6 + w * 10.2036 - h * 0.39336 - e * 6.204
        if (!maschio && bmr > 2996 || maschio && bmr > 2322) bmr = 5000.0
        bmr = tra(bmr, 500.0, 10000.0)

        val costante = if (!maschio) (if (eta <= 49) 9.25 else 7.25) else 0.8
        var coef = 1.0
        if (maschio && w < 61) coef = 0.98
        else if (!maschio && w > 60) { coef = 0.96; if (h > 160) coef *= 1.03 }
        else if (!maschio && w < 50) { coef = 1.02; if (h > 160) coef *= 1.03 }
        var grasso = (1.0 - ((lbm - costante) * coef) / w) * 100
        if (grasso > 63) grasso = 75.0
        grasso = tra(grasso, 5.0, 75.0)

        var acqua = (100 - grasso) * 0.7
        acqua *= if (acqua <= 50) 1.02 else 0.98
        if (acqua >= 65) acqua = 75.0
        acqua = tra(acqua, 35.0, 75.0)

        var ossa = ((if (maschio) 0.18016894 else 0.245691014) - lbm * 0.05158) * -1
        ossa += if (ossa > 2.2) 0.1 else -0.1
        if (!maschio && ossa > 5.1 || maschio && ossa > 5.2) ossa = 8.0
        ossa = tra(ossa, 0.5, 8.0)

        var muscoli = w - grasso * 0.01 * w - ossa
        if (!maschio && muscoli >= 84 || maschio && muscoli >= 93.5) muscoli = 120.0
        muscoli = tra(muscoli, 10.0, 120.0)

        val viscerale = if (maschio) {
            if (w > h * 0.5 - 13) {
                val s = ((h * 0.4) - (h * (h * 0.0826))) * -1
                ((w * 305) / (s + 48)) - 2.9 + e * 0.15
            } else {
                val s = 0.765 + h * -0.0015
                (((h * 0.143) - (w * s)) * -1) + e * 0.15 - 5.0
            }
        } else {
            if (w > (13 - h * 0.5) * -1) {
                val ss = ((h * 1.45) + (h * 0.1158) * h) - 120
                (w * 500 / ss - 6) + e * 0.07
            } else {
                val s = 0.691 + h * -0.0024 + h * -0.0024
                (((h * 0.027) - (s * w)) * -1) + e * 0.07 - e
            }
        }

        var proteine = muscoli / w * 100 - acqua
        proteine = tra(proteine, 5.0, 32.0)

        var etaCorpo = if (maschio) h * -0.7471 + w * 0.9161 + e * 0.4184 + imp * 0.0517 + 54.2267
                       else h * -1.1165 + w * 1.5784 + e * 0.4615 + imp * 0.0415 + 83.2548
        etaCorpo = tra(etaCorpo, 15.0, 80.0)

        val bmi = tra(w / ((h / 100) * (h / 100)), 10.0, 90.0)
        return mapOf(
            "grasso" to grasso, "acquaPerc" to acqua, "ossaKg" to ossa, "muscoliKg" to muscoli,
            "muscoliPerc" to muscoli / w * 100, "proteinePerc" to proteine,
            "viscerale" to Math.floor(tra(viscerale, 1.0, 50.0)), "metabolismo" to Math.floor(bmr),
            "etaCorpo" to Math.round(etaCorpo).toDouble(), "bmi" to bmi,
            "acquaKg" to acqua * w / 100, "magraKg" to w - grasso * w / 100
        )
    }
}
