package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.data.SessionEntity
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.io.OutputStream
import java.io.OutputStreamWriter

/** Caller runs on an IO worker. A provider can return only after cancellation. */
internal object SessionExportWriter {
    suspend fun write(sessions: List<SessionEntity>, open: () -> OutputStream?): Int {
        require(sessions.isNotEmpty())
        val job = currentCoroutineContext()
        job.ensureActive()
        val stream = open() ?: throw IOException("Document is unavailable")
        val writer = try {
            // Do not write a BOM or row if a blocked open returned after cancellation.
            job.ensureActive()
            OutputStreamWriter(stream, Charsets.UTF_8).buffered()
        } catch (failure: Throwable) {
            // Ownership has not reached the writer yet. Preserve cancellation even if close fails.
            try { stream.close() } catch (closeFailure: Throwable) { failure.addSuppressed(closeFailure) }
            throw failure
        }
        // The writer now owns the stream; closing both independently can close a provider twice.
        writer.use {
            job.ensureActive()
            SessionCsv.write(it, sessions) { job.ensureActive() }
        }
        return sessions.size
    }
}
