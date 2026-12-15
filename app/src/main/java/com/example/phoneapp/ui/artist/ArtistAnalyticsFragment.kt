package com.example.phoneapp.ui.artist

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.ui.UiAnimations
import com.example.phoneapp.ui.charts.BlinkGroupBreakdownChartView
import com.example.phoneapp.ui.charts.BlinkMonthlyBarChartView
import com.example.phoneapp.ui.charts.expandListViewHeight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@SuppressLint("SetTextI18n")
class ArtistAnalyticsFragment : Fragment() {

    private lateinit var tvSummary: TextView
    private lateinit var btnRefresh: Button
    private lateinit var listView: ListView
    private lateinit var progressBar: ProgressBar
    private lateinit var monthlyChart: BlinkMonthlyBarChartView
    private lateinit var groupChart: BlinkGroupBreakdownChartView

    private val fanItems = mutableListOf<String>()
    private lateinit var adapter: ArrayAdapter<String>
    private var loadJob: Job? = null

    private val groupDetailLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        when (result.resultCode) {
            InviteGroupDetailActivity.RESULT_BROADCAST_GROUP -> {
                val targetCode = result.data?.getStringExtra(InviteGroupDetailActivity.EXTRA_TARGET_INVITE_CODE)
                if (!targetCode.isNullOrBlank()) {
                    (activity as? ArtistDashboardActivity)?.openBroadcastForGroup(targetCode)
                }
            }
            Activity.RESULT_OK -> if (view != null) loadAnalytics()
        }
    }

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
        monthlyChart = view.findViewById(R.id.artistMonthlyChart)
        groupChart = view.findViewById(R.id.artistGroupChart)

        adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, fanItems)
        listView.adapter = adapter

        groupChart.onRowClick = { entry ->
            val intent = Intent(requireContext(), InviteGroupDetailActivity::class.java).apply {
                putExtra(InviteGroupDetailActivity.EXTRA_INVITE_CODE, entry.id)
            }
            groupDetailLauncher.launch(intent)
        }

        btnRefresh.setOnClickListener { btn ->
            UiAnimations.animatePulseTap(btn)
            loadAnalytics()
        }
        loadAnalytics()
        UiAnimations.enhanceScreen(view)
        return view
    }

    private fun loadAnalytics() {
        loadJob?.cancel()
        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.getArtistAnalytics()
                if (response.isSuccessful && response.body() != null) {
                    val data = response.body()!!
                    tvSummary.text =
                        "Subscribers: ${data.totalSubscribers}  |  Active ESP32s: ${data.activeEsp32Devices}\n" +
                        "Broadcasts Sent: ${data.broadcastsSent}  |  Avg Open Rate: ${data.averageOpenRatePercent}%"

                    monthlyChart.setData(data.monthlyActivity.orEmpty(), barLabel = "Broadcasts", lineLabel = "Alert Opens")
                    groupChart.setEntries(
                        data.groupActivity.orEmpty().map { grp ->
                            BlinkGroupBreakdownChartView.BarEntry(
                                id = grp.code,
                                title = "${grp.groupName} (${grp.code})",
                                subtitle = "${grp.activeEsp32Count} ESP32s • ${grp.broadcastsSent} broadcasts • ${grp.openRatePercent}% open",
                                value = grp.memberCount,
                                badgeText = "${grp.memberCount} fans",
                            )
                        },
                    )

                    fanItems.clear()
                    data.fans.orEmpty().forEach { fan ->
                        val bleState = if (fan.hasEsp32Connected) "ESP32 Connected" else "No ESP32"
                        val groupName = fan.groupName?.takeIf { it.isNotBlank() }
                        val inviteCode = fan.inviteCode?.takeIf { it.isNotBlank() }
                        val groupTag = when {
                            groupName != null && inviteCode != null -> " • $groupName ($inviteCode)"
                            groupName != null -> " • $groupName"
                            inviteCode != null -> " • $inviteCode"
                            else -> ""
                        }
                        fanItems.add("${fan.displayName} ($bleState)\nJoined ${fan.joinedAt}$groupTag")
                    }
                    adapter.notifyDataSetChanged()
                    expandListViewHeight(listView)
                } else {
                    tvSummary.text = "Could not load analytics"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                tvSummary.text = "Connection error — could not load analytics"
                context?.let { Toast.makeText(it, "Failed to load analytics", Toast.LENGTH_SHORT).show() }
            } finally {
                if (coroutineContext[Job] === loadJob) {
                    progressBar.visibility = View.GONE
                }
            }
        }
    }
}
