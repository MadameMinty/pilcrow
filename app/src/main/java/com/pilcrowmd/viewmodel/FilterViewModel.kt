// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 pleree

package com.pilcrowmd.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pilcrowmd.di.AppContainer
import com.pilcrowmd.domain.filter.FileFilter
import com.pilcrowmd.domain.filter.FileSort
import com.pilcrowmd.domain.filter.FilterControl
import com.pilcrowmd.domain.filter.FilterRow
import com.pilcrowmd.domain.filter.FilterTab
import com.pilcrowmd.domain.filter.FilteredRow
import com.pilcrowmd.domain.filter.SortBy
import com.pilcrowmd.domain.filter.VaultFilter
import com.pilcrowmd.domain.filter.filterFiles
import com.pilcrowmd.domain.filter.tapped
import com.pilcrowmd.repository.NotesFolder
import com.pilcrowmd.repository.VaultMembership
import com.pilcrowmd.storage.CachedAliases
import com.pilcrowmd.storage.FileKeys
import com.pilcrowmd.storage.PanelSortStore
import com.pilcrowmd.storage.ReadingStatuses
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * The [rows] a tab shows by [filter] and [sort], of [total] files; in a vault, those at [place], and
 * while a filter is on as [notes] too.
 */
data class FilterResult(
    val rows: List<FilteredRow>,
    val total: Int,
    val filter: FileFilter,
    val sort: FileSort?,
    val place: PanelFolderPlace? = null,
    val notes: List<PanelFolderRow.Note> = emptyList(),
)

/**
 * The filter bar of one tab. [result] is null until it is worked out for this very filter, sort and
 * place, a moment after each change: no empty state meanwhile. It also stays null for a vault not listed.
 */
data class TabFilterUi(
    val tab: FilterTab,
    val filter: FileFilter = FileFilter(),
    val sort: FileSort? = null,
    val result: FilterResult? = null,
) {
    /** The controls that work in this tab; the others are greyed. */
    val controls: Set<FilterControl> get() = tab.controls
}

/** What the filters read besides the panel's own lists. */
class FilterSources(
    val vaults: Flow<List<NotesFolder>>,
    val readings: Flow<ReadingStatuses>,
    val aliases: CachedAliases,
    val membership: VaultMembership,
    /** The URI of the note with a document ID in the vault with a tree URI. */
    val noteUri: (Uri, String) -> Uri,
)

