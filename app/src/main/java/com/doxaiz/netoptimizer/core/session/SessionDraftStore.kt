package com.doxaiz.netoptimizer.core.session

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Draft checkpoints are queued; deletion must be confirmed on disk off the UI thread. */
class SessionDraftStore(context: Context) {
    // SharedPreferences initialization may wait for disk; first access happens in a bounded worker.
    private val prefs by lazy { context.getSharedPreferences("doxaiz_session_draft", Context.MODE_PRIVATE) }

    fun load(): Result<SessionDraft?> = runCatching {
        val encoded = prefs.getString("draft", null) ?: return@runCatching null
        SessionDraftCodec.decode(encoded) ?: error("Invalid session draft")
    }

    fun save(draft: SessionDraft) {
        prefs.edit().putString("draft", SessionDraftCodec.encode(draft)).apply()
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        check(prefs.edit().remove("draft").commit()) { "Could not persist draft removal" }
    }
}
