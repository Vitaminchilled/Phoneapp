package com.example.phoneapp.ui.artist

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.InviteGroupDetailResponse
import com.example.phoneapp.api.InviteGroupMember
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.api.UpdateInviteCodeStatusRequest
import com.example.phoneapp.ui.UiAnimations
import com.example.phoneapp.ui.charts.BlinkMonthlyBarChartView
import com.example.phoneapp.ui.charts.expandListViewHeight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@SuppressLint("SetTextI18n")
class InviteGroupDetailActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_INVITE_CODE = "extra_invite_code"
        const val EXTRA_TARGET_INVITE_CODE = "extra_target_invite_code"
        const val RESULT_BROADCAST_GROUP = RESULT_FIRST_USER + 1
    }

    private lateinit var tvHeaderSubtitle: TextView
    private lateinit var tvGroupName: TextView
    private lateinit var tvGroupStatus: TextView
    private lateinit var tvGroupCode: TextView
    private lateinit var tvGroupExpiry: TextView
    private lateinit var tvGroupDescription: TextView
    private lateinit var tvGroupKpiSummary: TextView
    private lateinit var tvMembersSectionTitle: TextView
    private lateinit var tvMembersEmpty: TextView
    private lateinit var btnCopyCode: Button
    private lateinit var btnToggleActive: Button
    private lateinit var btnBroadcastToGroup: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var monthlyChart: BlinkMonthlyBarChartView
    private lateinit var membersListView: ListView

    private val members = mutableListOf<InviteGroupMember>()
    private lateinit var memberAdapter: GroupMemberAdapter
    private var currentDetail: InviteGroupDetailResponse? = null
    private var inviteCode: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_invite_group_detail)

        val mainLayout = findViewById<View>(R.id.mainInviteGroupDetailLayout)
        if (mainLayout != null) {
            val initialLeft = mainLayout.paddingLeft
            val initialTop = mainLayout.paddingTop
            val initialRight = mainLayout.paddingRight
            val initialBottom = mainLayout.paddingBottom
            ViewCompat.setOnApplyWindowInsetsListener(mainLayout) { v, insets ->
                val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                v.setPadding(
                    initialLeft + systemBars.left,
                    initialTop + systemBars.top,
                    initialRight + systemBars.right,
                    initialBottom + systemBars.bottom,
                )
                insets
            }
        }

        TokenManager.init(this)
        inviteCode = intent.getStringExtra(EXTRA_INVITE_CODE).orEmpty().trim()
        if (inviteCode.isEmpty()) {
            finish()
            return
        }

        tvHeaderSubtitle = findViewById(R.id.tvHeaderSubtitle)
        tvGroupName = findViewById(R.id.tvGroupName)
        tvGroupStatus = findViewById(R.id.tvGroupStatus)
        tvGroupCode = findViewById(R.id.tvGroupCode)
        tvGroupExpiry = findViewById(R.id.tvGroupExpiry)
        tvGroupDescription = findViewById(R.id.tvGroupDescription)
        tvGroupKpiSummary = findViewById(R.id.tvGroupKpiSummary)
        tvMembersSectionTitle = findViewById(R.id.tvMembersSectionTitle)
        tvMembersEmpty = findViewById(R.id.tvMembersEmpty)
        btnCopyCode = findViewById(R.id.btnCopyGroupCode)
        btnToggleActive = findViewById(R.id.btnToggleGroupActive)
        btnBroadcastToGroup = findViewById(R.id.btnBroadcastToGroup)
        progressBar = findViewById(R.id.progressBar)
        monthlyChart = findViewById(R.id.groupMonthlyChart)
        membersListView = findViewById(R.id.groupMembersListView)

        val btnBack = findViewById<Button>(R.id.btnBack)
        UiAnimations.attachButtonBounce(btnBack)
        btnBack.setOnClickListener { finish() }

        memberAdapter = GroupMemberAdapter()
        membersListView.adapter = memberAdapter

        tvGroupCode.text = inviteCode
        tvHeaderSubtitle.text = "Code $inviteCode"
        tvGroupStatus.visibility = View.GONE
        btnToggleActive.isEnabled = false
        btnBroadcastToGroup.isEnabled = false

        btnCopyCode.setOnClickListener {
            UiAnimations.animatePulseTap(it)
            val codeToCopy = currentDetail?.code ?: inviteCode
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Invite Code", codeToCopy))
            Toast.makeText(this, "Copied invite code: $codeToCopy", Toast.LENGTH_SHORT).show()
        }

        btnToggleActive.setOnClickListener {
            UiAnimations.animatePulseTap(it)
            toggleGroupStatus()
        }

        btnBroadcastToGroup.setOnClickListener {
            UiAnimations.animatePulseTap(it)
            val targetCode = currentDetail?.code ?: return@setOnClickListener
            val resultIntent = Intent().putExtra(EXTRA_TARGET_INVITE_CODE, targetCode)
            setResult(RESULT_BROADCAST_GROUP, resultIntent)
            finish()
        }

        loadGroupDetail()
    }

    private fun loadGroupDetail() {
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.getInviteGroupDetail(inviteCode)
                if (response.isSuccessful && response.body() != null) {
                    bindDetail(response.body()!!)
                } else {
                    currentDetail = null
                    tvGroupName.text = "Group unavailable"
                    tvGroupStatus.visibility = View.GONE
                    btnToggleActive.isEnabled = false
                    btnBroadcastToGroup.isEnabled = false
                    tvGroupKpiSummary.text = "Could not load details for $inviteCode"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                currentDetail = null
                tvGroupName.text = "Failed to load group"
                tvGroupStatus.visibility = View.GONE
                btnToggleActive.isEnabled = false
                btnBroadcastToGroup.isEnabled = false
                tvGroupKpiSummary.text = "Connection error — could not load group details"
                Toast.makeText(this@InviteGroupDetailActivity, "Failed to load group details", Toast.LENGTH_SHORT).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun toggleGroupStatus() {
        val detail = currentDetail ?: return
        val desiredActive = !detail.active
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                btnToggleActive.isEnabled = false
                val response = ApiClient.instance.updateInviteCodeStatus(
                    detail.code,
                    UpdateInviteCodeStatusRequest(active = desiredActive),
                )
                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    val updated = detail.copy(
                        code = body.code,
                        groupName = body.groupName ?: detail.groupName,
                        description = body.description ?: detail.description,
                        uses = body.uses,
                        maxUses = body.maxUses,
                        expiresAt = body.expiresAt,
                        active = body.active,
                        activeEsp32Count = body.activeEsp32Count,
                        broadcastsSent = body.broadcastsSent,
                    )
                    bindDetail(updated)
                    setResult(RESULT_OK)
                    val label = if (updated.active) "activated" else "paused"
                    Toast.makeText(this@InviteGroupDetailActivity, "${updated.code} $label", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@InviteGroupDetailActivity, "Could not update status", Toast.LENGTH_SHORT).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(this@InviteGroupDetailActivity, "Connection error", Toast.LENGTH_SHORT).show()
            } finally {
                progressBar.visibility = View.GONE
                btnToggleActive.isEnabled = currentDetail != null
            }
        }
    }

    private fun bindDetail(detail: InviteGroupDetailResponse) {
        currentDetail = detail
        tvGroupName.text = detail.groupName
        tvGroupCode.text = detail.code
        tvGroupExpiry.text = "Expires ${detail.expiresAt}"
        tvGroupDescription.text = detail.description
        tvHeaderSubtitle.text = "${detail.groupName} • ${detail.code}"
        tvGroupStatus.visibility = View.VISIBLE
        btnToggleActive.isEnabled = true
        btnBroadcastToGroup.isEnabled = true

        if (detail.active) {
            tvGroupStatus.text = "Active"
            tvGroupStatus.setBackgroundResource(R.drawable.bg_badge_success)
            tvGroupStatus.setTextColor(ContextCompat.getColor(this, R.color.success_green))
            btnToggleActive.text = "Pause Code"
        } else {
            tvGroupStatus.text = "Paused"
            tvGroupStatus.setBackgroundResource(R.drawable.bg_badge_error)
            tvGroupStatus.setTextColor(ContextCompat.getColor(this, R.color.error_red))
            btnToggleActive.text = "Resume Code"
        }

        tvGroupKpiSummary.text =
            "Members: ${detail.uses} / ${detail.maxUses} seats   |   Active ESP32s: ${detail.activeEsp32Count}\n" +
            "Broadcasts Sent: ${detail.broadcastsSent}   |   Avg Open Rate: ${detail.averageOpenRatePercent}%"

        monthlyChart.setData(detail.monthlyActivity.orEmpty(), barLabel = "Group Broadcasts", lineLabel = "Alert Opens")

        members.clear()
        members.addAll(detail.members.orEmpty())
        memberAdapter.notifyDataSetChanged()
        tvMembersSectionTitle.text = "Members in This Group (${members.size})"
        tvMembersEmpty.visibility = if (members.isEmpty()) View.VISIBLE else View.GONE
        membersListView.visibility = if (members.isEmpty()) View.GONE else View.VISIBLE
        if (members.isNotEmpty()) {
            expandListViewHeight(membersListView)
        }
    }

    inner class GroupMemberAdapter : BaseAdapter() {
        override fun getCount(): Int = members.size
        override fun getItem(position: Int): InviteGroupMember = members[position]
        override fun getItemId(position: Int): Long = members[position].fanId.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(this@InviteGroupDetailActivity)
                .inflate(R.layout.item_group_member, parent, false)

            val member = members[position]
            val tvName = view.findViewById<TextView>(R.id.tvMemberName)
            val tvBleStatus = view.findViewById<TextView>(R.id.tvMemberBleStatus)
            val tvEmail = view.findViewById<TextView>(R.id.tvMemberEmail)
            val tvDevice = view.findViewById<TextView>(R.id.tvMemberDevice)
            val tvStats = view.findViewById<TextView>(R.id.tvMemberStats)

            tvName.text = member.displayName
            tvEmail.text = member.email

            if (member.hasEsp32Connected) {
                tvBleStatus.text = "ESP32 Connected"
                tvBleStatus.setBackgroundResource(R.drawable.bg_badge_success)
                tvBleStatus.setTextColor(ContextCompat.getColor(this@InviteGroupDetailActivity, R.color.success_green))
                val name = member.esp32Name ?: "ESP32 Blink Node"
                val mac = member.esp32MacAddress ?: "Paired"
                tvDevice.text = "Hardware: $name ($mac)"
            } else {
                tvBleStatus.text = "No ESP32"
                tvBleStatus.setBackgroundResource(R.drawable.bg_badge_neutral)
                tvBleStatus.setTextColor(ContextCompat.getColor(this@InviteGroupDetailActivity, R.color.text_secondary))
                tvDevice.text = "Hardware: App-only alerts (no ESP32 paired)"
            }

            val openPct = if (member.alertsReceived > 0) {
                ((member.alertsOpened * 100) / member.alertsReceived).coerceIn(0, 100)
            } else {
                0
            }
            val activePart = member.lastActiveAt?.takeIf { it.isNotBlank() }?.let { " • Active $it" } ?: ""
            tvStats.text = "Alerts opened: ${member.alertsOpened}/${member.alertsReceived} ($openPct%) • Joined ${member.joinedAt}$activePart"

            return view
        }
    }
}
