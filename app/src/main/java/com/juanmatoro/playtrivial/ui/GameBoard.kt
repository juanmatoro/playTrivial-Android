package com.juanmatoro.playtrivial.ui

import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import com.juanmatoro.playtrivial.R
import com.juanmatoro.playtrivial.data.Category
import com.juanmatoro.playtrivial.utils.setCapsule
import com.juanmatoro.playtrivial.utils.setCircle

/** Trozos de pantalla que comparten la partida en un dispositivo y la partida en red. */
object GameBoard {

    /**
     * Muestra la categoría actual como una etiqueta informativa (no pulsable).
     * Sin categoría se ve como una etiqueta gris; con categoría se rellena con su color.
     */
    fun showCategory(container: View, imageView: ImageView, label: TextView, category: Category?) {
        val context = container.context
        if (category != null) {
            container.setCapsule(ContextCompat.getColor(context, category.colorRes))
            imageView.setImageResource(category.iconRes)
            imageView.setColorFilter(Color.WHITE)
            label.text = category.displayName
            label.setTextColor(Color.WHITE)
        } else {
            val fill = MaterialColors.getColor(container, com.google.android.material.R.attr.colorSurfaceVariant)
            val onFill = MaterialColors.getColor(container, com.google.android.material.R.attr.colorOnSurfaceVariant)
            container.setCapsule(fill)
            imageView.setImageResource(R.drawable.ic_question_mark)
            imageView.setColorFilter(onFill)
            label.text = context.getString(R.string.no_category)
            label.setTextColor(onFill)
        }
    }

    /** Pinta los quesitos: relleno si está ganado, solo el borde si no (el tag es el id de la categoría). */
    fun updateCheeses(row: ViewGroup, wonCategories: Set<Category>) {
        for (i in 0 until row.childCount) {
            val cheeseView = row.getChildAt(i)
            val category = Category.fromId(cheeseView.tag.toString().toInt()) ?: continue
            val color = ContextCompat.getColor(row.context, category.colorRes)
            if (wonCategories.contains(category)) {
                cheeseView.setCircle(fillColor = color, strokeColor = color, strokeWidthDp = 0f)
            } else {
                cheeseView.setCircle(fillColor = null, strokeColor = color, strokeWidthDp = 2f)
            }
            cheeseView.contentDescription = category.displayName
        }
    }
}
