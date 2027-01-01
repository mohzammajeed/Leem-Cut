package com.leemcut.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import com.leemcut.app.ui.components.TemplateDemoPreview
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leemcut.app.R
import com.leemcut.app.data.ProjectData
import com.leemcut.app.data.TemplateItem
import com.leemcut.app.ui.theme.LeemColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    projects: List<ProjectData>,
    templates: List<TemplateItem>,
    onNewProject: () -> Unit,
    onOpenProject: (String) -> Unit,
    onUseTemplate: (TemplateItem) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onOpenLanguagePicker: () -> Unit,
    onOpenAssets: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Edit, 1=Templates, 2=Drafts
    var searchQuery by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<ProjectData?>(null) }
    var renameText by remember { mutableStateOf("") }

    Scaffold(
        containerColor = LeemColors.Background,
        bottomBar = {
            NavigationBar(containerColor = LeemColors.Surface, tonalElevation = 0.dp) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.ContentCut, null) },
                    label = { Text(stringResource(R.string.home_tab_edit)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = LeemColors.Mint,
                        selectedTextColor = LeemColors.Mint,
                        indicatorColor = LeemColors.MintDim
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.AutoAwesome, null) },
                    label = { Text(stringResource(R.string.home_tab_templates)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = LeemColors.Mint,
                        selectedTextColor = LeemColors.Mint,
                        indicatorColor = LeemColors.MintDim
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.FolderOpen, null) },
                    label = { Text(stringResource(R.string.home_tab_drafts)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = LeemColors.Mint,
                        selectedTextColor = LeemColors.Mint,
                        indicatorColor = LeemColors.MintDim
                    )
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Top bar with LeemCut brand, Language switcher, and external Support us link
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.linearGradient(listOf(LeemColors.Mint, LeemColors.Sky))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.ContentCut,
                            contentDescription = null,
                            tint = Color(0xFF042219),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = LeemColors.TextPrimary
                        )
                        Text(
                            text = "FREE • NO WATERMARK",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = LeemColors.Mint
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Online templates & assets library — everything is managed from the website
                    Surface(
                        onClick = onOpenAssets,
                        shape = RoundedCornerShape(20.dp),
                        color = LeemColors.MintDim,
                        border = BorderStroke(1.dp, LeemColors.Mint.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.CloudDownload,
                                contentDescription = null,
                                tint = LeemColors.Mint,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Library",
                                style = MaterialTheme.typography.labelMedium,
                                color = LeemColors.Mint
                            )
                        }
                    }

                    Spacer(Modifier.width(6.dp))

                    // External-only Support us link (NO in-app payment)
                    Surface(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://leemcut.vercel.app/support.html"))
                                context.startActivity(intent)
                            }
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = LeemColors.SurfaceElevated,
                        border = BorderStroke(1.dp, LeemColors.Border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Favorite,
                                contentDescription = null,
                                tint = LeemColors.Rose,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.home_support_us),
                                style = MaterialTheme.typography.labelMedium,
                                color = LeemColors.TextPrimary
                            )
                        }
                    }

                    IconButton(onClick = onOpenLanguagePicker) {
                        Icon(
                            Icons.Default.Language,
                            contentDescription = stringResource(R.string.home_language),
                            tint = LeemColors.TextPrimary
                        )
                    }
                }
            }

            when (selectedTab) {
                0 -> EditHomeTab(
                    projects = projects,
                    trendingTemplates = templates.filter { it.isTrending },
                    onNewProject = onNewProject,
                    onOpenProject = onOpenProject,
                    onUseTemplate = onUseTemplate,
                    onRenameClick = {
                        renameTarget = it
                        renameText = it.name
                    },
                    onDuplicateProject = onDuplicateProject,
                    onDeleteProject = onDeleteProject
                )

                1 -> TemplatesTab(
                    templates = templates,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    onUseTemplate = onUseTemplate
                )

                2 -> DraftsTab(
                    drafts = projects.filter { it.isDraft },
                    onOpenProject = onOpenProject,
                    onRenameClick = {
                        renameTarget = it
                        renameText = it.name
                    },
                    onDuplicateProject = onDuplicateProject,
                    onDeleteProject = onDeleteProject
                )
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = LeemColors.SurfaceElevated,
            title = { Text(stringResource(R.string.home_rename), color = LeemColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LeemColors.Mint,
                        unfocusedBorderColor = LeemColors.Border,
                        focusedTextColor = LeemColors.TextPrimary,
                        unfocusedTextColor = LeemColors.TextPrimary
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameProject(target.id, renameText)
                    renameTarget = null
                }) { Text(stringResource(R.string.save), color = LeemColors.Mint) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.cancel), color = LeemColors.TextMuted)
                }
            }
        )
    }
}

