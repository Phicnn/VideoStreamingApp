package com.beswatch.app.ui.bottomsheet

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.beswatch.app.R
import com.beswatch.app.data.model.Series
import com.beswatch.app.ui.adapter.EpisodeAdapter

class EpisodeBottomSheet(
    private val series: Series,
    private val onEpisodeSelected: (seasonIndex: Int, episodeIndex: Int) -> Unit
) : BottomSheetDialogFragment() {

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.layout_episode_bottom_sheet, container, false)

        val spinnerSeasons = view.findViewById<Spinner>(R.id.spinnerSeasons)
        val rvEpisodes = view.findViewById<RecyclerView>(R.id.rvEpisodes)
        rvEpisodes.layoutManager = LinearLayoutManager(requireContext())

        val seasonNames = series.seasons.map { "Sezon ${it.seasonNumber}" }
        val spinnerAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, seasonNames)
        spinnerSeasons.adapter = spinnerAdapter

        spinnerSeasons.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val selectedSeason = series.seasons[position]

                val episodeAdapter = EpisodeAdapter(selectedSeason.episodes) { episode ->
                    val episodeIndex = selectedSeason.episodes.indexOf(episode)
                    onEpisodeSelected(position, episodeIndex)
                    dismiss()
                }
                rvEpisodes.adapter = episodeAdapter
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        return view
    }
}
