package com.markdownfox.app.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.markdownfox.app.R
import com.markdownfox.app.core.ui.SS
import com.markdownfox.app.editor.chrome.EditorBannerView
import com.markdownfox.app.editor.chrome.FolderButton
import com.markdownfox.app.editor.chrome.LandscapeBar
import com.markdownfox.app.editor.chrome.TopBar
import com.markdownfox.app.editor.chrome.stripDocumentFor
import com.markdownfox.app.editor.panes.EditorPanes
import com.markdownfox.app.editor.panes.PreviewHostState
import com.markdownfox.app.editor.preview.PreviewStripKeys
import com.markdownfox.app.editor.sheets.DisplayFacts
import com.markdownfox.app.editor.sheets.EditorOverlays
import com.markdownfox.app.editor.sheets.MessageBar
import com.markdownfox.app.editor.sheets.ThemeControlsPlaceholder
import com.markdownfox.app.editor.sheets.TooLargeMessage
import com.markdownfox.app.find.FindBar
import com.markdownfox.app.folder.FolderAction
import com.markdownfox.app.folder.FolderEmptyPanel
import com.markdownfox.app.folder.FolderPanel
import com.markdownfox.app.navigator.NavigatorSheet
import com.markdownfox.app.settings.Appearance
import com.markdownfox.app.settings.SplitTyping
import com.markdownfox.app.ui.strip.FormattingStrip
import com.markdownfox.app.ui.strip.StripLayout
import com.markdownfox.app.ui.strip.StripMode
import com.markdownfox.app.ui.strip.StripRows
import kotlin.math.roundToInt

/** The folder panel docks from this width (ux-spec "Layouts"). */
private val DockedWidth = 840.dp
private val PanelWidth = 300.dp
private val DrawerWidth = 320.dp

/** A window this short is a phone on its side: one 48 dp bar, no bottom bar. */
private val LandscapeMaxHeight = 480.dp

/** Above this font scale the switcher goes icon-only and Copy moves into ⋮. */
private const val LARGE_FONT_SCALE = 1.5f

/**
 * The editor screen: a pure `(state, onAction)` composable, so it renders
 * under Robolectric in every state. The panes are slots: [codePane] is the
 * `MarkdownEditor` in the app and a stand-in in tests; [previewPane] is
 * the `feature/preview` host, and [themeControls] the `core/theme`
 * pickers inside Display. Both default to placeholders. [stripRows] is
 * Settings → Formatting bar; the strip falls back to one row in landscape
 * and on a short window ([StripLayout.rowsFor]). [splitTyping] is Settings →
 * When typing in Split.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
    codePane: @Composable (Modifier) -> Unit,
    previewPane: @Composable (PreviewHostState) -> Unit,
    previewState: PreviewHostState,
    appearance: Appearance,
    modifier: Modifier = Modifier,
    themeControls: @Composable () -> Unit = { ThemeControlsPlaceholder() },
    display: DisplayFacts = DisplayFacts(appearance),
    stripRows: StripRows = StripRows.One,
    splitTyping: SplitTyping = SplitTyping.EditedPane,
) {
    val imeVisible = WindowInsets.isImeVisible
    LaunchedEffect(imeVisible) { onAction(EditorAction.ImeVisibilityChanged(imeVisible)) }
    BackHandler(enabled = !EditorReducer.backLeaves(state)) { onAction(EditorAction.BackPressed) }
    val largeFont = LocalDensity.current.fontScale > LARGE_FONT_SCALE
    BoxWithConstraints(modifier.fillMaxSize().background(SS.colors.bg)) {
        val landscape = maxWidth > maxHeight && maxHeight < LandscapeMaxHeight
        val docked = maxWidth >= DockedWidth && state.folder != null
        val layout = ScreenLayout(landscape, docked, imeVisible, largeFont, stripRows, wide = maxWidth > maxHeight)
        val drawerOpen = !docked && state.folderDrawer
        val behindDrawer = if (drawerOpen) Modifier.clearAndSetSemantics {} else Modifier
        // One progress for the whole drawer movement: the panel slides in on it and the
        // editor behind is pushed along with it (SquircleCE's drawer, ux-spec "Drawer").
        val drawerSlide = remember { Animatable(0f) }
        LaunchedEffect(state.folderDrawer, docked) {
            val target = if (state.folderDrawer && !docked) 1f else 0f
            drawerSlide.animateTo(target, tween(DRAWER_MILLIS, easing = FastOutSlowInEasing))
        }
        val density = LocalDensity.current
        val drawerPx = with(density) { minOf(DrawerWidth.toPx(), maxWidth.toPx()) }
        Row(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                // Read in the layout phase, so a moving drawer re-places the editor without
                // recomposing it. The push is a fraction of the drawer's width: depth, not a
                // second screen sliding away.
                .offset { IntOffset((drawerPx * DRAWER_PUSH * drawerSlide.value).roundToInt(), 0) }
                .then(behindDrawer),
        ) {
            if (docked && !state.folder.panelCollapsed) {
                FolderPanel(
                    state.folder,
                    { onAction(EditorAction.Folder(it)) },
                    Modifier.width(PanelWidth).statusBarsPadding(),
                )
                VerticalDivider(thickness = SS.dimens.hairline, color = SS.colors.border)
            }
            EditorColumn(state, onAction, layout, codePane, previewPane, previewState, splitTyping, Modifier.weight(1f))
        }
        if (!docked) Drawer(state, onAction, drawerSlide, drawerPx)
    }
    EditorOverlays(state, display, onAction, themeControls)
}

/** The layout facts every part of the screen agrees on. */
private data class ScreenLayout(
    val landscape: Boolean,
    val docked: Boolean,
    val imeVisible: Boolean,
    val largeFont: Boolean,
    /** Settings → Formatting bar, before the fallback. */
    val stripRows: StripRows = StripRows.One,
    /** Wider than tall: any landscape window, which always gets a one-row strip. */
    val wide: Boolean = landscape,
)