@Composable
private fun EditHomeTab(
    projects: List<ProjectData>,
    trendingTemplates: List<TemplateItem>,
    onNewProject: () -> Unit,
    onOpenProject: (String) -> Unit,
    onUseTemplate: (TemplateItem) -> Unit,
    onRenameClick: (ProjectData) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(LeemColors.Mint, Color(0xFF0EA5E9))
                        )
                    )
                    .clickable(onClick = onNewProject),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF042219)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            tint = LeemColors.Mint,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.home_new_project),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF042219)
                        )
                        Text(
                            text = "Multi-track • OpenGL Shaders • 4K Ready",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF063628)
                        )
                    }
                }
            }
        }

        // Quick tools grid
        item {
            var showTeleprompter by remember { mutableStateOf(false) }
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                listOf(
                    listOf("Auto cut", "Captions", "Remove BG"),
                    listOf("Retouch", "Teleprompter", "Photo editor")
                ).forEach { row ->
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { name ->
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    when (name) {
                                        "Teleprompter" -> showTeleprompter = true
                                        else -> onNewProject()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp, horizontal = 4.dp)
                            ) {
                                Text(name, fontSize = 11.sp, color = LeemColors.TextPrimary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                    }
                }
            }
            if (showTeleprompter) {
                var scriptText by remember { mutableStateOf("Welcome to LeemCut!\nSpeak clearly and look at the camera.\nYour free, watermark-free video editor.") }
                AlertDialog(
                    onDismissRequest = { showTeleprompter = false },
                    title = { Text("Teleprompter", color = LeemColors.TextPrimary) },
                    text = {
                        OutlinedTextField(
                            value = scriptText,
                            onValueChange = { scriptText = it },
                            modifier = Modifier.fillMaxWidth().height(160.dp),
                            label = { Text("Script") }
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { showTeleprompter = false }) { Text("Done", color = LeemColors.Mint) }
                    }
                )
            }
        }

        // Trending Templates Strip
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.TrendingUp, null, tint = LeemColors.Mint, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.home_trending),
                    style = MaterialTheme.typography.titleMedium,
                    color = LeemColors.TextPrimary
                )
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(trendingTemplates, key = { it.id }) { tpl ->
                    Surface(
                        modifier = Modifier
                            .width(176.dp)
                            .clickable { onUseTemplate(tpl) },
                        shape = RoundedCornerShape(14.dp),
                        color = LeemColors.Surface,
                        border = BorderStroke(1.dp, Color(tpl.accentColorHex).copy(alpha = 0.7f))
                    ) {
                        Column {
                            TemplateDemoPreview(template = tpl, height = 104.dp)
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = tpl.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LeemColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${tpl.clipCount} clips • ${tpl.filter.label}",
                                    fontSize = 10.sp,
                                    color = LeemColors.TextMuted,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.home_projects),
                style = MaterialTheme.typography.titleMedium,
                color = LeemColors.TextPrimary
            )
        }

        if (projects.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = LeemColors.Surface,
                    border = BorderStroke(1.dp, LeemColors.Border)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.MovieCreation,
                            contentDescription = null,
                            tint = LeemColors.TextMuted,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.home_no_projects),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LeemColors.TextMuted
                        )
                    }
                }
            }
        } else {
            items(projects, key = { it.id }) { project ->
                ProjectRowCard(
                    project = project,
                    onClick = { onOpenProject(project.id) },
                    onRename = { onRenameClick(project) },
                    onDuplicate = { onDuplicateProject(project.id) },
                    onDelete = { onDeleteProject(project.id) }
                )
            }
        }
    }
}

