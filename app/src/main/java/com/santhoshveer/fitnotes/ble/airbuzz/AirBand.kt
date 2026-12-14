// Adapted from davort/airbuzz and ThoreKoritzius/fitbit-air (see THIRD_PARTY_NOTICES.md).

package com.santhoshveer.fitnotes.ble.airbuzz

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothDevice.TRANSPORT_LE
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.BatteryManager
import android.os.PowerManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.fitbit.goldengate.bindings.GoldenGate
import com.fitbit.goldengate.bindings.coap.CoapEndpoint
import com.fitbit.goldengate.bindings.coap.data.IncomingResponse
import com.fitbit.goldengate.bindings.coap.data.Method
import com.fitbit.goldengate.bindings.coap.data.OutgoingRequestBuilder
import com.fitbit.goldengate.bindings.dtls.DtlsProtocolStatus.TlsProtocolState
import com.fitbit.goldengate.bindings.dtls.TlsKeyResolver
import com.fitbit.goldengate.bindings.io.RxSource
import com.fitbit.goldengate.bindings.io.TxSink
import com.fitbit.goldengate.bindings.node.BluetoothAddressNodeKey
import com.fitbit.goldengate.bindings.node.NodeKey
import com.fitbit.goldengate.bindings.stack.DtlsSocketNetifGattlink
import com.fitbit.goldengate.bindings.stack.Stack
import com.fitbit.goldengate.bindings.stack.StackEvent
import io.reactivex.Single
import io.reactivex.disposables.CompositeDisposable
import java.io.File
import java.util.ArrayDeque
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed interface BandCommand {
    val strength: Int

    data class Taps(val count: Int, override val strength: Int) : BandCommand

    data class Ring(override val strength: Int, val intervalMs: Long = 1_000, val maxMs: Long = 60_000) : BandCommand

    data object Battery : BandCommand { override val strength = 0 }

    companion object {
        const val GAP_MS = 600L
    }
}

data class BandResult(
    val ok: Boolean,
    val message: String,
    
    val firstBuzzMs: Long?,
    val totalMs: Long,
    val taps: Int,
    val handshakes: Int,
    val wrongKeys: Int,
    val lostRaces: Int,
    
    val link: String,
    val phases: Map<String, Long>,
    
    val bandSilent: Boolean = false,
    
    val sessionLost: Boolean = false,
)

@SuppressLint("MissingPermission")
class AirBand(private val context: Context, private val log: (String) -> Unit) {

    private companion object {
        val TRACKER: UUID = UUID.fromString("abbaff00-e56a-484c-b832-8b17cf6cbfe8")
        val TX: UUID = UUID.fromString("abbaff01-e56a-484c-b832-8b17cf6cbfe8")
        val RX: UUID = UUID.fromString("abbaff02-e56a-484c-b832-8b17cf6cbfe8")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        const val CONNECT_TIMEOUT_MS = 45_000L
        const val HANDSHAKE_TIMEOUT_MS = 6_000L
        
        const val LOST_RACE_RETRY_MS = 1_500L
        
        const val STUCK_BEFORE_SESSION_MS = 50_000L
        const val STUCK_MS = 100_000L
        const val MAX_HANDSHAKE_ATTEMPTS = 3
        const val TLS_UNKNOWN_IDENTITY = -10601
        const val TLS_LOST_RACE = -1
        const val HANDOFF_TIMEOUT_MS = 10_000L
        
        const val MTU_WANTED = 247
        const val DEFAULT_MTU = 23
        const val MTU_WAIT_MS = 1_500L
        const val REQUEST_TIMEOUT_S = 10L
        
        const val SETTLE_MS = 3_000L
        
        const val OPEN_LINK_SILENCE_MS = 2_000L
        
        const val BAND_SILENCE_MS = 3_000L
        const val STRENGTH_KEY = "band_strength"
        
        const val WARM_RETRY_MS = 5_000L
        const val WARM_RETRY_MAX_MS = 30 * 60_000L
        
        const val BATTERY_EVERY_MS = 60 * 60_000L
        
        const val DEAF_MS = 20 * 60_000L
        const val DEAF_CHECK_MS = 60_000L
        
        const val HEARD_EVERY_MS = 60_000L
        
        const val SYNC_CHECK_MS = 2_000L
        
        const val WRITE_RETRY_MS = 25L
        const val WRITE_RETRIES = 20
        
        const val STATUS_TIMEOUT_MS = 1_500L
        
        const val WRITE_BUSY = 201
        const val WRITE_UNKNOWN = -1
        
        const val WRITE_DEAD = -2
    }

    private object RefusingKeyResolver : TlsKeyResolver() {
        override fun resolveKey(nodeKey: NodeKey<*>, keyId: ByteArray): ByteArray? = null
    }

    private val main = Handler(Looper.getMainLooper())
    private val disposables = CompositeDisposable()
    private val prefs = context.getSharedPreferences("band", Context.MODE_PRIVATE)

    private var gatt: BluetoothGatt? = null
    private var txCharacteristic: BluetoothGattCharacteristic? = null
    private var rxCharacteristic: BluetoothGattCharacteristic? = null
    private var linkUp = false

    var keepLinkOpen = true
        set(value) {
            field = value
            if (!value) main.removeCallbacks(warmRetry)
            if (!value && !busy && gatt != null) closeTransport()
        }

    private var warming = false
    private var warmDelay = WARM_RETRY_MS
    private val warmRetry = Runnable { warmUp() }
    private var batteryAt = 0L
    private var linkReadyAt = 0L
    
    private var linkMtu = 0
    
    private var afterMtu: Runnable? = null
    private val recentRx = ArrayDeque<Pair<Long, Int>>()
    private var usedOpenLink = false
    
    private var awaitingSubscribe = false
    private var fellBack = false
    private var sessionRx = 0
    
    private var heardBand = false
    private var bandSilent = false
    
