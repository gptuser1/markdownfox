package com.markdownfox.app.fixtures

import com.markdownfox.app.editor.EditorOverlay
import com.markdownfox.app.editor.LinkFields
import com.markdownfox.app.editor.ViewMode
import com.markdownfox.app.fontpicker.FontOption
import com.markdownfox.app.fontpicker.FontOrigin
import com.markdownfox.app.fontpicker.FontPickerUiState
import com.markdownfox.app.fonts.FontCategory
import com.markdownfox.app.markdown.edit.TextSelection
import com.markdownfox.app.media.ExportImagesState
import com.markdownfox.app.media.MediaItem
import com.markdownfox.app.media.MediaType
import com.markdownfox.app.media.ViewerImage
import com.markdownfox.app.media.ViewerUiState
import com.markdownfox.app.preview.bridge.LinkTarget
import com.markdownfox.app.preview.bridge.MediaKind
import com.markdownfox.app.settings.ExportDefaults
import com.markdownfox.app.theme.BuiltInThemes
import com.markdownfox.app.theme.PaletteKey
import com.markdownfox.app.themes.FontRole
import com.markdownfox.app.themes.ThemeEditorAction
import com.markdownfox.app.themes.ThemeEditorReducer
import com.markdownfox.app.themes.ThemeTab

/** States for the Preview-side screens and sheets, as the mockups show them. */
object PreviewSamples {
    val images =
        listOf(
            MediaItem(MediaType.Diagram, 4, "Save flow"),
            MediaItem(MediaType.Diagram, 20, "Architecture"),
            MediaItem(MediaType.Picture, 31, "Screenshot", "img/shot.png"),
            MediaItem(MediaType.Diagram, 44, "Sequence"),
            MediaItem(MediaType.Picture, 60, "Logo", "img/logo.png"),
        )

    val viewer =
        ViewerUiState("release-notes", images, 1, mapOf(0 to ViewerImage.Failed, 1 to ViewerImage.Loading))

    val export = ExportImagesState.of("release-notes", images, ExportDefaults())

    val exportSheet = Samples.saved.copy(mode = ViewMode.Preview, overlay = EditorOverlay.ExportImages(export))

    val mermaidSheet =
        Samples.saved.copy(
            mode = ViewMode.Preview,
            overlay = EditorOverlay.MediaMenu(MediaKind.DIAGRAM, 4, "Save flow", 2),
        )

    val linkChip =
        Samples.saved.copy(
            mode = ViewMode.Preview,
            overlay = EditorOverlay.LinkChip(LinkTarget.External("https://www.scorchsoft.com"), 3),
        )

    /** "Tap to edit" off: the chip still asks first, without Edit link (SEC-7). */
    val linkChipReadOnly =
        linkChip.copy(overlay = EditorOverlay.LinkChip(LinkTarget.External("https://www.scorchsoft.com"), 3, false))

    /** The strip's Link prompt inside an existing link: Done, Remove link, Cancel. */
    val linkPrompt =
        Samples.saved.copy(
            overlay =
                EditorOverlay.LinkPrompt(
                    LinkFields("Scorchsoft", "https://www.scorchsoft.com", editing = true),
                    TextSelection.caret(3),
                ),
        )

    /** The Link prompt on a selection, with no address yet. */
    val linkPromptEmpty =
        Samples.saved.copy(overlay = EditorOverlay.LinkPrompt(LinkFields("the docs", ""), TextSelection(0, 8)))

    val display = Samples.zoomed.copy(overlay = EditorOverlay.Display())

    val tableMenu = Samples.saved.copy(mode = ViewMode.Preview, overlay = EditorOverlay.TableMenu(8))

    private val themeStart = ThemeEditorReducer.start(ThemeEditorReducer.copyOf(BuiltInThemes.READER), null)

    val themeType = themeStart

    val themeColours =
        ThemeEditorReducer.reduce(
            ThemeEditorReducer.reduce(themeStart, ThemeEditorAction.SelectTab(ThemeTab.Colours)),
            ThemeEditorAction.SetColor(PaletteKey.LINK, "#E8C9B8"),
        )

    val themeJson = ThemeEditorReducer.reduce(themeStart, ThemeEditorAction.SelectTab(ThemeTab.Json))

    val fonts =
        FontPickerUiState(
            role = FontRole.Body,
            themeName = "Studio Serif",
            current = "Source Serif 4",
            onPhone =
                listOf(
                    FontOption("Source Serif 4", FontCategory.SERIF, FontOrigin.BuiltIn),
                    FontOption("Inter", FontCategory.SANS, FontOrigin.BuiltIn),
                ),
            google =
                listOf(
                    FontOption("Lora", FontCategory.SERIF, FontOrigin.GoogleFonts, 4, 430),
                    FontOption("Merriweather", FontCategory.SERIF, FontOrigin.GoogleFonts, 8, 310),
                ),
            downloading = mapOf("Merriweather" to 0.4f),
            problem = "Couldn't download Lora — you're offline. Using Source Serif 4 until then.",
        )
}
