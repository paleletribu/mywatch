package it.paleletribu.mywatch

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

// Barra di avanzamento lungo il bordo dello schermo rotondo: pieno in proporzione (0-100) o girevole se la durata non è nota (-1).
class Cerchio(c: Context) : View(c) {
    var valore = -1
        set(v) { field = v; invalidate() }
    private val d = c.resources.displayMetrics.density
    private val pennello = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 7 * d; strokeCap = Paint.Cap.ROUND
    }
    private val testo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 22 * d
    }

    override fun onDraw(g: Canvas) {
        val m = 4 * d
        val r = RectF(m, m, width - m, height - m)
        pennello.color = Color.parseColor("#33FFFFFF")
        g.drawArc(r, 0f, 360f, false, pennello)
        pennello.color = Color.parseColor("#27D3B0")
        if (valore < 0) {
            val a = (System.currentTimeMillis() % 1200L) / 1200f * 360f
            g.drawArc(r, a, 100f, false, pennello)
            postInvalidateOnAnimation()
        } else {
            g.drawArc(r, -90f, 360f * valore.coerceIn(0, 100) / 100f, false, pennello)
            g.drawText("$valore%", width / 2f, height / 2f + testo.textSize / 3f, testo)
        }
    }
}
