package com.ikg.browser.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.ikg.browser.R
import com.ikg.browser.databinding.ItemTabBinding
import com.ikg.browser.model.BrowserTab

/** Adapter listing open regular and Incognito tabs in the tab switcher sheet. */
class TabsAdapter(
    private val tabs: List<BrowserTab>,
    private val activeTabId: Long,
    private val onSelectTab: (BrowserTab) -> Unit,
    private val onCloseTab: (BrowserTab) -> Unit
) : RecyclerView.Adapter<TabsAdapter.TabViewHolder>() {

    inner class TabViewHolder(val binding: ItemTabBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TabViewHolder {
        val binding = ItemTabBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return TabViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TabViewHolder, position: Int) {
        val tab = tabs[position]
        val ctx = holder.itemView.context
        val isActive = tab.id == activeTabId

        with(holder.binding) {
            tvTabTitle.text = if (tab.isIncognito && tab.isHome) "Incognito Tab" else tab.title
            tvTabUrl.text = if (tab.isHome) {
                if (tab.isIncognito) "Private IKGBrowser Home" else "IKGBrowser Home"
            } else {
                tab.url
            }

            ivTabIcon.setImageResource(
                if (tab.isIncognito) R.drawable.ic_incognito else R.drawable.ic_home
            )

            when {
                tab.isIncognito -> {
                    tabItemContainer.backgroundTintList =
                        ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.surface_incognito_pill))
                    val fg = ContextCompat.getColor(ctx, R.color.text_incognito_primary)
                    tvTabTitle.setTextColor(fg)
                    tvTabUrl.setTextColor(ContextCompat.getColor(ctx, R.color.text_incognito_secondary))
                    ivTabIcon.imageTintList = ColorStateList.valueOf(fg)
                    btnCloseTab.imageTintList = ColorStateList.valueOf(fg)
                }
                isActive -> {
                    tabItemContainer.backgroundTintList =
                        ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.badge_scallop_bg))
                    val fg = ContextCompat.getColor(ctx, R.color.primary_action_blue)
                    tvTabTitle.setTextColor(fg)
                    tvTabUrl.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                    ivTabIcon.imageTintList = ColorStateList.valueOf(fg)
                    btnCloseTab.imageTintList = ColorStateList.valueOf(fg)
                }
                else -> {
                    tabItemContainer.backgroundTintList =
                        ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.surface_pill))
                    val fg = ContextCompat.getColor(ctx, R.color.text_primary)
                    tvTabTitle.setTextColor(fg)
                    tvTabUrl.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                    ivTabIcon.imageTintList = ColorStateList.valueOf(fg)
                    btnCloseTab.imageTintList = ColorStateList.valueOf(fg)
                }
            }

            root.setOnClickListener { onSelectTab(tab) }
            btnCloseTab.setOnClickListener { onCloseTab(tab) }
        }
    }

    override fun getItemCount(): Int = tabs.size
}
