package com.zaid.studysync.ui.ai

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.zaid.studysync.R
import com.zaid.studysync.ui.common.EmptyStateView
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.launch

class ResourcesFragment : Fragment() {

    private val viewModel: AiViewModel by activityViewModels()

    private lateinit var btnBackResources: View
    private lateinit var btnRefreshResources: View
    private lateinit var btnOpenAiFromResources: View
    private lateinit var rvResources: RecyclerView
    private lateinit var emptyResources: EmptyStateView
    private lateinit var adapter: ResourceAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_resources, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        btnBackResources = view.findViewById(R.id.btnBackResources)
        btnRefreshResources = view.findViewById(R.id.btnRefreshResources)
        btnOpenAiFromResources = view.findViewById(R.id.btnOpenAiFromResources)
        rvResources = view.findViewById(R.id.rvResources)
        emptyResources = view.findViewById(R.id.emptyResources)

        adapter = ResourceAdapter(emptyList()) { resource ->
            if (resource.url.isBlank()) {
                Toast.makeText(requireContext(), "No URL available", Toast.LENGTH_SHORT).show()
                return@ResourceAdapter
            }
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(resource.url)))
            } catch (_: Exception) {
                Toast.makeText(requireContext(), "No browser app found to open link", Toast.LENGTH_SHORT).show()
            }
        }
        rvResources.layoutManager = LinearLayoutManager(requireContext())
        rvResources.adapter = adapter

        btnBackResources.setOnClickListener {
            findNavController().navigateUp()
        }

        btnRefreshResources.setOnClickListener {
            viewModel.loadResources(forceRefresh = true)
        }

        btnOpenAiFromResources.setOnClickListener {
            findNavController().navigate(R.id.aiAssistantFragment)
        }

        viewModel.loadResources(forceRefresh = false)
        observeResources()
    }

    private fun observeResources() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.resourcesState.collect { state ->
                    when (state) {
                        is UiState.Loading, is UiState.Idle -> {
                            rvResources.visibility = View.GONE
                            emptyResources.showLoading("Generating personalized study resources...")
                        }
                        is UiState.Error -> {
                            rvResources.visibility = View.GONE
                            emptyResources.showError(
                                message = state.message,
                                onRetryClick = { viewModel.loadResources(forceRefresh = true) }
                            )
                        }
                        is UiState.Success -> {
                            val list = state.data
                            if (list.isEmpty()) {
                                rvResources.visibility = View.GONE
                                emptyResources.showEmpty(
                                    iconResId = R.drawable.ic_book,
                                    title = "No recommended resources yet",
                                    message = "Tap Retry or open StudySync AI to ask a question first.",
                                    actionText = "Refresh",
                                    tileBgResId = R.drawable.bg_icon_tile_emerald,
                                    onActionClick = { viewModel.loadResources(forceRefresh = true) }
                                )
                            } else {
                                emptyResources.hide()
                                rvResources.visibility = View.VISIBLE
                                adapter.updateItems(
                                    list.map { res ->
                                        ResourceUiItem(
                                            id = res.id,
                                            url = res.url,
                                            reasonTag = res.reasonTag,
                                            title = res.title,
                                            meta = res.source,
                                            duration = res.duration,
                                            matchPercent = "${res.matchScore}%"
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
