package com.doxaiz.netoptimizer.core.traffic

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import com.doxaiz.netoptimizer.core.net.CellularNetwork
import com.doxaiz.netoptimizer.core.session.SessionNetworkGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId

/** One row per UID: shared UIDs are deliberately never attributed to one arbitrary app. */
data class AppTraffic(
    val uid: Int,
    val label: String,
    val packageNames: List<String>,
    val rxBytes: Long,
    val txBytes: Long,
    val systemProtected: Boolean,
    val outsideForegroundBytes: Long? = null
) {
    val totalBytes: Long get() = saturatedAdd(rxBytes, txBytes)
}

enum class TrafficSummaryStatus { READY, NO_ACCESS, UNAVAILABLE, BUSY }
data class TrafficSummary(val status: TrafficSummaryStatus, val apps: List<AppTraffic> = emptyList(), val window: TrafficWindow? = null)

class TrafficMonitor(private val context: Context) {
    companion object {
        private val summaryQueries = BoundedTrafficQueries(2)
        private val counterQueries = MobileCounterQueries(maxOutstanding = 2, timeoutMs = 3_000)
        private val manualListLoader = ManualTargetsLoader(BoundedTrafficQueries(2), 30_000L)
        private val protectionChecks = BoundedProtectionCheck(BoundedTrafficQueries(2), 5_000L)
    }
    private val protectedPackages = setOf("com.android.phone", "com.android.systemui", "com.google.android.dialer", "com.samsung.android.dialer")
    private val prefs = context.getSharedPreferences("protected_traffic_apps", Context.MODE_PRIVATE)

    fun protectedByUser(): Set<String> = prefs.getStringSet("packages", emptySet())?.toSet() ?: emptySet()
    fun setProtected(pkg: String, protect: Boolean) {
        val updated = protectedByUser().toMutableSet()
        if (protect) updated.add(pkg) else updated.remove(pkg)
        prefs.edit().putStringSet("packages", updated).apply()
    }

