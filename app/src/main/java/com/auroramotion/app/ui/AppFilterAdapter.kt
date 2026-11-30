package com.auroramotion.app.ui

import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.auroramotion.app.R
import com.auroramotion.app.model.AppNotificationRule
import com.auroramotion.app.model.ColorPresets
import com.google.android.material.materialswitch.MaterialSwitch

data class LaunchableAppItem(
    val packageName: String,
    val label: String,
    val icon: Drawable?
)

class AppFilterAdapter(
    private val items: List<LaunchableAppItem>,
    private var rules: Map<String, AppNotificationRule>,
    private val onRuleChanged: (packageName: String, rule: AppNotificationRule?) -> Unit
) : RecyclerView.Adapter<AppFilterAdapter.Holder>() {

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.ivAppIcon)
        val label: TextView = view.findViewById(R.id.tvAppLabel)
        val pkg: TextView = view.findViewById(R.id.tvAppPkg)
        val presetBtn: TextView = view.findViewById(R.id.btnAppPreset)
        val toggle: MaterialSwitch = view.findViewById(R.id.switchAppAllow)
    }

    fun updateRules(newRules: Map<String, AppNotificationRule>) {
        rules = newRules
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app_filter, parent, false)
        return Holder(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val app = items[position]
        val rule = rules[app.packageName]
        val isEnabled = rule?.enabled == true

        holder.icon.setImageDrawable(app.icon)
        holder.label.text = app.label
        holder.pkg.text = app.packageName

        val presetName = rule?.presetId?.let { id -> ColorPresets.findById(id)?.name } ?: "ตามสีหลัก"
        holder.presetBtn.text = presetName
        holder.presetBtn.alpha = if (isEnabled) 1f else 0.45f

        holder.toggle.setOnCheckedChangeListener(null)
        holder.toggle.isChecked = isEnabled
        holder.toggle.setOnCheckedChangeListener { _, checked ->
            if (checked) {
                val next = (rule ?: AppNotificationRule(app.packageName)).copy(enabled = true)
                onRuleChanged(app.packageName, next)
            } else {
                onRuleChanged(app.packageName, null)
            }
        }

        holder.presetBtn.setOnClickListener {
            if (!isEnabled) return@setOnClickListener
            val allIds = listOf<String?>(null) + ColorPresets.all.map { it.id }
            val currentIdx = allIds.indexOf(rule?.presetId).coerceAtLeast(0)
            val nextPresetId = allIds[(currentIdx + 1) % allIds.size]
            val next = (rule ?: AppNotificationRule(app.packageName)).copy(
                enabled = true,
                presetId = nextPresetId
            )
            onRuleChanged(app.packageName, next)
        }
    }
}
