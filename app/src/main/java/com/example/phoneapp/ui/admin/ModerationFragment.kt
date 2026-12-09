package com.example.phoneapp.ui.admin

import android.annotation.SuppressLint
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
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.ModerationActionRequest
import com.example.phoneapp.api.ModerationItem
import com.example.phoneapp.ui.UiAnimations
import kotlinx.coroutines.launch

@SuppressLint("SetTextI18n")
class ModerationFragment : Fragment() {

    private lateinit var listView: ListView
    private lateinit var tvEmpty: TextView
    private lateinit var progressBar: ProgressBar

    private val items = mutableListOf<ModerationItem>()
    private lateinit var adapter: ModerationAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_moderation, container, false)
        listView = view.findViewById(R.id.moderationListView)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        progressBar = view.findViewById(R.id.progressBar)

        adapter = ModerationAdapter()
        listView.adapter = adapter

        loadModerationQueue()
        UiAnimations.enhanceScreen(view)
        return view
    }

    private fun loadModerationQueue() {
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.getModerationQueue()
                if (response.isSuccessful) {
                    items.clear()
                    items.addAll(response.body() ?: emptyList())
                    adapter.notifyDataSetChanged()
                    tvEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
                }
            } catch (_: Exception) {
                Toast.makeText(context, "Failed to load moderation queue", Toast.LENGTH_SHORT).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun submitAction(item: ModerationItem, position: Int, action: String) {
        lifecycleScope.launch {
            try {
                val response = ApiClient.instance.submitModerationAction(
                    item.itemId,
                    ModerationActionRequest(action),
                )
                if (response.isSuccessful) {
                    val currentIndex = items.indexOfFirst { it.itemId == item.itemId }
                        .takeIf { it >= 0 } ?: position
                    if (currentIndex in items.indices) {
                        items.removeAt(currentIndex)
                        adapter.notifyDataSetChanged()
                        tvEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
                    }
                    Toast.makeText(context, "Moderation action applied: $action", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Moderation action failed", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(context, "Connection error", Toast.LENGTH_SHORT).show()
            }
        }
    }

    inner class ModerationAdapter : BaseAdapter() {
        override fun getCount(): Int = items.size
        override fun getItem(position: Int): ModerationItem = items[position]
        override fun getItemId(position: Int): Long = items[position].itemId.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(context)
                .inflate(R.layout.item_moderation, parent, false)
            val item = items[position]

            view.findViewById<TextView>(R.id.tvModerationTitle).text = "${item.title} (${item.artistName})"
            view.findViewById<TextView>(R.id.tvModerationDetails).text =
                "Reason: ${item.reason}\nReported: ${item.reportedAt}"

            view.findViewById<Button>(R.id.btnDismiss).setOnClickListener { btn ->
                UiAnimations.animatePulseTap(btn)
                submitAction(item, position, "DISMISS")
            }
            view.findViewById<Button>(R.id.btnRemove).setOnClickListener { btn ->
                UiAnimations.animatePulseTap(btn)
                submitAction(item, position, "REMOVE")
            }

            UiAnimations.attachInteractiveRow(view)
            return view
        }
    }
}
