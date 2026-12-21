package com.juanmatoro.playtrivial.utils

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import androidx.annotation.ColorInt

/** Convierte dp a píxeles según la densidad de la pantalla de la vista. */
fun View.dp(value: Float): Float = value * resources.displayMetrics.density

/**
 * Dibuja la vista como un círculo, relleno o solo con borde
 * (equivalente a `roundAsCircle()` + `setBorder(...)` de la app de iOS).
 */
fun View.setCircle(@ColorInt fillColor: Int?, @ColorInt strokeColor: Int, strokeWidthDp: Float) {
    val shape = GradientDrawable().apply {
        this.shape = GradientDrawable.OVAL
        setColor(fillColor ?: Color.TRANSPARENT)
        setStroke(dp(strokeWidthDp).toInt(), strokeColor)
    }
    background = shape
}

/** Forma de cápsula con el color de fondo indicado. */
fun View.setCapsule(@ColorInt fillColor: Int) {
    val shape = GradientDrawable().apply {
        this.shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(999f)
        color = ColorStateList.valueOf(fillColor)
    }
    background = shape
}