    fun hasUsageAccess(): Boolean {
        return try {
            val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
            when (appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)) {
                AppOpsManager.MODE_ALLOWED -> true
                AppOpsManager.MODE_DEFAULT -> context.checkSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
                else -> false
            }
        } catch (_: Exception) { false }
    }

    /** Mobile interface counters, not per-app rates and never Wi-Fi counters. */
    fun observeMobileRate(): Flow<MobileRateObservation?> = flow {
        val continuity = MobileRateContinuity()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { continuity.networkChanged() }
            override fun onLost(network: Network) { continuity.networkChanged() }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (!CellularNetwork.isDirectCellular(caps)) continuity.networkChanged()
            }
        }
        val manager = MobileRateRegistration.await(
            register = {
                try {
                    val candidate = context.getSystemService(ConnectivityManager::class.java)
                    if (candidate == null) null else {
                        candidate.registerDefaultNetworkCallback(callback)
                        candidate
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) { null }
            },
            onUnavailable = { emit(null) }
        )
        try {
            while (true) {
                val token = continuity.token()
                val query = counterQueries.read {
                    MobileCounterRead.read {
                        val network = CellularNetwork.active(context)
                        if (network != null) {
                            val rx = TrafficStats.getMobileRxBytes()
                            val tx = TrafficStats.getMobileTxBytes()
                            val now = SystemClock.elapsedRealtime()
                            if (rx >= 0 && tx >= 0 && CellularNetwork.active(context) == network)
                                MobileCounters(network.networkHandle, now, rx, tx) else null
                        } else null
                    }
                }
                // A busy or timed-out call is missing data, never a zero-rate observation.
                val current = (query as? MobileCounterQueryResult.Value)?.value
                val rate = continuity.record(current, token)
                val observation = if (continuity.current(token) && current != null && rate != null)
                    MobileRateObservation(rate, current.elapsedMs) else null
                emit(observation)
                delay(2_000)
            }
        } finally {
            try { manager.unregisterNetworkCallback(callback) } catch (_: Exception) { }
        }
    }.flowOn(Dispatchers.IO)

    /** No probes or permissions beyond network state: reads device-wide mobile counters only. */
    internal suspend fun measureMobileLoad(): MobileLoadResult = withContext(Dispatchers.IO) {
        val initial = when (val query = counterQueries.read { CellularNetwork.active(context) }) {
            MobileCounterQueryResult.Busy, MobileCounterQueryResult.TimedOut ->
                return@withContext MobileLoadResult.Failure(MobileLoadFailure.COUNTERS_BUSY)
            is MobileCounterQueryResult.Value -> query.value
                ?: return@withContext MobileLoadResult.Failure(MobileLoadFailure.NO_MOBILE)
        }
        val manager = context.getSystemService(ConnectivityManager::class.java)
            ?: return@withContext MobileLoadResult.Failure(MobileLoadFailure.NETWORK_CHANGED)
        val guard = SessionNetworkGuard(initial)
        val watcher = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { guard.available(network) }
            override fun onLost(network: Network) { guard.lost(network) }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                guard.capabilities(network, CellularNetwork.isDirectCellular(caps))
            }
        }
        try {
            manager.registerDefaultNetworkCallback(watcher)
        } catch (_: Exception) {
            return@withContext MobileLoadResult.Failure(MobileLoadFailure.NETWORK_CHANGED)
        }
        try {
            val samples = ArrayList<MobileCounters>(MobileLoadWindow.INTERVALS + 1)
            repeat(MobileLoadWindow.INTERVALS + 1) { index ->
                if (index > 0) delay(MobileLoadWindow.INTERVAL_MS)
                currentCoroutineContext().ensureActive()
                val query = counterQueries.read {
                    if (!guard.valid(CellularNetwork.active(context))) {
                        MobileLoadCounterRead.NetworkChanged
                    } else {
                        val rx = TrafficStats.getMobileRxBytes()
                        val tx = TrafficStats.getMobileTxBytes()
                        val now = SystemClock.elapsedRealtime()
                        when {
                            rx < 0 || tx < 0 -> MobileLoadCounterRead.Unavailable
                            !guard.valid(CellularNetwork.active(context)) -> MobileLoadCounterRead.NetworkChanged
                            else -> MobileLoadCounterRead.Value(MobileCounters(initial.networkHandle, now, rx, tx))
                        }
                    }
                }
                when (query) {
                    MobileCounterQueryResult.Busy, MobileCounterQueryResult.TimedOut ->
                        return@withContext MobileLoadResult.Failure(MobileLoadFailure.COUNTERS_BUSY)
                    is MobileCounterQueryResult.Value -> when (val reading = query.value) {
                        MobileLoadCounterRead.NetworkChanged -> return@withContext MobileLoadResult.Failure(MobileLoadFailure.NETWORK_CHANGED)
                        MobileLoadCounterRead.Unavailable -> return@withContext MobileLoadResult.Failure(MobileLoadFailure.COUNTERS_UNAVAILABLE)
                        is MobileLoadCounterRead.Value -> samples.add(reading.counters)
                    }
                }
            }
            val sample = MobileLoadWindow.result(samples)
                ?: return@withContext MobileLoadResult.Failure(MobileLoadFailure.INVALID_SAMPLE)
            when (val finalCheck = counterQueries.read { guard.valid(CellularNetwork.active(context)) }) {
                MobileCounterQueryResult.Busy, MobileCounterQueryResult.TimedOut ->
                    return@withContext MobileLoadResult.Failure(MobileLoadFailure.COUNTERS_BUSY)
                is MobileCounterQueryResult.Value -> if (!finalCheck.value)
                    return@withContext MobileLoadResult.Failure(MobileLoadFailure.NETWORK_CHANGED)
            }
            MobileLoadResult.Success(sample)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            MobileLoadResult.Failure(MobileLoadFailure.COUNTERS_UNAVAILABLE)
        } finally {
            try { manager.unregisterNetworkCallback(watcher) } catch (_: Exception) { }
        }
    }

    /** Historical mobile bytes for a calendar period; Android may report with a delay. */
    suspend fun summary(period: TrafficPeriod): TrafficSummary = withTimeoutOrNull(15_000L) {
        summaryQueries.run(
            onFull = { TrafficSummary(TrafficSummaryStatus.BUSY) },
            work = { readSummary(period) }
        )
    } ?: TrafficSummary(TrafficSummaryStatus.BUSY)

    private suspend fun readSummary(period: TrafficPeriod): TrafficSummary = withContext(Dispatchers.IO) {
        if (!hasUsageAccess()) return@withContext TrafficSummary(TrafficSummaryStatus.NO_ACCESS)
        val manager = context.getSystemService(NetworkStatsManager::class.java)
            ?: return@withContext TrafficSummary(TrafficSummaryStatus.UNAVAILABLE)
        val window = TrafficPeriods.window(period, System.currentTimeMillis(), ZoneId.systemDefault())
        try {
            @Suppress("DEPRECATION")
            val stats = manager.querySummary(ConnectivityManager.TYPE_MOBILE, null, window.startMs, window.endMs)
                ?: return@withContext TrafficSummary(TrafficSummaryStatus.UNAVAILABLE)
            val totals = TrafficTotals()
            stats.use {
                val bucket = NetworkStats.Bucket()
                while (it.hasNextBucket()) {
                    currentCoroutineContext().ensureActive()
                    if (!it.getNextBucket(bucket)) return@withContext TrafficSummary(TrafficSummaryStatus.UNAVAILABLE)
                    val state = when (bucket.state) {
                        NetworkStats.Bucket.STATE_DEFAULT -> TrafficBucketState.DEFAULT
                        NetworkStats.Bucket.STATE_FOREGROUND -> TrafficBucketState.FOREGROUND
                        else -> TrafficBucketState.UNKNOWN
                    }
                    if (!totals.add(bucket.uid, bucket.rxBytes, bucket.txBytes, state)) return@withContext TrafficSummary(TrafficSummaryStatus.UNAVAILABLE)
                }
            }
            currentCoroutineContext().ensureActive()
            if (!hasUsageAccess()) return@withContext TrafficSummary(TrafficSummaryStatus.NO_ACCESS)
            val pm = context.packageManager
            val apps = totals.snapshot().mapNotNull { (uid, amount) ->
                currentCoroutineContext().ensureActive()
                if (amount.rx == 0L && amount.tx == 0L) return@mapNotNull null
                val packages = if (uid >= 0) (pm.getPackagesForUid(uid)?.toList() ?: emptyList()).sorted() else emptyList()
                val info = if (packages.size == 1) try { pm.getApplicationInfo(packages.first(), 0) } catch (_: Exception) { null } else null
                val label = when {
                    uid == NetworkStats.Bucket.UID_TETHERING -> "Раздача интернета"
                    uid == NetworkStats.Bucket.UID_REMOVED -> "Удалённые приложения"
                    packages.size > 1 -> "Общий UID $uid · ${packages.size} приложений"
                    info != null -> try { pm.getApplicationLabel(info).toString() } catch (_: Exception) { packages.first() }
                    else -> "Система или неизвестное приложение · UID $uid"
                }
                val automaticProtection = packages.size != 1 || info == null || uid == Process.myUid() ||
                    packages.any { it in protectedPackages } || (info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                AppTraffic(uid, label, packages, amount.rx, amount.tx, automaticProtection, amount.outsideForeground)
            }.sortedByDescending { it.totalBytes }
            TrafficSummary(TrafficSummaryStatus.READY, apps, window)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            TrafficSummary(if (hasUsageAccess()) TrafficSummaryStatus.UNAVAILABLE else TrafficSummaryStatus.NO_ACCESS)
        }
    }

    /** User-installed apps available for a manual settings action, independent of usage access.
     * This list is not evidence that an app is active or consuming network traffic. */
    internal suspend fun manualStopTargets(): ManualTargetsResult = manualListLoader.load { readManualStopTargets() }

    private suspend fun readManualStopTargets(): List<StopTarget>? = withContext(Dispatchers.IO) {
        try {
            val pm = context.packageManager
            @Suppress("DEPRECATION")
            val installed = pm.getInstalledApplications(0)
            val targets = mutableListOf<StopTarget>()
            for (info in installed) {
                currentCoroutineContext().ensureActive()
                if (!info.enabled || info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0) continue
                val target = StopTarget(info.uid, info.packageName, try { pm.getApplicationLabel(info).toString() } catch (_: Exception) { info.packageName })
                if (readCanStopNow(target)) targets.add(target)
            }
            targets.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) { null }
    }

    /** Recheck package identity and protection immediately before each user-confirmed stop. */
    internal suspend fun canStopNow(target: StopTarget): Boolean =
        protectionChecks.allows { readCanStopNow(target) }

    private suspend fun readCanStopNow(target: StopTarget): Boolean = withContext(Dispatchers.IO) {
        try {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(target.packageName, 0)
            val packages = pm.getPackagesForUid(target.uid)?.toList().orEmpty()
            val roles = protectedRolePackages(
                dialer = {
                    val telecom = context.getSystemService(android.telecom.TelecomManager::class.java)
                        ?: throw IllegalStateException("Telecom service unavailable")
                    telecom.defaultDialerPackage
                },
                sms = { android.provider.Telephony.Sms.getDefaultSmsPackage(context) },
                homeCandidates = {
                    // resolveActivity may return Android's chooser when no default HOME is set.
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
                        .map { it.activityInfo?.packageName ?: error("HOME candidate unavailable") }
                }
            ) ?: return@withContext false
            // A user-installed keyboard or accessibility service can be essential even
            // when it is not a system app. Read these roles again before each action.
            val inputPackages = DeviceInputProtection.read(context) ?: return@withContext false
            val protected = protectedByUser() + protectedPackages + roles + inputPackages
            StopPolicy.eligible(target, Process.myUid(), info.uid, packages,
                info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0, protected)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) { false }
    }

    fun openUsageAccess(): Boolean = open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))

    /** This opens a user-controlled Android screen; it does not change or verify policy. */
    internal fun openBackgroundDataSettings(packageName: String, launch: ((Intent) -> Unit)? = null): ManualSettingsDestination =
        ManualSettingsPolicy.openBackgroundSettings { destination ->
            when (destination) {
                ManualSettingsDestination.DATA_USAGE -> open(Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS).apply {
                    data = android.net.Uri.fromParts("package", packageName, null)
                }, launch)
                ManualSettingsDestination.APP_DETAILS -> openAppSettings(packageName, launch)
                ManualSettingsDestination.UNAVAILABLE -> false
            }
        }

    fun openAppSettings(packageName: String, launch: ((Intent) -> Unit)? = null): Boolean = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = android.net.Uri.parse("package:$packageName")
    }, launch)
    private fun open(intent: Intent, launch: ((Intent) -> Unit)? = null): Boolean = try {
        if (launch != null) launch(intent) else context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) { false }
}
