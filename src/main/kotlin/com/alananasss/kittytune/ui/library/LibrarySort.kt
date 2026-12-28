package com.alananasss.kittytune.ui.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Update
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.common.ChoiceMenuItem

/** The orders of the library that can be chosen. Each is a [LibrarySortOption] and the way it runs. */
internal enum class LibrarySort(val label: String, val icon: ImageVector, val option: LibrarySortOption, val descending: Boolean = true) {
    ADDED("sort_recently_added", Icons.Rounded.ArrowDownward, LibrarySortOption.RECENTS),
    FIRST_ADDED("sort_first_added", Icons.Rounded.ArrowUpward, LibrarySortOption.RECENTS, descending = false),
    UPDATED("lib_sort_updated", Icons.Rounded.Update, LibrarySortOption.UPDATED),
    TITLE("sort_title_az", Icons.Rounded.SortByAlpha, LibrarySortOption.ALPHABETICAL),
    ARTIST("sort_artist_az", Icons.Rounded.Person, LibrarySortOption.CREATOR),
    ;

    companion object {
        /** Stations are remade every day and artists have but a name: those lists offer only what tells their rows apart. */
        fun offered(filter: LibraryFilter?): List<LibrarySort> = entries.filter {
            when (filter) {
                LibraryFilter.STATIONS -> it != UPDATED
                LibraryFilter.ARTISTS -> it != UPDATED && it != ARTIST
                else -> true
            }
        }

        /** The one in force, as [filter] shows it: an order it does not offer comes down to the nearest one. */
        fun of(option: LibrarySortOption, descending: Boolean, filter: LibraryFilter?): LibrarySort {
            val chosen = when (option) {
                LibrarySortOption.RECENTS, LibrarySortOption.DATE_ADDED -> if (descending) ADDED else FIRST_ADDED
                else -> entries.first { it.option == option }
            }
            return when {
                chosen in offered(filter) -> chosen
                chosen == ARTIST -> TITLE
                else -> ADDED
            }
        }
    }
}

/** The rows of the library's menu that choose its order; the uploads have orders of their own. */
@Composable
internal fun LibrarySortMenu(viewModel: LibraryViewModel, dismiss: () -> Unit) {
    if (viewModel.filterKind == LibraryFilter.UPLOADS) {
        UploadsSortOption.entries.forEach { option ->
            ChoiceMenuItem(str(option.stringResKey), option.icon, viewModel.uploadsSortOption == option) { viewModel.uploadsSortOption = option; dismiss() }
        }
        return
    }
    LibrarySort.offered(viewModel.filterKind).forEach { sort ->
        ChoiceMenuItem(str(sort.label), sort.icon, viewModel.sort == sort) { viewModel.chooseSort(sort); dismiss() }
    }
}

/** The name of the order in force, for the tooltip of the button. */
@Composable
internal fun librarySortLabel(viewModel: LibraryViewModel): String =
    str(if (viewModel.filterKind == LibraryFilter.UPLOADS) viewModel.uploadsSortOption.stringResKey else viewModel.sort.label)

private val UploadsSortOption.icon: ImageVector
    get() = when (this) {
        UploadsSortOption.RECENTLY_ADDED -> Icons.Rounded.ArrowDownward
        UploadsSortOption.FIRST_ADDED -> Icons.Rounded.ArrowUpward
        UploadsSortOption.TITLE -> Icons.Rounded.SortByAlpha
        UploadsSortOption.ARTIST -> Icons.Rounded.Person
    }
