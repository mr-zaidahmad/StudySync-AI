package com.zaid.studysync.ui.session

import android.app.Dialog
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.zaid.studysync.R
import com.zaid.studysync.ui.common.EmptyStateView
import com.zaid.studysync.utils.AnchoredMenuItem
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.TimeFormatter
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.attachInputPolish
import kotlinx.coroutines.launch

class ChatBottomSheet : BottomSheetDialogFragment() {

    private val viewModel: SessionViewModel by activityViewModels()

    private lateinit var layoutChatSheet: View
    private lateinit var tvChatCount: TextView
    private lateinit var rvChatMessages: RecyclerView
    private lateinit var emptyChatState: EmptyStateView
    private lateinit var etChatMessage: EditText
    private lateinit var btnEmoji: View
    private lateinit var btnSendChat: View
    private lateinit var adapter: ChatAdapter

    private var basePaddingLeft = 0
    private var basePaddingTop = 0
    private var basePaddingRight = 0

    private var hasInitializedBehaviorState = false
    private var bottomSheetView: View? = null
    private var coordinatorView: View? = null
    private var bottomSheetBehavior: BottomSheetBehavior<View>? = null
    private var currentBottomInset = 0
    private var isImeVisible = false
    private var previousMessageCount = 0
    private var preDrawAdjustCount = 0

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val bottomSheetDialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        bottomSheetDialog.window?.let { window ->
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        }
        return bottomSheetDialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.dialog_chat_sheet, container, false)
    }

    override fun onStart() {
        super.onStart()
        val sheetDialog = dialog as? BottomSheetDialog ?: return
        val bottomSheet = sheetDialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?: return
        val coordinator = sheetDialog.findViewById<View>(com.google.android.material.R.id.coordinator)
        val container = sheetDialog.findViewById<View>(com.google.android.material.R.id.container)

        bottomSheetView = bottomSheet
        coordinatorView = coordinator ?: (bottomSheet.parent as? View)

        // Prevent the outer Material wrappers from double-padding system bars or shrinking coordinator height
        listOfNotNull(container, coordinatorView, bottomSheet).forEach { wrapper ->
            wrapper.fitsSystemWindows = false
            wrapper.setPadding(0, 0, 0, 0)
        }
        bottomSheet.setBackgroundColor(Color.TRANSPARENT)

        val params = bottomSheet.layoutParams
        if (params != null && params.height != ViewGroup.LayoutParams.MATCH_PARENT) {
            params.height = ViewGroup.LayoutParams.MATCH_PARENT
            bottomSheet.layoutParams = params
        }

        val activityInsets = ViewCompat.getRootWindowInsets(requireActivity().window.decorView)
        val statusBarTopInset = activityInsets
            ?.getInsets(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout())
            ?.top ?: 0
        if (currentBottomInset == 0) {
            currentBottomInset = activityInsets
                ?.getInsets(WindowInsetsCompat.Type.ime() or WindowInsetsCompat.Type.navigationBars())
                ?.bottom ?: 0
        }

        val sheetBehavior = BottomSheetBehavior.from(bottomSheet)
        bottomSheetBehavior = sheetBehavior
        sheetBehavior.isFitToContents = false
        sheetBehavior.halfExpandedRatio = 0.5f
        sheetBehavior.isDraggable = true
        sheetBehavior.skipCollapsed = true
        sheetBehavior.expandedOffset = statusBarTopInset

        if (!hasInitializedBehaviorState) {
            hasInitializedBehaviorState = true
            sheetBehavior.state = BottomSheetBehavior.STATE_HALF_EXPANDED
        }

        sheetBehavior.addBottomSheetCallback(bottomSheetCallback)
        bottomSheet.addOnLayoutChangeListener(layoutChangeListener)
        coordinatorView?.addOnLayoutChangeListener(layoutChangeListener)
        bottomSheet.viewTreeObserver.addOnPreDrawListener(preDrawListener)

        val insetTarget = container ?: sheetDialog.window?.decorView
        insetTarget?.let { target ->
            ViewCompat.setOnApplyWindowInsetsListener(target) { _, windowInsets ->
                val systemTop = windowInsets
                    .getInsets(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout())
                    .top
                if (systemTop > 0) {
                    sheetBehavior.expandedOffset = systemTop
                }

                val imeBottom = windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                isImeVisible = imeBottom > 0
                currentBottomInset = windowInsets
                    .getInsets(WindowInsetsCompat.Type.ime() or WindowInsetsCompat.Type.navigationBars())
                    .bottom

                updateVisibleSheetPadding()
                maybeExpandForKeyboardIfNeeded()
                WindowInsetsCompat.CONSUMED
            }
            ViewCompat.requestApplyInsets(target)
        }

        coordinatorView?.doOnLayout { updateVisibleSheetPadding() }
        bottomSheet.doOnLayout { updateVisibleSheetPadding() }
    }

    override fun onStop() {
        bottomSheetBehavior?.removeBottomSheetCallback(bottomSheetCallback)
        bottomSheetView?.let { sheet ->
            sheet.removeOnLayoutChangeListener(layoutChangeListener)
            if (sheet.viewTreeObserver.isAlive) {
                sheet.viewTreeObserver.removeOnPreDrawListener(preDrawListener)
            }
        }
        coordinatorView?.removeOnLayoutChangeListener(layoutChangeListener)
        super.onStop()
    }

    private val layoutChangeListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        updateVisibleSheetPadding()
    }

    private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
        val changed = updateVisibleSheetPadding()
        if (changed && preDrawAdjustCount < 2) {
            preDrawAdjustCount++
            false
        } else {
            preDrawAdjustCount = 0
            true
        }
    }

    private val bottomSheetCallback = object : BottomSheetBehavior.BottomSheetCallback() {
        override fun onStateChanged(bottomSheet: View, newState: Int) {
            updateVisibleSheetPadding()
        }

        override fun onSlide(bottomSheet: View, slideOffset: Float) {
            updateVisibleSheetPadding()
        }
    }

    private fun updateVisibleSheetPadding(): Boolean {
        if (!this::layoutChatSheet.isInitialized) return false
        val bottomSheet = bottomSheetView ?: return false
        val coordinator = coordinatorView ?: (bottomSheet.parent as? View) ?: return false
        if (coordinator.height <= 0 || bottomSheet.height <= 0) return false

        val hiddenBelowScreen = (bottomSheet.bottom - coordinator.height).coerceAtLeast(0)
        val minChromeHeightPx = (140 * resources.displayMetrics.density).toInt()
        val maxPadding = (coordinator.height - minChromeHeightPx).coerceAtLeast(0)
        val targetBottomPadding = (hiddenBelowScreen + currentBottomInset).coerceIn(0, maxPadding)

        return if (layoutChatSheet.paddingBottom != targetBottomPadding) {
            layoutChatSheet.setPadding(
                basePaddingLeft,
                basePaddingTop,
                basePaddingRight,
                targetBottomPadding
            )
            true
        } else {
            false
        }
    }

    private fun maybeExpandForKeyboardIfNeeded() {
        val sheetBehavior = bottomSheetBehavior ?: return
        if (!isImeVisible || sheetBehavior.state != BottomSheetBehavior.STATE_HALF_EXPANDED) return
        val bottomSheet = bottomSheetView ?: return
        val coordinator = coordinatorView ?: (bottomSheet.parent as? View) ?: return
        if (coordinator.height <= 0 || bottomSheet.height <= 0) return

        val hiddenBelowScreen = (bottomSheet.bottom - coordinator.height).coerceAtLeast(0)
        val visibleSheetPx = coordinator.height - hiddenBelowScreen - currentBottomInset
        val headerAndInputPx = (148 * resources.displayMetrics.density).toInt()
        val minMessageSpacePx = (120 * resources.displayMetrics.density).toInt()
        if (visibleSheetPx - headerAndInputPx < minMessageSpacePx) {
            sheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        layoutChatSheet = view.findViewById(R.id.layoutChatSheet)
        basePaddingLeft = layoutChatSheet.paddingLeft
        basePaddingTop = layoutChatSheet.paddingTop
        basePaddingRight = layoutChatSheet.paddingRight

        tvChatCount = view.findViewById(R.id.tvChatCount)
        rvChatMessages = view.findViewById(R.id.rvChatMessages)
        emptyChatState = view.findViewById(R.id.emptyChatState)
        etChatMessage = view.findViewById(R.id.etChatMessage)
        btnEmoji = view.findViewById(R.id.btnEmoji)
        btnSendChat = view.findViewById(R.id.btnSendChat)

        adapter = ChatAdapter(mutableListOf())
        val lm = LinearLayoutManager(requireContext()).apply { stackFromEnd = true }
        rvChatMessages.layoutManager = lm
        rvChatMessages.adapter = adapter
        ViewCompat.setNestedScrollingEnabled(rvChatMessages, true)
        emptyChatState.setDarkSurfaceStyle()
        etChatMessage.attachInputPolish()

        btnEmoji.setOnClickListener { anchor ->
            val reactions = listOf("👍  Thumbs up", "❤️  Love", "💡  Great idea", "🔥  Fire", "👏  Clap", "🤔  Thinking")
            val rawEmojis = listOf("👍", "❤️", "💡", "🔥", "👏", "🤔")
            AnimationUtils.showAnchoredMenu(
                context = requireContext(),
                anchor = anchor,
                items = reactions.mapIndexed { idx, label ->
                    AnchoredMenuItem(id = idx, title = label)
                },
                alignEnd = true
            ) { item ->
                val emoji = rawEmojis.getOrNull(item.id).orEmpty()
                etChatMessage.append(emoji)
            }
        }

        btnSendChat.setOnClickListener {
            sendMessage()
        }

        etChatMessage.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendMessage()
                true
            } else {
                false
            }
        }

        observeChat()
    }

    private fun sendMessage() {
        val text = etChatMessage.text.toString().trim()
        if (text.isEmpty()) return
        viewModel.sendChatMessage(text)
    }

    private fun observeChat() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.messagesState.collect { state ->
                        when (state) {
                            is UiState.Loading, is UiState.Idle -> {
                                rvChatMessages.visibility = View.GONE
                                emptyChatState.showLoading("Loading chat...")
                            }
                            is UiState.Error -> {
                                rvChatMessages.visibility = View.GONE
                                emptyChatState.showError(state.message)
                            }
                            is UiState.Success -> {
                                val messages = state.data
                                val count = messages.size
                                tvChatCount.text = "$count MESSAGE${if (count == 1) "" else "S"}"
                                if (messages.isEmpty()) {
                                    previousMessageCount = 0
                                    rvChatMessages.visibility = View.GONE
                                    emptyChatState.showEmpty(
                                        iconResId = R.drawable.ic_chat,
                                        title = "No messages yet",
                                        message = "Say hello to start the room conversation"
                                    )
                                } else {
                                    emptyChatState.hide()
                                    rvChatMessages.visibility = View.VISIBLE
                                    val members = (viewModel.membersState.value as? UiState.Success)?.data
                                        ?.associateBy { it.uid }
                                        ?: emptyMap()
                                    val myUid = viewModel.getCurrentUid()
                                    val uiItems = messages.map { msg ->
                                        val isMine = msg.senderId == myUid
                                        ChatMessageUiItem(
                                            id = msg.id,
                                            senderName = msg.senderName,
                                            photoBase64 = members[msg.senderId]?.photoBase64.orEmpty(),
                                            timestamp = TimeFormatter.formatClockTime(msg.createdAt),
                                            message = msg.text,
                                            nameColorResId = if (isMine) {
                                                R.color.secondary_emerald
                                            } else {
                                                R.color.primary_indigo_text_accent
                                            }
                                        )
                                    }
                                    adapter.submitMessages(uiItems)
                                    val lastIndex = uiItems.size - 1
                                    if (previousMessageCount in 1 until uiItems.size) {
                                        rvChatMessages.smoothScrollToPosition(lastIndex)
                                    } else {
                                        rvChatMessages.scrollToPosition(lastIndex)
                                    }
                                    previousMessageCount = uiItems.size
                                }
                            }
                        }
                    }
                }

                launch {
                    viewModel.sendChatState.collect { state ->
                        when (state) {
                            is UiState.Loading -> {
                                btnSendChat.isEnabled = false
                            }
                            is UiState.Success -> {
                                btnSendChat.isEnabled = true
                                etChatMessage.text.clear()
                                val lastIndex = adapter.itemCount - 1
                                if (lastIndex >= 0) {
                                    rvChatMessages.smoothScrollToPosition(lastIndex)
                                }
                                viewModel.resetSendChatState()
                            }
                            is UiState.Error -> {
                                btnSendChat.isEnabled = true
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_SHORT).show()
                                viewModel.resetSendChatState()
                            }
                            is UiState.Idle -> {
                                btnSendChat.isEnabled = true
                            }
                        }
                    }
                }
            }
        }
    }
}
