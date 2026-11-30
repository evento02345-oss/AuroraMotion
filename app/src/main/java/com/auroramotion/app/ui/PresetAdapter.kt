package com.auroramotion.app.ui

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.auroramotion.app.R
import com.auroramotion.app.model.AuroraPalette

class PresetAdapter(
    private val presets: List<AuroraPalette>,
    private val onSelect: (AuroraPalette) -> Unit
) : RecyclerView.Adapter<PresetAdapter.Holder>() {

    var selectedId: String = ""
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    var customActive: Boolean = false
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val swatch: View = view.findViewById(R.id.viewPresetSwatch)
        val name: TextView = view.findViewById(R.id.tvPresetName)
        val badge: TextView = view.findViewById(R.id.tvPresetActive)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_color_preset, parent, false)
        return Holder(v)
    }

    override fun getItemCount(): Int = presets.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = presets[position]
        val isSelected = !customActive && item.id == selectedId
        holder.name.text = item.name
        holder.badge.visibility = if (isSelected) View.VISIBLE else View.GONE

        val gradient = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            item.colors
        ).apply {
            cornerRadius = 14f * holder.itemView.resources.displayMetrics.density
            if (isSelected) {
                setStroke(
                    (2f * holder.itemView.resources.displayMetrics.density).toInt(),
                    0xFFEAF8FF.toInt()
                )
            }
        }
        holder.swatch.background = gradient
        holder.itemView.setOnClickListener { onSelect(item) }
    }
}
