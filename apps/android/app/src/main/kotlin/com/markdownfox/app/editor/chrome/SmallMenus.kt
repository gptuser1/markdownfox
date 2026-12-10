package com.markdownfox.app.editor.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.markdownfox.app.R
import com.markdownfox.app.core.ui.SS
import com.markdownfox.app.editor.EditorAction
import com.markdownfox.app.editor.EditorOverlay
import com.markdownfox.app.editor.EditorUiState
import com.markdownfox.app.editor.MenuItem
import com.markdownfox.app.editor.ViewMode
import com.markdownfox.app.settings.CopyFormat
import com.markdownfox.app.ui.AppIcons

/** Long-press Save: Save as… · Autosave this file (on/off). */
@Composable
fun SaveMenu(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
) {
    val overlay = state.overlay as? EditorOverlay.SaveMenu
    DropdownMenu(expanded = overlay != null, onDismissRequest = {
        onAction(EditorAction.DismissOverlay)
    }, containerColor = SS.colors.chrome) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.save_as), style = SS.type.body, color = SS.colors.ink) },
            onClick = { onAction(EditorAction.ChooseMenuItem(MenuItem.SaveAs)) },
        )
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(R.string.save_menu_autosave_file),
                    style = SS.type.body,
                    color = SS.colors.ink,
                )
            },
            trailingIcon = {
                Switch(
                    checked = overlay?.autosaveThisFile == true,
                    onCheckedChange = null,
                    colors = inkSwitchColors(),
                )
            },
            onClick = { onAction(EditorAction.ToggleAutosaveThisFile) },
        )
    }
}

/**
 * The Copy chooser (ux-spec "Top bar"), anchored to Copy (or to ⋮ when Copy
 * has moved in there): Copy Markdown, the source exactly, and Copy formatted
 * text, for Gmail, Google Docs, Word…. The last-used choice is first, so a
 * copy stays two taps in the same place. Each row is a two-line, 56 dp item
 * that TalkBack reads as its title and what it is for.
 */
@Composable
fun CopyChooser(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
) {
    val chooser = state.overlay as? EditorOverlay.CopyChooser
    DropdownMenu(
        expanded = chooser != null,
        onDismissRequest = { onAction(EditorAction.DismissOverlay) },
        containerColor = SS.colors.chrome,
    ) {
        copyOrder(chooser?.first ?: state.copyFormat).forEach { format -> CopyRow(format, onAction) }
    }
}

/** The two copy choices, [first] on top. */
fun copyOrder(first: CopyFormat): List<CopyFormat> = listOf(first) + CopyFormat.entries.filter { it != first }

@Composable
private fun CopyRow(
    format: CopyFormat,
    onAction: (EditorAction) -> Unit,
) {
    val (title, hint, icon) =
        when (format) {
            CopyFormat.Markdown -> Triple(R.string.copy_markdown, R.string.copy_markdown_hint, AppIcons.code)
            CopyFormat.Formatted -> Triple(R.string.copy_formatted, R.string.copy_formatted_hint, AppIcons.preview)
        }
    DropdownMenuItem(
        text = {
            Column {
                Text(stringResource(title), style = SS.type.body, color = SS.colors.ink)
                Text(stringResource(hint), style = SS.type.meta, color = SS.colors.inkMuted)
            }
        },
        leadingIcon = { Icon(icon, contentDescription = null, tint = SS.colors.ink) },
        onClick = { onAction(EditorAction.CopyAs(format)) },
        modifier = Modifier.heightIn(min = CopyRowHeight).testTag("copy-${format.name.lowercase()}"),
    )
}

private val CopyRowHeight = 56.dp

/** Switches are ink, never red (ux-spec "Colour rule"). */
@Composable
fun inkSwitchColors() =
    SwitchDefaults.colors(
        checkedThumbColor = SS.colors.bg,
        checkedTrackColor = SS.colors.ink,
        uncheckedThumbColor = SS.colors.inkMuted,
        uncheckedTrackColor = SS.colors.segmentTrack,
        uncheckedBorderColor = SS.colors.border,
    )

/**
 * The top bar's mode button: one icon (the current mode's), which opens [ModeChooser].
 * Shared by the portrait header and the landscape bar. [iconOnly] is kept so both
 * call sites can pass their font-scale decision; the icon never changes size.
 */
@Composable
fun ModeButton(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
    @Suppress("UNUSED_PARAMETER") iconOnly: Boolean,
) {
    Box {
        IconButton(
            onClick = { onAction(EditorAction.OpenModeMenu) },
            modifier = Modifier.testTag("mode-button"),
        ) {
            Icon(
                modeIcon(state.mode),
                contentDescription = stringResource(R.string.view_mode),
                tint = SS.colors.ink,
            )
        }
        ModeChooser(state, onAction)
    }
}

/** The mode chooser: Code / Split / Preview, each keeping its original glyph. */
@Composable
fun ModeChooser(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
) {
    val chooser = state.overlay as? EditorOverlay.ModeMenu
    val modes = if (state.isMarkdown) ViewMode.entries else listOf(ViewMode.Code)
    DropdownMenu(
        expanded = chooser != null,
        onDismissRequest = { onAction(EditorAction.DismissOverlay) },
        containerColor = SS.colors.chrome,
    ) {
        modes.forEach { mode ->
            DropdownMenuItem(
                text = {
                    Text(
                        modeLabel(mode),
                        style = if (mode == state.mode) SS.type.bodyStrong else SS.type.body,
                        color = SS.colors.ink,
                    )
                },
                leadingIcon = {
                    Icon(
                        modeIcon(mode),
                        contentDescription = null,
                        tint = if (mode == state.mode) SS.colors.ink else SS.colors.inkMuted,
                        modifier = Modifier.size(SS.dimens.iconButton / 2),
                    )
                },
                onClick = { onAction(EditorAction.SelectMode(mode)) },
                modifier = Modifier.testTag("mode-${mode.name.lowercase()}"),
            )
        }
    }
}

/**
 * The top bar's edit toggle: the icon *is* the state — pencil while editing,
 * eye in read-only mode. Both bars share it.
 */
@Composable
fun EditButton(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
) {
    IconButton(
        onClick = { onAction(EditorAction.ToggleEditing) },
        modifier = Modifier.testTag("edit-toggle"),
    ) {
        Icon(
            if (state.editing) AppIcons.edit else AppIcons.preview,
            contentDescription =
                stringResource(if (state.editing) R.string.edit_on else R.string.edit_off),
            tint = if (state.editing) SS.colors.ink else SS.colors.inkMuted,
        )
    }
}

/**
 * The top bar's magnifier: opens the Navigator (outline, files and its search
 * field), and closes it again while it is open. The title used to carry this
 * tap; it is plain text now.
 */
@Composable
fun NavigatorButton(
    state: EditorUiState,
    onAction: (EditorAction) -> Unit,
) {
    val open = state.navigator != null
    IconButton(
        onClick = { onAction(EditorAction.NavigatorTapped) },
        modifier = Modifier.testTag("navigator-button"),
    ) {
        Icon(
            AppIcons.search,
            contentDescription =
                stringResource(if (open) R.string.close_navigator else R.string.open_navigator),
            tint = SS.colors.ink,
        )
    }
}
