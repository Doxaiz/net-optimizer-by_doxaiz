package androidx.compose.runtime
class State<T>(var value: T)
fun <T> mutableStateOf(v: T) = State(v)
operator fun <T> State<T>.getValue(ref: Any?, p: kotlin.reflect.KProperty<*>) = value
operator fun <T> State<T>.setValue(ref: Any?, p: kotlin.reflect.KProperty<*>, v: T) { value = v }