/**
 * F63, F64: each file panel tab's filters and sort, and its files by them. Sorts are remembered in
 * [sortStore]; filters live as long as this ViewModel, so a new start has none.
 *
 * The panel hands in its lists unfiltered ([onFiles], [onVault]). Nothing here lists or ticks a vault.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TooManyFunctions") // One per event of the filter bar, and one per stage from the lists to a result.
class FilterViewModel(
    private val sources: FilterSources,
    private val sortStore: PanelSortStore = PanelSortStore.NONE,
    /** The phone's time zone, which days are counted in. */
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private class Facts(val starred: FileKeys, val annotated: FileKeys, val readings: ReadingStatuses)

    /** A tab's [files], and their [rows] with all that is known of them; vaults only [withVaults]. */
    private class Known(val files: TabFiles, val rows: List<FilterRow>, val withVaults: Boolean)

    private val files = MutableStateFlow<PanelFiles?>(null)
    private val openVault = MutableStateFlow<OpenVault?>(null)
    private var lastVault: Uri? = null
    private val refreshes = MutableStateFlow(0)
    private val filters = FilterTab.entries.associateWith { MutableStateFlow(FileFilter()) }

    /** Null until read. */
    private val sorts = MutableStateFlow<Map<FilterTab, FileSort>?>(null)

    private val facts: StateFlow<Facts?> = combine(
        keysOf { files -> files.favorites.map { it.uri } },
        keysOf { files -> files.annotations.map { Uri.parse(it.uri) } },
        sources.readings,
        ::Facts,
    ).flowOn(ioDispatcher) // aliases are Binder calls
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val tabs: Map<FilterTab, StateFlow<TabFilterUi>> = FilterTab.entries.associateWith(::uiOf)

    /** The tree URIs of the vaults that hold a favorite, as text; looked up only while collected. */
    val vaultsWithFavorites: StateFlow<Set<String>> = combine(
        files.filterNotNull().map { all -> all.favorites.map { it.uri } }.distinctUntilChanged(),
        sources.vaults,
        refreshes,
        ::Triple,
    ).mapLatest { (uris, vaults, _) ->
        uris.flatMapTo(HashSet()) { uri -> sources.membership.vaultsOf(uri, vaults).map { "$it" } }
    }.flowOn(ioDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), emptySet())

    init {
        viewModelScope.launch { sorts.value = sortStore.sorts() }
        viewModelScope.launch { sources.vaults.collect(::dropRemoved) }
    }

    fun tab(tab: FilterTab): StateFlow<TabFilterUi> = tabs.getValue(tab)

    /** The filter of [tab] as set last, for the search field: [tab]'s own may come a moment later. */
    fun filterOf(tab: FilterTab): StateFlow<FileFilter> = filters.getValue(tab).asStateFlow()

    /** Changes the filter of [tab]; what the tab has no control for stays off. */
    fun update(tab: FilterTab, change: (FileFilter) -> FileFilter) {
        filters.getValue(tab).update { change(it).only(tab.controls) }
    }

    /** All filters of [tab] off. Its sort stays. */
    fun clear(tab: FilterTab) = update(tab) { FileFilter() }

    fun tapSort(tab: FilterTab, by: SortBy) {
        val before = sorts.value
        if (before == null || by.control !in tab.controls) return
        val sort = before[tab].tapped(by)
        sorts.value = if (sort == null) before - tab else before + (tab to sort)
        viewModelScope.launch { sortStore.setSort(tab, sort) }
    }

    fun onFiles(files: PanelFiles) {
        this.files.value = files
    }

    /** The panel is in [open], or in no vault. Another vault than the last one starts without filters. */
    fun onVault(open: OpenVault?) {
        val treeUri = open?.place?.treeUri
        if (treeUri != null && treeUri != lastVault) {
            clear(FilterTab.VAULTS)
            lastVault = treeUri
        }
        openVault.value = open
    }

    /** The panel is on the screen again: grants, and with them which URIs are one file, may have changed. */
    fun refresh() {
        sources.aliases.forget()
        sources.membership.refresh()
        refreshes.update { it + 1 }
    }

    /** A vault that was removed does not stay picked. */
    private fun dropRemoved(vaults: List<NotesFolder>) {
        val left = vaults.map { it.treeUri.toString() }
        for (filter in filters.values) {
            filter.update {
                val picked = it.vault as? VaultFilter.In
                if (picked == null || picked.treeUri in left) it else it.copy(vault = VaultFilter.Any)
            }
        }
    }

    private fun keysOf(uris: (PanelFiles) -> List<Uri>): Flow<FileKeys> =
        combine(files.filterNotNull().map(uris).distinctUntilChanged(), refreshes) { list, _ -> list }
            .mapLatest { FileKeys(it, sources.aliases) }

    private fun uiOf(tab: FilterTab): StateFlow<TabFilterUi> {
        val filter = filters.getValue(tab)
        val results = combine(knownOf(tab), filter, sorts, ::Triple)
            .mapLatest { (known, filter, sorts) -> resultOf(known, filter, sorts, tab) }
            .flowOn(computeDispatcher)
            .onStart { emit(null) }
        return combine(filter, sorts, openVault, results) { now, sorts, open, result ->
            val sort = sorts?.get(tab)
            val place = open?.place.takeIf { tab == FilterTab.VAULTS }
            TabFilterUi(tab, now, sort, result?.takeIf { it.filter == now && it.sort == sort && it.place == place })
        }.stateIn(viewModelScope, SharingStarted.Eagerly, TabFilterUi(tab))
    }

    private fun resultOf(
        known: Known?,
        filter: FileFilter,
        sorts: Map<FilterTab, FileSort>?,
        tab: FilterTab,
    ): FilterResult? {
        if (known == null || sorts == null) return null
        // The vaults of each file are on their way.
        if (filter.vault != VaultFilter.Any && !known.withVaults) return null
        val rows = filterFiles(known.rows, known.files.names, filter, sorts[tab], zone())
        val notes = if (filter.isOn) known.files.notesOf(rows) else emptyList()
        return FilterResult(rows, known.files.total, filter, sorts[tab], known.files.place, notes)
    }

    /** The files of [tab] and what is known of each. Vaults are looked up only while a filter asks. */
    private fun knownOf(tab: FilterTab): Flow<Known?> {
        val asksVaults = filters.getValue(tab).map { it.vault != VaultFilter.Any }.distinctUntilChanged()
        val vaults = combine(asksVaults, sources.vaults, refreshes) { asks, vaults, _ -> vaults.takeIf { asks } }
        return combine(filesOf(tab), facts, vaults, ::Triple).mapLatest { (files, facts, vaults) ->
            if (files == null || facts == null) null else known(files, facts, vaults)
        }
    }

    private suspend fun known(files: TabFiles, facts: Facts, vaults: List<NotesFolder>?): Known {
        val rows = files.rows.mapIndexed { i, row ->
            val uri = files.uris[i]
            row.copy(
                mark = files.marks[row.id]?.mark,
                starred = uri in facts.starred,
                annotated = uri in facts.annotated,
                reading = facts.readings.of(uri),
                vaults = vaults?.let { sources.membership.vaultsOf(uri, it) }.orEmpty().mapTo(HashSet()) { "$it" },
            )
        }
        return Known(files, rows, withVaults = vaults != null)
    }

    private fun filesOf(tab: FilterTab): Flow<TabFiles?> = when (tab) {
        FilterTab.ANNOTATIONS -> listed({ PanelFiles(annotations = it.annotations) }) { it.annotatedFiles() }
        FilterTab.FAVORITES -> listed({ PanelFiles(favorites = it.favorites) }) { it.favoriteFiles() }
        FilterTab.RECENT -> listed({ PanelFiles(it.recent, it.checks) }) { it.recentFiles() }
        FilterTab.VAULTS -> notesOfVault()
    }

    /** [files] worked out again only when the [part] of the lists it needs changes. */
    private fun listed(part: (PanelFiles) -> PanelFiles, files: (PanelFiles) -> TabFiles): Flow<TabFiles?> =
        this.files.map { it?.let(part) }.distinctUntilChanged().map { it?.let(files) }

    /** The open vault's notes, put in order once per listing and place. */
    private fun notesOfVault(): Flow<TabFiles?> {
        var last: Pair<OpenVault, TabFiles>? = null
        return openVault.map { open ->
            val root = open?.root ?: return@map null
            val files = last?.takeIf { (before, _) -> before.root === root && before.place == open.place }?.second
                ?: vaultFiles(root, open.place, sources.noteUri)
            last = open to files
            files.marked(open.marks)
        }
    }

    companion object {
        private const val STOP_AFTER_MILLIS = 5_000L

        fun provideFactory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val aliases = CachedAliases(container.fileAliases)
                val vaults = container.notesFolderRepository
                val links = container.noteLinkRepository
                return FilterViewModel(
                    FilterSources(
                        vaults.folders,
                        container.readingStore.statuses,
                        aliases,
                        VaultMembership(aliases, container.noteMarksStore, links::folderFor),
                        vaults::noteUri,
                    ),
                    container.panelSortStore,
                ) as T
            }
        }
    }
}