    private var sessionLost = false
    
    private var silentSince = 0L
    private var silenceCheck: Runnable? = null
    private val txQueue = ArrayDeque<ByteArray>()
    private var writeInFlight = false
    
    private var txWritten = 0
    private val txDeclined = ArrayList<Int>()
    
    private var writeRetries = 0
    private val writeRetry = Runnable { writeNext() }
    
    private var rediscovering = false
    
    private var healthyStatusLogged = false
    
    private var statusReason: String? = null
    private var statusThen: (() -> Unit)? = null
    private var statusConfig: String? = null
    
    private var statusLine: String? = null
    private val statusTimeout = Runnable { linkStatusDone("no answer in ${STATUS_TIMEOUT_MS} ms") }
    private var txSink: TxSink? = null
    private var rxSource: RxSource? = null
    private var stack: Stack? = null
    private var endpoint: CoapEndpoint? = null

    private var quietWait: QuietWait? = null
    private var quietPackets = 0
    private val traffic = HealthTraffic()
    private var handshakeAttempts = 0
    private var sessionStarted = false
    private var handshakeDeadline: Runnable? = null
    private var linkBoosted = false

    private var command: BandCommand? = null
    private var onBuzz: (() -> Unit)? = null
    private var onDone: ((BandResult) -> Unit)? = null
    private var startedAt = 0L
    private var firstBuzzAt: Long? = null
    private var taps = 0
    private var wrongKeys = 0
    private var lostRaces = 0
    private var stopRequested = false
    private var strength = 0
    private val phases = LinkedHashMap<String, Long>()
    private val connectTimeout = Runnable { fail("Couldn’t reach your Fitbit Air within ${CONNECT_TIMEOUT_MS / 1000} s.") }

    val busy: Boolean get() = onDone != null

    val link: String get() = if (fellBack) "open→new" else if (usedOpenLink) "open" else "new"

    val phasesSoFar: Map<String, Long> get() = LinkedHashMap(phases)

    var onPhase: () -> Unit = {}

    var onHealthSync: (Boolean) -> Unit = {}

    var onLink: (Boolean) -> Unit = {}

    var onHeardAgain: () -> Unit = {}

    var onHeard: () -> Unit = {}

    var onDeaf: () -> Unit = {}

    private val syncWatch = SyncWatch()
    private val syncCheck = object : Runnable {
        override fun run() {
            if (syncWatch.update(SystemClock.elapsedRealtime())) {
                syncEnded()

                val g = gatt
                if (!healthyStatusLogged && !busy && linkUp && !warming && g != null) {
                    healthyStatusLogged = true
                    readLinkStatus(g, "healthy, after a Google Health sync") {}
                }
            }
            else if (syncWatch.syncing) main.postDelayed(this, SYNC_CHECK_MS)
        }
    }
    private var lastRxAt = 0L
    
    private var heardAt = 0L
    private var heardReportedAt = 0L
    private var deafReported = false
    private val deafCheck = object : Runnable {
        override fun run() {
            val g = gatt
            if (!linkUp || warming || g == null) return
            val now = SystemClock.elapsedRealtime()
            if (!deafReported && now - maxOf(heardAt, linkReadyAt) >= DEAF_MS) {
                deafReported = true
                onDeaf()
            }
            val quietFor = now - maxOf(lastRxAt, linkReadyAt)
            if (!busy && quietFor >= DEAF_MS) {
                
                g.readRemoteRssi()
                if (resubscribedAt != 0L && lastRxAt == resubscribedAt) {

                    log("Open link: still heard nothing ${(now - resubscribedAt) / 60_000} min after subscribing again; connecting afresh")
                    readLinkStatus(g, "still deaf") {
                        if (!busy) {
                            closeTransport()
                            warmDelay = WARM_RETRY_MS
                            warmUp()
                        }
                    }
                    return
                }
                log("Open link: heard nothing for ${quietFor / 60_000} min; subscribing again")
                lastRxAt = now
                resubscribedAt = now
                
                readLinkStatus(g, "deaf") { if (!busy && !subscribe(g)) linkFailed("Could not subscribe to the tracker channel again.") }
            }
            main.postDelayed(this, DEAF_CHECK_MS)
        }
    }
    
    private var resubscribedAt = 0L
    
    private var duringSync = false

    init {

        runCatching { GoldenGate.init() }
    }

    var wantBattery: () -> Boolean = { false }
    
    var onBattery: (AirBattery.Reading) -> Unit = {}

    fun findBondedAir(): BluetoothDevice? {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
        return try {
            adapter.bondedDevices?.firstOrNull { it.name?.contains("Fitbit Air", ignoreCase = true) == true }
        } catch (_: SecurityException) {
            null
        }
    }

    fun run(cmd: BandCommand, buzzed: () -> Unit = {}, done: (BandResult) -> Unit) {
        check(!busy) { "The band is busy." }
        command = cmd
        onBuzz = buzzed
        onDone = done
        startedAt = SystemClock.elapsedRealtime()
        firstBuzzAt = null
        taps = 0
        wrongKeys = 0
        lostRaces = 0
        stopRequested = false
        usedOpenLink = false
        fellBack = false
        heardBand = false
        bandSilent = false
        sessionLost = false
        phases.clear()
        handshakeAttempts = 0
        sessionStarted = false
        quietPackets = 0
        txWritten = 0
        txDeclined.clear()
        duringSync = syncWatch.syncing
        
        if (context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == false) return fail("Bluetooth is off.")
        val device = findBondedAir() ?: return fail("No paired Fitbit Air. Pair it in the Google Health app first.")
        main.postDelayed(connectTimeout, CONNECT_TIMEOUT_MS)
        awaitingSubscribe = true
        val open = gatt
        if (keepLinkOpen && open != null && linkUp && !warming && !rediscovering && SystemClock.elapsedRealtime() - linkReadyAt >= SETTLE_MS) {
            usedOpenLink = true
            log("Using the open link")
            
            linkBoosted = open.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
            if (statusReason != null) {
                
                val token = startedAt
                val after = statusThen
                statusThen = {
                    after?.invoke()
                    if (busy && startedAt == token && gatt === open && awaitingSubscribe && !subscribe(open)) reconnectFresh(device, "could not refresh the subscription")
                }
            } else if (!subscribe(open)) {

                val token = startedAt
                main.postDelayed({
                    if (busy && startedAt == token && gatt === open && awaitingSubscribe && !subscribe(open)) reconnectFresh(device, "could not refresh the subscription")
                }, 200)
            }
            return
        }
        if (open != null) closeTransport()
        connectFresh(device)
    }

