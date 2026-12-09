package com.example.phoneapp.ui.artist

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
class ArtistAnalyticsFragment : Fragment() {

    private lateinit var tvSummary: TextView
    private lateinit var btnRefresh: Button
    private lateinit var listView: ListView
    private lateinit var progressBar: ProgressBar

    private val fanItems = mutableListOf<String>()
    private lateinit var adapter: ArrayAdapter<String>

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_artist_analytics, container, false)
        tvSummary = view.findViewById(R.id.tvAnalyticsSummary)
        btnRefresh = view.findViewById(R.id.btnRefreshAnalytics)
        listView = view.findViewById(R.id.fanRosterListView)
        progressBar = view.findViewById(R.id.progressBar)

        adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, fanItems)
        listView.adapter = adapter

        btnRefresh.setOnClickListener { btn ->
            UiAnimations.animatePulseTap(btn)
            loadAnalytics()
        }
        loadAnalytics()
        UiAnimations.enhanceScreen(view)
        return view
    }

    private fun loadAnalytics() {
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.getArtistAnalytics()
                if (response.isSuccessful && response.body() != null) {
                    val data = response.body()!!
                    tvSummary.text =
                        "Subscribers: ${data.totalSubscribers}  |  Active ESP32s: ${data.activeEsp32Devices}\n" +
                        "Broadcasts Sent: ${data.broadcastsSent}  |  Avg Open Rate: ${data.averageOpenRatePercent}%"
                    fanItems.clear()
                    data.fans.forEach { fan ->
                        val bleState = if (fan.hasEsp32Connected) "ESP32 Connected" else "No ESP32"
                        fanItems.add("${fan.displayName} ($bleState)\nJoined ${fan.joinedAt}")
                    }
                    adapter.notifyDataSetChanged()
                } else {
                    tvSummary.text = "Could not load analytics"
                }
            } catch (_: Exception) {
                tvSummary.text = "Connection error — could not load analytics"
                Toast.makeText(context, "Failed to load analytics", Toast.LENGTH_SHORT).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }
}
