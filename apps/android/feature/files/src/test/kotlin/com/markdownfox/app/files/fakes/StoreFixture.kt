package com.markdownfox.app.files.fakes

import com.markdownfox.app.files.document.DocumentStore
import com.markdownfox.app.files.document.JournalExecutor
import com.markdownfox.app.files.memory.MemoryGovernor
import com.markdownfox.app.files.provider.DocumentProvider
import com.markdownfox.app.files.save.BaseCopyStore
import com.markdownfox.app.history.journal.Cancellable
import com.markdownfox.app.history.journal.FlushScheduler
import com.markdownfox.app.history.journal.JournalStore
import kotlinx.coroutines.CoroutineDispatcher
import java.io.File

/**
 * A store over real app-storage directories under [root] and any
 * provider. Building a second fixture over the same [root] is a process
 * restart: whatever was flushed survives, nothing else does.
 */
class StoreFixture(
    val root: File,
    val provider: DocumentProvider,
    io: CoroutineDispatcher,
    val memory: FakeMemorySource = FakeMemorySource(),
    val history: RecordingHistory = RecordingHistory(),
    val journalThread: JournalExecutor = JournalExecutor.INLINE,
) {
    // Deferred flushes never run by themselves; tests flush explicitly, as onPause does.
    private val scheduler = FlushScheduler { _, _ -> Cancellable { } }
    val journals = JournalStore(File(root, "journal"), scheduler)
    val baseCopies = BaseCopyStore(File(root, "base"))
    val governor = MemoryGovernor(memory)
    val store = DocumentStore(provider, journals, baseCopies, governor, io, history, journalThread = journalThread)
}