    fun checkStuck() {
        if (!busy) return
        val ran = SystemClock.elapsedRealtime() - startedAt
        if (ran < (if (sessionStarted) STUCK_MS else STUCK_BEFORE_SESSION_MS)) return
        log("Command stuck for ${ran / 1000} s (session ${if (sessionStarted) "started" else "not started"}, " +
            "$handshakeAttempts handshakes, retry timer ${if (handshakeDeadline != null) "set" else "none"}, " +
            "stack ${if (stack != null) "open" else "closed"}); ending it")
        sessionStarted = false
        disposeSession()
        fail("fitnotes stopped waiting for your Fitbit Air. Try again in a moment.")
    }

    fun stopRing() {
        if (!busy) return
        stopRequested = true
        if (!sessionStarted) succeed("Stopped before the Fitbit Air was reached.")
    }

    fun warmUp() {
        main.removeCallbacks(warmRetry)
        if (!keepLinkOpen || busy || gatt != null) return
        if (context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled != true) return
        val device = findBondedAir() ?: return
        log("Opening the link to ${device.name}")
        onLink(false)
        val g = try { device.connectGatt(context, true, callback, TRANSPORT_LE) } catch (_: SecurityException) { null }
        if (g == null) return scheduleWarm()
        warming = true
        gatt = g
    }

    private fun scheduleWarm() {
        if (!keepLinkOpen) return
        main.removeCallbacks(warmRetry)
        main.postDelayed(warmRetry, warmDelay)
        warmDelay = minOf(warmDelay * 2, WARM_RETRY_MAX_MS)
    }

    private fun linkFailed(message: String) {
        if (busy) return fail(message)
        log("Open link: $message")
        onLink(false)
        closeTransport()
        scheduleWarm()
    }

    fun shutdown() {
        if (!busy) closeTransport()
    }

    private fun connectFresh(device: BluetoothDevice) {
        
        log("Connecting to ${device.name} (Android: ${androidLinkState(device)})")
        val g = device.connectGatt(context, false, callback, TRANSPORT_LE)
        if (g == null) fail("Android did not create a Bluetooth connection.") else gatt = g
    }

    private fun androidLinkState(device: BluetoothDevice): String = try {
        when (context.getSystemService(BluetoothManager::class.java)?.getConnectionState(device, BluetoothProfile.GATT)) {
            BluetoothProfile.STATE_CONNECTED -> "connected"
            BluetoothProfile.STATE_CONNECTING -> "connecting"
            BluetoothProfile.STATE_DISCONNECTING -> "disconnecting"
            BluetoothProfile.STATE_DISCONNECTED -> "not connected"
            else -> "unknown"
        }
    } catch (_: SecurityException) {
        "unknown"
    }

    private fun readLinkStatus(g: BluetoothGatt, reason: String, then: () -> Unit) {
        if (statusReason != null) return then()
        val c = g.getService(AirLinkStatus.SERVICE)?.getCharacteristic(AirLinkStatus.CONFIGURATION)
        if (c == null) {
            log("Link status ($reason): the Fitbit Air offers no link-status service")
            return then()
        }
        statusReason = reason
        statusThen = then
        statusConfig = null
        main.postDelayed(statusTimeout, STATUS_TIMEOUT_MS)
        if (!g.readCharacteristic(c)) linkStatusDone("not read: Android declined the read")
    }

