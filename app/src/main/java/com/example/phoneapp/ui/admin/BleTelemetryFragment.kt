package com.example.phoneapp.ui.admin

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.AdminPlatformAnalytics
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.ui.UiAnimations
import com.example.phoneapp.ui.charts.BlinkGroupBreakdownChartView
import com.example.phoneapp.ui.charts.BlinkMonthlyBarChartView
import com.example.phoneapp.ui.charts.expandListViewHeight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@SuppressLint("SetTextI18n")
class BleTelemetryFragment : Fragment() {

    companion object {
        private const val STATE_SELECTED_ARTIST_ID = "state_selected_artist_id"
    }

    private lateinit var tvSummary: TextView
    private lateinit var btnRefresh: Button
    private lateinit var listView: ListView
    private lateinit var progressBar: ProgressBar
    private lateinit var analyticsContainer: View
    private lateinit var spinnerArtistFilter: Spinner
    private lateinit var tvAdminAnalyticsSummary: TextView
    private lateinit var tvAdminMonthlyTitle: TextView
    private lateinit var tvAdminMonthlySubtitle: TextView
    private lateinit var tvAdminBreakdownTitle: TextView
    private lateinit var tvAdminBreakdownSubtitle: TextView
    private lateinit var adminMonthlyChart: BlinkMonthlyBarChartView
    private lateinit var adminBreakdownChart: BlinkGroupBreakdownChartView

    private val eventItems = mutableListOf<String>()
    private lateinit var adapter: ArrayAdapter<String>

    private val filterLabels = mutableListOf<String>()
    private lateinit var filterAdapter: ArrayAdapter<String>
    private var currentAnalytics: AdminPlatformAnalytics? = null
    private var selectedArtistId: Int? = null
    private var loadJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        if (savedInstanceState != null && savedInstanceState.containsKey(STATE_SELECTED_ARTIST_ID)) {
            selectedArtistId = savedInstanceState.getInt(STATE_SELECTED_ARTIST_ID)
        }
        val view = inflater.inflate(R.layout.fragment_ble_telemetry, container, false)
        tvSummary = view.findViewById(R.id.tvTelemetrySummary)
        btnRefresh = view.findViewById(R.id.btnRefreshTelemetry)
        listView = view.findViewById(R.id.telemetryEventsListView)
        progressBar = view.findViewById(R.id.progressBar)
        analyticsContainer = view.findViewById(R.id.adminAnalyticsContainer)
        spinnerArtistFilter = view.findViewById(R.id.spinnerAdminArtistFilter)
        tvAdminAnalyticsSummary = view.findViewById(R.id.tvAdminAnalyticsSummary)
        tvAdminMonthlyTitle = view.findViewById(R.id.tvAdminMonthlyTitle)
        tvAdminMonthlySubtitle = view.findViewById(R.id.tvAdminMonthlySubtitle)
        tvAdminBreakdownTitle = view.findViewById(R.id.tvAdminBreakdownTitle)
        tvAdminBreakdownSubtitle = view.findViewById(R.id.tvAdminBreakdownSubtitle)
        adminMonthlyChart = view.findViewById(R.id.adminMonthlyChart)
        adminBreakdownChart = view.findViewById(R.id.adminBreakdownChart)

        adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, eventItems)
        listView.adapter = adapter

        filterAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            filterLabels,
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        spinnerArtistFilter.adapter = filterAdapter
        spinnerArtistFilter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
                renderSelectedScope(position)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {
                renderSelectedScope(0)
            }
        }

        adminBreakdownChart.onRowClick = { entry ->
            val analytics = currentAnalytics
            if (analytics != null && spinnerArtistFilter.selectedItemPosition == 0) {
                val artistIdx = analytics.approvedArtists.orEmpty().indexOfFirst { it.artistId.toString() == entry.id }
                if (artistIdx >= 0) {
                    spinnerArtistFilter.setSelection(artistIdx + 1)
                }
            }
        }

        btnRefresh.setOnClickListener { btn ->
            UiAnimations.animatePulseTap(btn)
            loadTelemetry()
        }
        loadTelemetry()
        UiAnimations.enhanceScreen(view)
        return view
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        selectedArtistId?.let { outState.putInt(STATE_SELECTED_ARTIST_ID, it) }
    }

    private fun loadTelemetry() {
        loadJob?.cancel()
        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.getBleTelemetry()
                if (response.isSuccessful && response.body() != null) {
                    val data = response.body()!!
                    tvSummary.text =
                        "Active Nodes: ${data.activeNodes}  |  Blinking: ${data.blinkingNodes}  |  Solid On: ${data.solidOnNodes}\n" +
                        "Disconnects (24h): ${data.disconnectsLast24h}  |  Write Retries (24h): ${data.writeRetriesLast24h}"
                    eventItems.clear()
                    data.recentEvents.orEmpty().forEach { ev ->
                        eventItems.add("${ev.eventType} — ${ev.macAddress}\n${ev.timestamp}")
                    }
                    adapter.notifyDataSetChanged()
                    expandListViewHeight(listView)

                    var analytics = data.platformAnalytics
                    if (analytics == null) {
                        try {
                            val analyticsResponse = ApiClient.instance.getAdminAnalytics()
                            if (analyticsResponse.isSuccessful) {
                                analytics = analyticsResponse.body()
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // Keep telemetry visible even if standalone admin analytics fails
                        }
                    }
                    bindPlatformAnalytics(analytics)
                } else {
                    tvSummary.text = "Could not load BLE telemetry"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                tvSummary.text = "Connection error — could not load telemetry"
                context?.let { Toast.makeText(it, "Failed to load BLE telemetry", Toast.LENGTH_SHORT).show() }
            } finally {
                if (coroutineContext[Job] === loadJob) {
                    progressBar.visibility = View.GONE
                }
            }
        }
    }

    private fun bindPlatformAnalytics(analytics: AdminPlatformAnalytics?) {
        currentAnalytics = analytics
        if (analytics == null) {
            selectedArtistId = null
            analyticsContainer.visibility = View.GONE
            return
        }
        analyticsContainer.visibility = View.VISIBLE
        val approvedArtists = analytics.approvedArtists.orEmpty()
        val targetArtistId = selectedArtistId

        filterLabels.clear()
        filterLabels.add("Global Platform (${analytics.totalApprovedArtists} Approved Artists)")
        approvedArtists.forEach { artist ->
            filterLabels.add("${artist.stageName} (${artist.totalSubscribers} fans)")
        }
        filterAdapter.notifyDataSetChanged()

        val restoredIndex = if (targetArtistId != null) {
            val matchedIndex = approvedArtists.indexOfFirst { it.artistId == targetArtistId }
            if (matchedIndex >= 0) matchedIndex + 1 else 0
        } else {
            0
        }
        spinnerArtistFilter.setSelection(restoredIndex)
        renderSelectedScope(restoredIndex)
    }

    private fun renderSelectedScope(position: Int) {
        val analytics = currentAnalytics ?: return
        val approvedArtists = analytics.approvedArtists.orEmpty()
        if (position <= 0 || position - 1 !in approvedArtists.indices) {
            // Global Platform View
            selectedArtistId = null
            tvAdminAnalyticsSummary.text =
                "Approved Artists: ${analytics.totalApprovedArtists}  |  Total Fans: ${analytics.totalFans}\n" +
                "Total Broadcasts: ${analytics.totalBroadcasts}  |  Fleet ESP32s: ${analytics.totalActiveEsp32s}  |  Avg Open: ${analytics.globalOpenRatePercent}%"

            tvAdminMonthlyTitle.text = "Global Month-by-Month Activity"
            tvAdminMonthlySubtitle.text = "Platform broadcasts & alert opens across all approved artists"
            adminMonthlyChart.setData(
                analytics.globalMonthlyActivity.orEmpty(),
                barLabel = "Global Broadcasts",
                lineLabel = "Global Opens",
            )

            tvAdminBreakdownTitle.text = "Approved Artists Reach & Activity"
            tvAdminBreakdownSubtitle.text = "Tap any approved artist to inspect their individual graphs & groups"
            adminBreakdownChart.setEntries(
                approvedArtists.map { artist ->
                    BlinkGroupBreakdownChartView.BarEntry(
                        id = artist.artistId.toString(),
                        title = artist.stageName,
                        subtitle = "${artist.activeEsp32Devices} ESP32s • ${artist.broadcastsSent} broadcasts • ${artist.inviteGroupCount} groups • ${artist.averageOpenRatePercent}% open",
                        value = artist.totalSubscribers,
                        badgeText = "${artist.totalSubscribers} fans",
                    )
                },
            )
        } else {
            // Specific Approved Artist View
            val artist = approvedArtists[position - 1]
            selectedArtistId = artist.artistId
            tvAdminAnalyticsSummary.text =
                "Artist: ${artist.stageName} (${artist.email})\n" +
                "Subscribers: ${artist.totalSubscribers}  |  ESP32s: ${artist.activeEsp32Devices}  |  Groups: ${artist.inviteGroupCount}\n" +
                "Broadcasts Sent: ${artist.broadcastsSent}  |  Avg Open Rate: ${artist.averageOpenRatePercent}%"

            tvAdminMonthlyTitle.text = "${artist.stageName} — Monthly Activity"
            tvAdminMonthlySubtitle.text = "Broadcasts & alert opens for ${artist.stageName}"
            adminMonthlyChart.setData(
                artist.monthlyActivity.orEmpty(),
                barLabel = "Broadcasts",
                lineLabel = "Opens",
            )

            tvAdminBreakdownTitle.text = "${artist.stageName} — Invite Group Breakdown"
            tvAdminBreakdownSubtitle.text = "Members, connected ESP32s, and open rate per invite code group"
            adminBreakdownChart.setEntries(
                artist.groupActivity.orEmpty().map { grp ->
                    BlinkGroupBreakdownChartView.BarEntry(
                        id = grp.code,
                        title = "${grp.groupName} (${grp.code})",
                        subtitle = "${grp.activeEsp32Count} ESP32s • ${grp.broadcastsSent} broadcasts • ${grp.openRatePercent}% open",
                        value = grp.memberCount,
                        badgeText = "${grp.memberCount} fans",
                    )
                },
            )
        }
    }
}
