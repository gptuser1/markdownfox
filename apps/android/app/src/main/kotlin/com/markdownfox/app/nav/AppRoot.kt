package com.markdownfox.app.nav

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.markdownfox.app.AppGraph
import com.markdownfox.app.about.AboutScreen
import com.markdownfox.app.about.Licence
import com.markdownfox.app.about.LicencesRoute
import com.markdownfox.app.conflict.CompareAction
import com.markdownfox.app.conflict.CompareScreen
import com.markdownfox.app.conflict.MergeAction
import com.markdownfox.app.conflict.MergeResolveScreen
import com.markdownfox.app.editor.EditorAction
import com.markdownfox.app.editor.EditorScreen
import com.markdownfox.app.editor.EditorViewModel
import com.markdownfox.app.editor.Pane
import com.markdownfox.app.editor.ViewMode
import com.markdownfox.app.editor.panes.CodePaneHost
import com.markdownfox.app.editor.panes.PreviewHostState
import com.markdownfox.app.editor.panes.PreviewPaneHost
import com.markdownfox.app.editor.panes.PreviewPlaceholder
import com.markdownfox.app.editor.preview.PreviewSession
import com.markdownfox.app.editor.sheets.DisplayFacts
import com.markdownfox.app.history.HistoryScreen
import com.markdownfox.app.markdown.edit.TextSelection
import com.markdownfox.app.navigator.NavigatorAction
import com.markdownfox.app.platform.PlatformActions
import com.markdownfox.app.preview.PreviewView
import com.markdownfox.app.settings.SettingsAction
import com.markdownfox.app.settings.SettingsReducer
import com.markdownfox.app.settings.SettingsScreen
import com.markdownfox.app.storage.StorageScreen
import com.markdownfox.app.text.EditOp
import com.markdownfox.app.themes.ThemeControls
import com.markdownfox.app.themes.isDark
import com.markdownfox.app.themes.rememberPreviewLook

/**
 * The app's composition: the editor always, with any other screen drawn
 * over it. Keeping the editor composed means the Code view (and, later,
 * the WebView) survives a visit to Settings or History with its cursor,
 * scroll and keyboard state intact.
 *
 * @param previewView the Activity's one Preview WebView; null draws a stand-in (tests without a WebView).
 * @param previewPane overrides the Preview slot entirely, for tests.
 */
@Composable
fun AppRoot(
    graph: AppGraph,
    platform: PlatformActions,
    versionName: String,
    licences: () -> List<Licence>,
    previewView: PreviewView? = null,
    previewPane: (@Composable (PreviewHostState) -> Unit)? = null,
) {
    val screens by graph.screens.screens.collectAsState()
    // Remembered once: EditorPanes hosts this with movableContentOf, so its identity must never change.
    val pane =
        remember(previewView, previewPane) {
            previewPane ?: previewView?.let { view -> previewPaneFor(view, graph.editor.preview) }
                ?: { PreviewPlaceholder(it) }
        }
    Box(Modifier.fillMaxSize()) {
        EditorRoute(graph, pane)
        ScreenOver(screens.last(), graph, platform, versionName, licences)
        if (screens.size > 1) BackHandler { graph.screens.pop() }
    }
    EditorEffectsHost(graph, platform)
}

/** Whatever screen is on top of the editor, drawn over it. */
@Composable
private fun ScreenOver(
    screen: AppScreen,
    graph: AppGraph,
    platform: PlatformActions,
    versionName: String,
    licences: () -> List<Licence>,
) {
    when (screen) {
        AppScreen.Editor -> {
            Unit
        }

        AppScreen.Settings -> {
            SettingsRoute(graph)
        }

        AppScreen.Storage -> {
            StorageRoute(graph)
        }

        AppScreen.History -> {
            HistoryRoute(graph)
        }

        AppScreen.About -> {
            AboutScreen(versionName, platform::openSource, {
                graph.screens.push(AppScreen.Licences)
            }, { graph.screens.pop() })
        }

        AppScreen.Licences -> {
            LicencesRoute(licences(), { graph.screens.pop() })
        }

        AppScreen.Merge -> {
            MergeRoute(graph.editor, graph.screens)
        }

        AppScreen.Compare -> {
            CompareRoute(graph.editor, graph.screens)
        }

        AppScreen.Viewer -> {
            ViewerRoute(graph)
        }

        AppScreen.ThemeEditor -> {
            ThemeEditorRoute(graph, platform)
        }

        AppScreen.FontPicker -> {
            FontPickerRoute(graph)
        }
    }
}

@Composable
private fun SettingsRoute(graph: AppGraph) {
    val settings by graph.settings.settings.collectAsState()
    val breakdown = graph.accountant.lastKnown
    LaunchedEffect(Unit) { graph.accountant.measure() }
    SettingsScreen(
        settings = settings,
        storageSummary =
            breakdown?.let {
                com.markdownfox.app.storage
                    .bytesText(it.totalBytes)
            },
        onAction = { action ->
            when (action) {
                SettingsAction.Back -> graph.screens.pop()
                SettingsAction.OpenStorage -> graph.screens.push(AppScreen.Storage)
                SettingsAction.OpenAbout -> graph.screens.push(AppScreen.About)
                else -> graph.settings.update { SettingsReducer.reduce(it, action) }
            }
        },
    )
}

@Composable
private fun StorageRoute(graph: AppGraph) {
    val vm = graph.storage
    val state by vm.state.collectAsState()
    LaunchedEffect(Unit) { vm.load() }
    StorageScreen(state, vm::onAction)
}

@Composable
private fun HistoryRoute(graph: AppGraph) {
    val vm = graph.history
    val state by vm.state.collectAsState()
    LaunchedEffect(Unit) { vm.load() }
    HistoryScreen(state, vm::onAction)
}

@Composable
private fun MergeRoute(
    vm: EditorViewModel,
    screens: ScreenStack,
) {
    val state by vm.conflicts.merge.collectAsState()
    val merge = state ?: return
    MergeResolveScreen(merge, onAction = { action ->
        when (action) {
            is MergeAction.Choose -> vm.conflicts.chooseOverlap(action.choice)
            is MergeAction.Show -> vm.conflicts.showOverlap(action.index)
            is MergeAction.EditByHand -> vm.conflicts.editOverlap(action.editing)
            MergeAction.Done -> vm.conflicts.finishMerge().also { screens.popToEditor() }
            MergeAction.Back -> screens.pop()
        }
    })
}

@Composable
private fun CompareRoute(
    vm: EditorViewModel,
    screens: ScreenStack,
) {
    val state by vm.conflicts.compare.collectAsState()
    val compare = state ?: return
    CompareScreen(compare, onAction = { action ->
        when (action) {
            is CompareAction.SetView -> vm.conflicts.setCompareView(action.view)
            CompareAction.KeepTheirs -> vm.onAction(EditorAction.KeepTheirs).also { screens.popToEditor() }
            CompareAction.Merge -> screens.pop().also { vm.onAction(EditorAction.MergeMine) }
            CompareAction.Back -> screens.pop()
        }
    })
}
