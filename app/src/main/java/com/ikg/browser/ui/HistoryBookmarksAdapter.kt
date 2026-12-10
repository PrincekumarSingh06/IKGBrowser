package com.ikg.browser.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.recyclerview.widget.RecyclerView
import com.ikg.browser.databinding.ItemHistoryBookmarkBinding
import com.ikg.browser.model.SavedEntry

/** Reusable RecyclerView adapter for Bookmarks and History bottom sheets. */
class HistoryBookmarksAdapter(
    private val entries: MutableList<SavedEntry>,
    @DrawableRes private val iconRes: Int,
    private val onOpen: (SavedEntry) -> Unit,
    private val onDelete: (SavedEntry, Int) -> Unit
) : RecyclerView.Adapter<HistoryBookmarksAdapter.EntryViewHolder>() {

    inner class EntryViewHolder(val binding: ItemHistoryBookmarkBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EntryViewHolder {
        val binding = ItemHistoryBookmarkBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return EntryViewHolder(binding)
    }

    override fun onBindViewHolder(holder: EntryViewHolder, position: Int) {
        val entry = entries[position]
        with(holder.binding) {
            ivEntryIcon.setImageResource(iconRes)
            tvEntryTitle.text = entry.title
            tvEntryUrl.text = entry.url
            root.setOnClickListener { onOpen(entry) }
            btnDeleteEntry.setOnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    onDelete(entry, pos)
                }
            }
        }
    }

    override fun getItemCount(): Int = entries.size
}
