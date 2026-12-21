package com.juanmatoro.playtrivial.data

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.juanmatoro.playtrivial.R
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Las 6 categorías del Trivial. El `id` (0…5) es el mismo que el `rawValue` del enum
 * de iOS: es el valor que viaja por la red y el que identifica los quesitos.
 */
@Serializable(with = CategoryIdSerializer::class)
enum class Category(
    val id: Int,
    val displayName: String,
    @ColorRes val colorRes: Int,
    @DrawableRes val iconRes: Int
) {
    GEOGRAPHY(0, "Geografía", R.color.category_geography, R.drawable.ic_globe),
    ART_AND_LITERATURE(1, "Arte y Literatura", R.color.category_art, R.drawable.ic_palette),
    HISTORY(2, "Historia", R.color.category_history, R.drawable.ic_columns),
    ENTERTAINMENT(3, "Entretenimiento", R.color.category_entertainment, R.drawable.ic_film),
    SCIENCE(4, "Ciencias y Naturaleza", R.color.category_science, R.drawable.ic_leaf),
    SPORTS(5, "Deportes y Pasatiempos", R.color.category_sports, R.drawable.ic_soccer_ball);

    companion object {
        fun fromId(id: Int): Category? = entries.firstOrNull { it.id == id }
    }
}

/** En JSON la categoría es siempre su id entero, nunca el nombre ni el ordinal. */
object CategoryIdSerializer : KSerializer<Category> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("Category", PrimitiveKind.INT)

    override fun serialize(encoder: Encoder, value: Category) {
        encoder.encodeInt(value.id)
    }

    override fun deserialize(decoder: Decoder): Category {
        val id = decoder.decodeInt()
        return Category.fromId(id) ?: throw SerializationException("Categoría desconocida: $id")
    }
}
