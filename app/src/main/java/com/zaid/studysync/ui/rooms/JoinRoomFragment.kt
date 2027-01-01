package com.zaid.studysync.ui.rooms

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R
import com.zaid.studysync.ui.session.RoomActivity
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.Constants
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.setLoadingState
import kotlinx.coroutines.launch

class JoinRoomFragment : Fragment() {

    private val viewModel: RoomsViewModel by viewModels()

    private lateinit var btnBack: View
    private lateinit var pinBoxes: List<TextView>
    private lateinit var tvJoinRoomError: TextView
    private lateinit var btnJoinRoomConfirm: MaterialButton

    private val codeBuilder = StringBuilder()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_join_room, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        btnBack = view.findViewById(R.id.btnBackJoinRoom)
        tvJoinRoomError = view.findViewById(R.id.tvJoinRoomError)
        btnJoinRoomConfirm = view.findViewById(R.id.btnJoinRoomConfirm)
        AnimationUtils.applyColoredShadow(btnJoinRoomConfirm, R.color.primary_indigo)
        pinBoxes = listOf(
            view.findViewById(R.id.tvPin0),
            view.findViewById(R.id.tvPin1),
            view.findViewById(R.id.tvPin2),
            view.findViewById(R.id.tvPin3),
            view.findViewById(R.id.tvPin4),
            view.findViewById(R.id.tvPin5)
        )

        btnBack.setOnClickListener {
            findNavController().navigateUp()
        }

        val digitIds = mapOf(
            R.id.key0 to '0',
            R.id.key1 to '1',
            R.id.key2 to '2',
            R.id.key3 to '3',
            R.id.key4 to '4',
            R.id.key5 to '5',
            R.id.key6 to '6',
            R.id.key7 to '7',
            R.id.key8 to '8',
            R.id.key9 to '9'
        )

        digitIds.forEach { (id, digit) ->
            view.findViewById<View>(id).setOnClickListener {
                if (codeBuilder.length < 6) {
                    codeBuilder.append(digit)
                    clearError()
                    renderPinBoxes()
                }
            }
        }

        view.findViewById<View>(R.id.keyBackspace).setOnClickListener {
            if (codeBuilder.isNotEmpty()) {
                codeBuilder.deleteCharAt(codeBuilder.length - 1)
                clearError()
                renderPinBoxes()
            }
        }

        btnJoinRoomConfirm.setOnClickListener {
            if (codeBuilder.length == 6) {
                clearError()
                viewModel.joinRoomByCode(codeBuilder.toString())
            }
        }

        renderPinBoxes()
        observeJoinState()
    }

    private fun clearError() {
        tvJoinRoomError.visibility = View.GONE
        tvJoinRoomError.text = ""
    }

    private fun observeJoinState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.joinRoomState.collect { state ->
                    when (state) {
                        is UiState.Idle -> {
                            btnJoinRoomConfirm.setLoadingState(false, "Join Room")
                            renderPinBoxes()
                        }
                        is UiState.Loading -> {
                            btnJoinRoomConfirm.setLoadingState(true, "Join Room")
                        }
                        is UiState.Success -> {
                            val room = state.data
                            viewModel.resetJoinRoomState()
                            val intent = Intent(requireContext(), RoomActivity::class.java).apply {
                                putExtra(RoomActivity.EXTRA_ROOM_ID, room.id)
                                putExtra(RoomActivity.EXTRA_ROOM_TITLE, room.name)
                                putExtra(RoomActivity.EXTRA_ROOM_CODE, room.code)
                                putExtra(
                                    RoomActivity.EXTRA_START_IN_PLAYER,
                                    room.status == Constants.ROOM_STATUS_LIVE
                                )
                            }
                            startActivity(intent)
                            findNavController().navigateUp()
                        }
                        is UiState.Error -> {
                            btnJoinRoomConfirm.setLoadingState(false, "Join Room")
                            renderPinBoxes()
                            tvJoinRoomError.text = state.message
                            tvJoinRoomError.visibility = View.VISIBLE
                            viewModel.resetJoinRoomState()
                        }
                    }
                }
            }
        }
    }

    private fun renderPinBoxes() {
        val primaryColor = ContextCompat.getColor(requireContext(), R.color.text_primary)
        val mutedColor = ContextCompat.getColor(requireContext(), R.color.text_muted)
        val activeIndex = codeBuilder.length.coerceAtMost(5)

        pinBoxes.forEachIndexed { index, textView ->
            if (index < codeBuilder.length) {
                textView.text = codeBuilder[index].toString()
                textView.setTextColor(primaryColor)
            } else {
                textView.text = "—"
                textView.setTextColor(mutedColor)
            }
            val isActive = index == activeIndex
            textView.setBackgroundResource(
                if (isActive) R.drawable.bg_pin_box_active else R.drawable.bg_pin_box_inactive
            )
        }

        val ready = codeBuilder.length == 6
        btnJoinRoomConfirm.isEnabled = ready
        if (ready) {
            btnJoinRoomConfirm.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.primary_indigo)
            )
            btnJoinRoomConfirm.setTextColor(
                ContextCompat.getColor(requireContext(), R.color.text_white)
            )
        } else {
            btnJoinRoomConfirm.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.button_disabled_bg)
            )
            btnJoinRoomConfirm.setTextColor(
                ContextCompat.getColor(requireContext(), R.color.button_disabled_text)
            )
        }
    }
}