    private fun onLinkStatusRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
        if (statusReason == null) return
        val text = when {
            status != BluetoothGatt.GATT_SUCCESS -> "unreadable (status $status)"
            c.uuid == AirLinkStatus.CONFIGURATION -> AirLinkStatus.configuration(value)
            else -> AirLinkStatus.status(value)
        }
        if (c.uuid != AirLinkStatus.CONFIGURATION) return linkStatusDone(text)
        statusConfig = text
        val next = g.getService(AirLinkStatus.SERVICE)?.getCharacteristic(AirLinkStatus.STATUS)
        if (next == null || !g.readCharacteristic(next)) linkStatusDone("not read")
    }

    private fun linkStatusDone(statusText: String) {
        val reason = statusReason ?: return
        if (statusLine != null) return signalRead("no answer in ${STATUS_TIMEOUT_MS} ms")
        statusLine = "Link status ($reason): Android ${gatt?.device?.let(::androidLinkState) ?: "unknown"}; " +
            "configuration ${statusConfig ?: "not read"}; status $statusText"
        
        main.removeCallbacks(statusTimeout)
        main.postDelayed(statusTimeout, STATUS_TIMEOUT_MS)
        if (gatt?.readRemoteRssi() != true) signalRead("not read")
    }

    private fun signalRead(signal: String) {
        val line = statusLine ?: return
        val then = statusThen
        main.removeCallbacks(statusTimeout)
        log("$line; signal $signal")
        statusReason = null
        statusThen = null
        statusConfig = null
        statusLine = null
        writeNext()
        then?.invoke()
    }

    private fun reconnectFresh(device: BluetoothDevice, reason: String) {
        log("Open link unusable ($reason); connecting afresh")
        mark("fell back")
        fellBack = true
        usedOpenLink = false
        closeTransport()
        handshakeAttempts = 0
        sessionStarted = false
        awaitingSubscribe = true
        connectFresh(device)
    }

    private fun subscribe(g: BluetoothGatt): Boolean {
        val rx = rxCharacteristic ?: return false
        val cccd = rx.getDescriptor(CCCD) ?: return false
        
        return try {
            g.setCharacteristicNotification(rx, true) && if (Build.VERSION.SDK_INT >= 33) {
                g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                g.writeDescriptor(cccd)
            }
        } catch (e: RuntimeException) {
            log("Tracker subscription failed: ${e.cause?.javaClass?.simpleName ?: e.javaClass.simpleName}")
            false
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) = onMain(g) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) linkUp = true
            if (status != BluetoothGatt.GATT_SUCCESS || newState == BluetoothProfile.STATE_DISCONNECTED) linkUp = false
            if (!busy) {
                
                if (!linkUp) linkFailed(if (warming) "couldn’t connect (status $status)" else "dropped (status $status)")
                else if (warming) g.discoverServices()
                return@onMain
            }
            
            when {
                status != BluetoothGatt.GATT_SUCCESS -> { sessionStarted = false; fail("Couldn’t connect to your Fitbit Air (status $status).") }
                newState == BluetoothProfile.STATE_CONNECTED -> { mark("connected"); g.discoverServices() }
                newState == BluetoothProfile.STATE_DISCONNECTED -> { sessionStarted = false; fail("Your Fitbit Air disconnected.") }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = onMain(g) {
            if (status != BluetoothGatt.GATT_SUCCESS) return@onMain linkFailed("Service discovery failed (status $status).")
            val service = g.getService(TRACKER)
            val tx = service?.getCharacteristic(TX)
            val rx = service?.getCharacteristic(RX)
            if (tx == null || rx == null || rx.getDescriptor(CCCD) == null) return@onMain linkFailed("Your Fitbit Air’s tracker channel is missing.")
            txCharacteristic = tx
            rxCharacteristic = rx

            val next = Runnable {
                afterMtu = null
                if (g == gatt && !subscribe(g)) linkFailed("Could not subscribe to the tracker channel.")
            }
            afterMtu?.let(main::removeCallbacks)
            afterMtu = next
            if (g.requestMtu(MTU_WANTED)) main.postDelayed(next, MTU_WAIT_MS) else next.run()
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) = onMain(g) {
            if (status == BluetoothGatt.GATT_SUCCESS && mtu != linkMtu) {
                linkMtu = mtu
                log("Link MTU $mtu")
                stack?.updateMtu(mtu)
            }
            afterMtu?.let { main.removeCallbacks(it); it.run() }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = onMain(g) {
            if (d.uuid != CCCD) return@onMain
            if (status != BluetoothGatt.GATT_SUCCESS) return@onMain linkFailed("Tracker subscription failed (status $status).")
            warmDelay = WARM_RETRY_MS
            main.removeCallbacks(deafCheck)
            main.postDelayed(deafCheck, DEAF_CHECK_MS)
            if (!busy) {
                if (warming) {
                    warming = false
                    linkReadyAt = SystemClock.elapsedRealtime()
                    log("The link is open")
                    onLink(true)
                    logBattery(linkReadyAt)
                } else if (rediscovering) {
                    rediscovering = false
                    log("Open link: subscribed again after the services changed")
                } else if (resubscribedAt != 0L) {
                    log("Open link: subscribed again")
                }
                return@onMain
            }
            
            if (!awaitingSubscribe) return@onMain
            awaitingSubscribe = false
            mark("subscribed")
            if (!usedOpenLink) linkReadyAt = SystemClock.elapsedRealtime()
            waitForQuietChannel()
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) = onMain(g) {
            writeInFlight = false
            if (status != BluetoothGatt.GATT_SUCCESS) fail("Tracker write failed (status $status).") else writeNext()
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) =
            onMain(g) { onLinkStatusRead(g, c, value, status) }

        @Deprecated("Used below API 33")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT >= 33) return
            @Suppress("DEPRECATION")
            val value = c.value?.copyOf() ?: ByteArray(0)
            onMain(g) { onLinkStatusRead(g, c, value, status) }
        }

        override fun onServiceChanged(g: BluetoothGatt) = onMain(g) {
            log("The Fitbit Air says its services changed; finding them again")
            if (busy) {
                
                sessionStarted = false
                disposeSession()
                fail("Your Fitbit Air changed its Bluetooth services. Try again in a moment.")
            }
            if (gatt !== g) return@onMain
            rediscovering = true
            if (!g.discoverServices()) linkFailed("Could not find the Fitbit Air’s services again.")
        }

        override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) = onMain(g) {
            val signal = if (status == BluetoothGatt.GATT_SUCCESS) "$rssi dBm" else "unreadable (status $status)"
            if (statusLine != null) signalRead(signal) else log("Open link: signal $signal")
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) =
            onMain(g) { if (c.uuid == RX) received(value) }

        @Deprecated("Used below API 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT >= 33) return
            @Suppress("DEPRECATION")
            val value = c.value?.copyOf() ?: ByteArray(0)
            onMain(g) { if (c.uuid == RX) received(value) }
        }
    }

    private fun onMain(g: BluetoothGatt, block: () -> Unit) {
        main.post { if (g == gatt) block() }
    }

    private fun received(packet: ByteArray) {
        val now = SystemClock.elapsedRealtime()
        recentRx.addLast(now to packet.size)
        while (recentRx.size > 64 || (recentRx.isNotEmpty() && now - recentRx.first().first > 2_000)) recentRx.removeFirst()
        lastRxAt = now
        heardAt = now
        checkStuck()
        if (deafReported || now - heardReportedAt >= HEARD_EVERY_MS) {
            deafReported = false
            heardReportedAt = now
            onHeard()
        }
        if (rxSource != null) { sessionRx++; heardBand = true } else {
            traffic.record(now, packet.size)?.let(log)
            if (syncWatch.record(now, packet.size)) {
                
                log(String.format(Locale.ROOT, "Google Health sync started, its traffic %.1f s before", (now - syncWatch.startedAt) / 1000.0))
                onHealthSync(true)
                main.removeCallbacks(syncCheck)
                main.postDelayed(syncCheck, SYNC_CHECK_MS)
            }
        }
        if (silentSince != 0L) {
            log("The Fitbit Air is sending again, ${(now - silentSince) / 1000} s after it stopped answering")
            silentSince = 0L
            onHeardAgain()
        }
        
        logBattery(now)
        quietWait?.record(now, packet.size)
        rxSource?.receiveData(packet)?.subscribe({}, { fail("Receive failed: ${it.message}") })?.let(disposables::add)
    }

    private fun logBattery(now: Long) {
        if (now - batteryAt < BATTERY_EVERY_MS && batteryAt != 0L) return
        batteryAt = now
        val bm = context.getSystemService(BatteryManager::class.java) ?: return

        val restricted = Build.VERSION.SDK_INT >= 28 && context.getSystemService(ActivityManager::class.java)?.isBackgroundRestricted == true
        val unrestricted = context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
        val background = if (restricted) "restricted" else if (unrestricted) "unrestricted" else "optimised"
        log("Battery: phone ${bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}%${if (bm.isCharging) " charging" else ""}; " +
            "background $background; ${openFiles()} files open")
    }

    private fun openFiles(): Int = File("/proc/self/fd").list()?.size ?: -1

    private fun enqueue(packet: ByteArray) {
        txQueue.addLast(packet)
        writeNext()
    }

    private fun writeNext() {
        val g = gatt ?: return
        val c = txCharacteristic ?: return
        if (writeInFlight || statusReason != null) return
        main.removeCallbacks(writeRetry)
        val packet = txQueue.pollFirst() ?: return
        writeInFlight = true

        val status = try {
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeCharacteristic(c, packet, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
            } else {
                @Suppress("DEPRECATION")
                c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                @Suppress("DEPRECATION")
                c.value = packet
                @Suppress("DEPRECATION")
                if (g.writeCharacteristic(c)) BluetoothGatt.GATT_SUCCESS else WRITE_UNKNOWN
            }
        } catch (e: RuntimeException) {
            log("Tracker write failed: ${e.cause?.javaClass?.simpleName ?: e.javaClass.simpleName}")
            WRITE_DEAD
        }
        if (status == BluetoothGatt.GATT_SUCCESS) {
            txWritten++
            writeRetries = 0
            return
        }
        writeInFlight = false
        txQueue.addFirst(packet)
        txDeclined.add(status)
        
        if ((status == WRITE_BUSY || status == WRITE_UNKNOWN) && writeRetries < WRITE_RETRIES) {
            writeRetries++
            main.postDelayed(writeRetry, WRITE_RETRY_MS)
            return
        }
        val retries = writeRetries
        writeRetries = 0
        log("Tracker write declined (status $status${if (retries > 0) " after $retries retries" else ""})")
        
        if (status != WRITE_BUSY && status != WRITE_UNKNOWN) {
            txQueue.clear()

            if (status == WRITE_DEAD) { linkUp = false; sessionStarted = false }
            if (busy) fail("Android declined a Bluetooth write (status $status).")
        }
    }

    private fun waitForQuietChannel() {
        val now0 = SystemClock.elapsedRealtime()
        
        val wait = if (usedOpenLink) QuietWait(now0 - 700).also { w -> recentRx.forEach { w.record(it.first, it.second) } }
            else QuietWait(now0)
        quietWait = wait
        val tick = object : Runnable {
            override fun run() {
                if (quietWait !== wait) return
                val now = SystemClock.elapsedRealtime()
                if (wait.shouldWait(now)) {
                    main.postDelayed(this, 100)
                } else {
                    quietWait = null
                    quietPackets = wait.packets
                    mark("quiet")
                    startSession()
                }
            }
        }
        main.post(tick)
    }

    private fun startSession() {
        val g = gatt ?: return
        
        if (stack != null) disposeSession()
        try {
            GoldenGate.init()
            val tx = TxSink().also { txSink = it }
            val rx = RxSource().also { rxSource = it }
            disposables.add(tx.dataObservable.subscribe({ p -> main.post { if (txSink === tx) enqueue(p) } }, {}))
            val s = Stack(BluetoothAddressNodeKey(g.device.address), tx.thisPointer, rx.thisPointer,
                DtlsSocketNetifGattlink(), false)
            stack = s
            val ep = CoapEndpoint().also { endpoint = it }
            ep.attach(s)
            disposables.add(s.dtlsEventObservable.subscribe({ status ->
                main.post {
                    if (endpoint !== ep) return@post
                    when {
                        status.state == TlsProtocolState.TLS_STATE_SESSION && !sessionStarted -> onSession(ep)

                        status.state == TlsProtocolState.TLS_STATE_ERROR && sessionStarted && taps == 0 -> {
                            log("Handshake error ${status.lastError} after the secure session started, before the first buzz")
                            sessionLost = true
                            fail("Google Health took your Fitbit Air before the buzz. Try again in a moment.")
                        }
                        status.state == TlsProtocolState.TLS_STATE_ERROR && sessionStarted ->
                            log("Handshake error ${status.lastError} after the secure session started; carrying on")
                        status.state == TlsProtocolState.TLS_STATE_ERROR && status.lastError == TLS_UNKNOWN_IDENTITY -> {

                            wrongKeys++
                            mark("wrong key $wrongKeys")
                        }
                        status.state == TlsProtocolState.TLS_STATE_ERROR && status.lastError == TLS_LOST_RACE -> {
                            lostRaces++
                            retryHandshake("lost a handshake race with Google Health", LOST_RACE_RETRY_MS)
                        }
                    }
                }
            }, { main.post { fail("Secure transport failed: ${it.message}") } }))
            handshakeAttempts++
            armHandshakeDeadline(HANDSHAKE_TIMEOUT_MS)
            sessionRx = 0
            silenceCheck?.let(main::removeCallbacks)
            val onOpenLink = usedOpenLink && !fellBack
            silenceCheck = Runnable {
                silenceCheck = null
                if (endpoint !== ep || sessionStarted || sessionRx != 0) return@Runnable

                if (onOpenLink) reconnectFresh(g.device, "nothing received")
                else if (!heardBand) {
                    bandSilent = true
                    val message = "Your Fitbit Air didn’t answer. Try again in a moment."
                    
                    if (silentSince == 0L) readLinkStatus(g, "not answering") { fail(message) } else fail(message)
                }
            }.also { main.postDelayed(it, if (onOpenLink) OPEN_LINK_SILENCE_MS else BAND_SILENCE_MS) }
            log("Starting the secure session (attempt $handshakeAttempts)")
            s.start()
            applyMtu(s)
        } catch (e: UnsatisfiedLinkError) {
            fail("Golden Gate native libraries did not load: ${e.message}")
        } catch (t: Throwable) {
            fail("Golden Gate failed to start: ${t.message ?: t}")
        }
    }

    private fun armHandshakeDeadline(delayMs: Long) {
        handshakeDeadline?.let(main::removeCallbacks)
        val r = Runnable {
            handshakeDeadline = null
            if (sessionStarted) return@Runnable
            if (handshakeAttempts >= MAX_HANDSHAKE_ATTEMPTS) {
                fail("Google Health is using your Fitbit Air. Try again in a moment.")
            } else {
                disposeSession()
                startSession()
            }
        }
        handshakeDeadline = r
        main.postDelayed(r, delayMs)
    }

    private fun retryHandshake(reason: String, delayMs: Long) {
        mark("handshake $handshakeAttempts failed")
        if (handshakeAttempts >= MAX_HANDSHAKE_ATTEMPTS) return fail("Google Health is using your Fitbit Air ($reason).")
        log("Handshake $handshakeAttempts failed: $reason. Retrying in $delayMs ms")
        disposeSession()
        handshakeDeadline?.let(main::removeCallbacks)
        val r = Runnable {
            handshakeDeadline = null
            if (!sessionStarted && busy) startSession()
            else log("Retry not started (session ${if (sessionStarted) "started" else "not started"}, ${if (busy) "busy" else "idle"})")
        }
        handshakeDeadline = r
        main.postDelayed(r, delayMs)
    }

    private fun onSession(ep: CoapEndpoint) {
        sessionStarted = true
        main.removeCallbacks(connectTimeout)
        mark("session")
        handshakeDeadline?.let(main::removeCallbacks)
        handshakeDeadline = null

        if (!linkBoosted) linkBoosted = gatt?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH) == true
        if (stopRequested) return succeed("Stopped before the first buzz.")
        if (command is BandCommand.Battery) return readBattery(ep) { ok -> if (ok) succeed("Read the battery.") else fail("Couldn’t read the battery.") }
        val cached = prefs.getInt(STRENGTH_KEY, 0).takeIf { it == AirHaptics.LOW || it == AirHaptics.HIGH }
        val current: Single<Int> = if (cached != null) Single.just(cached) else readStrength(ep)
        disposables.add(current.subscribe(
            { s -> main.post { strength = s; nextTap(ep, 0) } },
            { e -> main.post { fail("Couldn’t read the strength: ${e.message}") } },
        ))
    }

    private fun nextTap(ep: CoapEndpoint, index: Int) {
        if (endpoint !== ep || !busy) return
        val cmd = command ?: return
        val elapsed = SystemClock.elapsedRealtime() - startedAt
        val more = when (cmd) {
            is BandCommand.Taps -> index < cmd.count
            is BandCommand.Ring -> !stopRequested && elapsed < cmd.maxMs
            BandCommand.Battery -> false
        }
        if (!more) return verifyAndFinish(ep)
        val tapStart = SystemClock.elapsedRealtime()
        val body = AirHaptics.tapBody(strength, cmd.strength)
        disposables.add(post(ep, body).subscribe({
            main.post {
                strength = cmd.strength
                taps++
                if (firstBuzzAt == null) {
                    firstBuzzAt = SystemClock.elapsedRealtime()
                    mark("buzzed")
                    onBuzz?.invoke()
                }
                val gap = when (cmd) {
                    is BandCommand.Taps -> BandCommand.GAP_MS
                    is BandCommand.Ring -> (cmd.intervalMs - (SystemClock.elapsedRealtime() - tapStart)).coerceAtLeast(0)
                    BandCommand.Battery -> 0L
                }
                main.postDelayed({ nextTap(ep, index + 1) }, if (cmd is BandCommand.Taps && index + 1 >= cmd.count) 0 else gap)
            }
        }, { e ->
            main.post {
                if (endpoint !== ep) return@post
                
                if (taps == 0) sessionLost = true
                fail("The buzz failed: ${e.message}")
            }
        }))
    }

    private fun verifyAndFinish(ep: CoapEndpoint) {
        val expected = strength
        disposables.add(readStrength(ep).flatMap { after ->
            if (after == expected) Single.just(expected)
            else post(ep, AirHaptics.entry(expected)).flatMap {
                Single.error<Int>(IllegalStateException("Strength read back as $after; restored $expected."))
            }
        }.subscribe(
            { s ->
                main.post {
                    prefs.edit().putInt(STRENGTH_KEY, s).apply()
                    val buzzed = "Buzzed $taps time${if (taps == 1) "" else "s"}."
                    if (wantBattery()) readBattery(ep) { succeed(buzzed) } else succeed(buzzed)
                }
            },
            { e -> main.post { fail(e.message ?: "Strength check failed.") } },
        ))
    }

    private fun readBattery(ep: CoapEndpoint, then: (Boolean) -> Unit) {
        mark("battery")
        val request = OutgoingRequestBuilder(AirBattery.PATH, Method.GET).expectSuccess(false).forceNonBlockwise(true)
            .maxResendCount(0).build()
        disposables.add(ep.responseFor(request).timeout(REQUEST_TIMEOUT_S, TimeUnit.SECONDS).flatMap { response ->
            response.body.asData().map { body ->
                if (response.responseCode.responseClass.toInt() != 2) throw IllegalStateException("rejected (${response.responseCode})")
                AirBattery.decode(body) ?: throw IllegalStateException("unreadable reply of ${body.size} bytes")
            }
        }.subscribe(
            { r -> main.post { onBattery(r); then(true) } },
            { e -> main.post { log("Battery read failed: ${e.message}"); then(false) } },
        ))
    }

    private fun mark(phase: String) {
        phases[phase] = SystemClock.elapsedRealtime() - startedAt
        onPhase()
    }

    private fun readStrength(ep: CoapEndpoint): Single<Int> =
        send(ep, Method.PUT, AirHaptics.READ_REQUEST, maxResend = null).flatMap { response ->
            response.body.asData().map { body ->
                if (response.responseCode.responseClass.toInt() != 2) {
                    throw IllegalStateException("Strength read rejected (${response.responseCode}).")
                }
                AirHaptics.parseStrength(body)
                    ?: throw IllegalStateException("Unexpected settings body ${body.joinToString(" ") { "%02X".format(it) }}.")
            }
        }

    private fun post(ep: CoapEndpoint, body: ByteArray): Single<Unit> =
        send(ep, Method.POST, body, maxResend = 0).map { response ->
            if (response.responseCode.responseClass.toInt() != 2) {
                throw IllegalStateException("Your Fitbit Air rejected the write (${response.responseCode}).")
            }
        }

    private fun send(ep: CoapEndpoint, method: Method, body: ByteArray, maxResend: Int?): Single<IncomingResponse> {
        val builder = OutgoingRequestBuilder("/settings", method).expectSuccess(false).forceNonBlockwise(true)
        if (maxResend != null) builder.maxResendCount(maxResend)
        return ep.responseFor(builder.body(body).build()).timeout(REQUEST_TIMEOUT_S, TimeUnit.SECONDS)
    }

    private fun succeed(message: String) = finish(true, message)

    private fun fail(message: String) = finish(false, message)

    private fun finish(ok: Boolean, message: String) {
        val done = onDone ?: return
        onDone = null
        onBuzz = null
        command = null
        awaitingSubscribe = false
        main.removeCallbacks(connectTimeout)

        handshakeDeadline?.let(main::removeCallbacks)
        handshakeDeadline = null
        silenceCheck?.let(main::removeCallbacks)
        silenceCheck = null
        quietWait = null
        log(if (ok) message else "Failed: $message")
        log(stepsLine())
        val result = {
            BandResult(ok, message, firstBuzzAt?.let { it - startedAt }, SystemClock.elapsedRealtime() - startedAt,
                taps, handshakeAttempts, wrongKeys, lostRaces,
                link, LinkedHashMap(phases), bandSilent, sessionLost)
        }
        if (bandSilent && silentSince == 0L) silentSince = SystemClock.elapsedRealtime()
        val end = {

            if (keepLinkOpen && linkUp && gatt != null && !bandSilent) { releaseSession(); onLink(true) } else { closeTransport(); scheduleWarm() }
        }

        val ranStack = stack != null && linkUp && !bandSilent
        if ((sessionStarted || ranStack) && gatt != null) {
            handOff { end(); done(result()) }
        } else {
            end()
            done(result())
        }
    }

    private fun stepsLine(): String = buildString {
        append("Steps on the ").append(if (fellBack) "open link, then a new connection" else if (usedOpenLink) "open link" else "new connection").append(": ")
        append(phases.entries.joinToString(", ") { "${it.key} ${it.value} ms" }.ifEmpty { "none" })
        append("; $handshakeAttempts handshake${if (handshakeAttempts == 1) "" else "s"}, $wrongKeys wrong key${if (wrongKeys == 1) "" else "s"}, ")
        append("$lostRaces lost race${if (lostRaces == 1) "" else "s"}; $quietPackets packets heard while waiting for quiet")
        append("; $txWritten packets written")
        append(if (linkMtu > DEFAULT_MTU) " (MTU $linkMtu)" else " (20-byte pieces, MTU unknown)")
        if (txDeclined.isNotEmpty()) append(", ${txDeclined.size} declined (status ${txDeclined.distinct().joinToString("/")})")
        if (duringSync) append("; started during a Google Health sync")
        append("; ${openFiles()} files open")
    }

    private fun handOff(then: () -> Unit) {
        val g = gatt ?: return then()
        disposeSession()
        var finished = false
        val handOffAt = SystemClock.elapsedRealtime()
        
        val muted = java.util.concurrent.atomic.AtomicBoolean(false)
        val complete = { outcome: String ->
            if (!finished) {
                finished = true
                muted.set(true)
                log("Handed the channel back to Google Health: $outcome after ${SystemClock.elapsedRealtime() - handOffAt} ms")
                then()
            }
        }
        main.postDelayed({ complete("timed out") }, HANDOFF_TIMEOUT_MS)
        try {
            val tx = TxSink().also { txSink = it }
            val rx = RxSource().also { rxSource = it }
            disposables.add(tx.dataObservable.subscribe({ p -> if (!muted.get()) main.post { if (txSink === tx && !muted.get()) enqueue(p) } }, {}))
            val s = Stack(BluetoothAddressNodeKey(g.device.address), tx.thisPointer, rx.thisPointer,
                DtlsSocketNetifGattlink(), false, RefusingKeyResolver)
            stack = s
            disposables.add(s.stackEventObservable.subscribe({ event ->
                if (event is StackEvent.GattlinkSessionResent) { muted.set(true); main.post { complete("done") } }
            }, {}))
            s.start()
            applyMtu(s)
        } catch (t: Throwable) {
            complete("failed: ${t.message}")
        }
    }

    private fun applyMtu(s: Stack) {
        if (linkMtu > DEFAULT_MTU) s.updateMtu(linkMtu)
    }

    private fun disposeSession() {
        disposables.clear()
        endpoint?.close(); endpoint = null
        stack?.close(); stack = null
        rxSource?.close(); rxSource = null
        txSink?.close(); txSink = null
        txQueue.clear()
        writeInFlight = false
        main.removeCallbacks(writeRetry)
        writeRetries = 0
    }

    private fun releaseSession() {
        handshakeDeadline?.let(main::removeCallbacks)
        handshakeDeadline = null
        silenceCheck?.let(main::removeCallbacks)
        silenceCheck = null
        quietWait = null
        disposeSession()
        if (linkBoosted) gatt?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_LOW_POWER)
        linkBoosted = false
    }

    private fun syncEnded() {
        main.removeCallbacks(syncCheck)
        log(String.format(Locale.ROOT, "Google Health sync ended: %.1f kB in %d s", syncWatch.lastBytes / 1000.0, syncWatch.lastMs / 1000))
        onHealthSync(false)
    }

    private fun closeTransport() {
        traffic.close(SystemClock.elapsedRealtime())?.let(log)
        main.removeCallbacks(deafCheck)
        resubscribedAt = 0L
        if (syncWatch.stop(SystemClock.elapsedRealtime())) syncEnded()
        handshakeDeadline?.let(main::removeCallbacks)
        handshakeDeadline = null
        silenceCheck?.let(main::removeCallbacks)
        silenceCheck = null
        quietWait = null
        
        main.removeCallbacks(statusTimeout)
        statusReason = null
        statusThen = null
        statusConfig = null
        statusLine = null
        rediscovering = false
        healthyStatusLogged = false
        disposeSession()
        val g = gatt
        gatt = null
        if (linkUp) onLink(false)
        deafReported = false
        linkUp = false
        warming = false
        txCharacteristic = null
        linkMtu = 0
        afterMtu?.let(main::removeCallbacks)
        afterMtu = null
        rxCharacteristic = null
        if (g != null) {
            if (linkBoosted) g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_LOW_POWER)
            g.disconnect()
            g.close()
        }
        linkBoosted = false
    }
}

