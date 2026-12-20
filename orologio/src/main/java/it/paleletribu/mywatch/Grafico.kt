package it.paleletribu.mywatch

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

// Piccolo grafico a linea: l'ultimo punto e' evidenziato.
class Grafico(c: Context) : View(c) {
    var valori: List<Double> = emptyList()
        set(v) { field = v; invalidate() }
    private val d = c.resources.displayMetrics.density
    private val linea = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 3 * d; color = Color.parseColor("#27D3B0")
        strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    private val punto = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val testo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#8FA0A6"); textSize = 11 * d }

    override fun onDraw(g: Canvas) {
        if (valori.size < 2) return
        val min = valori.min(); val max = valori.max()
        val sp = if (max - min < 0.2) 0.2 else max - min
        val l = 4 * d; val r = width - 4 * d; val t = 14 * d; val bt = height - 14 * d
        val p = Path()
        valori.forEachIndexed { i, v ->
            val x = l + (r - l) * i / (valori.size - 1)
            val y = bt - (bt - t) * ((v - min) / sp).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            if (i == valori.size - 1) g.drawCircle(x, y, 5 * d, punto)
        }
        g.drawPath(p, linea)
        g.drawText("%.1f".format(max), l, 11 * d, testo)
        g.drawText("%.1f".format(min), l, height - 2 * d, testo)
    }
}
