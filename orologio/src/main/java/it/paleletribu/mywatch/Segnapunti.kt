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
            p.color = Color.WHITE; p.textAlign = Paint.Align.LEFT; p.textSize = w * 0.05f
            val nome = if (gioco.isEmpty()) "Nessun gioco scelto" else if (gioco.length > 30) gioco.take(29) + "…" else gioco
            val rt = w / 2 - w * 0.085f
            val alto = Path().apply { addArc(RectF(w / 2 - rt, h / 2 - rt, w / 2 + rt, h / 2 + rt), 180f, 180f) }
            cv.drawTextOnPath(nome, alto, (Math.PI.toFloat() * rt - p.measureText(nome)) / 2f, 0f, p)
            val rb = w / 2 - w * 0.03f
            val basso = Path().apply { addArc(RectF(w / 2 - rb, h / 2 - rb, w / 2 + rb, h / 2 + rb), 180f, -180f) }
            val mk = if (messaggio.isEmpty()) GRUPPI[gruppo] else messaggio
            p.textSize = w * 0.048f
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
            // nel cerchio: il gruppo (due righe) e sotto «Invia»
            val parti = GRUPPI_BREVI[gruppo].split(" ")
            p.textSize = w * 0.042f; p.color = Color.WHITE
            cv.drawText(parti[0], w / 2, h / 2 - p.textSize * 0.9f, p)
            cv.drawText(parti.drop(1).joinToString(" "), w / 2, h / 2 + p.textSize * 0.1f, p)
            p.textSize = w * 0.06f; p.color = if (ordine.isEmpty()) Stile.GRIGIO else Stile.VERDE
            cv.drawText(if (ordine.isEmpty()) "⋯" else "Invia", w / 2, h / 2 + p.textSize * 1.45f, p)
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
            setPadding(Stile.dp(c, 52), Stile.dp(c, 46), Stile.dp(c, 52), Stile.dp(c, 56))
        }
        col.addView(Stile.titolo(this, "Punti per posto"))
        col.addView(Stile.nota(this, "Scorri a destra per tornare"))
        col.addView(Stile.nota(this, "Gruppo di squadre"))
        for (r in 0..1) {
            val riga = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            for (k in 0..1) {
                val i = r * 2 + k
                val t = TextView(this).apply {
                    gravity = Gravity.CENTER; textSize = 10f; text = GRUPPI_BREVI[i]
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    layoutParams = LinearLayout.LayoutParams(Stile.dp(c, 62), Stile.dp(c, 32)).apply { setMargins(3, 3, 3, 3) }
                    setOnClickListener {
                        gruppo = i
                        getSharedPreferences("watchp", MODE_PRIVATE).edit().putInt("gruppo", i).apply()
                        aggiornaMenu(); vista.invalidate()
                    }
                }
                chipGruppi[i] = t; riga.addView(t)
            }
            col.addView(riga)
        }
        col.addView(Stile.nota(this, "Posto in classifica"))
        // Posti 1°–4° come bollini: tocca per sceglierne uno, poi gira la rotella (o trascina sul disco)
        val bollini = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        for (i in 0..3) {
            val t = TextView(this).apply {
                gravity = Gravity.CENTER; textSize = 11f; typeface = android.graphics.Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(Stile.dp(c, 34), Stile.dp(c, 34)).apply { setMargins(3, 3, 3, 3) }
                setOnClickListener { scelto = i; aggiornaMenu() }
            }
            valori[i] = t; bollini.addView(t)
        }
        col.addView(bollini)
        disco = Disco(this)
        col.addView(disco, LinearLayout.LayoutParams(Stile.dp(c, 120), Stile.dp(c, 120)).apply { setMargins(0, 6, 0, 6) })
        col.addView(Stile.nota(this, "Gira la rotella o trascina sul disco"))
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
        if (menu?.visibility == View.VISIBLE && e.action == MotionEvent.ACTION_SCROLL &&
            e.isFromSource(android.view.InputDevice.SOURCE_ROTARY_ENCODER)) {
            // meno sensibile: un punto ogni 4 scatti, nella stessa direzione
            val dir = if (e.getAxisValue(MotionEvent.AXIS_SCROLL) < 0) 1 else -1
            val adesso = System.currentTimeMillis()
            if (dir != scattiDir || adesso - ultimoScatto > 500) scatti = 0
            scattiDir = dir; ultimoScatto = adesso
            if (++scatti >= 4) { scatti = 0; cambia(scelto, dir) }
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
            text = "${i + 1}°"
            setTextColor(if (i == scelto) Color.BLACK else Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(if (i == scelto) Stile.VERDE else Color.parseColor("#2A323C"))
            }
        }
        for (i in 0..3) chipGruppi[i]?.apply {
            setTextColor(if (i == gruppo) Color.BLACK else Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 40f; setColor(if (i == gruppo) Stile.VERDE else Color.parseColor("#2A323C"))
            }
        }
        disco?.invalidate()
    }

    private var scelto = 0
    private var scatti = 0
    private var scattiDir = 0
    private var ultimoScatto = 0L
    private var disco: Disco? = null

    // Disco rotondo: i tacche girano quando cambia il valore
    inner class Disco(c: android.content.Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var yd = 0f; private var resto = 0f
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val r = w / 2 - 6f
            p.style = Paint.Style.FILL; p.color = Color.parseColor("#1B222B"); cv.drawCircle(w / 2, w / 2, r, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 5f; p.color = Stile.VERDE; cv.drawCircle(w / 2, w / 2, r, p)
            cv.save(); cv.rotate(punti[scelto] * 12f, w / 2, w / 2)
            p.strokeWidth = 4f
            for (k in 0 until 30) {
                p.color = if (k % 5 == 0) Color.WHITE else Color.parseColor("#667085")
                val l = if (k % 5 == 0) 20f else 11f
                cv.drawLine(w / 2, w / 2 - r + 8f, w / 2, w / 2 - r + 8f + l, p)
                cv.rotate(12f, w / 2, w / 2)
            }
            cv.restore()
            p.style = Paint.Style.FILL; p.color = Color.WHITE; p.textAlign = Paint.Align.CENTER
            p.typeface = android.graphics.Typeface.DEFAULT_BOLD; p.textSize = w * 0.30f
            cv.drawText("${punti[scelto]}", w / 2, w / 2 + p.textSize * 0.15f, p)
            p.textSize = w * 0.10f; p.color = Stile.VERDE
            cv.drawText("${scelto + 1}° posto", w / 2, w / 2 + w * 0.30f, p)
        }
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { yd = e.y; resto = 0f; parent.requestDisallowInterceptTouchEvent(true) }
                MotionEvent.ACTION_MOVE -> {
                    resto += yd - e.y; yd = e.y
                    val passi = (resto / 30f).toInt()
                    if (passi != 0) { resto -= passi * 30f; cambia(scelto, passi) }
                }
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
        if (menu?.visibility == View.VISIBLE) menu?.visibility = View.GONE else super.onBackPressed()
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
