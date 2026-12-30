package com.tyranor.runtime.wolf

import android.app.AlertDialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

internal class PadSettings(private val context: Context) {
    private val prefs = context.getSharedPreferences("virtual-pad", Context.MODE_PRIVATE)
    var size = prefs.getInt("size", 100)
        private set
    var position = prefs.getInt("position", 60)
        private set
    var vibration = prefs.getBoolean("vibration", true)
        private set

    fun dialog(onChange: () -> Unit): AlertDialog {
        val margin = (20f * context.resources.displayMetrics.density).toInt()
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(margin, margin / 2, margin, 0)
        }
        fun slider(title: Int, low: Int, high: Int, value: Int, change: (Int) -> Unit): SeekBar {
            val label = TextView(context).apply {
                textSize = 15f
                setPadding(0, margin / 3, 0, 0)
                content.addView(this)
            }
            return SeekBar(context).apply {
                min = low
                max = high
                minimumHeight = (margin * 2.4f).toInt()
                progress = value
                label.text = context.getString(title, value)
                contentDescription = label.text
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                    override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) {
                        label.text = context.getString(title, value)
                        bar.contentDescription = label.text
                        change(value)
                        onChange()
                    }
                })
                content.addView(this)
            }
        }
        val zoom = slider(R.string.pad_size, 75, 115, size) { size = it }
        val vertical = slider(R.string.pad_position, 0, 100, position) { position = it }
        val haptics = CheckBox(context).apply {
            setText(R.string.pad_vibration)
            isChecked = vibration
            setOnCheckedChangeListener { _, enabled -> vibration = enabled }
            content.addView(this)
        }
        val dialog = AlertDialog.Builder(context)
            .setTitle(R.string.pad_settings)
            .setView(ScrollView(context).apply { addView(content) })
            .setNeutralButton(R.string.pad_reset, null)
            .setPositiveButton(android.R.string.ok, null)
            .create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(GradientDrawable().apply {
                setColor(0xff192c39.toInt())
                cornerRadius = margin.toFloat()
            })
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                zoom.progress = 100
                vertical.progress = 60
                haptics.isChecked = true
            }
        }
        return dialog
    }

    fun save() {
        prefs.edit().putInt("size", size).putInt("position", position)
            .putBoolean("vibration", vibration).apply()
    }
}
