package com.ikg.browser.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.ikg.browser.R
import com.ikg.browser.databinding.ItemTipPageBinding
import com.ikg.browser.model.TipAction
import com.ikg.browser.model.TipItem

/** ViewPager2 adapter for the IKGBrowser tips carousel card. */
class TipsPagerAdapter(
    private val items: List<TipItem>,
    private val onActionClick: (TipAction) -> Unit
) : RecyclerView.Adapter<TipsPagerAdapter.TipViewHolder>() {

    var isIncognito: Boolean = false
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    inner class TipViewHolder(val binding: ItemTipPageBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TipViewHolder {
        val binding = ItemTipPageBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return TipViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TipViewHolder, position: Int) {
        val tip = items[position]
        val ctx = holder.itemView.context
        with(holder.binding) {
            tvTipTitle.text = tip.title
            tvTipSubtitle.text = tip.subtitle
            btnTipAction.text = tip.actionLabel
            ivTipIcon.setImageResource(tip.iconRes)

            if (isIncognito) {
                tvTipTitle.setTextColor(ContextCompat.getColor(ctx, R.color.text_incognito_primary))
                tvTipSubtitle.setTextColor(ContextCompat.getColor(ctx, R.color.text_incognito_secondary))
                ivTipBadgeBg.imageTintList =
                    ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.surface_incognito_pill))
                ivTipIcon.imageTintList =
                    ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.primary_incognito_accent))
                btnTipAction.backgroundTintList =
                    ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.primary_incognito_accent))
                btnTipAction.setTextColor(ContextCompat.getColor(ctx, R.color.primary_incognito_on_accent))
            } else {
                tvTipTitle.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                tvTipSubtitle.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                ivTipBadgeBg.imageTintList = null
                ivTipIcon.imageTintList = null
                btnTipAction.backgroundTintList =
                    ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.primary_action_blue))
                btnTipAction.setTextColor(ContextCompat.getColor(ctx, android.R.color.white))
            }

            btnTipAction.setOnClickListener { onActionClick(tip.actionType) }
        }
    }

    override fun getItemCount(): Int = items.size
}
