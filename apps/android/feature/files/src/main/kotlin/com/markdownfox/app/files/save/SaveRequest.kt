package com.markdownfox.app.files.save

import com.markdownfox.app.files.provider.DocumentUri
import com.markdownfox.app.history.journal.BaseFingerprint
import com.markdownfox.app.text.Snapshot
import com.markdownfox.app.text.TextFileFormat

/**
 * Everything a save needs, captured on the editing thread so the pipeline
 * can run on the I/O dispatcher without touching the live document.
 *
 * @property uri where to write.
 * @property text an immutable snapshot of the buffer.
 * @property format the file's encoding details, written back exactly.
 * @property base the fingerprint the edits started from; the disk must still match it.
 * @property readOnly true when this document may not be written at all.
 */
class SaveRequest(
    val uri: DocumentUri,
    val text: Snapshot,
    val format: TextFileFormat,
    val base: BaseFingerprint,
    val readOnly: Boolean = false,
)