class QuietWait(private val startedAt: Long) {
    private val recent = ArrayDeque<Pair<Long, Int>>()
    var packets = 0
        private set

    fun record(now: Long, bytes: Int) {
        packets++
        recent.addLast(now to bytes)
    }

    fun shouldWait(now: Long): Boolean {
        val elapsed = now - startedAt
        if (elapsed >= 10_000) return false
        if (packets == 0 && elapsed >= 300) return false
        while (recent.isNotEmpty() && now - recent.first().first > 1_200) recent.removeFirst()
        val busy = recent.sumOf { it.second } >= 400
        return busy || elapsed < 700
    }
}

class SyncWatch {
    private val recent = ArrayDeque<Pair<Long, Int>>()
    
    var startedAt = 0L
        private set
    private var bytes = 0L

    var syncing = false
        private set
    
    var windowBytes = 0
        private set
    
    var lastBytes = 0L
        private set
    var lastMs = 0L
        private set

    fun record(now: Long, size: Int): Boolean {
        recent.addLast(now to size)
        if (syncing) bytes += size
        trim(now)
        if (syncing || windowBytes < START_BYTES) return false
        syncing = true
        startedAt = recent.first().first
        bytes = windowBytes.toLong()
        return true
    }

    fun update(now: Long): Boolean {
        trim(now)
        return syncing && windowBytes < END_BYTES && stop(now)
    }

