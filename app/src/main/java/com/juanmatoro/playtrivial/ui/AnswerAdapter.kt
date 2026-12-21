package com.juanmatoro.playtrivial.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import com.juanmatoro.playtrivial.R
import com.juanmatoro.playtrivial.data.Question
import com.juanmatoro.playtrivial.databinding.ItemAnswerBinding

/**
 * Lista de respuestas de la pregunta actual (equivale al UITableView + AnswerViewCell de iOS).
 * Una vez respondida, la correcta se pinta en verde y la elegida (si es errónea) en rojo.
 */
class AnswerAdapter(
    private val onAnswerSelected: (Int) -> Unit
) : RecyclerView.Adapter<AnswerAdapter.AnswerViewHolder>() {

    var question: Question? = null
        private set
    var selectedAnswer: Int? = null
        private set

    fun show(question: Question?, selectedAnswer: Int?) {
        this.question = question
        this.selectedAnswer = selectedAnswer
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = question?.answers?.size ?: 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AnswerViewHolder {
        val binding = ItemAnswerBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AnswerViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AnswerViewHolder, position: Int) {
        val question = question ?: return
        val context = holder.itemView.context

        var highlightColor: Int? = null
        selectedAnswer?.let { selected ->
            if (question.isCorrect(position)) {
                highlightColor = ContextCompat.getColor(context, R.color.answer_correct)
            } else if (position == selected) {
                highlightColor = ContextCompat.getColor(context, R.color.answer_wrong)
            }
        }
        holder.configure(question.answers[position], highlightColor)
        holder.itemView.setOnClickListener { onAnswerSelected(position) }
    }

    class AnswerViewHolder(private val binding: ItemAnswerBinding) : RecyclerView.ViewHolder(binding.root) {

        /**
         * Configura la celda con el texto de la respuesta.
         * @param highlightColor color de fondo para marcar si la respuesta es correcta o incorrecta
         * (null si aún no se ha respondido).
         */
        fun configure(answer: String, @ColorInt highlightColor: Int?) {
            binding.answerLabel.text = answer
            if (highlightColor != null) {
                binding.cardView.setCardBackgroundColor(highlightColor)
                binding.answerLabel.setTextColor(Color.WHITE)
            } else {
                binding.cardView.setCardBackgroundColor(
                    MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorSurface)
                )
                binding.answerLabel.setTextColor(
                    MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorOnSurface)
                )
            }
        }
    }
}
