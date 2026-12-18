package it.paleletribu.mywatch

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

// Prova di isolamento: nessuna libreria esterna, solo un testo.
class Principale : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val col = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
        }
        col.addView(TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 14f; gravity = Gravity.CENTER
            text = "MyWatch Mk 30\napertura ok"
        })
        setContentView(col)
    }
}
