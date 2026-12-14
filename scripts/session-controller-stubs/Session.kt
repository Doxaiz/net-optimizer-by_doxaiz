package com.doxaiz.netoptimizer.core.session
import android.content.Context
import com.doxaiz.netoptimizer.core.net.PingResult
class SessionDraft(val id: Long,val startedAt: Long,val mode: String,val progress: SessionProgress)
object FakeDraftRead {
    @Volatile var entered: java.util.concurrent.CountDownLatch? = null
    @Volatile var unblock: java.util.concurrent.CountDownLatch? = null
    @Volatile var finished: java.util.concurrent.CountDownLatch? = null
    @Volatile var value: SessionDraft? = null
}
class SessionDraftStore(c: Context) {
    fun load(): Result<SessionDraft?> {
        val value = FakeDraftRead.value
        val finished = FakeDraftRead.finished
        FakeDraftRead.entered?.countDown(); FakeDraftRead.unblock?.await(); finished?.countDown()
        return Result.success(value)
    }
    fun save(d: SessionDraft) {}; suspend fun clear() {}
}
enum class SessionProbeAction { RECORD, RETRY_DNS, PAUSE_BATTERY, PAUSE_NETWORK, PAUSE_NETWORK_CHECK, PAUSE_BUSY, PAUSE_TIMEOUT, PAUSE_INVALID, PAUSE_ERROR }
class SessionProbeOutcome(val action: SessionProbeAction,val result: PingResult? = null)
object SessionProbePolicy { suspend fun run(f: suspend () -> PingResult) = SessionProbeOutcome(SessionProbeAction.RECORD, f()) }
class SessionDnsRetry { companion object { const val MAX_FAILURES = 3 }; class Decision(val retryAfterMs: Long?,val failures: Int); fun failed() = Decision(null, 3); fun completedSeries() {} }
