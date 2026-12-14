package android.net
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
class Network
class NetworkCapabilities
object FakeNetwork { val network = Network(); @Volatile var entered: CountDownLatch? = null; @Volatile var unblock: CountDownLatch? = null; val registered = AtomicInteger(); val unregistered = AtomicInteger() }
class ConnectivityManager { open class NetworkCallback { open fun onAvailable(available: Network) {}; open fun onLost(lost: Network) {}; open fun onCapabilitiesChanged(current: Network, caps: NetworkCapabilities) {} }; fun registerDefaultNetworkCallback(c: NetworkCallback) { FakeNetwork.entered?.countDown(); FakeNetwork.unblock?.await(); FakeNetwork.registered.incrementAndGet() }; fun unregisterNetworkCallback(c: NetworkCallback) { FakeNetwork.unregistered.incrementAndGet() } }