    fun stop(now: Long): Boolean {
        if (!syncing) { recent.clear(); windowBytes = 0; return false }
        syncing = false
        lastBytes = bytes
        lastMs = now - startedAt
        recent.clear()
        windowBytes = 0
        return true
    }

    private fun trim(now: Long) {
        while (recent.isNotEmpty() && now - recent.first().first >= WINDOW_MS) recent.removeFirst()
        windowBytes = recent.sumOf { it.second }
    }

    companion object {
        const val WINDOW_MS = 10_000L
        const val START_BYTES = 3_000
        const val END_BYTES = 1_000
    }
}

class HealthTraffic {
    private var since = 0L
    private var packets = 0
    private var bytes = 0L
    private var bucketStart = 0L
    private var bucketBytes = 0
    private var busiest = 0

    fun record(now: Long, size: Int): String? {
        if (packets == 0) since = now
        if (packets == 0 || now - bucketStart >= BUCKET_MS) {
            busiest = maxOf(busiest, bucketBytes)
            bucketStart = now
            bucketBytes = 0
        }
        bucketBytes += size
        packets++
        bytes += size
        return if (now - since >= REPORT_MS) report(now) else null
    }

    fun close(now: Long): String? {
        if (packets > 0 && now - since >= MIN_REPORT_MS) return report(now)
        reset()
        return null
    }

    private fun report(now: Long): String {
        val line = String.format(Locale.ROOT, "Google Health traffic: %d packets, %.1f kB in %.1f min; busiest 10 s %.1f kB",
            packets, bytes / 1000.0, (now - since) / 60_000.0, maxOf(busiest, bucketBytes) / 1000.0)
        reset()
        return line
    }

    private fun reset() {
        packets = 0
        bytes = 0
        bucketBytes = 0
        busiest = 0
    }

    companion object {
        const val REPORT_MS = 5 * 60_000L
        const val BUCKET_MS = 10_000L
        const val MIN_REPORT_MS = 60_000L
    }
}
