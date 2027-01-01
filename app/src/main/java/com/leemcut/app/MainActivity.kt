package com.leemcut.app

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.leemcut.app.editor.EditorViewModel
import com.leemcut.app.localization.AppLanguage
import com.leemcut.app.localization.LanguageManager
import com.leemcut.app.ui.screens.AssetsScreen
import com.leemcut.app.ui.screens.EditorScreen
import com.leemcut.app.ui.screens.HomeScreen
import com.leemcut.app.ui.screens.LanguagePickerScreen
import com.leemcut.app.ui.screens.MediaPickerScreen
import com.leemcut.app.ui.theme.LeemCutTheme
import kotlinx.coroutines.launch

private enum class AppRoute { LANGUAGE, HOME, MEDIA_PICKER_NEW, MEDIA_PICKER_ADD, EDITOR, ASSETS }

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val languageManager = LanguageManager(applicationContext)

        setContent {
            val scope = rememberCoroutineScope()
            val selectedLanguage by languageManager.selectedLanguage.collectAsState(initial = AppLanguage.ENGLISH)
            val hasPicked by languageManager.hasPickedLanguage.collectAsState(initial = false)
            var currentRoute by remember(hasPicked) {
                mutableStateOf(if (hasPicked) AppRoute.HOME else AppRoute.LANGUAGE)
            }
            var pendingTemplate by remember { mutableStateOf<com.leemcut.app.data.TemplateItem?>(null) }
            val editorViewModel: EditorViewModel = viewModel()
            val projects by editorViewModel.projects.collectAsState()
            val templates by editorViewModel.templates.collectAsState()

            // Hardware/gesture back: one press = one step back. The editor and pickers
            // install their own inner handlers (which win) to close an open panel first.
            BackHandler(enabled = currentRoute != AppRoute.HOME && currentRoute != AppRoute.EDITOR) {
                when (currentRoute) {
                    AppRoute.LANGUAGE -> if (hasPicked) currentRoute = AppRoute.HOME else finish()
                    AppRoute.MEDIA_PICKER_NEW -> currentRoute = AppRoute.HOME
                    AppRoute.MEDIA_PICKER_ADD -> currentRoute = AppRoute.EDITOR
                    AppRoute.ASSETS -> currentRoute = AppRoute.HOME
                    else -> Unit
                }
            }

            LeemCutTheme(language = selectedLanguage) {
                when (currentRoute) {
                    AppRoute.LANGUAGE -> {
                        LanguagePickerScreen(
                            initialLanguage = selectedLanguage,
                            onLanguageConfirmed = { lang ->
                                scope.launch {
                                    languageManager.setLanguage(lang)
                                    currentRoute = AppRoute.HOME
                                }
                            }
                        )
                    }

                    AppRoute.HOME -> {
                        HomeScreen(
                            projects = projects,
                            templates = templates,
                            onNewProject = {
                                currentRoute = AppRoute.MEDIA_PICKER_NEW
                            },
                            onOpenProject = { id ->
                                editorViewModel.openProjectById(id)
                                currentRoute = AppRoute.EDITOR
                            },
                            onUseTemplate = { tpl ->
                                pendingTemplate = tpl
                                currentRoute = AppRoute.MEDIA_PICKER_NEW
                            },
                            onRenameProject = { id, name -> editorViewModel.renameProject(id, name) },
                            onDuplicateProject = { id -> editorViewModel.duplicateProject(id) },
                            onDeleteProject = { id -> editorViewModel.deleteProject(id) },
                            onOpenLanguagePicker = { currentRoute = AppRoute.LANGUAGE },
                            onOpenAssets = { currentRoute = AppRoute.ASSETS }
                        )
                    }

                    AppRoute.ASSETS -> {
                        AssetsScreen(
                            onBack = { currentRoute = AppRoute.HOME },
                            onUseTemplate = { tpl ->
                                pendingTemplate = tpl
                                currentRoute = AppRoute.MEDIA_PICKER_NEW
                            }
                        )
                    }

                    AppRoute.MEDIA_PICKER_NEW -> {
                        BackHandler {
                            pendingTemplate = null
                            currentRoute = AppRoute.HOME
                        }
                        MediaPickerScreen(
                            title = pendingTemplate?.let { "Pick Media for ${it.title}" } ?: "Select Photos & Videos",
                            onBack = {
                                pendingTemplate = null
                                currentRoute = AppRoute.HOME
                            },
                            onConfirmSelection = { selectedMedia ->
                                val tpl = pendingTemplate
                                if (tpl != null) {
                                    pendingTemplate = null
                                    editorViewModel.createFromTemplateWithMedia(tpl, selectedMedia) {
                                        currentRoute = AppRoute.EDITOR
                                    }
                                } else {
                                    editorViewModel.createProjectWithMedia(
                                        name = "Project ${projects.size + 1}",
                                        items = selectedMedia
                                    ) {
                                        currentRoute = AppRoute.EDITOR
                                    }
                                }
                            }
                        )
                    }

                    AppRoute.MEDIA_PICKER_ADD -> {
                        BackHandler { currentRoute = AppRoute.EDITOR }
                        MediaPickerScreen(
                            title = "Add Media",
                            onBack = { currentRoute = AppRoute.EDITOR },
                            onConfirmSelection = { selectedMedia ->
                                editorViewModel.addMediaItems(selectedMedia)
                                currentRoute = AppRoute.EDITOR
                            }
                        )
                    }

                    AppRoute.EDITOR -> {
                        EditorScreen(
                            viewModel = editorViewModel,
                            onAddMediaClick = { currentRoute = AppRoute.MEDIA_PICKER_ADD },
                            onBack = {
                                editorViewModel.refreshProjects()
                                currentRoute = AppRoute.HOME
                            }
                        )
                    }
                }
            }
        }
    }
}
