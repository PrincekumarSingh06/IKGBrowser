package com.ikg.browser.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.ikg.browser.R
import com.ikg.browser.databinding.ItemShortcutBinding
import com.ikg.browser.model.ShortcutItem

/** Horizontal adapter rendering pinned site shortcuts on the home screen card. */
class ShortcutAdapter(
    private val items: MutableList<ShortcutItem>,
    private val onClick: (ShortcutItem) -> Unit,
    private val onLongClick: (ShortcutItem) -> Unit
) : RecyclerView.Adapter<ShortcutAdapter.ShortcutViewHolder>() {

    var isIncognito: Boolean = false
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    inner class ShortcutViewHolder(val binding: ItemShortcutBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ShortcutViewHolder {
        val binding = ItemShortcutBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ShortcutViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ShortcutViewHolder, position: Int) {
        val item = items[position]
        val ctx = holder.itemView.context
        with(holder.binding) {
            tvShortcutLabel.text = item.title
            ivShortcutIcon.setImageResource(item.iconRes)

            val circleColor = if (isIncognito) {
                ContextCompat.getColor(ctx, R.color.surface_incognito_icon)
            } else {
                ContextCompat.getColor(ctx, R.color.surface_icon_circle)
            }
            val labelColor = if (isIncognito) {
                ContextCompat.getColor(ctx, R.color.text_incognito_primary)
            } else {
                ContextCompat.getColor(ctx, R.color.text_primary)
            }

            shortcutIconBg.backgroundTintList = ColorStateList.valueOf(circleColor)
            tvShortcutLabel.setTextColor(labelColor)

            if (item.isAddButton) {
                ivShortcutIcon.imageTintList = ColorStateList.valueOf(labelColor)
            } else {
                ivShortcutIcon.imageTintList = null
            }

            root.setOnClickListener { onClick(item) }
            root.setOnLongClickListener {
                onLongClick(item)
                true
            }
        }
    }

    override fun getItemCount(): Int = items.size
}
