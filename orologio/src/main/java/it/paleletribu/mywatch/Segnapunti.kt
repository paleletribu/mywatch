package it.paleletribu.mywatch

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import org.json.JSONObject

// Quadrante diviso in quattro spicchi (le quattro squadre) con un cerchietto al centro.
// Spicchio: tocca per dargli il posto successivo (1°, 2°…), tieni premuto per toglierlo.
// Centro: un tocco manda i punti al telefono. Scorrendo a destra si apre la schermata dei punti per posto.
class Segnapunti : Activity(), MessageClient.OnMessageReceivedListener {
    private val squadre = listOf("Gialla", "Blu", "Rossa", "Verde")
    private val colori = listOf("#D9A62B", "#2E6F8E", "#B23A3A", "#3E7C6B").map { Color.parseColor(it) }
    private var punti = intArrayOf(10, 7, 5, 3)
    private val ordine = mutableListOf<Int>()
    private var gioco = ""
    private val GRUPPI = arrayOf("Elementari bambine", "Medie bambine", "Elementari maschi", "Medie maschi")
    private val GRUPPI_BREVI = arrayOf("Elem. bambine", "Medie bambine", "Elem. maschi", "Medie maschi")
    private var gruppo = 0
    private val chipGruppi = arrayOfNulls<TextView>(4)
    private lateinit var stato: TextView
    private lateinit var vista: Quadrante
    private var menu: ScrollView? = null
    private val valori = arrayOfNulls<TextView>(4)

