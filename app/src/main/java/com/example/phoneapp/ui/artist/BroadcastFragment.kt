package com.example.phoneapp.ui.artist

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.BroadcastRequest
import com.example.phoneapp.api.InviteCodeResponse
import com.example.phoneapp.ui.UiAnimations
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@SuppressLint("SetTextI18n")
class BroadcastFragment : Fragment() {

    companion object {
        private const val ARG_PREFILL_INVITE_CODE = "arg_prefill_invite_code"
        private const val STATE_SELECTED_INVITE_CODE = "state_selected_invite_code"
        private const val STATE_HAS_USER_SELECTION = "state_has_user_selection"

        fun newInstance(prefillInviteCode: String? = null): BroadcastFragment {
            return BroadcastFragment().apply {
                if (!prefillInviteCode.isNullOrBlank()) {
                    arguments = Bundle().apply {
                        putString(ARG_PREFILL_INVITE_CODE, prefillInviteCode)
                    }
                }
            }
        }
    }

    private lateinit var etTitle: EditText
    private lateinit var etMessage: EditText
    private lateinit var etLinkUrl: EditText
    private lateinit var etLinkLabel: EditText
    private lateinit var spinnerTargetGroup: Spinner
    private lateinit var tvTargetAudienceHint: TextView
    private lateinit var rgLedMode: RadioGroup
    private lateinit var btnSend: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var tvStatus: TextView

    private val inviteGroups = mutableListOf<InviteCodeResponse>()
    private val audienceLabels = mutableListOf<String>()
    private lateinit var audienceAdapter: ArrayAdapter<String>
    private var pendingPrefillCode: String? = null
    private var unresolvedPrefillCode: String? = null
    private var hasPlaceholderEntry: Boolean = false
    private var isSendingBroadcast: Boolean = false
    private var hasSavedUserSelection: Boolean = false
    private var hasInitializedSpinner: Boolean = false
    private var inviteGroupsLoadFailed: Boolean = false

    private val globalOptionPosition: Int
        get() = if (hasPlaceholderEntry) 1 else 0

    private val firstGroupPosition: Int
        get() = globalOptionPosition + 1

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
        spinnerTargetGroup = view.findViewById(R.id.spinnerTargetGroup)
        tvTargetAudienceHint = view.findViewById(R.id.tvTargetAudienceHint)
        rgLedMode = view.findViewById(R.id.rgLedMode)
        btnSend = view.findViewById(R.id.btnSendBroadcast)
        progressBar = view.findViewById(R.id.progressBar)
        tvStatus = view.findViewById(R.id.tvBroadcastStatus)

        hasSavedUserSelection = savedInstanceState?.getBoolean(STATE_HAS_USER_SELECTION, false) == true
        val savedCode = savedInstanceState?.getString(STATE_SELECTED_INVITE_CODE)?.trim()?.takeIf { it.isNotEmpty() }
        pendingPrefillCode = if (hasSavedUserSelection) {
            savedCode
        } else {
            arguments?.getString(ARG_PREFILL_INVITE_CODE)?.trim()?.takeIf { it.isNotEmpty() }
        }
        unresolvedPrefillCode = null
        hasInitializedSpinner = false
        inviteGroupsLoadFailed = false
        audienceLabels.clear()
        if (pendingPrefillCode != null) {
            hasPlaceholderEntry = true
            audienceLabels.add("Loading group $pendingPrefillCode...")
        } else {
            hasPlaceholderEntry = false
            audienceLabels.add("All Subscribers (Global)")
        }
        updateSendButtonState()

        audienceAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            audienceLabels,
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        spinnerTargetGroup.adapter = audienceAdapter
        spinnerTargetGroup.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
                updateAudienceHint(position)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {
                updateAudienceHint(0)
            }
        }
        hasInitializedSpinner = true
        updateAudienceHint(0)

        btnSend.setOnClickListener { sendBroadcast() }
        loadInviteGroups()
        UiAnimations.enhanceScreen(view)
        return view
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val activeCode = pendingPrefillCode
            ?: unresolvedPrefillCode?.takeIf { hasPlaceholderEntry && hasInitializedSpinner && spinnerTargetGroup.selectedItemPosition <= 0 }
            ?: if (hasInitializedSpinner) selectedInviteGroup()?.code else null
        outState.putBoolean(STATE_HAS_USER_SELECTION, true)
        outState.putString(STATE_SELECTED_INVITE_CODE, activeCode)
    }

    private fun loadInviteGroups() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val response = ApiClient.instance.getInviteCodes()
                if (response.isSuccessful && response.body() != null) {
                    inviteGroupsLoadFailed = false
                    inviteGroups.clear()
                    inviteGroups.addAll(response.body()!!)

                    val target = pendingPrefillCode
                    val matchedIdx = if (!target.isNullOrBlank()) {
                        inviteGroups.indexOfFirst { it.code.equals(target, ignoreCase = true) }
                    } else {
                        -1
                    }

                    audienceLabels.clear()
                    if (!target.isNullOrBlank() && matchedIdx < 0) {
                        hasPlaceholderEntry = true
                        pendingPrefillCode = null
                        unresolvedPrefillCode = target
                        audienceLabels.add("Target group $target not found — select audience")
                        audienceLabels.add("All Subscribers (Global)")
                        inviteGroups.forEach { group ->
                            val name = group.groupName ?: group.code
                            audienceLabels.add("$name (${group.code} • ${group.uses} members)")
                        }
                        audienceAdapter.notifyDataSetChanged()
                        spinnerTargetGroup.setSelection(0)
                        updateAudienceHint(0)
                        tvStatus.text = "Target group $target was not found — select an audience before sending"
                        updateSendButtonState()
                    } else {
                        hasPlaceholderEntry = false
                        pendingPrefillCode = null
                        unresolvedPrefillCode = null
                        audienceLabels.add("All Subscribers (Global)")
                        inviteGroups.forEach { group ->
                            val name = group.groupName ?: group.code
                            audienceLabels.add("$name (${group.code} • ${group.uses} members)")
                        }
                        audienceAdapter.notifyDataSetChanged()
                        if (matchedIdx >= 0) {
                            spinnerTargetGroup.setSelection(matchedIdx + 1)
                            updateAudienceHint(matchedIdx + 1)
                        } else {
                            updateAudienceHint(spinnerTargetGroup.selectedItemPosition)
                        }
                        updateSendButtonState()
                    }
                } else {
                    handlePrefillLoadFailure()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                handlePrefillLoadFailure()
            }
        }
    }

    private fun handlePrefillLoadFailure() {
        val target = pendingPrefillCode
        if (target == null) {
            inviteGroupsLoadFailed = true
            updateAudienceHint(spinnerTargetGroup.selectedItemPosition)
            updateSendButtonState()
            return
        }
        pendingPrefillCode = null
        unresolvedPrefillCode = target
        hasPlaceholderEntry = true
        audienceLabels.clear()
        audienceLabels.add("Failed to load $target — select audience")
        audienceLabels.add("All Subscribers (Global)")
        audienceAdapter.notifyDataSetChanged()
        spinnerTargetGroup.setSelection(0)
        updateAudienceHint(0)
        tvStatus.text = "Could not load invite group $target — select an audience before sending"
        updateSendButtonState()
    }

    private fun updateSendButtonState() {
        btnSend.isEnabled = !isSendingBroadcast && pendingPrefillCode == null
    }

    private fun updateAudienceHint(position: Int) {
        val pending = pendingPrefillCode
        if (pending != null) {
            tvTargetAudienceHint.text = "Loading target group $pending..."
            return
        }
        if (hasPlaceholderEntry && position <= 0) {
            tvTargetAudienceHint.text =
                "Target group $unresolvedPrefillCode unavailable — select an audience to send"
            return
        }
        if (inviteGroupsLoadFailed) {
            tvTargetAudienceHint.text = "Could not load invite groups — only Global broadcast is available"
            return
        }
        val groupIdx = position - firstGroupPosition
        if (position == globalOptionPosition || groupIdx !in inviteGroups.indices) {
            tvTargetAudienceHint.text = "Delivering globally to all subscribers"
        } else {
            val group = inviteGroups[groupIdx]
            val name = group.groupName ?: group.code
            tvTargetAudienceHint.text =
                "Targeted to $name (${group.code}) — ${group.uses} members, ${group.activeEsp32Count} ESP32s"
        }
    }

    private fun selectedInviteGroup(): InviteCodeResponse? {
        val pos = spinnerTargetGroup.selectedItemPosition
        val groupIdx = pos - firstGroupPosition
        return if (groupIdx in inviteGroups.indices) inviteGroups[groupIdx] else null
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

        val pending = pendingPrefillCode
        if (pending != null) {
            tvStatus.text = "Loading target group $pending — please wait"
            UiAnimations.animateErrorShake(tvStatus)
            return
        }

        if (hasPlaceholderEntry && spinnerTargetGroup.selectedItemPosition <= 0) {
            tvStatus.text = "Select a target audience before sending (group $unresolvedPrefillCode unavailable)"
            UiAnimations.animateErrorShake(tvStatus)
            return
        }

        val ledMode = when (rgLedMode.checkedRadioButtonId) {
            R.id.rbLedSolid -> "SOLID_ON"
            R.id.rbLedOff -> "OFF"
            else -> "BLINK"
        }
        val targetGroup = selectedInviteGroup()

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                isSendingBroadcast = true
                updateSendButtonState()
                val response = ApiClient.instance.broadcastNotification(
                    BroadcastRequest(
                        title = title,
                        message = message,
                        linkUrl = linkUrl,
                        linkLabel = linkLabel,
                        ledMode = ledMode,
                        targetInviteCode = targetGroup?.code,
                    ),
                )
                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    val targetCode = body.targetInviteCode ?: targetGroup?.code
                    val targetName = body.targetGroupName ?: targetGroup?.groupName ?: targetCode
                    tvStatus.text = if (!targetCode.isNullOrBlank()) {
                        "Broadcast #${body.broadcastId} sent to $targetName ($targetCode) — ${body.recipientCount} fans ($ledMode)"
                    } else {
                        "Broadcast #${body.broadcastId} sent to ${body.recipientCount} fans ($ledMode)"
                    }
                    UiAnimations.animatePulseTap(tvStatus)
                    etTitle.setText("")
                    etMessage.setText("")
                    etLinkUrl.setText("")
                    etLinkLabel.setText("")
                    context?.let { Toast.makeText(it, "Broadcast delivered!", Toast.LENGTH_SHORT).show() }
                } else {
                    tvStatus.text = "Failed to send broadcast"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                tvStatus.text = "Connection error — could not send broadcast"
            } finally {
                progressBar.visibility = View.GONE
                isSendingBroadcast = false
                updateSendButtonState()
            }
        }
    }
}