@Suppress("LongParameterList") // The screen's slots, passed straight through.
@Composable
private fun EditorColumn(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
    layout: ScreenLayout,
    codePane: @Composable (Modifier) -> Unit,
    previewPane: @Composable (PreviewHostState) -> Unit,
    previewState: PreviewHostState,
    splitTyping: SplitTyping,
    modifier: Modifier,
) {
    Column(modifier.fillMaxHeight()) {
        Header(state, onAction, layout)
        state.banner?.let { EditorBannerView(it, state.title, onAction) }
        state.find?.let { FindBar(it, { action -> onAction(EditorAction.Find(action)) }) }
        // The panes and the footer share this room, so the strip's rows are chosen from it.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val rows = stripRowsFor(layout, maxHeight)
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val tooLarge = state.tooLarge
                    if (tooLarge != null) {
                        TooLargeMessage(tooLarge)
                    } else {
                        EditorPanes(state, onAction, codePane, previewPane, previewState, splitTyping)
                    }
                    state.navigator?.let { nav ->
                        // Below the header, so the title, the unsaved dot and Save stay visible.
                        NavigatorSurface {
                            NavigatorSheet(nav, { action -> onAction(EditorAction.Navigator(action)) }, it)
                        }
                    }
                    state.message?.let { MessageBar(it, onAction, Modifier.align(Alignment.BottomCenter)) }
                }
                Footer(state, onAction, layout, rows)
            }
        }
    }
}

/**
 * The strip's rows: the setting, unless the window is landscape or the
 * editor would be left under [StripLayout.minEditorAboveTwoRows] above two
 * rows. [room] is what the panes and the footer share. The keyboard's
 * height is the largest of where it is, where it started and where it is
 * going, so the answer holds for the whole of its slide and the strip never
 * changes rows mid-animation; and it is a derived state, so a keyboard
 * frame recomposes nothing unless the answer changes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun stripRowsFor(
    layout: ScreenLayout,
    room: Dp,
): StripRows {
    val density = LocalDensity.current
    val key = SS.dimens.key
    val ime = WindowInsets.ime
    val source = WindowInsets.imeAnimationSource
    val target = WindowInsets.imeAnimationTarget
    val rows by remember(layout.stripRows, layout.wide, room, density, key) {
        derivedStateOf {
            val keyboard = maxOf(ime.getBottom(density), source.getBottom(density), target.getBottom(density))
            val oneRow = room - with(density) { keyboard.toDp() } - key
            StripLayout.rowsFor(layout.stripRows, layout.wide, oneRow, key)
        }
    }
    return rows
}

@Composable
private fun Header(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
    layout: ScreenLayout,
) {
    val folder = state.folder
    // UX2-4: docked, the ≡ collapses and restores the panel, so it is never stuck open.
    // Everywhere else ≡ is always there: with no folder it opens the drawer's empty
    // state, which is where "Open folder" lives.
    val folderButton =
        when {
            folder == null -> FolderButton.OpenDrawer
            !layout.docked -> FolderButton.OpenDrawer
            folder.panelCollapsed -> FolderButton.ShowPanel
            else -> FolderButton.HidePanel
        }
    when {
        // Landscape with the keyboard while editing: the header steps aside; the strip carries name, dot and Save.
        layout.landscape && layout.imeVisible && state.editing ->
            Box(Modifier.background(SS.colors.chrome).statusBarsPadding())

        // Both bars paint the status-bar strip in the chrome colour themselves (UX-27).
        layout.landscape -> LandscapeBar(state, onAction, folderButton, layout.largeFont)

        else -> TopBar(state, onAction, folderButton, layout.largeFont)
    }
}

@Composable
private fun Footer(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
    layout: ScreenLayout,
    rows: StripRows,
) {
    // Read-only browsing has no bottom bar. The mode switch now lives in the top bar.
    if (!state.editing) {
        Box(Modifier.navigationBarsPadding())
        return
    }
    // Editing is on: the strip stays resident, whether or not the keyboard is up.
    val strip =
        state.strip.copy(
            mode = if (state.previewTyping) StripMode.Preview else StripMode.Code,
            canUndo = state.canUndo || state.strip.canUndo,
            // In landscape with the keyboard the header stepped aside, so the strip carries the header's document.
            document = if (layout.landscape && layout.imeVisible) stripDocumentFor(state) else null,
        )
    FormattingStrip(
        state = strip,
        onKey = { onAction(EditorAction.StripKeyTapped(it)) },
        onSymbol = { onAction(EditorAction.SymbolTapped(it)) },
        onCursor = { onAction(EditorAction.CursorStepped(it)) },
        onBlock = { onAction(EditorAction.BlockChosen(it)) },
        onSave = { onAction(EditorAction.SaveTapped) },
        onTableAction = { action ->
            onAction(EditorAction.Table(PreviewStripKeys.tableOp(action)))
        },
        // One inset, always: the larger of the navigation bar and the keyboard. Switching
        // between the two made the strip jump to the keyboard's height the moment a tap
        // raised it, which read as a second bar sliding out. A floating keyboard sits off
        // the bottom, so its inset is zero and the strip stays put.
        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
        rows = rows,
    )
}

/**
 * The modal folder drawer on phones and small tablets. To TalkBack it is a
 * pane titled with the folder's name (UX-13); the scrim is a "Close the
 * file list" button, and the editor behind is hidden from accessibility
 * while the drawer is open, so swiping cannot wander out of the drawer.
 * With no folder open it is the way in: a titled pane with "Open folder".
 */
