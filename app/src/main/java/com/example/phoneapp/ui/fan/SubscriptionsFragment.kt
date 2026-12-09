package com.example.phoneapp.ui.fan

import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.ArtistSummary
import com.example.phoneapp.api.InviteCodeRequest
import com.example.phoneapp.ui.UiAnimations
import kotlinx.coroutines.launch

class SubscriptionsFragment : Fragment() {

    private lateinit var listView: ListView
    private lateinit var tvEmpty: TextView
    private lateinit var btnJoin: Button
    private lateinit var progressBar: ProgressBar
    private val subscriptions = mutableListOf<ArtistSummary>()
    private lateinit var adapter: ArrayAdapter<String>
    private val displayItems = mutableListOf<String>()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_subscriptions, container, false)

        listView    = view.findViewById(R.id.subscriptionListView)
        tvEmpty     = view.findViewById(R.id.tvEmpty)
        btnJoin     = view.findViewById(R.id.btnJoin)
        progressBar = view.findViewById(R.id.progressBar)

        adapter = ArrayAdapter(requireContext(),
            android.R.layout.simple_list_item_1, displayItems)
        listView.adapter = adapter

        setupButtons()
        loadSubscriptions()
        UiAnimations.enhanceScreen(view)

        return view
    }

    private fun setupButtons() {
        btnJoin.setOnClickListener {
            showInviteCodeDialog()
        }

        listView.setOnItemLongClickListener { _, _, pos, _ ->
            showUnsubscribeDialog(subscriptions[pos])
            true
        }
    }

    private fun loadSubscriptions() {
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.getSubscriptions()
                if (response.isSuccessful) {
                    subscriptions.clear()
                    displayItems.clear()
                    subscriptions.addAll(response.body() ?: emptyList())
                    subscriptions.forEach {
                        displayItems.add("🎵 ${it.stageName}\nSince ${it.subscribedAt}")
                    }
                    adapter.notifyDataSetChanged()
                    tvEmpty.visibility = if (subscriptions.isEmpty()) View.VISIBLE else View.GONE
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to load subscriptions", Toast.LENGTH_SHORT).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun showInviteCodeDialog() {
        val input = EditText(context).apply {
            hint = "Enter invite code"
        }
        AlertDialog.Builder(requireContext())
            .setTitle("Join an Artist")
            .setView(input)
            .setPositiveButton("Join") { _, _ ->
                val code = input.text.toString().trim()
                if (code.isNotEmpty()) joinWithCode(code)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showUnsubscribeDialog(artist: ArtistSummary) {
        AlertDialog.Builder(requireContext())
            .setTitle("Unsubscribe")
            .setMessage("Stop following ${artist.stageName}?")
            .setPositiveButton("Unsubscribe") { _, _ ->
                unsubscribe(artist)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun joinWithCode(code: String) {
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.joinWithInviteCode(InviteCodeRequest(code))
                if (response.isSuccessful) {
                    Toast.makeText(context, "Joined successfully!", Toast.LENGTH_SHORT).show()
                    loadSubscriptions()
                } else {
                    Toast.makeText(context, "Invalid or expired code", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Connection error", Toast.LENGTH_SHORT).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun unsubscribe(artist: ArtistSummary) {
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.unsubscribe(artist.artistId)
                if (response.isSuccessful) {
                    Toast.makeText(context, "Unsubscribed from ${artist.stageName}", Toast.LENGTH_SHORT).show()
                    loadSubscriptions()
                } else {
                    Toast.makeText(context, "Failed to unsubscribe", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Connection error", Toast.LENGTH_SHORT).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }
}