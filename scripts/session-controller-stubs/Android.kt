package android.content
import android.net.ConnectivityManager
open class Context { val applicationContext: Context get() = this; val manager = ConnectivityManager(); fun <T> getSystemService(c: Class<T>): T? = c.cast(manager) }
