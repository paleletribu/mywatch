package it.paleletribu.mywatch

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View

// Menu rotondo: le icone sono disposte in cerchio e girano con la rotella (o col dito).
// Se non entrano tutte in un giro, girando spariscono da una parte e riappaiono dall'altra.
class Anello(c: Context, private val voci: MutableList<Voce>, private val etichettaFondo: String,
             private val tocco: (Int) -> Unit) : View(c) {
    class Voce(var icona: String, val testo: String, var colore: Int, var tondoEvidente: Boolean = false)

    private val n = voci.size
    private val capienza = 9
    private var pos = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val h = Handler(Looper.getMainLooper())
    private var ultimoFocus = 0
    private val soglia = Stile.dp(c, 12)
    private var xd = 0f; private var yd = 0f; private var angPrec = 0f; private var mosso = 0f

    fun aggiorna(i: Int, icona: String, colore: Int) {
        voci[i].icona = icona; voci[i].colore = colore; invalidate()
    }

    private fun giro() = n > capienza
    private fun passo() = if (giro()) 360f / capienza else 360f / n

    // distanza (in posti) dalla cima, con avvolgimento
    private fun d(i: Int): Float {
        var x = (i - pos) % n
        if (x >= n / 2f) x -= n
        if (x < -n / 2f) x += n
        return x
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val cx = w / 2; val cy = w / 2
        val raggio = w * 0.36f; val dia = w * 0.21f
        val focus = ((Math.round(pos) % n) + n) % n
        for (i in 0 until n) {
            val dd = d(i)
            val vis = if (giro()) Math.abs(dd) <= 4.45f else true
            if (!vis) continue
            val alfa = if (giro()) (255 * Math.min(1f, (4.8f - Math.abs(dd)) / 0.7f)).toInt().coerceIn(0, 255) else 255
            val a = Math.toRadians((dd * passo()).toDouble())
            val x = cx + raggio * Math.sin(a).toFloat(); val y = cy - raggio * Math.cos(a).toFloat()
            val prima = Math.abs(dd) < 0.5f
            p.style = Paint.Style.FILL; p.color = voci[i].colore; p.alpha = alfa
            cv.drawCircle(x, y, if (prima) dia * 0.58f else dia * 0.5f, p)
            if (prima) {
                p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = Color.WHITE; p.alpha = alfa
                cv.drawCircle(x, y, dia * 0.58f, p)
            }
            p.style = Paint.Style.FILL; p.color = Color.WHITE; p.alpha = alfa; p.textAlign = Paint.Align.CENTER
            p.textSize = dia * (if (prima) 0.62f else 0.55f)
            cv.drawText(voci[i].icona, x, y + p.textSize * 0.35f, p)
        }
        p.alpha = 255
        // nome della voce in cima, al centro
        p.style = Paint.Style.FILL; p.color = Color.WHITE; p.textAlign = Paint.Align.CENTER
        p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        val nome = voci[focus].testo
        p.textSize = w * 0.075f
        val parole = nome.split(" ")
        if (p.measureText(nome) <= w * 0.5f || parole.size < 2) {
            cv.drawText(nome, cx, cy + p.textSize * 0.3f, p)
        } else {
            val m = parole.size / 2
            val r1 = parole.take(m).joinToString(" "); val r2 = parole.drop(m).joinToString(" ")
            cv.drawText(r1, cx, cy - p.textSize * 0.1f, p)
            cv.drawText(r2, cx, cy + p.textSize * 1.0f, p)
        }
        p.typeface = android.graphics.Typeface.DEFAULT; p.textSize = w * 0.04f; p.color = Color.parseColor("#889099")
        cv.drawText(etichettaFondo, cx, cy + w * 0.2f, p)
    }

    private fun cambiato() {
        val f = ((Math.round(pos) % n) + n) % n
        if (f != ultimoFocus) { ultimoFocus = f; try { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } catch (_: Throwable) { } }
        invalidate()
    }

    private val aggancia = Runnable {
        val da = pos; val a = Math.round(pos).toFloat()
        ValueAnimator.ofFloat(da, a).apply { duration = 160; addUpdateListener { pos = it.animatedValue as Float; invalidate() }; start() }
    }
    private fun programmaAggancio() { h.removeCallbacks(aggancia); h.postDelayed(aggancia, 220) }

    fun rotella(e: MotionEvent): Boolean {
        if (e.action != MotionEvent.ACTION_SCROLL || !e.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) return false
        val v = e.getAxisValue(MotionEvent.AXIS_SCROLL).coerceIn(-1f, 1f)
        pos += -v * 0.25f; cambiato(); programmaAggancio()
        return true
    }

    private fun angolo(x: Float, y: Float): Float =
        Math.toDegrees(Math.atan2((x - width / 2f).toDouble(), (height / 2f - y).toDouble())).toFloat()

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                h.removeCallbacks(aggancia); xd = e.x; yd = e.y; mosso = 0f; angPrec = angolo(e.x, e.y)
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                val a = angolo(e.x, e.y)
                var da = a - angPrec
                if (da > 180) da -= 360; if (da < -180) da += 360
                angPrec = a
                mosso += Math.abs(da) * (width / 2f) * 0.0175f
                if (mosso > soglia) { pos -= da / passo(); cambiato() }
            }
            MotionEvent.ACTION_UP -> {
                if (mosso <= soglia) {
                    val w = width.toFloat(); val raggio = w * 0.36f; val dia = w * 0.21f
                    for (i in 0 until n) {
                        val dd = d(i); if (giro() && Math.abs(dd) > 4.2f) continue
                        val a = Math.toRadians((dd * passo()).toDouble())
                        val x = w / 2 + raggio * Math.sin(a).toFloat(); val y = w / 2 - raggio * Math.cos(a).toFloat()
                        if (Math.hypot((e.x - x).toDouble(), (e.y - y).toDouble()) <= dia * 0.62) { tocco(i); break }
                    }
                } else programmaAggancio()
            }
            MotionEvent.ACTION_CANCEL -> programmaAggancio()
        }
        return true
    }
}
