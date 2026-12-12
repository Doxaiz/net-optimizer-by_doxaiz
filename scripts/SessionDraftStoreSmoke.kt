import android.content.Context
import android.content.SharedPreferences
import com.doxaiz.netoptimizer.core.session.SessionDraft
import com.doxaiz.netoptimizer.core.session.SessionDraftStore
import com.doxaiz.netoptimizer.core.session.SessionProgress
import kotlinx.coroutines.runBlocking

private class FakePrefs : SharedPreferences {
    var value: String? = null
    var commitSucceeds = true
    var commitThread: Thread? = null
    override fun getString(key: String, default: String?) = value ?: default
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private var next: String? = value
        override fun putString(key: String, value: String) = apply { next = value }
        override fun remove(key: String) = apply { next = null }
        override fun apply() { value = next }
        override fun commit(): Boolean {
            commitThread = Thread.currentThread()
            if (commitSucceeds) value = next
            return commitSucceeds
        }
    }
}

fun main() = runBlocking {
    val prefs = FakePrefs()
    val context = object : Context() {
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = prefs
    }
    val store = SessionDraftStore(context)
    val draft = SessionDraft(-2, 1, "Обычный", SessionProgress())
    store.save(draft)
    check(store.load().getOrThrow() == draft)
    val callingThread = Thread.currentThread()
    prefs.commitSucceeds = false
    check(runCatching { store.clear() }.isFailure)
    check(store.load().getOrThrow() == draft)
    check(prefs.commitThread != callingThread)
    prefs.commitSucceeds = true
    store.clear()
    check(store.load().getOrThrow() == null)
    println("Draft removal: failure reported, retry succeeded, disk commit off caller thread")
}
