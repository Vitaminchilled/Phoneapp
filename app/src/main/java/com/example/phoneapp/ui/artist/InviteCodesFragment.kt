package com.example.phoneapp.ui.artist

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.CreateInviteCodeRequest
import com.example.phoneapp.api.InviteCodeResponse
import com.example.phoneapp.ui.UiAnimations
import kotlinx.coroutines.launch

class InviteCodesFragment : Fragment() {

    private lateinit var etMaxUses: EditText
    private lateinit var btnGenerate: Button
    private lateinit var listView: ListView
    private lateinit var tvEmpty: TextView
    private lateinit var progressBar: ProgressBar

    private val codes = mutableListOf<InviteCodeResponse>()
    private val displayItems = mutableListOf<String>()
    private lateinit var adapter: ArrayAdapter<String>

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_invite_codes, container, false)
        etMaxUses = view.findViewById(R.id.etMaxUses)
        btnGenerate = view.findViewById(R.id.btnGenerateInvite)
        listView = view.findViewById(R.id.inviteCodesListView)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        progressBar = view.findViewById(R.id.progressBar)

        adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, displayItems)
        listView.adapter = adapter

        listView.setOnItemClickListener { _, _, pos, _ ->
            val code = codes.getOrNull(pos)?.code ?: return@setOnItemClickListener
            val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Invite Code", code))
            Toast.makeText(context, "Copied invite code: $code", Toast.LENGTH_SHORT).show()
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
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.getInviteCodes()
                if (response.isSuccessful) {
                    updateList(response.body() ?: emptyList())
                }
            } catch (_: Exception) {
                Toast.makeText(context, "Failed to load invite codes", Toast.LENGTH_SHORT).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun generateInviteCode() {
        val maxUses = etMaxUses.text.toString().trim().toIntOrNull()?.coerceAtLeast(1) ?: 50
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                btnGenerate.isEnabled = false
                val response = ApiClient.instance.createInviteCode(
                    CreateInviteCodeRequest(maxUses = maxUses),
                )
                if (response.isSuccessful && response.body() != null) {
                    val created = response.body()!!
                    codes.add(0, created)
                    refreshDisplay()
                    Toast.makeText(context, "Created code: ${created.code}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Failed to generate invite code", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(context, "Connection error", Toast.LENGTH_SHORT).show()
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
        displayItems.clear()
        codes.forEach { c ->
            val status = if (c.active) "Active" else "Expired"
            displayItems.add("${c.code} ($status)\nUses: ${c.uses}/${c.maxUses} • Expires: ${c.expiresAt}")
        }
        adapter.notifyDataSetChanged()
        tvEmpty.visibility = if (codes.isEmpty()) View.VISIBLE else View.GONE
    }
}