@Composable
private fun TemplatesTab(
    templates: List<TemplateItem>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onUseTemplate: (TemplateItem) -> Unit
) {
    val filtered = remember(templates, searchQuery) {
        if (searchQuery.isBlank()) templates
        else templates.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.category.contains(searchQuery, ignoreCase = true) ||
                it.description.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.home_search_templates), color = LeemColors.TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = LeemColors.Mint) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = LeemColors.Mint,
                unfocusedBorderColor = LeemColors.Border,
                focusedContainerColor = LeemColors.Surface,
                unfocusedContainerColor = LeemColors.Surface,
                focusedTextColor = LeemColors.TextPrimary,
                unfocusedTextColor = LeemColors.TextPrimary
            )
        )
        Spacer(Modifier.height(12.dp))
        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 48.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = LeemColors.TextMuted,
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (searchQuery.isBlank()) stringResource(R.string.home_no_projects) else "No templates match your search",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LeemColors.TextMuted
                    )
                }
            }
        } else
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(filtered, key = { it.id }) { tpl ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = LeemColors.Surface,
                    border = BorderStroke(1.dp, LeemColors.Border)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        TemplateDemoPreview(template = tpl, height = 148.dp)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(tpl.title, style = MaterialTheme.typography.titleMedium, color = LeemColors.TextPrimary)
                                Text(
                                    "${tpl.category} • ${tpl.durationSec}s • ${tpl.clipCount} clips • ${tpl.downloadableSizeKb} KB pack",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LeemColors.TextMuted
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(tpl.description, style = MaterialTheme.typography.bodyMedium, color = LeemColors.TextMuted)
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onUseTemplate(tpl) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LeemColors.Mint, contentColor = Color(0xFF042219))
                        ) {
                            Text(stringResource(R.string.home_use_template), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DraftsTab(
    drafts: List<ProjectData>,
    onOpenProject: (String) -> Unit,
    onRenameClick: (ProjectData) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (drafts.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.home_no_drafts),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LeemColors.TextMuted,
                    modifier = Modifier.padding(24.dp)
                )
            }
        } else {
            items(drafts, key = { it.id }) { draft ->
                ProjectRowCard(
                    project = draft,
                    onClick = { onOpenProject(draft.id) },
                    onRename = { onRenameClick(draft) },
                    onDuplicate = { onDuplicateProject(draft.id) },
                    onDelete = { onDeleteProject(draft.id) }
                )
            }
        }
    }
}

@Composable
private fun ProjectRowCard(
    project: ProjectData,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dateStr = remember(project.updatedAtMs) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(project.updatedAtMs))
    }
    val durSec = project.totalDurationMs / 1000L

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = LeemColors.Surface,
        border = BorderStroke(1.dp, LeemColors.Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(project.thumbnailColorHex)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = project.aspectRatio.label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = LeemColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${String.format(Locale.US, "%02d:%02d", durSec / 60, durSec % 60)} • $dateStr • ${project.tracks.sumOf { it.clips.size }} clips",
                    style = MaterialTheme.typography.labelSmall,
                    color = LeemColors.TextMuted
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = null, tint = LeemColors.TextMuted)
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(LeemColors.SurfaceElevated)
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.home_rename), color = LeemColors.TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.Edit, null, tint = LeemColors.Sky) },
                        onClick = { menuExpanded = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.home_duplicate), color = LeemColors.TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.FileCopy, null, tint = LeemColors.Mint) },
                        onClick = { menuExpanded = false; onDuplicate() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.home_delete), color = LeemColors.Rose) },
                        leadingIcon = { Icon(Icons.Default.Delete, null, tint = LeemColors.Rose) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}
