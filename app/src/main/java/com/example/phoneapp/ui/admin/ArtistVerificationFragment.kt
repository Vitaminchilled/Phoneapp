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
import com.example.phoneapp.api.ArtistVerificationItem
import com.example.phoneapp.api.VerifyArtistRequest
import com.example.phoneapp.ui.UiAnimations
import kotlinx.coroutines.launch

@SuppressLint("SetTextI18n")
class ArtistVerificationFragment : Fragment() {

    private lateinit var listView: ListView
    private lateinit var tvEmpty: TextView
    private lateinit var progressBar: ProgressBar

    private val artists = mutableListOf<ArtistVerificationItem>()
    private lateinit var adapter: VerificationAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_artist_verification, container, false)
        listView = view.findViewById(R.id.verificationListView)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        progressBar = view.findViewById(R.id.progressBar)

        adapter = VerificationAdapter()
        listView.adapter = adapter

        loadQueue()
        UiAnimations.enhanceScreen(view)
        return view
    }

    private fun loadQueue() {
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.getArtistVerificationQueue()
                if (response.isSuccessful) {
                    artists.clear()
                    artists.addAll(response.body() ?: emptyList())
                    adapter.notifyDataSetChanged()
                    tvEmpty.visibility = if (artists.isEmpty()) View.VISIBLE else View.GONE
                }
            } catch (_: Exception) {
                Toast.makeText(context, "Failed to load verification queue", Toast.LENGTH_SHORT).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun updateArtistStatus(item: ArtistVerificationItem, position: Int, approved: Boolean) {
        lifecycleScope.launch {
            try {
                val response = ApiClient.instance.verifyArtist(
                    artistId = item.artistId,
                    request = VerifyArtistRequest(
                        approved = approved,
                        reason = if (approved) "Approved by admin" else "Revoked by admin",
                    ),
                )
                if (response.isSuccessful) {
                    val updated = response.body() ?: item.copy(
                        status = if (approved) "APPROVED" else "REVOKED",
                    )
                    val currentIndex = artists.indexOfFirst { it.artistId == item.artistId }
                        .takeIf { it >= 0 } ?: position
                    if (currentIndex in artists.indices) {
                        artists[currentIndex] = updated
                        adapter.notifyDataSetChanged()
                    }
                    val action = if (approved) "Approved" else "Revoked"
                    Toast.makeText(context, "$action ${item.stageName}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Verification update failed", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(context, "Connection error", Toast.LENGTH_SHORT).show()
            }
        }
    }

    inner class VerificationAdapter : BaseAdapter() {
        override fun getCount(): Int = artists.size
        override fun getItem(position: Int): ArtistVerificationItem = artists[position]
        override fun getItemId(position: Int): Long = artists[position].artistId.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(context)
                .inflate(R.layout.item_artist_verification, parent, false)
            val item = artists[position]

            view.findViewById<TextView>(R.id.tvArtistName).text = "${item.stageName} [${item.status}]"
            view.findViewById<TextView>(R.id.tvArtistDetails).text =
                "${item.email}\nSubmitted: ${item.submittedAt}"

            view.findViewById<Button>(R.id.btnApprove).setOnClickListener { btn ->
                UiAnimations.animatePulseTap(btn)
                updateArtistStatus(item, position, approved = true)
            }
            view.findViewById<Button>(R.id.btnRevoke).setOnClickListener { btn ->
                UiAnimations.animatePulseTap(btn)
                updateArtistStatus(item, position, approved = false)
            }

            UiAnimations.attachInteractiveRow(view)
            return view
        }
    }
}
