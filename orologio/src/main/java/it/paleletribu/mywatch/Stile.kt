package it.paleletribu.mywatch

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.FrameLayout
import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher

// Aspetto comune dell'app dell'orologio: pulsanti arrotondati, verde acqua su nero.
object Stile {
    val VERDE = Color.parseColor("#27D3B0")
    val CARTA = Color.parseColor("#1B2326")
    val GRIGIO = Color.parseColor("#8FA0A6")

    fun dp(c: Context, x: Int) = (x * c.resources.displayMetrics.density).toInt()

    fun tasto(c: Context, testo: String, primario: Boolean = false, azione: () -> Unit): Button =
        Button(c).apply {
            text = testo
            isAllCaps = false
            textSize = 15f
            setTextColor(if (primario) Color.parseColor("#00231C") else Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(c, 26).toFloat()
                setColor(if (primario) VERDE else CARTA)
                if (!primario) setStroke(dp(c, 1), Color.parseColor("#5527D3B0"))
            }
            stateListAnimator = null
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 48))
                .apply { setMargins(dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4)) }
            setOnClickListener { azione() }
        }

    // Cambia l'aspetto di un pulsante già creato (es. «Ferma» in rosso)
    fun colora(c: Context, b: Button, testo: String, riempimento: Int, scuro: Boolean, tondo: Boolean = false) {
        b.text = testo
        b.setTextColor(if (scuro) Color.parseColor("#00231C") else Color.WHITE)
        b.background = GradientDrawable().apply {
            if (tondo) shape = GradientDrawable.OVAL else cornerRadius = dp(c, 26).toFloat()
            setColor(riempimento)
            if (!scuro) setStroke(dp(c, 1), Color.parseColor("#5527D3B0"))
        }
    }

    // Pulsante tondo con solo l'icona (vista «Icone»)
    fun icona(c: Context, simbolo: String, primario: Boolean, azione: () -> Unit): Button =
        Button(c).apply {
            isAllCaps = false; textSize = 26f; setPadding(0, 0, 0, 0)
            colora(c, this, simbolo, if (primario) VERDE else CARTA, primario, tondo = true)
            stateListAnimator = null
            layoutParams = LinearLayout.LayoutParams(dp(c, 64), dp(c, 64))
                .apply { setMargins(dp(c, 6), dp(c, 6), dp(c, 6), dp(c, 6)) }
            setOnClickListener { azione() }
        }

    // Fascia fissa in alto, sopra a tutto: compare quando cambia il testo e si spegne da sola.
    // Va creata dopo setContentView.
    fun banner(a: Activity): TextView {
        val t = TextView(a).apply {
            visibility = android.view.View.GONE
            textSize = 12f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; maxLines = 4
            setPadding(dp(a, 12), dp(a, 8), dp(a, 12), dp(a, 8))
            background = GradientDrawable().apply {
                cornerRadius = dp(a, 18).toFloat()
                setColor(Color.parseColor("#F01B2326"))
                setStroke(dp(a, 1), VERDE)
            }
            elevation = dp(a, 8).toFloat()
        }
        t.setOnClickListener { t.visibility = android.view.View.GONE }   // un tocco la chiude
        val h = Handler(Looper.getMainLooper())
        val nascondi = Runnable { t.visibility = android.view.View.GONE }
        t.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) { }
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { }
            override fun afterTextChanged(e: Editable?) {
                if (e.isNullOrEmpty()) return
                t.visibility = android.view.View.VISIBLE
                h.removeCallbacks(nascondi); h.postDelayed(nascondi, 5000)
            }
        })
        a.addContentView(t, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(a, 22); leftMargin = dp(a, 34); rightMargin = dp(a, 34)
        })
        return t
    }

    fun titolo(c: Context, testo: String) = TextView(c).apply {
        text = testo; setTextColor(VERDE); textSize = 18f
        typeface = android.graphics.Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        setPadding(0, dp(c, 6), 0, dp(c, 6))
    }

    fun nota(c: Context, testo: String) = TextView(c).apply {
        text = testo; setTextColor(GRIGIO); textSize = 12f; gravity = Gravity.CENTER
        setPadding(dp(c, 6), dp(c, 4), dp(c, 6), dp(c, 4))
    }
}
