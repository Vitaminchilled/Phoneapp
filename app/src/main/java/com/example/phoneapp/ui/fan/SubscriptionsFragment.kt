package com.example.phoneapp.ui.fan

import android.annotation.SuppressLint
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
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.ArtistSummary
import com.example.phoneapp.api.InviteCodeRequest
import com.example.phoneapp.ui.UiAnimations
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@SuppressLint("SetTextI18n")
class SubscriptionsFragment : Fragment() {

    private lateinit var listView: ListView
    private lateinit var tvEmpty: TextView
    private lateinit var btnJoin: Button
    private lateinit var progressBar: ProgressBar
    private val subscriptions = mutableListOf<ArtistSummary>()
    private lateinit var adapter: SubscriptionAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_subscriptions, container, false)

        listView = view.findViewById(R.id.subscriptionListView)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        btnJoin = view.findViewById(R.id.btnJoin)
        progressBar = view.findViewById(R.id.progressBar)

        adapter = SubscriptionAdapter()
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

        listView.setOnItemClickListener { _, _, pos, _ ->
            subscriptions.getOrNull(pos)?.let { showMembershipDetailDialog(it) }
        }

        listView.setOnItemLongClickListener { _, _, pos, _ ->
            subscriptions.getOrNull(pos)?.let { showUnsubscribeDialog(it) }
            true
        }
    }

    private fun loadSubscriptions() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.getSubscriptions()
                if (response.isSuccessful) {
                    subscriptions.clear()
                    subscriptions.addAll(response.body() ?: emptyList())
                    adapter.notifyDataSetChanged()
                    tvEmpty.visibility = if (subscriptions.isEmpty()) View.VISIBLE else View.GONE
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                context?.let { Toast.makeText(it, "Failed to load subscriptions", Toast.LENGTH_SHORT).show() }
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun showMembershipDetailDialog(artist: ArtistSummary) {
        val groupName = artist.groupName ?: "General Subscribers"
        val inviteCode = artist.inviteCode ?: "Standard Subscription"
        val groupDesc = artist.groupDescription ?: "You receive official alerts and Blink LED triggers from ${artist.stageName}."
        val memberLine = if (artist.groupMemberCount > 0) {
            "Group Members: ${artist.groupMemberCount}\n"
        } else {
            ""
        }
        val details = buildString {
            append("Artist: ${artist.stageName}\n")
            if (!artist.bio.isNullOrBlank()) {
                append("About: ${artist.bio}\n")
            }
            append("\nYour Group: $groupName\n")
            append("Invite Code: $inviteCode\n")
            append(memberLine)
            append("Joined: ${artist.subscribedAt}\n\n")
            append(groupDesc)
        }

        AlertDialog.Builder(requireContext())
            .setTitle("${artist.stageName} • $groupName")
            .setMessage(details)
            .setPositiveButton("Close", null)
            .setNegativeButton("Unsubscribe") { _, _ ->
                showUnsubscribeDialog(artist)
            }
            .show()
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
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.joinWithInviteCode(InviteCodeRequest(code))
                if (response.isSuccessful) {
                    context?.let { Toast.makeText(it, "Joined successfully!", Toast.LENGTH_SHORT).show() }
                    loadSubscriptions()
                } else {
                    context?.let { Toast.makeText(it, "Invalid or expired code", Toast.LENGTH_SHORT).show() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                context?.let { Toast.makeText(it, "Connection error", Toast.LENGTH_SHORT).show() }
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun unsubscribe(artist: ArtistSummary) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.unsubscribe(artist.artistId)
                if (response.isSuccessful) {
                    context?.let { Toast.makeText(it, "Unsubscribed from ${artist.stageName}", Toast.LENGTH_SHORT).show() }
                    loadSubscriptions()
                } else {
                    context?.let { Toast.makeText(it, "Failed to unsubscribe", Toast.LENGTH_SHORT).show() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                context?.let { Toast.makeText(it, "Connection error", Toast.LENGTH_SHORT).show() }
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    inner class SubscriptionAdapter : BaseAdapter() {
        override fun getCount(): Int = subscriptions.size
        override fun getItem(position: Int): ArtistSummary = subscriptions[position]
        override fun getItemId(position: Int): Long = subscriptions[position].artistId.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(requireContext())
                .inflate(R.layout.item_subscription, parent, false)

            val artist = subscriptions[position]
            val tvName = view.findViewById<TextView>(R.id.tvArtistName)
            val tvSince = view.findViewById<TextView>(R.id.tvSubscribedSince)
            val tvBio = view.findViewById<TextView>(R.id.tvArtistBio)
            val tvGroupBadge = view.findViewById<TextView>(R.id.tvGroupBadge)
            val tvGroupDesc = view.findViewById<TextView>(R.id.tvGroupDescription)
            val tvMeta = view.findViewById<TextView>(R.id.tvSubscriptionMeta)

            tvName.text = artist.stageName
            tvSince.text = "Since ${artist.subscribedAt}"

            if (!artist.bio.isNullOrBlank()) {
                tvBio.visibility = View.VISIBLE
                tvBio.text = artist.bio
            } else {
                tvBio.visibility = View.GONE
            }

            val groupLabel = when {
                !artist.groupName.isNullOrBlank() && !artist.inviteCode.isNullOrBlank() ->
                    "Group: ${artist.groupName} (${artist.inviteCode})"
                !artist.groupName.isNullOrBlank() ->
                    "Group: ${artist.groupName}"
                !artist.inviteCode.isNullOrBlank() ->
                    "Invite Code: ${artist.inviteCode}"
                else ->
                    "General Fan Club"
            }
            tvGroupBadge.text = groupLabel

            if (!artist.groupDescription.isNullOrBlank()) {
                tvGroupDesc.visibility = View.VISIBLE
                tvGroupDesc.text = artist.groupDescription
            } else {
                tvGroupDesc.visibility = View.GONE
            }

            val membersPart = if (artist.groupMemberCount > 0) "${artist.groupMemberCount} members  •  " else ""
            tvMeta.text = "${membersPart}Tap for group details  •  Hold to leave"

            return view
        }
    }
}
