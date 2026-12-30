package it.paleletribu.mywatch

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import java.math.BigDecimal
import java.math.MathContext

// Calcolatrice per schermo rotondo: 10 cifre in righe 2-3-3-2, le operazioni si scelgono con la corona
// (si vede la voce scelta nel pulsante verde, un tocco la applica).
class Calcolatrice : Activity() {
    private val OPS = arrayOf("+", "−", "×", "÷", "%", ",", "⌫")
    private val OPS2 = arrayOf("+", "−", "×", "÷", "(", ")", "√", "²", "%", ",", "⌫")
    private var lungo = false      // pagina a destra: operazioni lunghe con parentesi e radice
    private var espr = ""
    private fun ops() = if (lungo) OPS2 else OPS
    private var sel = 0
    private var cur = ""
    private var acc: BigDecimal? = null
    private var op = ""
    private var errore = false
    private var scatti = 0; private var scattiDir = 0; private var ultimo = 0L
    private var ultimoPasso = 0L
    private var v: Quadro? = null

    private fun num(s: String) = BigDecimal(if (s.isEmpty() || s == ".") "0" else s)
    private fun mostra(x: BigDecimal): String {
        val r = x.round(MathContext(10)).stripTrailingZeros()
        return r.toPlainString().replace('.', ',')
    }

    private fun calcola(a: BigDecimal, o: String, b: BigDecimal): BigDecimal? = when (o) {
        "+" -> a.add(b); "−" -> a.subtract(b); "×" -> a.multiply(b)
        "÷" -> if (b.signum() == 0) null else a.divide(b, MathContext(12))
        else -> b
    }

    private class Analisi(val s: String) {
        var i = 0
        fun pk(): Char = if (i < s.length) s[i] else '\u0000'
        fun espr(): Double { var v = termine(); while (pk() == '+' || pk() == '−') { val o = s[i++]; val b = termine(); v = if (o == '+') v + b else v - b }; return v }
        fun termine(): Double { var v = unario(); while (pk() == '×' || pk() == '÷') { val o = s[i++]; val b = unario(); v = if (o == '×') v * b else v / b }; return v }
        fun unario(): Double { if (pk() == '−') { i++; return -unario() }; if (pk() == '+') { i++; return unario() }; return posticipo() }
        fun posticipo(): Double {
            var v = fattore()
            while (pk() == '²' || pk() == '%') { if (s[i++] == '²') v *= v else v /= 100 }
            return v
        }
        fun fattore(): Double {
            val c = pk()
            if (c == '√') { i++; val x = fattore(); if (x < 0) throw ArithmeticException(); return Math.sqrt(x) }
            if (c == '(') { i++; val v = espr(); if (pk() != ')') throw ArithmeticException(); i++; return v }
            val st = i
            while (pk().isDigit() || pk() == '.') i++
            if (st == i) throw ArithmeticException()
            return s.substring(st, i).toDouble()
        }
    }
    private fun valuta(t: String): String? = try {
        var x = t; val aperte = x.count { it == '(' } - x.count { it == ')' }
        if (aperte > 0) x += ")".repeat(aperte)
        val a = Analisi(x); val v = a.espr()
        if (a.i != x.length || v.isNaN() || v.isInfinite()) null
        else BigDecimal(v).round(MathContext(10)).stripTrailingZeros().toPlainString()
    } catch (_: Throwable) { null }

    private fun applica2(o: String) {
        if (errore && o != "C") return
        when (o) {
            "C" -> { espr = ""; errore = false }
            "⌫" -> if (espr.isNotEmpty()) espr = espr.dropLast(1)
            "," -> espr += "."
            "=" -> if (espr.isNotEmpty()) { val r = valuta(espr); if (r == null) errore = true else espr = r }
            else -> if (espr.length < 60) espr += o
        }
    }
    private fun cifra2(c: String) { if (errore) { espr = ""; errore = false }; if (espr.length < 60) espr += c }

    private fun cifra(c: String) { if (lungo) { cifra2(c); return }; if (errore) tutto(); if (cur.length < 12) cur = if (cur == "0") c else cur + c }

    private fun tutto() { cur = ""; acc = null; op = ""; errore = false }

    private fun applica(o: String) {
        if (lungo) { applica2(o); return }
        if (errore && o != "C") return
        when (o) {
            "C" -> tutto()
            "⌫" -> if (cur.isNotEmpty()) cur = cur.dropLast(1)
            "," -> if (!cur.contains('.')) cur = if (cur.isEmpty()) "0." else "$cur."
            "%" -> if (cur.isNotEmpty()) {
                val x = num(cur)
                val a = acc
                val r = if (a != null && (op == "+" || op == "−")) a.multiply(x).divide(BigDecimal(100)) else x.divide(BigDecimal(100))
                cur = r.round(MathContext(10)).stripTrailingZeros().toPlainString()
            }
            "=" -> {
                val a = acc
                if (a != null && op.isNotEmpty() && cur.isNotEmpty()) {
                    val r = calcola(a, op, num(cur))
                    if (r == null) errore = true else { cur = r.round(MathContext(10)).stripTrailingZeros().toPlainString(); acc = null; op = "" }
                }
            }
            else -> { // + − × ÷
                if (cur.isNotEmpty()) {
                    val a = acc
                    if (a != null && op.isNotEmpty()) {
                        val r = calcola(a, op, num(cur))
                        if (r == null) { errore = true; return }
                        acc = r
                    } else acc = num(cur)
                    cur = ""
                }
                if (acc != null) op = o
            }
        }
    }

