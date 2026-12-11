package com.markdownfox.app.editor.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.markdownfox.app.R
import com.markdownfox.app.core.ui.SS
import com.markdownfox.app.editor.EditorAction
import com.markdownfox.app.editor.EditorOverlay
import com.markdownfox.app.editor.EditorUiState
import com.markdownfox.app.folder.FolderAction
import com.markdownfox.app.ui.AppIcons

/** The title's minimum width; Save leaves it this much before taking more (UX2-1). */
internal val TitleMinWidth = 120.dp
private val ProgressHeight = 2.dp

/** Above this font scale the portrait header's two lines fold into one (UX-7). */
const val PORTRAIT_COMPACT_FONT_SCALE = 1.5f

/** Above this font scale the 48 dp landscape bar's title folds into one line (UX-7). */
const val LANDSCAPE_COMPACT_FONT_SCALE = 1.3f

/**
 * The 56 dp header (docs/ux-spec.md, "Top bar"): ≡ · title · search · mode
 * · edit · Save · ⋮, with the reading-position line as its bottom hairline.
 * The title keeps 120 dp and truncates before it can push the actions out.
 *
 * It paints the status-bar strip above itself in the chrome colour (UX-27)
 * and grows taller with the font rather than letting its two lines bleed
 * out (UX-7); above [PORTRAIT_COMPACT_FONT_SCALE] the two lines fold into
 * one ([TitleBlock]).
 */
@Composable
fun TopBar(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.background(SS.colors.chrome).statusBarsPadding()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = SS.dimens.topBar)
                    .padding(start = SS.dimens.grid, end = SS.dimens.grid),
        ) {
            FolderButtonView(onAction)
            TitleBlock(
                state,
                onAction,
                Modifier.weight(1f).widthIn(min = TitleMinWidth),
                compact = LocalDensity.current.fontScale > PORTRAIT_COMPACT_FONT_SCALE,
            )
            TopBarActions(state, onAction)
        }
        ReadingLine(state.readingFraction)
    }
}

/**
 * The `≡` itself, shared by the portrait header and the landscape bar. It is
 * always there — with no folder it opens the drawer's empty state, which is
 * where "Open folder" lives.
 */
@Composable
fun FolderButtonView(onAction: (EditorAction) -> Unit) {
    IconButton(onClick = { onAction(EditorAction.Folder(FolderAction.OpenDrawer)) }) {
        Icon(AppIcons.menu, stringResource(R.string.open_folder_drawer), tint = SS.colors.ink)
    }
}

/** Search, the view controls, Save and ⋮: shared by both bars. */
@Composable
fun RowScope.TopBarActions(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
) {
    // The magnifier leads, then the two view controls, then Save and ⋮. Copy
    // lives in ⋮ ("Copy as…"), so the header spends no 48 dp on it.
    NavigatorButton(state, onAction)
    ModeButton(state, onAction)
    EditButton(state, onAction)
    // Save sits before ⋮. The slot keeps a fixed width so neither moves
    // between states, and its content is right-aligned against ⋮, so the
    // slack falls on the title side, where it reads as title space.
    SaveSlot(
        button = state.save.button,
        onTap = { onAction(EditorAction.SaveTapped) },
        onLongPress = { onAction(EditorAction.SaveLongPressed) },
        // The Row measures Save before ⋮, the three view buttons and the
        // weighted title, so Save's room still includes them: leave them their
        // 48 dp each and the title its minimum.
        reserve = TitleMinWidth + SS.dimens.iconButton * 4,
    )
    Box {
        IconButton(onClick = { onAction(EditorAction.OpenMenu) }) {
            Icon(AppIcons.more, stringResource(R.string.more), tint = SS.colors.ink)
        }
        OverflowMenu(
            expanded = state.overlay == EditorOverlay.Menu,
            onChoose = { onAction(EditorAction.ChooseMenuItem(it)) },
            onDismiss = { onAction(EditorAction.DismissOverlay) },
            unsavedCount = state.folder?.unsavedCount ?: 0,
            picturesNeedFolder = state.preview.picturesNeedFolder,
            history =
                MenuHistoryState(
                    canUndo = state.canUndo,
                    canRedo = state.canRedo,
                    onUndo = { onAction(EditorAction.MenuHistory(redo = false)) },
                    onRedo = { onAction(EditorAction.MenuHistory(redo = true)) },
                    onView = { onAction(EditorAction.OpenView(highlight = null)) },
                    onTidy = { onAction(EditorAction.TidyTapped) },
                ),
        )
        SaveMenu(state, onAction)
        ExportChooser(state, onAction)
        // "Copy as…" in ⋮ opens this chooser.
        CopyChooser(state, onAction)
    }
}

/** The header's bottom hairline, doubling as a neutral 2 dp reading-position line. */
@Composable
fun ReadingLine(fraction: Float) {
    Box(Modifier.fillMaxWidth().height(ProgressHeight).background(SS.colors.border)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(ProgressHeight).background(SS.colors.gutter))
    }
}
