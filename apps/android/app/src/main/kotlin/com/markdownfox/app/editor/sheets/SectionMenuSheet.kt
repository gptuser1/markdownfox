package com.markdownfox.app.editor.sheets

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.markdownfox.app.R
import com.markdownfox.app.editor.EditorAction
import com.markdownfox.app.editor.EditorOverlay
import com.markdownfox.app.editor.chrome.copyOrder
import com.markdownfox.app.navigator.NavigatorAction
import com.markdownfox.app.settings.CopyFormat

/**
 * The section menu (ux-spec "Navigator"; J10 in two taps): Copy section as
 * Markdown · Copy section as formatted text (the last-used first, as in the
 * Copy chooser) · Select section · Export section…, with Select text instead
 * as its last row.
 */
@Composable
fun SectionMenuSheet(
    menu: EditorOverlay.SectionMenu,
    onAction: (EditorAction) -> Unit,
) {
    val nav = { action: NavigatorAction -> onAction(EditorAction.Navigator(action)) }
    SSSheet(onDismiss = { onAction(EditorAction.DismissOverlay) }) {
        SheetTitle(menu.heading)
        SheetBody(
            menu.nextHeading?.let {
                pluralStringResource(
                    R.plurals.section_lines_up_to,
                    menu.lineCount,
                    menu.lineCount,
                    it,
                )
            }
                ?: pluralStringResource(R.plurals.section_lines, menu.lineCount, menu.lineCount),
            muted = true,
        )
        // The same choice as the header's Copy, last-used first and filled.
        copyOrder(menu.copyFirst).forEachIndexed { index, format ->
            val label =
                when (format) {
                    CopyFormat.Markdown -> R.string.section_copy
                    CopyFormat.Formatted -> R.string.section_copy_formatted
                }
            SheetButton(stringResource(label), if (index == 0) Emphasis.Ink else Emphasis.Outline, {
                nav(NavigatorAction.CopySection(menu.headingLine, format))
            })
        }
        SheetButton(stringResource(R.string.section_select), Emphasis.Outline, {
            nav(NavigatorAction.SelectSection(menu.headingLine))
        })
        SheetButton(stringResource(R.string.section_export), Emphasis.Outline, {
            nav(NavigatorAction.ExportSection(menu.headingLine))
        })
        SheetButton(
            stringResource(R.string.section_select_text),
            Emphasis.Quiet,
            { onAction(EditorAction.DismissOverlay) },
        )
    }
}
