package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.relation.ProjectWithDetails
import com.example.domain.model.ProjectSortOption
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioStatusPill
import com.example.ui.components.StudioTopHeader
import com.example.ui.strings.StudioStrings
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioSuccess
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectsScreen(
    strings: StudioStrings,
    projects: List<ProjectWithDetails>,
    searchQuery: String,
    sortOption: ProjectSortOption,
    showArchived: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSortChange: (ProjectSortOption) -> Unit,
    onShowArchivedChange: (Boolean) -> Unit,
    onCreateProject: (title: String, genre: String) -> Unit,
    onCreateStoryAi: () -> Unit,
    onOpenProject: (String) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onArchiveProject: (String, Boolean) -> Unit,
    onDeleteProject: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ProjectWithDetails?>(null) }
    var deleteTarget by remember { mutableStateOf<ProjectWithDetails?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            StudioTopHeader(
                title = strings.screenProjects,
                subtitle = "${projects.size} ${strings.statsProjects}",
                trailingAction = {
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.testTag("projects_sort_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = "Sort projects",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            listOf(
                                ProjectSortOption.UPDATED_DESC to strings.sortUpdated,
                                ProjectSortOption.CREATED_DESC to strings.sortCreated,
                                ProjectSortOption.TITLE_ASC to strings.sortTitle,
                                ProjectSortOption.DURATION_DESC to strings.sortDuration
                            ).forEach { (opt, label) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (opt == sortOption) "✓ $label" else label,
                                            color = if (opt == sortOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        onSortChange(opt)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("projects_search_input"),
                    placeholder = { Text(strings.searchProjectsHint) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showArchived,
                        onClick = { onShowArchivedChange(false) },
                        label = { Text(strings.filterActive) },
                        modifier = Modifier.testTag("filter_active_projects"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    FilterChip(
                        selected = showArchived,
                        onClick = { onShowArchivedChange(true) },
                        label = { Text(strings.filterArchived) },
                        modifier = Modifier.testTag("filter_archived_projects"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }

            if (projects.isEmpty()) {
                StudioEmptyState(
                    title = strings.emptyProjectsTitle,
                    description = strings.emptyProjectsDesc,
                    actionLabel = strings.startNewStory,
                    onAction = onCreateStoryAi
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp, top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(projects, key = { it.project.id }) { item ->
                        ProjectRowCard(
                            item = item,
                            strings = strings,
                            onOpen = { onOpenProject(item.project.id) },
                            onRename = { renameTarget = item },
                            onDuplicate = { onDuplicateProject(item.project.id) },
                            onArchiveToggle = { onArchiveProject(item.project.id, !item.project.isArchived) },
                            onDelete = { deleteTarget = item }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("fab_create_project")
        ) {
            Icon(Icons.Filled.Add, contentDescription = strings.createProjectBtn)
        }
    }

    if (showCreateDialog) {
        var title by remember { mutableStateOf("") }
        var genre by remember { mutableStateOf("Drama") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(strings.createProjectBtn) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(strings.projectTitleLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_project_title_input")
                    )
                    OutlinedTextField(
                        value = genre,
                        onValueChange = { genre = it },
                        label = { Text(strings.genreLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCreateProject(title.ifBlank { "New Film Project" }, genre.ifBlank { "Drama" })
                        showCreateDialog = false
                    },
                    modifier = Modifier.testTag("confirm_create_project_btn")
                ) {
                    Text(strings.save, color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.project.id) { mutableStateOf(target.project.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(strings.rename) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(strings.projectTitleLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameProject(target.project.id, newName)
                    renameTarget = null
                }) {
                    Text(strings.save, color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(strings.confirmDeleteTitle) },
            text = { Text("${target.project.title}\n\n${strings.confirmDeleteDesc}") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteProject(target.project.id)
                    deleteTarget = null
                }) {
                    Text(strings.delete, color = StudioError)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun ProjectRowCard(
    item: ProjectWithDetails,
    strings: StudioStrings,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onArchiveToggle: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dateFormatted = remember(item.project.updatedAt) {
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
            .format(Date(item.project.updatedAt))
    }

    StudioCard(
        onClick = onOpen,
        highlighted = item.project.status == "APPROVED",
        modifier = Modifier
            .fillMaxWidth()
            .testTag("project_card_${item.project.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.project.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = dateFormatted,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StudioStatusPill(
                    text = item.project.status,
                    tint = if (item.project.status == "APPROVED") StudioSuccess else StudioGold
                )
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("project_menu_${item.project.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Project actions",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, null) },
                            text = { Text(strings.rename) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                            text = { Text(strings.duplicate) },
                            onClick = {
                                menuExpanded = false
                                onDuplicate()
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    if (item.project.isArchived) Icons.Filled.Restore else Icons.Filled.Archive,
                                    null
                                )
                            },
                            text = {
                                Text(if (item.project.isArchived) strings.restoreProject else strings.archiveProject)
                            },
                            onClick = {
                                menuExpanded = false
                                onArchiveToggle()
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Filled.Delete, null, tint = StudioError) },
                            text = { Text(strings.delete, color = StudioError) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            if (item.project.storyIdea.isNotBlank()) {
                Text(
                    text = item.project.storyIdea,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioStatusPill(text = item.project.genre)
                StudioStatusPill(text = "${item.orderedScenes.size} ${strings.statsScenes}")
                StudioStatusPill(text = "${item.characters.size} ${strings.statsCharacters}")
                StudioStatusPill(text = "${item.project.durationSeconds}s")
            }
        }
    }
}
