package com.diy.homeview.data.buds

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import com.diy.homeview.BuildConfig
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID

/** Live buds state for the Home face. Null means not connected. Sample data by default so previews work. */
val LocalBudsState = staticCompositionLocalOf<StateFlow<BudsState?>> { MutableStateFlow(BudsReader.Sample) }

/** Sends settings to the buds (the noise control tile). Does nothing by default, e.g. in previews. */
interface BudsControl {
    fun setNoise(mode: NoiseMode)
}

val LocalBudsControl = staticCompositionLocalOf<BudsControl> { object : BudsControl { override fun setNoise(mode: NoiseMode) = Unit } }

/** Where a bud is, as the buds report it. */
enum class BudPlace { Unknown, Wearing, Idle, InOpenCase, InClosedCase }

/**
 * Noise control modes, in the order the tile shows them, with the value the buds use for each.
 * Values follow GalaxyBudsClient's newer buds (0 off, 1 noise cancelling, 2 ambient, 3 the fourth mode); the spike on
 * the S23 checks them against what Galaxy Wearable sends (see the plan doc).
 */
enum class NoiseMode(val wire: Int) {
    Off(0),
    Ambient(2),
    Adaptive(3),
    NoiseCancelling(1),
    ;

    companion object {
        fun fromWire(v: Int) = entries.firstOrNull { it.wire == v }
    }
}

data class BudsState(
    /** The name given to the buds when they were paired, e.g. "Neresh's Buds4 Pro". */
    val name: String,
    val left: Int?,
    val right: Int?,
    val case: Int?,
    val leftPlace: BudPlace,
    val rightPlace: BudPlace,
    /** False when these are the last numbers seen (buds asleep in the closed case or out of range). */
    val connected: Boolean = true,
    /** The noise control mode, once the buds have told us (null until then). */
    val noise: NoiseMode? = null,
)

/**
 * Reads battery straight from paired Galaxy Buds over Samsung's own Bluetooth channel, the way the open-source
 * GalaxyBudsClient does. No server, nothing installed. The buds send a status message when the channel opens and
 * again whenever something changes (a bud taken out, the case opened).
 *
 * Message frame (Buds+ and newer): 0xFD, 2-byte little-endian header (low 10 bits = length of id + payload + CRC),
 * message id, payload, 2-byte CRC, 0xDD.
 *
 * SPIKE: everything raw is logged under the logcat tag "BudsReader" so the Buds4 Pro layout can be checked.
 */
class BudsReader(private val context: Context) : BudsControl {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var name: String = "Galaxy Buds"
    @Volatile private var hadSession = false

    private val prefs = context.getSharedPreferences("buds", Context.MODE_PRIVATE)

    /** Starts with the last numbers seen, so the tile has something to show while the buds sleep in the case. */
    private val _state = MutableStateFlow(loadLast())
    val state: StateFlow<BudsState?> = _state

    private fun loadLast(): BudsState? {
        val parts = prefs.getString(KEY_LAST, null)?.split('|') ?: return null
        if (parts.size < 6) return null
        return runCatching {
            BudsState(
                name = parts[0],
                left = parts[1].toIntOrNull(),
                right = parts[2].toIntOrNull(),
                case = parts[3].toIntOrNull(),
                leftPlace = BudPlace.valueOf(parts[4]),
                rightPlace = BudPlace.valueOf(parts[5]),
                connected = false,
                noise = prefs.getString(KEY_NOISE, null)?.let { n -> NoiseMode.entries.firstOrNull { it.name == n } },
            )
        }.getOrNull()
    }

    private fun saveNoise(m: NoiseMode) {
        prefs.edit().putString(KEY_NOISE, m.name).apply()
    }

    private fun saveLast(s: BudsState) {
        prefs.edit().putString(KEY_LAST, listOf(s.name, s.left, s.right, s.case, s.leftPlace, s.rightPlace).joinToString("|") { it?.toString() ?: "" }).apply()
    }

