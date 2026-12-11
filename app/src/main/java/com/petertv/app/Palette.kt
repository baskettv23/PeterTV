package com.petertv.app

import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.widget.TextView

object Palette {
    const val BG = 0xFF0D0B1E.toInt()
    const val CARD = 0xFF1B1836.toInt()
    const val MUTED = 0xFF9A97B8.toInt()
    const val PINK = 0xFFFF3D7F.toInt()
    const val ORANGE = 0xFFFF9F1C.toInt()
    const val YELLOW = 0xFFFFE14D.toInt()
    const val GREEN = 0xFF2EE59D.toInt()
    const val CYAN = 0xFF00D1FF.toInt()
    const val PURPLE = 0xFF7B61FF.toInt()

    val ALL = intArrayOf(PINK, ORANGE, YELLOW, GREEN, CYAN, PURPLE)

    fun forKey(key: String): Int = ALL[Math.floorMod(key.hashCode(), ALL.size)]

    fun at(i: Int): Int = ALL[Math.floorMod(i, ALL.size)]

    fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

    private fun dp(v: View, d: Float): Float = d * v.resources.displayMetrics.density

    private fun shape(fill: Int, radius: Float, strokeW: Int = 0, stroke: Int = 0) =
        GradientDrawable().apply {
            cornerRadius = radius
            setColor(fill)
            if (strokeW > 0) setStroke(strokeW, stroke)
        }

    /** Tarjeta oscura con borde de color; al enfocar (control remoto) se ilumina. */
    fun card(v: View, color: Int, radiusDp: Float = 16f) {
        val r = dp(v, radiusDp)
        val normal = shape(CARD, r, dp(v, 2f).toInt(), withAlpha(color, 0xAA))
        val focused = shape(withAlpha(color, 0x55), r, dp(v, 3f).toInt(), Color.WHITE)
        v.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focused)
            addState(intArrayOf(android.R.attr.state_pressed), focused)
            addState(intArrayOf(), normal)
        }
    }

    /** Botón tipo píldora relleno de color. */
    fun pill(v: View, color: Int) {
        val r = dp(v, 999f)
        val normal = shape(color, r)
        val focused = shape(color, r, dp(v, 3f).toInt(), Color.WHITE)
        val disabled = shape(withAlpha(color, 0x55), r)
        v.background = StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled), disabled)
            addState(intArrayOf(android.R.attr.state_focused), focused)
            addState(intArrayOf(android.R.attr.state_pressed), focused)
            addState(intArrayOf(), normal)
        }
        focusZoom(v, 1.08f)
    }

    /** Chip de categoría: contorno de color, relleno cuando está seleccionado. */
    fun chip(v: View, color: Int) {
        val r = dp(v, 999f)
        val normal = shape(CARD, r, dp(v, 2f).toInt(), color)
        val selected = shape(color, r)
        val focused = shape(color, r, dp(v, 3f).toInt(), Color.WHITE)
        v.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focused)
            addState(intArrayOf(android.R.attr.state_selected), selected)
            addState(intArrayOf(), normal)
        }
    }

    /** Fondo con degradado (con borde blanco al enfocar con el control). */
    fun gradient(
        v: View,
        colors: IntArray,
        radiusDp: Float = 20f,
        orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.TL_BR,
        focusable: Boolean = true
    ) {
        val r = dp(v, radiusDp)
        fun make(stroke: Boolean) = GradientDrawable(orientation, colors).apply {
            cornerRadius = r
            if (stroke) setStroke(dp(v, 3f).toInt(), Color.WHITE)
        }
        if (!focusable) {
            v.background = make(false)
            return
        }
        v.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), make(true))
            addState(intArrayOf(android.R.attr.state_pressed), make(true))
            addState(intArrayOf(), make(false))
        }
        focusZoom(v, 1.05f)
    }

    /** Tarjeta de lista: brillo de color a la izquierda que se desvanece. */
    fun glowCard(v: View, color: Int, radiusDp: Float = 20f) {
        val r = dp(v, radiusDp)
        fun make(focused: Boolean) = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(withAlpha(color, if (focused) 0x88 else 0x40), CARD, CARD)
        ).apply {
            cornerRadius = r
            setStroke(dp(v, if (focused) 3f else 1.5f).toInt(), if (focused) Color.WHITE else withAlpha(color, 0x99))
        }
        v.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), make(true))
            addState(intArrayOf(android.R.attr.state_pressed), make(true))
            addState(intArrayOf(), make(false))
        }
    }

    fun gradientCircle(a: Int, b: Int) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(a, b)).apply {
            shape = GradientDrawable.OVAL
        }

    fun circle(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    fun focusZoom(v: View, scale: Float = 1.06f) {
        v.setOnFocusChangeListener { view, has ->
            val s = if (has) scale else 1f
            view.animate().scaleX(s).scaleY(s).setDuration(120).start()
        }
    }

    /** Texto con degradado arcoíris. */
    fun rainbowText(tv: TextView) {
        tv.post {
            val w = tv.paint.measureText(tv.text.toString()).coerceAtLeast(1f)
            tv.paint.shader = LinearGradient(0f, 0f, w, 0f, ALL, null, Shader.TileMode.CLAMP)
            tv.invalidate()
        }
    }
}
