package com.example.phoneapp.ui.admin

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.ui.UiAnimations
import kotlinx.coroutines.launch

@SuppressLint("SetTextI18n")
class BleTelemetryFragment : Fragment() {

    private lateinit var tvSummary: TextView
    private lateinit var btnRefresh: Button
    private lateinit var listView: ListView
    private lateinit var progressBar: ProgressBar

    private val eventItems = mutableListOf<String>()
    private lateinit var adapter: ArrayAdapter<String>

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_ble_telemetry, container, false)
        tvSummary = view.findViewById(R.id.tvTelemetrySummary)
        btnRefresh = view.findViewById(R.id.btnRefreshTelemetry)
        listView = view.findViewById(R.id.telemetryEventsListView)
        progressBar = view.findViewById(R.id.progressBar)

        adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, eventItems)
        listView.adapter = adapter

        btnRefresh.setOnClickListener { btn ->
            UiAnimations.animatePulseTap(btn)
            loadTelemetry()
        }
        loadTelemetry()
        UiAnimations.enhanceScreen(view)
        return view
    }

    private fun loadTelemetry() {
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.getBleTelemetry()
                if (response.isSuccessful && response.body() != null) {
                    val data = response.body()!!
                    tvSummary.text =
                        "Active Nodes: ${data.activeNodes}  |  Blinking: ${data.blinkingNodes}  |  Solid On: ${data.solidOnNodes}\n" +
                        "Disconnects (24h): ${data.disconnectsLast24h}  |  Write Retries (24h): ${data.writeRetriesLast24h}"
                    eventItems.clear()
                    data.recentEvents.forEach { ev ->
                        eventItems.add("${ev.eventType} — ${ev.macAddress}\n${ev.timestamp}")
                    }
                    adapter.notifyDataSetChanged()
                } else {
                    tvSummary.text = "Could not load BLE telemetry"
                }
            } catch (_: Exception) {
                tvSummary.text = "Connection error — could not load telemetry"
                Toast.makeText(context, "Failed to load BLE telemetry", Toast.LENGTH_SHORT).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }
}