    private fun markDisconnected() {
        _state.value = _state.value?.copy(connected = false)
    }

    /** Marks the buds disconnected only if no new session starts within the grace period. */
    private var graceJob: Job? = null

    /**
     * Starts reading. Call when the app comes on screen ([stop] when it leaves), so nothing runs in the background.
     * Retries: 2 s after a session ends (the buds sometimes drop the link while worn), otherwise 15 s, 30 s, then
     * every 60 s while the buds are asleep in the closed case or out of range.
     */
    /** Wakes the retry wait at once when the phone connects to the buds (the case was opened). */
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var aclReceiver: BroadcastReceiver? = null

    private fun listenForBuds() {
        if (aclReceiver != null) return
        val r = object : BroadcastReceiver() {
            @SuppressLint("MissingPermission")
            override fun onReceive(c: Context, intent: Intent) {
                val d = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                val isBuds = runCatching { d?.uuids?.any { it.uuid == SPP_UUID } == true || d?.name?.contains("Buds", true) == true }.getOrDefault(false)
                if (isBuds) {
                    log { "phone connected to the buds: retry now" }
                    wake.trySend(Unit)
                }
            }
        }
        aclReceiver = r
        runCatching { context.registerReceiver(r, IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED)) }
    }

    private fun stopListening() {
        aclReceiver?.let { runCatching { context.unregisterReceiver(it) } }
        aclReceiver = null
    }

    /** Waits [ms], or less if the phone connects to the buds meanwhile. Returns true if woken. */
    private suspend fun waitOrWake(ms: Long): Boolean = withTimeoutOrNull(ms) { wake.receive() } != null

    @SuppressLint("MissingPermission")
    fun start() {
        if (job?.isActive == true) return
        listenForBuds()
        job = scope.launch {
            var failures = 0
            while (isActive) {
                hadSession = false
                try {
                    val device = findBuds()
                    if (device == null) {
                        log { "no paired Buds found" }
                    } else {
                        readFrom(device)
                    }
                } catch (e: SecurityException) {
                    log { "no Bluetooth permission: ${e.message}" }
                    return@launch
                } catch (e: IOException) {
                    log { "connection ended: ${e.message}" }
                }
                if (hadSession) {
                    failures = 0
                    startGrace()
                    delay(2_000)
                } else {
                    failures++
                    val woken = waitOrWake(
                        when {
                            failures <= 0 -> 2_000L // just woken by the phone connecting: a quick second try
                            failures == 1 -> 15_000L
                            failures == 2 -> 30_000L
                            else -> 60_000L
                        },
                    )
                    if (woken) {
                        // The buds' own channel opens a moment after the phone's connection: give it a second,
                        // then retry quickly a couple of times.
                        failures = -1
                        delay(1_200)
                    }
                }
            }
        }
    }

    fun stop() {
        stopListening()
        job?.cancel()
        job = null
        graceJob?.cancel()
        graceJob = null
        runCatching { socket?.close() }
        socket = null
        markDisconnected()
    }

    /** The tile keeps the buds as connected for 8 s after a drop, so a quick reconnect doesn't flash "Not connected". */
    private fun startGrace() {
        graceJob?.cancel()
        // The lid was shut (a bud said "in closed case"): no reconnect is coming, so only leave time for the tile's
        // lid-closing animation, then free the 3D view.
        val s = _state.value
        val lidShut = s?.leftPlace == BudPlace.InClosedCase || s?.rightPlace == BudPlace.InClosedCase
        graceJob = scope.launch {
            delay(if (lidShut) 1_600 else 8_000)
            markDisconnected()
        }
    }

    @SuppressLint("MissingPermission")
    private fun findBuds(): BluetoothDevice? {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
        val bonded = adapter.bondedDevices.orEmpty()
        return bonded.firstOrNull { d -> d.uuids?.any { it.uuid == SPP_UUID } == true }
            ?: bonded.firstOrNull { it.name?.contains("Buds", ignoreCase = true) == true }
    }

    @SuppressLint("MissingPermission")
    private fun readFrom(device: BluetoothDevice) {
        log { "connecting to ${device.name}" }
        name = device.name ?: "Galaxy Buds"
        val s = device.createRfcommSocketToServiceRecord(SPP_UUID)
        socket = s
        s.use { sock ->
            sock.connect()
            hadSession = true
            graceJob?.cancel()
            wake.tryReceive() // drop a wake-up that arrived before we connected
            log { "connected" }
            val input = sock.inputStream
            val buf = ByteArray(2048)
            var pending = ByteArray(0)
            while (true) {
                val n = input.read(buf)
                if (n < 0) throw IOException("stream closed")
                pending += buf.copyOf(n)
                pending = consumeFrames(pending)
            }
        }
    }

    /** Pulls every complete frame out of [data] and returns what is left over. */
    private fun consumeFrames(data: ByteArray): ByteArray {
        var i = 0
        while (true) {
            while (i < data.size && data[i] != SOM) i++
            if (data.size - i < 4) break
            val header = (data[i + 1].toInt() and 0xFF) or ((data[i + 2].toInt() and 0xFF) shl 8)
            val length = header and 0x3FF
            val end = i + 3 + length // index of EOM
            if (end >= data.size) break
            if (data[end] != EOM || length < 3) { i++; continue }
            val id = data[i + 3].toInt() and 0xFF
            val payload = data.copyOfRange(i + 4, end - 2)
            checkCrc(data, i, end)
            log { "msg 0x%02X len=%d payload=%s".format(id, payload.size, payload.hex()) }
            handle(id, payload)
            i = end + 1
        }
        return data.copyOfRange(i.coerceAtMost(data.size), data.size)
    }

    private fun handle(id: Int, p: ByteArray) {
        // SPIKE: which message carries the noise mode on the Buds4 Pro is not known yet. 0x77 is not it (it follows
        // the placement byte). Log ids other than the usual status ones, to spot the one that changes with the mode.
        if (id != MSG_STATUS && id != MSG_EXTENDED_STATUS && id != 0xC2 && id != 0x77 && id != 0xF4) {
            log { "other msg 0x%02X: %s".format(id, p.hex()) }
        }
        if (id == MSG_NOISE_REPORT && p.size >= 9 && p[0] == p[8]) {
            // Captured on the S23: byte 0 (repeated at byte 8) is the mode, 0 off, 2 ambient, 3 adaptive, 1 noise cancelling.
            NoiseMode.fromWire(p[0].toInt())?.let { m ->
                log { "noise mode $m" }
                _state.value = _state.value?.copy(noise = m)
                saveNoise(m)
            }
            return
        }
        val parsed = when (id) {
            MSG_EXTENDED_STATUS -> if (p.size >= 8) status(p[2], p[3], p[6], p[7]) else null
            MSG_STATUS -> if (p.size >= 7) status(p[1], p[2], p[5], p[6]) else null
            else -> null
        } ?: return
        log { "battery L=${parsed.left} R=${parsed.right} case=${parsed.case} place L=${parsed.leftPlace} R=${parsed.rightPlace}" }
        _state.value = parsed
        saveLast(parsed)
    }

    private fun status(left: Byte, right: Byte, placement: Byte, case: Byte): BudsState {
        val pl = placement.toInt() and 0xFF
        return BudsState(
            name = name,
            left = percent(left),
            right = percent(right),
            case = percent(case),
            leftPlace = place(pl shr 4),
            rightPlace = place(pl and 0x0F),
            noise = _state.value?.noise,
        )
    }

    /** Which byte order the buds use for the CRC, learned from the first message that checks out (null: not yet). */
    @Volatile private var crcLowFirst: Boolean? = null

    /** Spike check: does the CRC of a received frame match, and in which byte order? Logged until it is known. */
    private fun checkCrc(data: ByteArray, som: Int, eom: Int) {
        if (crcLowFirst != null) return
        val crc = crc16(data, som + 3, eom - 2)
        val lo = data[eom - 2].toInt() and 0xFF
        val hi = data[eom - 1].toInt() and 0xFF
        crcLowFirst = when (crc) {
            lo or (hi shl 8) -> true
            hi or (lo shl 8) -> false
            else -> null
        }
        log { "crc check: computed %04X, frame bytes %02X %02X -> lowFirst=%s".format(crc, lo, hi, crcLowFirst) }
    }

    /** Switches the buds' noise control. Shown on the tile straight away; the buds confirm with a noise update. */
    override fun setNoise(mode: NoiseMode) {
        val s = socket ?: return
        _state.value = _state.value?.copy(noise = mode)
        saveNoise(mode)
        scope.launch {
            val frame = encode(MSG_NOISE_SET, byteArrayOf(mode.wire.toByte()))
            log { "send noise $mode: ${frame.hex()}" }
            try {
                synchronized(s) { s.outputStream.apply { write(frame); flush() } }
            } catch (e: IOException) {
                log { "send failed: ${e.message}" }
            }
        }
    }

    /** A request frame: 0xFD, header (length of id + payload + CRC), id, payload, CRC16, 0xDD. */
    private fun encode(id: Int, payload: ByteArray): ByteArray {
        val size = 1 + payload.size + 2
        val body = byteArrayOf(id.toByte()) + payload
        val crc = crc16(body, 0, body.size)
        val crcBytes = if (crcLowFirst != false) byteArrayOf(crc.toByte(), (crc shr 8).toByte())
        else byteArrayOf((crc shr 8).toByte(), crc.toByte())
        return byteArrayOf(SOM, size.toByte(), (size shr 8).toByte()) + body + crcBytes + byteArrayOf(EOM)
    }

    /** CRC-16/XMODEM (CCITT polynomial 0x1021, start 0), over bytes [from, until). */
    private fun crc16(b: ByteArray, from: Int, until: Int): Int {
        var crc = 0
        for (k in from until until) {
            crc = crc xor ((b[k].toInt() and 0xFF) shl 8)
            repeat(8) { crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1 }
            crc = crc and 0xFFFF
        }
        return crc
    }

    private fun percent(b: Byte): Int? = (b.toInt() and 0xFF).takeIf { it in 1..100 }

    private fun place(v: Int) = when (v) {
        1 -> BudPlace.Wearing
        2 -> BudPlace.Idle
        3 -> BudPlace.InOpenCase
        4 -> BudPlace.InClosedCase
        else -> BudPlace.Unknown
    }

    private fun ByteArray.hex() = joinToString(" ") { "%02X".format(it) }

    companion object {
        /** Made-up data for previews and the dev panel's "Use sample data" switch. */
        val Sample = BudsState("Galaxy Buds4 Pro", left = 100, right = 100, case = 88, leftPlace = BudPlace.InOpenCase, rightPlace = BudPlace.InOpenCase, noise = NoiseMode.NoiseCancelling)

        private const val TAG = "BudsReader"

        /** Debug builds only: the buds' name (which carries the owner's name) and raw frames never reach a release log. */
        private inline fun log(message: () -> String) {
            if (BuildConfig.DEBUG) Log.i(TAG, message())
        }
        private const val KEY_LAST = "last_state"
        /** Samsung's channel on Buds+ and newer. Listed in the Buds4 Pro's service list on the S23. */
        val SPP_UUID: UUID = UUID.fromString("2e73a4ad-332d-41fc-90e2-16bef06523f2")
        private const val SOM: Byte = 0xFD.toByte()
        private const val EOM: Byte = 0xDD.toByte()
        private const val MSG_STATUS = 0x60
        private const val MSG_EXTENDED_STATUS = 0x61
        /** To the buds: set the noise control (GalaxyBudsClient: NOISE_CONTROLS). */
        private const val MSG_NOISE_SET = 0x78
        /** From the buds: the noise mode changed (sent on a change, not on connect). */
        private const val MSG_NOISE_REPORT = 0x77
        private const val KEY_NOISE = "noise"
    }
}