@Composable
private fun Drawer(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
    slide: Animatable<Float, AnimationVector1D>,
    panelPx: Float,
) {
    // Stays composed for the close animation, then goes away; while the drawer is shut
    // nothing of it is in the tree. Keyed on the flag so the check sees the new state.
    val open = state.folderDrawer
    val present by remember(open) { derivedStateOf { open || slide.value > 0f } }
    if (!present) return
    val folder = state.folder
    val emptyTitle = stringResource(R.string.folder_empty_title)
    val close = { onAction(EditorAction.Folder(FolderAction.CloseDrawer)) }
    val closeLabel = stringResource(R.string.close_folder_drawer)
    Box(Modifier.fillMaxSize()) {
        // The scrim deepens as the panel comes in, so the two move as one. Drawn on the
        // draw phase: a moving drawer repaints this, it never recomposes the panel.
        val scrim =
            if (state.folderDrawer) {
                Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = closeLabel,
                    onClick = close,
                ).semantics { contentDescription = closeLabel }
            } else {
                Modifier
            }
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { drawRect(Color.Black, alpha = SCRIM_ALPHA * slide.value) }
                .then(scrim),
        )
        // The panel swallows taps on its empty areas, so only the scrim closes the
        // drawer; a gesture detector does that without making the panel a button.
        val panel =
            Modifier
                .width(DrawerWidth)
                .offset { IntOffset((-panelPx * (1f - slide.value)).roundToInt(), 0) }
                .pointerInput(Unit) { detectTapGestures { } }
                .semantics { paneTitle = folder?.name ?: emptyTitle }
                .statusBarsPadding()
                .navigationBarsPadding()
        if (folder != null) {
            FolderPanel(folder, { onAction(EditorAction.Folder(it)) }, panel)
        } else {
            FolderEmptyPanel(panel, onOpen = { onAction(EditorAction.Folder(FolderAction.OpenAnotherFolder)) })
        }
    }
}

private const val SCRIM_ALPHA = 0.32f

/** How far the editor is pushed aside while the drawer is open, as a share of its width. */
private const val DRAWER_PUSH = 0.2f

private const val DRAWER_MILLIS = 280

/** From this width the Navigator is a popover under the title, not a sheet across the pane. */
private val NavigatorPopoverFrom = 600.dp
private val NavigatorPopoverWidth = 420.dp
private val NavigatorPopoverMaxHeight = 560.dp

/**
 * Where the Navigator sits in the pane area below the header. On a phone
 * it fills that area down to the mode bar, so it reads as a deliberate
 * surface: capped at its content's height it stopped part way over the
 * editor and looked like a layout fault. On a tablet it is a 420 dp
 * popover under the title (ux-spec "Navigator").
 */
@Composable
private fun NavigatorSurface(sheet: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= NavigatorPopoverFrom) {
            sheet(
                Modifier
                    .width(NavigatorPopoverWidth)
                    .heightIn(max = NavigatorPopoverMaxHeight),
            )
        } else {
            sheet(Modifier.fillMaxSize())
        }
    }
}