    // Spicchi: 0 alto-sinistra, 1 alto-destra, 2 basso-destra, 3 basso-sinistra
    inner class Quadrante(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var x0 = 0f; private var y0 = 0f; private var t0 = 0L
        private var lungo = false; private var attivo = false
        var messaggio = ""
        private val spegni = Runnable { messaggio = ""; invalidate() }
        fun mostra(t: String) { messaggio = t; invalidate(); removeCallbacks(spegni); if (t.isNotEmpty()) postDelayed(spegni, 4000) }
        private val longa = Runnable { lungo = true; premuto(x0, y0, true) }

        private fun centro() = minOf(width, height) * 0.19f
        private fun spicchio(x: Float, y: Float) =
            if (x < width / 2f) (if (y < height / 2f) 0 else 3) else (if (y < height / 2f) 1 else 2)
        private fun nelCentro(x: Float, y: Float): Boolean {
            val dx = x - width / 2f; val dy = y - height / 2f
            return dx * dx + dy * dy <= centro() * centro()
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; lungo = false; attivo = true; postDelayed(longa, 550) }
                MotionEvent.ACTION_MOVE -> if (attivo && (Math.abs(e.x - x0) > 40 || Math.abs(e.y - y0) > 40)) removeCallbacks(longa)
                MotionEvent.ACTION_UP -> {
                    removeCallbacks(longa)
                    val dx = e.x - x0; val dy = e.y - y0
                    if (attivo && !lungo) {
                        if (dx < -100 && -dx > 1.8f * Math.abs(dy)) apriMenu()
                        else if (dx > 100 && dx > 1.8f * Math.abs(dy)) finish()
                        else premuto(e.x, e.y, false)
                    }
                    attivo = false
                }
                MotionEvent.ACTION_CANCEL -> { removeCallbacks(longa); attivo = false }
            }
            return true
        }

        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val r = RectF(0f, 0f, w, h)
            val inizio = floatArrayOf(180f, 270f, 0f, 90f)
            for (i in 0..3) {
                val pos = ordine.indexOf(i)
                p.style = Paint.Style.FILL
                p.color = colori[i]; p.alpha = if (pos < 0) 130 else 255
                cv.drawArc(r, inizio[i], 90f, true, p)
            }
            // linee di separazione
            p.color = Color.BLACK; p.alpha = 255; p.strokeWidth = 5f; p.style = Paint.Style.STROKE
            cv.drawLine(w / 2, 0f, w / 2, h, p); cv.drawLine(0f, h / 2, w, h / 2, p)
            // testi negli spicchi
            p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.color = Color.WHITE
            val cx = floatArrayOf(w * 0.30f, w * 0.70f, w * 0.70f, w * 0.30f)
            val cy = floatArrayOf(h * 0.30f, h * 0.30f, h * 0.70f, h * 0.70f)
            for (i in 0..3) {
                val pos = ordine.indexOf(i)
                p.typeface = android.graphics.Typeface.DEFAULT_BOLD
                if (pos < 0) {
                    p.textSize = w * 0.075f; cv.drawText(squadre[i], cx[i], cy[i] + p.textSize / 3, p)
                } else {
                    p.textSize = w * 0.13f; cv.drawText("${pos + 1}°", cx[i], cy[i], p)
                    p.textSize = w * 0.085f; cv.drawText("+${punti[pos]}", cx[i], cy[i] + w * 0.10f, p)
                }
            }
            // gioco lungo il bordo in alto, Mk lungo il bordo in basso
            p.style = Paint.Style.FILL; p.typeface = android.graphics.Typeface.DEFAULT_BOLD
            p.color = Color.WHITE; p.textAlign = Paint.Align.LEFT; p.textSize = w * 0.052f
            val nome = if (gioco.isEmpty()) "Nessun gioco scelto" else if (gioco.length > 30) gioco.take(29) + "…" else gioco
            val rt = w / 2 - w * 0.085f
            val alto = Path().apply { addArc(RectF(w / 2 - rt, h / 2 - rt, w / 2 + rt, h / 2 + rt), 180f, 180f) }
            cv.drawTextOnPath(nome, alto, (Math.PI.toFloat() * rt - p.measureText(nome)) / 2f, 0f, p)
            val rb = w / 2 - w * 0.045f
            val basso = Path().apply { addArc(RectF(w / 2 - rb, h / 2 - rb, w / 2 + rb, h / 2 + rb), 180f, -180f) }
            val mk = if (messaggio.isEmpty()) GRUPPI[gruppo] else messaggio
            p.textSize = w * 0.052f
            p.color = if (messaggio.isEmpty()) Stile.VERDE else Color.WHITE
            val utile = Math.PI.toFloat() * rb * 0.9f
            if (p.measureText(mk) > utile) p.textSize = p.textSize * utile / p.measureText(mk)
            cv.drawTextOnPath(mk, basso, (Math.PI.toFloat() * rb - p.measureText(mk)) / 2f, 0f, p)
            // cerchietto centrale
            p.color = Color.parseColor("#10151C"); cv.drawCircle(w / 2, h / 2, centro(), p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 5f; p.color = Stile.VERDE
            cv.drawCircle(w / 2, h / 2, centro(), p)
            p.style = Paint.Style.FILL; p.color = if (ordine.isEmpty()) Stile.GRIGIO else Stile.VERDE
            p.typeface = android.graphics.Typeface.DEFAULT_BOLD
            // nel cerchio: sigla del gruppo (E/M, rosa bambine, blu maschi) e sotto «Invia»
            p.textAlign = Paint.Align.CENTER
            p.color = Color.parseColor(if (gruppo < 2) "#FF6FAE" else "#4DA3FF")
            p.textSize = w * 0.15f
            cv.drawText(if (gruppo % 2 == 0) "E" else "M", w / 2, h / 2 + w * 0.035f, p)
            p.textSize = w * 0.05f; p.color = if (ordine.isEmpty()) Stile.GRIGIO else Stile.VERDE
            cv.drawText(if (ordine.isEmpty()) "⋯" else "Invia", w / 2, h / 2 + w * 0.115f, p)
        }
    }

    private fun premuto(x: Float, y: Float, lungo: Boolean) {
        val w = vista.width.toFloat(); val h = vista.height.toFloat()
        val dx = x - w / 2; val dy = y - h / 2
        val centro = minOf(w, h) * 0.19f
        if (dx * dx + dy * dy <= centro * centro) {
            if (!lungo) invia()
            return
        }
        val s = if (x < w / 2) (if (y < h / 2) 0 else 3) else (if (y < h / 2) 1 else 2)
        if (lungo) { ordine.remove(s); vista.invalidate(); return }
        if (s in ordine) { stato.text = squadre[s] + " ha già un posto (tieni premuto per toglierla)"; return }
        ordine.add(s); vista.invalidate()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val c = this
        try {
            getSharedPreferences("watchp", MODE_PRIVATE).getString("punti", null)?.split(",")
                ?.map { it.trim().toInt() }?.takeIf { it.size == 4 }?.let { punti = it.toIntArray() }
            gruppo = getSharedPreferences("watchp", MODE_PRIVATE).getInt("gruppo", 0).coerceIn(0, 3)
        } catch (_: Throwable) { }
        val radice = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        vista = Quadrante(this)
        radice.addView(vista, FrameLayout.LayoutParams(-1, -1))

        // Scelta dei punti per posto (si apre tenendo premuto il centro)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            val lw = resources.displayMetrics.widthPixels; val lh = resources.displayMetrics.heightPixels
            setPadding((lw * 0.17f).toInt(), (lh * 0.20f).toInt(), (lw * 0.17f).toInt(), (lh * 0.26f).toInt())
        }
        col.addView(Stile.titolo(this, "Punti per posto"))
        col.addView(Stile.nota(this, "Gruppo di squadre"))
        fun pillola(testo: String, az: () -> Unit) = TextView(this).apply {
            gravity = Gravity.CENTER; textSize = 12f; text = testo
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(-1, Stile.dp(c, 38)).apply { setMargins(0, 3, 0, 3) }
            setOnClickListener { az() }
        }
        for (i in 0..3) {
            val t = pillola(GRUPPI[i]) {
                gruppo = i
                getSharedPreferences("watchp", MODE_PRIVATE).edit().putInt("gruppo", i).apply()
                aggiornaMenu(); vista.invalidate()
            }
            chipGruppi[i] = t; col.addView(t)
        }
        col.addView(Stile.nota(this, "Punti per posto: tocca per cambiarli"))
        for (i in 0..3) {
            val t = pillola("") { apriEditor(i) }
            valori[i] = t; col.addView(t)
        }
        col.addView(Stile.tasto(this, "Fatto", true) { menu?.visibility = View.GONE })
        menu = object : ScrollView(this) {
            private var xd = 0f; private var yd = 0f
            override fun dispatchTouchEvent(e: MotionEvent): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_DOWN) { xd = e.x; yd = e.y }
                if (e.actionMasked == MotionEvent.ACTION_UP) {
                    val dx = e.x - xd; val dy = e.y - yd
                    if (dx > 100 && dx > 1.8f * Math.abs(dy)) { visibility = View.GONE; return true }
                }
                return super.dispatchTouchEvent(e)
            }
        }.apply { setBackgroundColor(Color.parseColor("#F2000000")); visibility = View.GONE; addView(col) }
        radice.addView(menu, FrameLayout.LayoutParams(-1, -1))
        // Cambio dei punti di un posto: disco a tutto schermo, la rotella cambia il valore
        val ed = Disco(this).apply { visibility = View.GONE }
        disco = ed; editor = ed
        radice.addView(ed, FrameLayout.LayoutParams(-1, -1))
        setContentView(radice)
        stato = TextView(this).apply {
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(x: CharSequence?, a: Int, b: Int, c: Int) { }
                override fun onTextChanged(x: CharSequence?, a: Int, b: Int, c: Int) { }
                override fun afterTextChanged(e: android.text.Editable?) { vista.mostra(e?.toString() ?: "") }
            })
        }
        aggiornaMenu()
        stato.text = "Scorri a destra: punti per posto"
    }

    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        val rotella = e.action == MotionEvent.ACTION_SCROLL && e.isFromSource(android.view.InputDevice.SOURCE_ROTARY_ENCODER)
        if (rotella && editor?.visibility == View.VISIBLE) {
            // dentro il posto scelto: un punto ogni 2 scatti, nella stessa direzione
            val dir = if (e.getAxisValue(MotionEvent.AXIS_SCROLL) < 0) 1 else -1
            val adesso = System.currentTimeMillis()
            if (dir != scattiDir || adesso - ultimoScatto > 500) scatti = 0
            scattiDir = dir; ultimoScatto = adesso
            if (++scatti >= 2) { scatti = 0; cambia(scelto, dir) }
            return true
        }
        if (rotella && menu?.visibility == View.VISIBLE && Rotella.scorri(e, menu)) return true
        if (rotella) {
            // schermata principale: la rotella cambia il gruppo (E/M rosa o blu), toccando il centro parte l'invio
            val dir = if (e.getAxisValue(MotionEvent.AXIS_SCROLL) < 0) 1 else -1
            val adesso = System.currentTimeMillis()
            if (dir != scattiDir || adesso - ultimoScatto > 500) scatti = 0
            scattiDir = dir; ultimoScatto = adesso
            if (++scatti >= 2) {
                scatti = 0
                gruppo = (gruppo + dir + 4) % 4
                getSharedPreferences("watchp", MODE_PRIVATE).edit().putInt("gruppo", gruppo).apply()
                aggiornaMenu(); vista.invalidate()
            }
            return true
        }
        return super.onGenericMotionEvent(e)
    }

    private fun piccolo(t: String, az: () -> Unit) = Stile.tasto(this, t, false, az).apply {
        textSize = 18f
        layoutParams = LinearLayout.LayoutParams(Stile.dp(this@Segnapunti, 48), Stile.dp(this@Segnapunti, 38))
            .apply { setMargins(4, 2, 4, 2) }
    }

    private fun apriMenu() { aggiornaMenu(); menu?.visibility = View.VISIBLE; menu?.scrollTo(0, 0) }

    private fun cambia(i: Int, d: Int) {
        punti[i] = (punti[i] + d).coerceIn(0, 999)
        getSharedPreferences("watchp", MODE_PRIVATE).edit().putString("punti", punti.joinToString(",")).apply()
        aggiornaMenu(); vista.invalidate()
    }

    private fun aggiornaMenu() {
        for (i in 0..3) valori[i]?.apply {
            text = "${i + 1}° posto  ·  ${punti[i]}"
            setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 60f; setColor(Color.parseColor("#2A323C")) }
        }
        for (i in 0..3) chipGruppi[i]?.apply {
            setTextColor(if (i == gruppo) Color.BLACK else Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 60f; setColor(if (i == gruppo) Stile.VERDE else Color.parseColor("#2A323C"))
            }
        }
        disco?.invalidate()
    }

    private var scelto = 0
    private var editor: Disco? = null
    private fun apriEditor(i: Int) { scelto = i; scatti = 0; disco?.invalidate(); editor?.visibility = View.VISIBLE }
    private var scatti = 0
    private var scattiDir = 0
    private var ultimoScatto = 0L
    private var disco: Disco? = null

    // Disco a tutto schermo: le tacche girano col valore, il numero è al centro, «Fatto» in basso
    inner class Disco(c: android.content.Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var yd = 0f; private var resto = 0f; private var mosso = 0f
        private val fatto = RectF()
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); val cx = w / 2; val cy = h / 2
            val r = minOf(w, h) / 2 * 0.94f
            cv.drawColor(Color.BLACK)
            p.style = Paint.Style.FILL; p.color = Color.parseColor("#1B222B"); cv.drawCircle(cx, cy, r - 4f, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.03f; p.color = Stile.VERDE; cv.drawCircle(cx, cy, r - r * 0.03f, p)
            cv.save(); cv.rotate(punti[scelto] * 12f, cx, cy)
            p.strokeWidth = r * 0.025f
            for (k in 0 until 30) {
                p.color = if (k % 5 == 0) Color.WHITE else Color.parseColor("#667085")
                val l = r * (if (k % 5 == 0) 0.14f else 0.08f)
                cv.drawLine(cx, cy - r + r * 0.09f, cx, cy - r + r * 0.09f + l, p)
                cv.rotate(12f, cx, cy)
            }
            cv.restore()
            p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER
            p.typeface = android.graphics.Typeface.DEFAULT_BOLD
            // «N° posto» lungo il bordo in alto
            p.color = Stile.VERDE; p.textSize = r * 0.13f
            val t = "${scelto + 1}° posto"
            val ra = r * 0.64f
            val arco = Path().apply { addArc(RectF(cx - ra, cy - ra, cx + ra, cy + ra), 180f, 180f) }
            p.textAlign = Paint.Align.LEFT
            cv.drawTextOnPath(t, arco, (Math.PI.toFloat() * ra - p.measureText(t)) / 2f, 0f, p)
            // numero grande al centro
            p.textAlign = Paint.Align.CENTER; p.color = Color.WHITE; p.textSize = r * 0.62f
            cv.drawText("${punti[scelto]}", cx, cy + p.textSize * 0.2f, p)
            // «Fatto»
            fatto.set(cx - r * 0.30f, cy + r * 0.50f, cx + r * 0.30f, cy + r * 0.70f)
            p.color = Stile.VERDE; cv.drawRoundRect(fatto, r * 0.12f, r * 0.12f, p)
            p.color = Color.BLACK; p.textSize = r * 0.14f
            cv.drawText("Fatto", cx, fatto.centerY() + p.textSize * 0.35f, p)
        }
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { yd = e.y; resto = 0f; mosso = 0f }
                MotionEvent.ACTION_MOVE -> {
                    resto += yd - e.y; mosso += Math.abs(yd - e.y); yd = e.y
                    val passi = (resto / 30f).toInt()
                    if (passi != 0) { resto -= passi * 30f; cambia(scelto, passi) }
                }
                MotionEvent.ACTION_UP -> if (mosso < 20f && fatto.contains(e.x, e.y)) visibility = View.GONE
            }
            return true
        }
    }

    private fun invia() {
        if (ordine.isEmpty()) { stato.text = "Prima tocca gli spicchi nell'ordine di arrivo"; return }
        val p = JSONObject()
        for (s in 0..3) { val pos = ordine.indexOf(s); p.put(squadre[s], if (pos < 0) 0 else punti[pos]) }
        val m = JSONObject().put("game", if (gioco.isEmpty()) "Partita" else gioco)
            .put("points", p).put("group", GRUPPI[gruppo]).put("ts", System.currentTimeMillis())
        stato.text = "Mando i punti…"
        try {
            Collegamento.manda(this, "/partita", m.toString()) { r ->
                runOnUiThread {
                    if (r == "Inviato") { ordine.clear(); vista.invalidate(); stato.text = "Punti salvati sul telefono" }
                    else stato.text = r
                }
            }
        } catch (e: Throwable) { stato.text = "Errore: ${e.message}" }
    }

    override fun onBackPressed() {
        if (editor?.visibility == View.VISIBLE) editor?.visibility = View.GONE
        else if (menu?.visibility == View.VISIBLE) menu?.visibility = View.GONE else super.onBackPressed()
    }

    override fun onResume() {
        super.onResume()
        try {
            Wearable.getMessageClient(this).addListener(this)
            Collegamento.manda(this, "/gioco", "") { if (it != "Inviato") runOnUiThread { stato.text = it } }
        } catch (e: Throwable) { stato.text = "Errore: ${e.message}" }
    }

    override fun onPause() {
        try { Wearable.getMessageClient(this).removeListener(this) } catch (_: Throwable) { }
        super.onPause()
    }

    override fun onMessageReceived(e: MessageEvent) {
        if (e.path != "/gioco_ris") return
        val t = try { JSONObject(String(e.data)).optString("gioco") } catch (_: Throwable) { "" }
        runOnUiThread { gioco = t; vista.invalidate() }
    }
}
