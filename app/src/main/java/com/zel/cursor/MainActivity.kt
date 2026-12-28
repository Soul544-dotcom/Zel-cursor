package com.zel.cursor

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private data class AppEntry(val label: String, val packageName: String)

    private var apps: List<AppEntry> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val enableSwitch = findViewById<Switch>(R.id.enableSwitch)
        enableSwitch.isChecked = Prefs.isEnabled(this)
        enableSwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setEnabled(this, checked)
        }

        apps = loadApps()
        val list = findViewById<ListView>(R.id.appList)
        list.adapter = AppAdapter()

        findViewById<Button>(R.id.openSettingsButton).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (e: Exception) {
                // Some TV builds hide this screen; nothing else we can do here.
            }
        }
    }

    private fun loadApps(): List<AppEntry> {
        val pm = packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val leanback = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        return (pm.queryIntentActivities(launcher, 0) + pm.queryIntentActivities(leanback, 0))
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.packageName != packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    private inner class AppAdapter : BaseAdapter() {
        override fun getCount(): Int = apps.size
        override fun getItem(position: Int): Any = apps[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = convertView
                ?: LayoutInflater.from(this@MainActivity).inflate(R.layout.item_app, parent, false)
            val entry = apps[position]
            val check = row.findViewById<CheckBox>(R.id.appCheck)
            val label = row.findViewById<TextView>(R.id.appLabel)

            label.text = entry.label
            // Detach listener before setting state to avoid recycled-row callbacks.
            check.setOnCheckedChangeListener(null)
            check.isChecked = Prefs.getTargets(this@MainActivity).contains(entry.packageName)
            check.setOnCheckedChangeListener { _, checked ->
                if (checked) {
                    Prefs.addTarget(this@MainActivity, entry.packageName)
                } else {
                    Prefs.removeTarget(this@MainActivity, entry.packageName)
                }
            }
            // Touch / label tap toggles the checkbox as well.
            row.setOnClickListener { check.toggle() }
            return row
        }
    }
}