    override fun onCreate(b: Bundle?) { super.onCreate(b); v = Quadro(this); setContentView(v); v?.requestFocus() }

    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_SCROLL && e.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) {
            val dir = if (e.getAxisValue(MotionEvent.AXIS_SCROLL) < 0) 1 else -1
            val t = System.currentTimeMillis()
            if (dir != scattiDir || t - ultimo > 500) scatti = 0
            scattiDir = dir; ultimo = t
            if (++scatti >= 8 && t - ultimoPasso > 250) { ultimoPasso = t; scatti = 0; sel = (sel + dir + ops().size) % ops().size; v?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); v?.invalidate() }
            return true
        }
        return super.onGenericMotionEvent(e)
    }

    inner class Quadro(c: android.content.Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val tasti = ArrayList<Pair<RectF, String>>()
        private val pillola = RectF()
        private fun h0() = height * 0.42f
        init { isFocusable = true; isFocusableInTouchMode = true }

        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); val cx = w / 2
            cv.drawColor(Color.BLACK)
            p.textAlign = Paint.Align.CENTER; p.typeface = android.graphics.Typeface.DEFAULT_BOLD
            // display: riga piccola con il calcolo in corso e numero grande
            p.style = Paint.Style.FILL; p.color = Color.parseColor("#9AA5B1"); p.textSize = w * 0.06f
            val prima = if (lungo) (if (errore || espr.isEmpty()) "" else valuta(espr)?.takeIf { it != espr }?.let { "= " + it.replace('.', ',') } ?: "") else acc?.let { mostra(it) + " " + op } ?: ""
            cv.drawText(prima, cx, h * 0.145f, p)
            val grande = if (errore) "Errore" else if (lungo) (if (espr.isEmpty()) "0" else espr.replace('.', ',').let { if (it.length > 14) "…" + it.takeLast(13) else it }) else if (cur.isNotEmpty()) cur.replace('.', ',') else acc?.let { mostra(it) } ?: "0"
            p.color = Color.WHITE; p.textSize = w * (if (grande.length > 9) 0.085f else if (grande.length > 6) 0.11f else 0.14f)
            cv.drawText(grande, cx, h * 0.265f, p)
            // pulsante dell'operazione scelta con la corona
            pillola.set(w * 0.24f, h * 0.305f, w * 0.76f, h * 0.405f)
            p.color = Stile.VERDE; cv.drawRoundRect(pillola, h * 0.05f, h * 0.05f, p)
            p.color = Color.BLACK; p.textSize = w * 0.085f
            cv.drawText("◂  " + ops()[sel] + "  ▸", cx, pillola.centerY() + p.textSize * 0.35f, p)
            p.color = if (lungo) Color.parseColor("#9AA5B1") else Stile.VERDE; cv.drawCircle(cx - w * 0.03f, h * 0.045f, w * 0.012f, p)
            p.color = if (lungo) Stile.VERDE else Color.parseColor("#9AA5B1"); cv.drawCircle(cx + w * 0.03f, h * 0.045f, w * 0.012f, p)
            // cifre in righe 2-3-3-2
            tasti.clear()
            val righe = arrayOf(arrayOf("1", "2"), arrayOf("3", "4", "5"), arrayOf("6", "7", "8"), arrayOf("9", "0"))
            val y0 = h * 0.43f; val rh = h * 0.117f; val gap = h * 0.01f
            val kw = w * 0.25f; val kg = w * 0.02f
            for ((r, riga) in righe.withIndex()) {
                val tot = riga.size * kw + (riga.size - 1) * kg
                for ((i, c) in riga.withIndex()) {
                    val x = cx - tot / 2 + i * (kw + kg); val y = y0 + r * (rh + gap)
                    val rc = RectF(x, y, x + kw, y + rh)
                    p.color = Color.parseColor("#26343A"); cv.drawRoundRect(rc, rh * 0.4f, rh * 0.4f, p)
                    p.color = Color.WHITE; p.textSize = w * 0.12f
                    cv.drawText(c, rc.centerX(), rc.centerY() + p.textSize * 0.35f, p)
                    tasti.add(rc to c)
                }
                if (r == 0) { // "=" ai due lati della prima riga
                    val ew = w * 0.17f
                    for (lato in 0..1) {
                        val x = if (lato == 0) cx - tot / 2 - kg - ew else cx + tot / 2 + kg
                        val rc = RectF(x, y0, x + ew, y0 + rh)
                        val nome = if (lato == 0) "C" else "="
                        p.color = Stile.VERDE; cv.drawRoundRect(rc, rh * 0.4f, rh * 0.4f, p)
                        p.color = Color.BLACK; p.textSize = w * 0.12f
                        cv.drawText(nome, rc.centerX(), rc.centerY() + p.textSize * 0.35f, p)
                        tasti.add(rc to nome)
                    }
                }
            }
        }

        private var dx0 = 0f; private var dy0 = 0f
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) { dx0 = e.x; dy0 = e.y }
            if (e.actionMasked == MotionEvent.ACTION_UP) {
                val dx = e.x - dx0; val dy = e.y - dy0
                if (Math.abs(dx) > width * 0.2f && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                    val nuovo = dx < 0
                    if (nuovo != lungo) { lungo = nuovo; sel = 0; errore = false; invalidate(); performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                    return true
                }
                if (e.y < h0()) { applica(ops()[sel]); invalidate(); performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
                else tasti.firstOrNull { it.first.contains(e.x, e.y) }?.let { if (it.second == "=" || it.second == "C") applica(it.second) else cifra(it.second); invalidate(); performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
            }
            return true
        }
    }
}
