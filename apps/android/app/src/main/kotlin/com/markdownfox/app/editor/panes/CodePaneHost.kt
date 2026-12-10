package com.markdownfox.app.editor.panes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.markdownfox.app.core.ui.SS
import com.markdownfox.app.core.ui.components.FastScrollState
import com.markdownfox.app.core.ui.components.fastScrollTouches
import com.markdownfox.app.document.ActiveDocument
import com.markdownfox.app.editor.EditorListener
import com.markdownfox.app.editor.EditorTheme
import com.markdownfox.app.editor.MarkdownCodeView
import com.markdownfox.app.editor.ViewMode
import com.markdownfox.app.editor.compose.MarkdownEditor
import com.markdownfox.app.text.TextDocument
import com.markdownfox.app.theme.SyntaxColors
import com.markdownfox.app.theme.Theme
import com.markdownfox.app.theme.ThemeVariant
import com.markdownfox.app.ui.ChromeFonts
import java.util.concurrent.Executor

/**
 * The real Code pane: `feature/editor`'s [MarkdownEditor] bound to the
 * document on screen. It is the content the screen hosts with
 * `movableContentOf`, so this one view instance travels between Code,
 * Split and the side-by-side layout (robustness §5a, rule 2).
 *
 * [onAttach] / [onDetach] tell the session which view programmatic edits
 * must go through; a new [document] (a reload, a resolved conflict, a
 * different file) re-attaches the same view. [lineNumbers] is whether
 * the gutter shows ([showsLineNumbers]); it changes in place.
 */
@Composable
fun CodePaneHost(
    document: ActiveDocument?,
    wrap: Boolean,
    zoomPercent: Int,
    onAttach: (MarkdownCodeView) -> Unit,
    onDetach: (MarkdownCodeView) -> Unit,
    /** Where large pastes are prepared: AppGraph's paste thread. */
    background: Executor,
    modifier: Modifier = Modifier,
    lineNumbers: Boolean = true,
    /** Whether editing is on; off keeps the Code view selectable but raises no keyboard. */
    editable: Boolean = true,
    /** The Preview theme, whose code colours fenced blocks use here too; null for the defaults. */
    codeTheme: Theme? = null,
) {
    val doc = document ?: return
    val holder = remember { ViewHolder() }
    // The fast-scroll thumb (ux-spec "Fast scroll"): shown by a scroll that follows a touch on this pane.
    val thumb = remember { FastScrollState() }
    var shown by remember { mutableStateOf<MarkdownCodeView?>(null) }
    val current = rememberUpdatedState(doc)
    Box(modifier.fastScrollTouches(thumb)) {
        CodePane(
            text = doc.text,
            wrap = wrap,
            zoomPercent = zoomPercent,
            lineNumbers = lineNumbers,
            listener = doc,
            background = background,
            modifier = Modifier.fillMaxSize(),
            codeTheme = codeTheme,
            editable = editable,
            onViewReady = { view ->
                holder.view = view
                shown = view
                onAttach(view)
            },
        )
        shown?.let { view -> CodeScrollThumb(view, { current.value.outline }, thumb) }
    }
    LaunchedEffect(doc) { holder.view?.let(onAttach) }
    DisposableEffect(Unit) {
        onDispose { holder.view?.let(onDetach) }
    }
}

/**
 * The Code pane's look in the app: [MarkdownEditor] over [text] with the
 * core/ui colours ([EditorTheme.fromColors]), the Preview theme's code
 * colours (`codeTheme`, so a fenced block looks the same in both views)
 * and the bundled code font ([ChromeFonts.codeTypeface]). [CodePaneHost] binds it to the open
 * document; the screenshot harness draws it over a sample, so the
 * screenshots show the colouring the app really draws.
 */
@Composable
internal fun CodePane(
    text: TextDocument,
    wrap: Boolean,
    zoomPercent: Int,
    modifier: Modifier = Modifier,
    lineNumbers: Boolean = true,
    listener: EditorListener? = null,
    background: Executor? = null,
    codeTheme: Theme? = null,
    editable: Boolean = true,
    onViewReady: (MarkdownCodeView) -> Unit = {},
) {
    val colors = SS.colors
    val theme =
        remember(colors, codeTheme) {
            val variant = if (colors.isDark) ThemeVariant.DARK else ThemeVariant.LIGHT
            EditorTheme.fromColors(
                colors,
                syntax =
                    codeTheme?.palette(variant)?.syntax ?: SyntaxColors.defaults(variant),
            )
        }
    val assets = LocalContext.current.assets
    val typeface = remember { ChromeFonts.codeTypeface(assets) }
    MarkdownEditor(
        document = text,
        modifier = modifier,
        theme = theme,
        wrap = wrap,
        zoomPercent = zoomPercent,
        typeface = typeface,
        lineNumbers = lineNumbers,
        listener = listener,
        background = background,
        editable = editable,
        onViewReady = onViewReady,
    )
}

/**
 * Whether the Code view draws its line numbers: Settings → Show line
 * numbers ([setting]) applies wherever the Code view shows, Split's Code
 * pane included (ux-spec "Settings"). [mode] is kept for callers and tests.
 */
@Suppress("UnusedParameter") // The rule once differed for Split; callers still pass the mode.
internal fun showsLineNumbers(
    setting: Boolean,
    mode: ViewMode,
): Boolean = setting

private class ViewHolder {
    var view: MarkdownCodeView? = null
}
