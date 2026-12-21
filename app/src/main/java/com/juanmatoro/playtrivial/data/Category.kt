package com.juanmatoro.playtrivial.data

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.juanmatoro.playtrivial.R

/**
 * Las 6 categorías del Trivial. El orden (`ordinal`) es el mismo que el `rawValue`
 * del enum de iOS, y se usa para identificar los quesitos del indicador.
 */
enum class Category(
    val displayName: String,
    @ColorRes val colorRes: Int,
    @DrawableRes val iconRes: Int
) {
    GEOGRAPHY("Geografía", R.color.category_geography, R.drawable.ic_globe),
    ART_AND_LITERATURE("Arte y Literatura", R.color.category_art, R.drawable.ic_palette),
    HISTORY("Historia", R.color.category_history, R.drawable.ic_columns),
    ENTERTAINMENT("Entretenimiento", R.color.category_entertainment, R.drawable.ic_film),
    SCIENCE("Ciencias y Naturaleza", R.color.category_science, R.drawable.ic_leaf),
    SPORTS("Deportes y Pasatiempos", R.color.category_sports, R.drawable.ic_soccer_ball);
}
