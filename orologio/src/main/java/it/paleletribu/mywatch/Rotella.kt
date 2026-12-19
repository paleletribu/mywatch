package it.paleletribu.mywatch

import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.ScrollView

// La rotella (corona) dell'orologio fa scorrere la schermata
object Rotella {
    fun scorri(e: MotionEvent, v: ScrollView?): Boolean {
        if (v == null || e.action != MotionEvent.ACTION_SCROLL) return false
        if (!e.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) return false
        val passo = -e.getAxisValue(MotionEvent.AXIS_SCROLL) *
            ViewConfiguration.get(v.context).getScaledVerticalScrollFactor()
        v.smoothScrollBy(0, passo.toInt())
        return true
    }
}
