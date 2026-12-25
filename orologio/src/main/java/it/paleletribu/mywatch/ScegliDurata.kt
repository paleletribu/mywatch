package it.paleletribu.mywatch

import android.app.Activity
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View

// Pagina a tutto schermo per scegliere la durata del silenzio con la corona (o trascinando).
class ScegliDurata : Activity() {
    private var min = 30
    private var v: Quadro? = null

    private fun cambia(su: Boolean) {
        val passo = if (min < 60 || (min == 60 && !su)) 5 else if (min < 180 || (min == 180 && !su)) 15 else 30
        min = (min + if (su) passo else -passo).coerceIn(5, 720)
        v?.invalidate()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        min = intent.getIntExtra("min", 30).coerceIn(5, 720)
        v = Quadro(this); setContentView(v); v?.requestFocus()
    }

    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_SCROLL && e.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) {
            cambia(e.getAxisValue(MotionEvent.AXIS_SCROLL) < 0); return true
        }
        return super.onGenericMotionEvent(e)
    }

    private fun fine() { setResult(RESULT_OK, Intent().putExtra("min", min)); finish() }

    inner class Quadro(c: android.content.Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val tasto = RectF()
        private var yd = 0f; private var resto = 0f; private var mosso = 0f
        init { isFocusable = true; isFocusableInTouchMode = true }
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); val cx = w / 2; val cy = h / 2
            val r = minOf(w, h) / 2 * 0.94f
            cv.drawColor(Color.BLACK)
            p.style = Paint.Style.FILL; p.color = Color.parseColor("#1B222B"); cv.drawCircle(cx, cy, r, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.03f; p.color = Stile.VERDE; cv.drawCircle(cx, cy, r - r * 0.015f, p)
            p.style = Paint.Style.FILL; p.typeface = android.graphics.Typeface.DEFAULT_BOLD; p.textAlign = Paint.Align.CENTER
            p.color = Stile.VERDE; p.textSize = r * 0.13f
            cv.drawText("Silenzia per", cx, cy - r * 0.50f, p)
            p.color = Color.WHITE; p.textSize = r * (if (Silenzio.nome(min).length > 6) 0.34f else 0.42f)
            cv.drawText(Silenzio.nome(min), cx, cy + r * 0.12f, p)
            p.color = Color.parseColor("#9AA5B1"); p.textSize = r * 0.09f
            cv.drawText("gira la corona", cx, cy + r * 0.30f, p)
            tasto.set(cx - r * 0.34f, cy + r * 0.45f, cx + r * 0.34f, cy + r * 0.68f)
            p.color = Stile.VERDE; cv.drawRoundRect(tasto, r * 0.12f, r * 0.12f, p)
            p.color = Color.BLACK; p.textSize = r * 0.14f
            cv.drawText("Fatto", cx, tasto.centerY() + p.textSize * 0.35f, p)
        }
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { yd = e.y; resto = 0f; mosso = 0f }
                MotionEvent.ACTION_MOVE -> {
                    resto += yd - e.y; mosso += Math.abs(yd - e.y); yd = e.y
                    val passi = (resto / 30f).toInt()
                    if (passi != 0) { resto -= passi * 30f; repeat(Math.abs(passi)) { cambia(passi > 0) } }
                }
                MotionEvent.ACTION_UP -> if (mosso < 20f && tasto.contains(e.x, e.y)) fine()
            }
            return true
        }
    }
}
