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
import com.markdownfox.app.about.LicencesScreen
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
import com.markdownfox.app.editor.panes.showsLineNumbers
import com.markdownfox.app.editor.preview.PreviewSession
import com.markdownfox.app.editor.sheets.DisplayFacts
import com.markdownfox.app.history.HistoryScreen
import com.markdownfox.app.markdown.edit.TextSelection
import com.markdownfox.app.navigator.NavigatorAction
import com.markdownfox.app.platform.PlatformActions
import com.markdownfox.app.preview.PreviewView
import com.markdownfox.app.settings.PreviewWrap
import com.markdownfox.app.settings.SettingsAction
import com.markdownfox.app.settings.SettingsReducer
import com.markdownfox.app.settings.SettingsRepository
import com.markdownfox.app.settings.SettingsScreen
import com.markdownfox.app.storage.StorageScreen
import com.markdownfox.app.text.EditOp
import com.markdownfox.app.theme.Theme
import com.markdownfox.app.themes.ThemeControls
import com.markdownfox.app.themes.ThemeLibrary
import com.markdownfox.app.themes.isDark
import com.markdownfox.app.themes.rememberPreviewLook
import java.util.concurrent.Executor

@Composable
internal fun EditorRoute(
    graph: AppGraph,
    previewPane: @Composable (PreviewHostState) -> Unit,
) {
    val vm = graph.editor
    val state by vm.uiState.collectAsState()
    val active by vm.activeDocument.collectAsState()
    val settings by graph.settings.settings.collectAsState()
    // Remembered once: EditorPanes hosts this with movableContentOf, so its identity must never change.
    val codePane = remember(vm) { codePaneFor(vm, graph.settings, graph.themes, graph.pasteExecutor) }
    val look = rememberPreviewLook(graph.themes, settings.previewThemeId, settings.appearance, graph.fonts.faceSource)
    val preview =
        PreviewHostState(
            document = active?.text,
            version = active?.text?.version ?: 0,
            // Read when the pane lands, outside composition: observing it here recomposed the whole
            // screen on every frame of a fling (PERF-13).
            anchorLine = vm.anchorLine::value,
            zoomPercent = state.previewZoom,
            // Editing off is read-only: no tap-to-edit keyboard on the page either.
            tapToEdit = settings.tapToEditPreview && state.editing,
            onAnchorLineChanged = { vm.onPaneTopLine(Pane.Preview, it) },
            onZoomChanged = {
                percent,
                pinching,
                ->
                vm.onAction(EditorAction.ZoomChanged(Pane.Preview, percent, pinching))
            },
            onEdit = { start, end, text -> previewEdit(vm, start, end, text) },
            onHeadingLongPress = { vm.onAction(EditorAction.Navigator(NavigatorAction.HeadingMenu(it))) },
            look = look,
            pageMode = settings.previewWrap == PreviewWrap.Page,
            noWrap = settings.previewWrap == PreviewWrap.NoWrap,
            readOnly = active?.open?.readOnly != null,
            renderer = state.preview.renderer,
            onTouched = { vm.onAction(EditorAction.PaneTouched(Pane.Preview)) },
            onRetry = { vm.onAction(EditorAction.RetryPreview) },
            onShowCode = { vm.onAction(EditorAction.SelectMode(ViewMode.Code)) },
        )
    EditorScreen(
        state = state,
        onAction = vm::onAction,
        codePane = codePane,
        previewPane = previewPane,
        previewState = preview,
        appearance = settings.appearance,
        themeControls = { DisplayThemeControls(graph, vm::onAction) },
        display =
            DisplayFacts(
                settings.appearance,
                graph.themes
                    .byId(settings.previewThemeId)
                    .size.base,
                settings.previewWrap,
            ),
        stripRows = settings.formattingBar,
        splitTyping = settings.splitTyping,
    )
}

@Composable
private fun DisplayThemeControls(
    graph: AppGraph,
    onAction: (EditorAction) -> Unit,
) {
    val settings by graph.settings.settings.collectAsState()
    val customs by graph.themes.themes.collectAsState()
    val all = remember(customs) { graph.themes.all() }
    ThemeControls(
        themes = all,
        selectedId = settings.previewThemeId,
        dark = isDark(settings.appearance),
        onSelect = { onAction(EditorAction.SetPreviewTheme(it)) },
        onEdit = { onAction(EditorAction.EditTheme(it)) },
    )
}

internal fun previewPaneFor(
    view: PreviewView,
    session: PreviewSession,
): @Composable (PreviewHostState) -> Unit = { state -> PreviewPaneHost(state, view, session) }

/**
 * The Code pane as the editor route hosts it: wrap and zoom from [vm]'s
 * state, and line numbers from [settingsRepository], read live so a change in
 * Settings reaches the open document's view at once. With [themes], fenced
 * code takes the Preview theme's code colours, so it looks the same in Code
 * and Preview; without, the default code colours.
 */
internal fun codePaneFor(
    vm: EditorViewModel,
    settingsRepository: SettingsRepository,
    themes: ThemeLibrary? = null,
    background: Executor,
): @Composable (Modifier) -> Unit =
    { modifier ->
        val active by vm.activeDocument.collectAsState()
        val state by vm.uiState.collectAsState()
        // Read here, not at open: Settings → Show line numbers applies to the open document at once.
        val settings by settingsRepository.settings.collectAsState()
        val codeTheme = themes?.let { rememberCodeTheme(it, settings.previewThemeId) }
        CodePaneHost(
            active,
            state.codeWrap,
            state.codeZoom,
            vm::attach,
            vm::detach,
            background,
            modifier,
            lineNumbers = showsLineNumbers(settings.lineNumbers, state.mode),
            editable = state.editing,
            codeTheme = codeTheme,
        )
    }

/** The Preview theme with [id], kept current as custom themes change. */
@Composable
private fun rememberCodeTheme(
    themes: ThemeLibrary,
    id: String,
): Theme {
    val customs by themes.themes.collectAsState()
    return remember(id, customs) { themes.byId(id) }
}

/** A Preview edit becomes a minimal source change through the editor surface (one undo step). */
private fun previewEdit(
    vm: EditorViewModel,
    start: Int,
    end: Int,
    text: String,
) {
    val doc = vm.active ?: return
    val snapshot = doc.text.snapshot()
    if (end > snapshot.length || start > end) return
    doc.surface.apply(
        listOf(EditOp(start, snapshot.subSequence(start, end), text)),
        TextSelection.caret(start + text.length),
    )
}
