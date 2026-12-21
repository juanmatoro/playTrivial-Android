package com.juanmatoro.playtrivial.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.juanmatoro.playtrivial.R
import com.juanmatoro.playtrivial.data.Category
import com.juanmatoro.playtrivial.data.CategoryStats
import com.juanmatoro.playtrivial.data.Player
import com.juanmatoro.playtrivial.databinding.ItemCategoryStatsBinding
import com.juanmatoro.playtrivial.databinding.ItemPlayerHeaderBinding
import com.juanmatoro.playtrivial.utils.setCapsule

/**
 * Estadísticas de la pantalla de victoria: una sección por jugador (con cabecera
 * sólo si hay varios) y una fila por categoría. RecyclerView no tiene secciones
 * como UITableView, así que aplanamos todo en una lista de elementos.
 */
class StatsAdapter(players: List<Player>, showHeaders: Boolean) :
    RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed class Item {
        data class Header(val player: Player) : Item()
        data class Row(val category: Category, val stats: CategoryStats) : Item()
    }

    private val items: List<Item> = buildList {
        for (player in players) {
            if (showHeaders) add(Item.Header(player))
            for (category in Category.entries) {
                add(Item.Row(category, player.stats.statsFor(category)))
            }
        }
    }

    override fun getItemCount(): Int = items.size

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is Item.Header -> TYPE_HEADER
        is Item.Row -> TYPE_ROW
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderViewHolder(ItemPlayerHeaderBinding.inflate(inflater, parent, false))
        } else {
            CategoryStatsViewHolder(ItemCategoryStatsBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is Item.Header -> (holder as HeaderViewHolder).configure(item.player)
            is Item.Row -> (holder as CategoryStatsViewHolder).configure(item.category, item.stats)
        }
    }

    class HeaderViewHolder(private val binding: ItemPlayerHeaderBinding) : RecyclerView.ViewHolder(binding.root) {
        fun configure(player: Player) {
            binding.headerLabel.text = binding.root.context.getString(
                R.string.player_section_header,
                player.name, player.wonCategories.size, player.stats.totalCorrect, player.stats.totalWrong
            )
        }
    }

    /** Equivale a CategoryStatsViewCell en iOS. */
    class CategoryStatsViewHolder(private val binding: ItemCategoryStatsBinding) : RecyclerView.ViewHolder(binding.root) {
        fun configure(category: Category, stats: CategoryStats) {
            val context = binding.root.context
            binding.colorView.setCapsule(ContextCompat.getColor(context, category.colorRes))
            binding.categoryLabel.text = category.displayName
            binding.correctLabel.text = context.getString(R.string.correct_count, stats.correct)
            binding.wrongLabel.text = context.getString(R.string.wrong_count, stats.wrong)
        }
    }

    private companion object {
        const val TYPE_HEADER = 0
        const val TYPE_ROW = 1
    }
}
