package com.markdownfox.app.calm

import android.view.View
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.markdownfox.app.editor.EditorUiState
import com.markdownfox.app.editor.ViewMode
import com.markdownfox.app.fixtures.Samples
import com.markdownfox.app.folder.FolderEntryRow
import com.markdownfox.app.folder.FolderUiState
import com.markdownfox.app.ui.EditorFor
import com.markdownfox.app.ui.Themed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * Rubric #2, Calm: "At rest only two bars are visible. No control appears
 * until it applies (folder button, zoom chip, Save all, formatting strip).
 * There are no dialogs on the happy path." Every state the rubric names is
 * rendered here and its visible chrome counted: each control a finger can
 * tap, by its TalkBack name, and the bars they sit in (controls whose
 * centres share a row). The expectations are docs/ux-spec.md's "Chrome".
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp-420dpi")
class ChromeCountTest {
    @get:Rule val rule = createComposeRule()

    private lateinit var view: View

    private fun show(
        state: EditorUiState,
        fontScale: Float = 1f,
    ) {
        rule.setContent {
            view = LocalView.current
            Themed(dark = false, fontScale) { EditorFor(state) }
        }
    }

    /** The keyboard comes up, as the system reports it. */
    private fun raiseKeyboard() {
        rule.runOnIdle {
            val insets =
                WindowInsetsCompat
                    .Builder()
                    .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, KEYBOARD_PX))
                    .setVisible(WindowInsetsCompat.Type.ime(), true)
                    .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        rule.waitForIdle()
    }

    private data class Control(
        val label: String,
        val centreY: Float,
        val left: Float,
    )

    /** Every visible tappable control, top to bottom, named as TalkBack names it; the title is "Title". */
    private fun controls(): List<Control> =
        rule
            .onAllNodes(hasClickAction())
            .fetchSemanticsNodes()
            .filter { it.boundsInRoot.width > 0f && it.boundsInRoot.height > 0f }
            .map { node ->
                val label =
                    node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                        ?: node.config
                            .getOrNull(SemanticsProperties.Text)
                            ?.joinToString { it.text }
                            .orEmpty()
                val title = Samples.saved.title
                val name = if (label.startsWith(title) || label.startsWith("invoice")) TITLE else label
                Control(name, node.boundsInRoot.center.y, node.boundsInRoot.left)
            }.let { all ->
                // Reading order: bar by bar, then left to right.
                val rowGap = with(rule.density) { ROW_GAP_DP * density }
                all.sortedWith(compareBy({ (it.centreY / rowGap).toInt() }, { it.left }))
            }

    /** Rows of controls: what the eye reads as a bar. */
    private fun bars(controls: List<Control>): Int {
        val rowGap = with(rule.density) { ROW_GAP_DP * density }
        var bars = 0
        var last = Float.NEGATIVE_INFINITY
        for (c in controls) {
            if (abs(c.centreY - last) > rowGap) bars++
            last = c.centreY
        }
        return bars
    }

    private fun labels() = controls().map { it.label }

    private fun assertNoDialog() {
        assertTrue("a dialog is up", rule.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty())
        assertTrue("a popup is up", rule.onAllNodes(isPopup()).fetchSemanticsNodes().isEmpty())
    }

    private fun assertRest(expected: List<String>) {
        val controls = controls()
        assertEquals(expected, controls.map { it.label })
        assertEquals("bars at rest", 1, bars(controls))
        assertNoDialog()
    }

    // At rest in browsing: one bar, eight controls, in every mode. The strip only
    // appears while editing, so the resting chrome is the header alone.

    @Test
    fun `at rest in Code the header is the only bar`() {
        show(Samples.saved)
        assertRest(REST)
    }

    @Test
    fun `at rest in Split the header is the only bar`() {
        show(Samples.saved.copy(mode = ViewMode.Split))
        assertRest(REST)
    }

    @Test
    fun `at rest in Preview the header is the only bar`() {
        show(Samples.saved.copy(mode = ViewMode.Preview))
        assertRest(REST)
    }

    @Test
    fun `unsaved changes the Save control, never adds one`() {
        show(Samples.unsaved)
        assertRest(listOf(OPEN_FOLDER, TITLE, NAVIGATOR, VIEW_MODE, EDIT_OFF, "Save", COPY, MORE))
    }

    // Editing: the strip joins the header; the header keeps its order.

    @Test
    fun `editing keeps the header and adds the strip below it`() {
        show(Samples.unsaved.copy(editing = true))
        val controls = controls()
        val labels = controls.map { it.label }
        assertEquals(listOf(OPEN_FOLDER, TITLE, NAVIGATOR, VIEW_MODE, EDIT_ON, "Save", COPY, MORE), labels.take(8))
        assertTrue("Bold" in labels && "Undo" in labels)
        assertFalse("the mode bar is gone", SPLIT in labels || PREVIEW in labels)
        assertEquals("bars while typing", 2, bars(controls))
        assertNoDialog()
    }

    // Folder mode: ≡ is always there; Save all only while something is unsaved.

    private fun folder(dirty: Boolean) =
        FolderUiState(
            "product-docs",
            "t",
            listOf(FolderEntryRow("a", "notes.md", 0, false, dirty = dirty)),
            1,
            unsavedCount = if (dirty) 1 else 0,
        )

    @Test
    fun `folder mode adds only the folder button`() {
        show(Samples.saved.copy(folder = folder(dirty = false)))
        assertRest(listOf(OPEN_FOLDER, TITLE, NAVIGATOR, VIEW_MODE, EDIT_OFF, ALL_SAVED, COPY, MORE))
    }

    @Test
    fun `folder mode with unsaved files adds no Save all to the bars`() {
        show(Samples.unsaved.copy(folder = folder(dirty = true)))
        assertRest(listOf(OPEN_FOLDER, TITLE, NAVIGATOR, VIEW_MODE, EDIT_OFF, "Save", COPY, MORE))
    }

    @Test
    fun `the drawer offers Save all only while a file is unsaved`() {
        show(Samples.unsaved.copy(folder = folder(dirty = true), folderDrawer = true))
        assertTrue(SAVE_ALL in labels())
    }

    @Test
    fun `a clean folder's drawer has no Save all`() {
        show(Samples.saved.copy(folder = folder(dirty = false), folderDrawer = true))
        assertFalse(SAVE_ALL in labels())
    }

    @Test
    @Config(qualifiers = "w900dp-h1200dp-320dpi")
    fun `on a tablet the drawer offers Save all while a file is unsaved`() {
        show(Samples.unsaved.copy(folder = folder(dirty = true), folderDrawer = true))
        assertTrue(SAVE_ALL in labels())
    }

    @Test
    @Config(qualifiers = "w900dp-h1200dp-320dpi")
    fun `a clean tablet drawer has no Save all`() {
        show(Samples.saved.copy(folder = folder(dirty = false), folderDrawer = true))
        assertFalse(SAVE_ALL in labels())
        assertNoDialog()
    }

    // Zoom: the chip only while this file differs from the default.

    @Test
    fun `zoomed, the zoom chip appears in its pane`() {
        show(Samples.saved.copy(codeZoom = 120))
        val labels = labels()
        assertEquals(1, labels.count { it.startsWith(RESET_ZOOM) })
        assertEquals(REST.size + 1, labels.size)
    }

    @Test
    fun `a file at the default zoom shows no chip, even when that default is not 100 percent`() {
        show(Samples.saved.copy(codeZoom = 120, defaultCodeZoom = 120, previewZoom = 90, defaultPreviewZoom = 90))
        assertRest(REST)
    }

    @Test
    fun `zoomed in Preview, the chip is the Preview pane's`() {
        show(Samples.saved.copy(mode = ViewMode.Preview, previewZoom = 120))
        assertEquals(1, labels().count { it.startsWith(RESET_ZOOM) })
    }

    // Read-only: the same controls; Save becomes Save as

    @Test
    fun `read-only shows the same controls, Save as in Save's place`() {
        show(Samples.readOnlyClean)
        assertRest(listOf(OPEN_FOLDER, TITLE, NAVIGATOR, VIEW_MODE, EDIT_OFF, SAVE_AS, COPY, MORE))
    }

    @Test
    fun `read-only with edits is still the same controls`() {
        show(Samples.readOnly)
        assertRest(listOf(OPEN_FOLDER, TITLE, NAVIGATOR, VIEW_MODE, EDIT_OFF, SAVE_AS, COPY, MORE))
    }

    // The folder header at 360 dp and 2× font. The header now carries the folder,
    // search, mode, edit and menu controls, so the name truncates; what must not
    // happen is a control being pushed off the window.

    @Test
    @Config(qualifiers = "w360dp-h780dp-420dpi")
    fun `on a 360 dp phone in folder mode at double font no header control falls off`() {
        show(Samples.readOnly.copy(folder = folder(dirty = true)), fontScale = 2f)
        val window = rule.onRoot().getBoundsInRoot()
        listOf(OPEN_FOLDER, NAVIGATOR, VIEW_MODE, MORE).forEach { label ->
            val bounds = rule.onNodeWithContentDescription(label).getUnclippedBoundsInRoot()
            assertTrue(
                "$label is off the window: $bounds inside $window",
                bounds.left >= window.left && bounds.right <= window.right,
            )
        }
        val node = rule.onNode(hasText("invoice-notes.md"), useUnmergedTree = true).fetchSemanticsNode()
        val results = ArrayList<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        assertTrue("the name still says something", results.single().getLineEnd(0, visibleEnd = true) >= 1)
        assertNoDialog()
    }

    private companion object {
        const val KEYBOARD_PX = 900
        const val ROW_GAP_DP = 24
        const val TITLE = "Title"
        const val COPY = "Copy all"
        const val ALL_SAVED = "All saved"
        const val MORE = "More"
        const val CODE = "Code"
        const val SPLIT = "Split"
        const val PREVIEW = "Preview"
        const val OPEN_FOLDER = "Open folder"
        const val NAVIGATOR = "Open navigator"
        const val VIEW_MODE = "Change view mode"
        const val EDIT_OFF = "Browse mode, tap to edit"
        const val EDIT_ON = "Editing on, tap to browse"
        const val SAVE_ALL = "Save all"
        const val SAVE_AS = "Save as"
        const val RESET_ZOOM = "Reset zoom"
        val REST = listOf(OPEN_FOLDER, TITLE, NAVIGATOR, VIEW_MODE, EDIT_OFF, ALL_SAVED, COPY, MORE)
    }
}
