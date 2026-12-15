package com.example.phoneapp.ui.fan

import android.annotation.SuppressLint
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
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.ble.BleManager
import com.example.phoneapp.model.Notification
import com.example.phoneapp.ui.UiAnimations
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@SuppressLint("SetTextI18n")
class NotificationsFragment : Fragment() {

    private lateinit var listView: ListView
    private lateinit var tvEmpty: TextView
    private lateinit var progressBar: ProgressBar
    private val notifications = mutableListOf<Notification>()
    private lateinit var adapter: NotificationAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_notifications, container, false)
        listView = view.findViewById(R.id.notificationListView)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        progressBar = view.findViewById(R.id.progressBar)

        adapter = NotificationAdapter()
        listView.adapter = adapter

        loadNotifications()
        UiAnimations.enhanceScreen(view)
        return view
    }

    private fun loadNotifications() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.getNotifications()
                if (response.isSuccessful) {
                    notifications.clear()
                    notifications.addAll(response.body() ?: emptyList())
                    adapter.notifyDataSetChanged()
                    tvEmpty.visibility = if (notifications.isEmpty()) View.VISIBLE else View.GONE

                    // If any unread → start ESP32 blinking (queued if temporarily disconnected)
                    val hasUnread = notifications.any { !it.readStatus }
                    val dashboard = activity as? FanDashboardActivity
                    if (hasUnread) {
                        dashboard?.bleManager?.queueWrite(BleManager.COMMAND_BLINK)
                    } else {
                        dashboard?.bleManager?.queueWrite(BleManager.COMMAND_OFF)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                context?.let { Toast.makeText(it, "Failed to load notifications", Toast.LENGTH_SHORT).show() }
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun markAsRead(notification: Notification, position: Int) {
        if (notification.readStatus) return

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val response = ApiClient.instance.markAsRead(notification.notificationId)
                if (response.isSuccessful) {
                    val currentIndex = notifications.indexOfFirst {
                        it.notificationId == notification.notificationId
                    }.takeIf { it >= 0 } ?: position
                    if (currentIndex in notifications.indices) {
                        notifications[currentIndex].readStatus = true
                    }
                    adapter.notifyDataSetChanged()

                    // Check if all notifications are now read
                    val stillUnread = notifications.any { !it.readStatus }
                    val dashboard = activity as? FanDashboardActivity
                    if (!stillUnread) {
                        dashboard?.bleManager?.queueWrite(BleManager.COMMAND_OFF) // stop blinking
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                context?.let { Toast.makeText(it, "Failed to mark as read", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    inner class NotificationAdapter : BaseAdapter() {
        override fun getCount() = notifications.size
        override fun getItem(pos: Int) = notifications[pos]
        override fun getItemId(pos: Int) = pos.toLong()

        override fun getView(pos: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(context)
                .inflate(R.layout.item_notification, parent, false)

            val notification = notifications[pos]

            val tvSource = view.findViewById<TextView>(R.id.tvAlertSource)
            val tvTitle = view.findViewById<TextView>(R.id.tvTitle)
            val tvMessage = view.findViewById<TextView>(R.id.tvMessage)
            val tvTime = view.findViewById<TextView>(R.id.tvTime)
            val btnLink = view.findViewById<Button>(R.id.btnLink)
            val ivUnread = view.findViewById<View>(R.id.ivUnread)

            val artist = notification.artistName?.takeIf { it.isNotBlank() }
            val group = notification.groupName?.takeIf { it.isNotBlank() }
            val code = notification.inviteCode?.takeIf { it.isNotBlank() }

            if (artist != null || group != null || code != null) {
                tvSource.visibility = View.VISIBLE
                val isGroupTargeted = group != null || code != null
                if (isGroupTargeted) {
                    val groupText = when {
                        group != null && code != null -> "$group ($code)"
                        group != null -> group
                        else -> code!!
                    }
                    tvSource.text = if (artist != null) "$artist • $groupText" else groupText
                    tvSource.setBackgroundResource(R.drawable.bg_badge_orange)
                    tvSource.setTextColor(ContextCompat.getColor(requireContext(), R.color.brand_primary_dark))
                } else {
                    tvSource.text = "$artist • Global Broadcast"
                    tvSource.setBackgroundResource(R.drawable.bg_badge_neutral)
                    tvSource.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
                }
            } else {
                tvSource.visibility = View.GONE
            }

            tvTitle.text = notification.title
            tvMessage.text = notification.message
            tvTime.text = notification.createdAt

            // Show unread indicator
            ivUnread.visibility = if (!notification.readStatus) View.VISIBLE else View.GONE

            // Show link button if URL exists
            if (!notification.linkUrl.isNullOrEmpty()) {
                btnLink.visibility = View.VISIBLE
                btnLink.text = notification.linkLabel ?: "Open Link"
                btnLink.setOnClickListener {
                    val intent = Intent(Intent.ACTION_VIEW, notification.linkUrl.toUri())
                    startActivity(intent)
                }
            } else {
                btnLink.visibility = View.GONE
            }

            // Mark as read when tapped
            view.setOnClickListener { clicked ->
                UiAnimations.animatePulseTap(clicked)
                markAsRead(notification, pos)
            }

            // Style unread vs read
            view.alpha = if (notification.readStatus) 0.6f else 1.0f
            UiAnimations.attachInteractiveRow(view)

            return view
        }
    }
}
