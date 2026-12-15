package com.example.phoneapp.ui.artist

import android.annotation.SuppressLint
import android.app.Activity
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
import android.widget.EditText
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.CreateInviteCodeRequest
import com.example.phoneapp.api.InviteCodeResponse
import com.example.phoneapp.ui.UiAnimations
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@SuppressLint("SetTextI18n")
class InviteCodesFragment : Fragment() {

    private lateinit var etGroupName: EditText
    private lateinit var etGroupDescription: EditText
    private lateinit var etMaxUses: EditText
    private lateinit var btnGenerate: Button
    private lateinit var listView: ListView
    private lateinit var tvEmpty: TextView
    private lateinit var progressBar: ProgressBar

    private val codes = mutableListOf<InviteCodeResponse>()
    private lateinit var adapter: InviteGroupAdapter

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
            Activity.RESULT_OK -> if (view != null) loadInviteCodes()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_invite_codes, container, false)
        etGroupName = view.findViewById(R.id.etGroupName)
        etGroupDescription = view.findViewById(R.id.etGroupDescription)
        etMaxUses = view.findViewById(R.id.etMaxUses)
        btnGenerate = view.findViewById(R.id.btnGenerateInvite)
        listView = view.findViewById(R.id.inviteCodesListView)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        progressBar = view.findViewById(R.id.progressBar)

        adapter = InviteGroupAdapter()
        listView.adapter = adapter

        listView.setOnItemClickListener { _, _, pos, _ ->
            val group = codes.getOrNull(pos) ?: return@setOnItemClickListener
            val intent = Intent(requireContext(), InviteGroupDetailActivity::class.java).apply {
                putExtra(InviteGroupDetailActivity.EXTRA_INVITE_CODE, group.code)
            }
            groupDetailLauncher.launch(intent)
        }

        btnGenerate.setOnClickListener { btn ->
            UiAnimations.animatePulseTap(btn)
            generateInviteCode()
        }
        loadInviteCodes()
        UiAnimations.enhanceScreen(view)
        return view
    }

    private fun loadInviteCodes() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.getInviteCodes()
                if (response.isSuccessful) {
                    updateList(response.body() ?: emptyList())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                context?.let { Toast.makeText(it, "Failed to load invite groups", Toast.LENGTH_SHORT).show() }
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun generateInviteCode() {
        val groupName = etGroupName.text.toString().trim().ifEmpty { null }
        val description = etGroupDescription.text.toString().trim().ifEmpty { null }
        val maxUses = etMaxUses.text.toString().trim().toIntOrNull()?.coerceAtLeast(1) ?: 50
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                btnGenerate.isEnabled = false
                val response = ApiClient.instance.createInviteCode(
                    CreateInviteCodeRequest(
                        maxUses = maxUses,
                        groupName = groupName,
                        description = description,
                    ),
                )
                if (response.isSuccessful && response.body() != null) {
                    val created = response.body()!!
                    codes.add(0, created)
                    etGroupName.setText("")
                    etGroupDescription.setText("")
                    etMaxUses.setText("")
                    refreshDisplay()
                    val label = created.groupName ?: created.code
                    context?.let {
                        Toast.makeText(it, "Created group \"$label\" (${created.code})", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    context?.let { Toast.makeText(it, "Failed to create invite group", Toast.LENGTH_SHORT).show() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                context?.let { Toast.makeText(it, "Connection error", Toast.LENGTH_SHORT).show() }
            } finally {
                progressBar.visibility = View.GONE
                btnGenerate.isEnabled = true
            }
        }
    }

    private fun updateList(items: List<InviteCodeResponse>) {
        codes.clear()
        codes.addAll(items)
        refreshDisplay()
    }

    private fun refreshDisplay() {
        adapter.notifyDataSetChanged()
        tvEmpty.visibility = if (codes.isEmpty()) View.VISIBLE else View.GONE
    }

    inner class InviteGroupAdapter : BaseAdapter() {
        override fun getCount(): Int = codes.size
        override fun getItem(position: Int): InviteCodeResponse = codes[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(requireContext())
                .inflate(R.layout.item_invite_group, parent, false)

            val group = codes[position]
            val tvName = view.findViewById<TextView>(R.id.tvInviteGroupName)
            val tvStatus = view.findViewById<TextView>(R.id.tvInviteStatus)
            val tvDesc = view.findViewById<TextView>(R.id.tvInviteDescription)
            val tvCode = view.findViewById<TextView>(R.id.tvInviteCode)
            val btnCopy = view.findViewById<Button>(R.id.btnCopyInviteCode)
            val tvMetrics = view.findViewById<TextView>(R.id.tvInviteMetrics)
            val tvFooter = view.findViewById<TextView>(R.id.tvInviteFooter)

            tvName.text = group.groupName ?: group.code
            tvCode.text = group.code
            tvDesc.text = group.description ?: "Tap to view members and group activity"

            if (group.active) {
                tvStatus.text = "Active"
                tvStatus.setBackgroundResource(R.drawable.bg_badge_success)
                tvStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.success_green))
            } else {
                tvStatus.text = "Paused"
                tvStatus.setBackgroundResource(R.drawable.bg_badge_error)
                tvStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.error_red))
            }

            tvMetrics.text =
                "Members: ${group.uses}/${group.maxUses}  •  ESP32s: ${group.activeEsp32Count}  •  Broadcasts: ${group.broadcastsSent}"
            tvFooter.text = "Expires ${group.expiresAt}   •   View members & details →"

            btnCopy.setOnClickListener {
                UiAnimations.animatePulseTap(it)
                val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Invite Code", group.code))
                context?.let { ctx ->
                    Toast.makeText(ctx, "Copied invite code: ${group.code}", Toast.LENGTH_SHORT).show()
                }
            }

            return view
        }
    }
}
