package com.example.phoneapp.ui.artist

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.BroadcastRequest
import com.example.phoneapp.ui.UiAnimations
import kotlinx.coroutines.launch

@SuppressLint("SetTextI18n")
class BroadcastFragment : Fragment() {

    private lateinit var etTitle: EditText
    private lateinit var etMessage: EditText
    private lateinit var etLinkUrl: EditText
    private lateinit var etLinkLabel: EditText
    private lateinit var rgLedMode: RadioGroup
    private lateinit var btnSend: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var tvStatus: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_broadcast, container, false)

        etTitle = view.findViewById(R.id.etBroadcastTitle)
        etMessage = view.findViewById(R.id.etBroadcastMessage)
        etLinkUrl = view.findViewById(R.id.etBroadcastLinkUrl)
        etLinkLabel = view.findViewById(R.id.etBroadcastLinkLabel)
        rgLedMode = view.findViewById(R.id.rgLedMode)
        btnSend = view.findViewById(R.id.btnSendBroadcast)
        progressBar = view.findViewById(R.id.progressBar)
        tvStatus = view.findViewById(R.id.tvBroadcastStatus)

        btnSend.setOnClickListener { sendBroadcast() }
        UiAnimations.enhanceScreen(view)
        return view
    }

    private fun sendBroadcast() {
        val title = etTitle.text.toString().trim()
        val message = etMessage.text.toString().trim()
        val linkUrl = etLinkUrl.text.toString().trim().ifEmpty { null }
        val linkLabel = etLinkLabel.text.toString().trim().ifEmpty { null }

        if (title.isEmpty() || message.isEmpty()) {
            tvStatus.text = "Title and message are required"
            UiAnimations.animateErrorShake(tvStatus)
            return
        }

        val ledMode = when (rgLedMode.checkedRadioButtonId) {
            R.id.rbLedSolid -> "SOLID_ON"
            R.id.rbLedOff -> "OFF"
            else -> "BLINK"
        }

        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                btnSend.isEnabled = false
                val response = ApiClient.instance.broadcastNotification(
                    BroadcastRequest(
                        title = title,
                        message = message,
                        linkUrl = linkUrl,
                        linkLabel = linkLabel,
                        ledMode = ledMode,
                    ),
                )
                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    tvStatus.text = "Broadcast #${body.broadcastId} sent to ${body.recipientCount} fans ($ledMode)"
                    UiAnimations.animatePulseTap(tvStatus)
                    etTitle.setText("")
                    etMessage.setText("")
                    etLinkUrl.setText("")
                    etLinkLabel.setText("")
                    Toast.makeText(context, "Broadcast delivered!", Toast.LENGTH_SHORT).show()
                } else {
                    tvStatus.text = "Failed to send broadcast"
                }
            } catch (_: Exception) {
                tvStatus.text = "Connection error — could not send broadcast"
            } finally {
                progressBar.visibility = View.GONE
                btnSend.isEnabled = true
            }
        }
    }
}
