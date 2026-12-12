package com.diy.homeview.data.rides

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.util.Log
import android.view.accessibility.AccessibilityWindowInfo
import com.diy.homeview.BuildConfig
import com.diy.homeview.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * "Ride Reader": reads the live fares off the Uber and PickMe screens. Turned on by hand in Android's
 * Accessibility settings. It only runs when HomeView asks for a scan:
 *
 * 1. Opens Uber with a link that fills in pickup = my location and drop = Home. Uber lands on its fare list.
 * 2. Opens PickMe, taps the search box and then the saved Home place (PickMe has no such link).
 * 3. Reads both fare lists and brings HomeView back to the front.
 *
 * It never books anything: the only taps it makes are on the two PickMe elements named in [AllowedTaps], found by
 * their labels (never by a fixed screen position), and it refuses any tap whose element mentions booking words.
 */
class RideReaderService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var scanJob: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        enabled.value = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        stop()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stop()
        scope.cancel()
        super.onDestroy()
    }

    private fun stop() {
        scanJob?.cancel()
        if (instance === this) instance = null
        enabled.value = false
        scanning.value = false
    }

    // Screens are read by polling during a scan, not from events.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    private fun scan(homeLat: Double?, homeLng: Double?) {
        if (scanJob?.isActive == true) return
        scanning.value = true
        scanJob = scope.launch {
            val status = mutableMapOf<RideProvider, ProviderStatus>()
            val quotes = mutableListOf<RideQuote>()
            try {
                for (provider in RideProvider.entries) {
                    val (s, q) = withTimeoutOrNull(PER_APP_TIMEOUT_MS) { readProvider(provider, homeLat, homeLng) }
                        ?: (ProviderStatus.CouldNotRead to emptyList())
                    status[provider] = s
                    quotes += q
                    if (BuildConfig.DEBUG) Log.d(TAG, "${provider.label} result: $s $q")
                }
            } finally {
                scanning.value = false
                results.value = RideSnapshot(
                    quotes = quotes,
                    checkedAtMillis = System.currentTimeMillis(),
                    status = RideProvider.entries.associateWith { status[it] ?: ProviderStatus.CouldNotRead },
                )
                bringHomeViewBack()
            }
        }
    }

    private suspend fun readProvider(
        provider: RideProvider,
        homeLat: Double?,
        homeLng: Double?,
    ): Pair<ProviderStatus, List<RideQuote>> {
        if (packageManager.getLaunchIntentForPackage(provider.packageName) == null) {
            return ProviderStatus.NotInstalled to emptyList()
        }
        val launch = when (provider) {
            RideProvider.Uber -> {
                if (homeLat == null || homeLng == null) return ProviderStatus.NeedsHome to emptyList()
                Intent(Intent.ACTION_VIEW, Uri.parse(uberLink(homeLat, homeLng))).setPackage(provider.packageName)
            }
            RideProvider.PickMe -> packageManager.getLaunchIntentForPackage(provider.packageName)!!
        }
        startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

        // Fares fill in (and Uber's selected row can drop its fare again), so keep the latest fare seen for each
        // vehicle and stop once all three are known, or a few seconds after the first fare appeared.
        val best = mutableMapOf<RideKind, RideQuote>()
        var firstFareAt = 0L
        var scrolls = 0
        var scrollsBack = 0
        var backs = 0
        val tapsDone = mutableMapOf<String, Int>()
        while (true) {
            delay(POLL_MS)
            val root = rootInActiveWindow ?: continue
            if (root.packageName?.toString() != provider.packageName) continue
            val texts = collectTexts(root)
            debugLog(provider, texts)

            // PickMe can still be showing the fares of an older trip. Only trust fares after the reader itself chose
            // Home in this scan; until then step back (Android's own Back, never a tap) toward PickMe's search.
            if (provider == RideProvider.PickMe && RidePriceParser.hasPrices(texts) && "btn_home_location" !in tapsDone) {
                if (backs >= MAX_BACKS) return ProviderStatus.CouldNotRead to emptyList()
                backs++
                if (BuildConfig.DEBUG) Log.d(TAG, "PickMe shows an old trip's fares: back")
                performGlobalAction(GLOBAL_ACTION_BACK)
                delay(AFTER_TAP_MS)
                continue
            }

            if (RidePriceParser.hasPrices(texts)) {
                RidePriceParser.parse(provider, texts).forEach { best[it.kind] = it }
                if (firstFareAt == 0L) firstFareAt = System.currentTimeMillis()
                if (best.size == RideKind.entries.size) break
                // PickMe shows three cards at a time and may open already scrolled (e.g. Flex, Mini, Car with Tuk and
                // Bike off to the left): go back to the start first, then forward (never a tap).
                if (provider == RideProvider.PickMe) {
                    if (scrollsBack < MAX_SCROLLS_BACK && scrollFares(root, forward = false)) {
                        scrollsBack++
                        delay(AFTER_TAP_MS)
                        continue
                    }
                    if (scrolls < MAX_SCROLLS && scrollFares(root, forward = true)) {
                        scrolls++
                        delay(AFTER_TAP_MS)
                        continue
                    }
                }
                if (System.currentTimeMillis() - firstFareAt >= SETTLE_MS) break
                continue
            }

            if (provider == RideProvider.PickMe) {
                val home = findByLabel(root, "btn_home_location")
                if (home != null) {
                    // "Add Home" means no Home is saved in PickMe yet.
                    if (subtreeText(home).any { it.contains("Add Home", ignoreCase = true) }) {
                        return ProviderStatus.NeedsHome to emptyList()
                    }
                    if (tapOnce(home, "btn_home_location", tapsDone)) continue
                }
                // Since 2026-11-15 the search box opens a map with an empty drop field; tapping that field brings up
                // the list with the saved Home row (also when it still holds an old trip's drop).
                val drop = findByLabel(root, "txt_drop_location")
                if (drop != null) {
                    if (tapOnce(drop, "txt_drop_location", tapsDone)) continue
                } else {
                    val search = findByLabel(root, "btn_search")
                    if (search != null && tapOnce(search, "btn_search", tapsDone)) continue
                }
                // PickMe can also resume on a leftover booking screen (map, Cash, Book Now) with no fare cards and
                // none of the search elements: step back (Android's Back, never a tap). Only when the screen has its
                // own back arrow, so a loading splash is never backed out of.
                if (home == null && drop == null && "btn_home_location" !in tapsDone &&
                    findByLabel(root, "btn_back_arrow") != null && backs < MAX_BACKS
                ) {
                    backs++
                    if (BuildConfig.DEBUG) Log.d(TAG, "PickMe stuck on an old booking screen: back")
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    delay(AFTER_TAP_MS)
                    continue
                }
            }
        }
        val quotes = RideKind.entries.mapNotNull { best[it] }
        return (if (quotes.isEmpty()) ProviderStatus.CouldNotRead else ProviderStatus.Ok) to quotes
    }

    /** Scrolls the sideways list of fare cards one page on (or back). False if there is no such list or it is at the end. */
    private fun scrollFares(root: AccessibilityNodeInfo, forward: Boolean): Boolean {
        fun holdsFare(n: AccessibilityNodeInfo) = RidePriceParser.hasPrices(subtreeText(n).map { ScreenText(it, 0, 0, 0, 0) })
        fun find(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
            if (depth > 40) return null
            if (node.isScrollable && holdsFare(node)) return node
            for (i in 0 until node.childCount) node.getChild(i)?.let { c -> find(c, depth + 1)?.let { return it } }
            return null
        }
        val list = find(root, 0) ?: return false
        val scrolled = list.performAction(
            if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,
        )
        if (BuildConfig.DEBUG) Log.d(TAG, "scroll fares ${if (forward) "forward" else "back"}: $scrolled")
        return scrolled
    }

    private var lastLogged: List<ScreenText>? = null

    /** Debug builds only: every screen the reader sees (once per change), for fixing the parser. */
    private fun debugLog(provider: RideProvider, texts: List<ScreenText>) {
        if (!BuildConfig.DEBUG || texts == lastLogged) return
        lastLogged = texts
        Log.d(TAG, "${provider.label} screen, ${texts.size} texts:")
        texts.forEach { Log.d(TAG, "  [${it.left},${it.top},${it.right},${it.bottom}] ${it.text.replace('\n', ' ')}") }
    }

    /**
     * Taps an allowed element at most twice per scan, after the safety check. Uses the element's own click action;
     * if the app does not support that, taps the centre of the element's current bounds, but never where the
     * keyboard is showing.
     */
    private suspend fun tapOnce(node: AccessibilityNodeInfo, label: String, done: MutableMap<String, Int>): Boolean {
        if (label !in AllowedTaps || (done[label] ?: 0) >= 2) return false
        if (mentionsBooking(node)) {
            if (BuildConfig.DEBUG) Log.d(TAG, "refused tap on $label: mentions booking")
            return false
        }
        done[label] = (done[label] ?: 0) + 1

        // The element itself, or a clickable parent that holds nothing that books.
        val clickable = generateSequence(node) { it.parent }.take(4).firstOrNull { it.isClickable }
        val clicked = clickable != null && !mentionsBooking(clickable) &&
            clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (!clicked) {
            val bounds = Rect().also { node.getBoundsInScreen(it) }
            val x = bounds.exactCenterX()
            val y = bounds.exactCenterY()
            if (bounds.isEmpty || keyboardCovers(x, y)) {
                if (BuildConfig.DEBUG) Log.d(TAG, "skipped tap on $label: hidden or under the keyboard")
                return false
            }
            if (BuildConfig.DEBUG) Log.d(TAG, "gesture tap on $label at $x,$y")
            val path = Path().apply { moveTo(x, y) }
            dispatchGesture(
                GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 60)).build(),
                null,
                null,
            )
        } else if (BuildConfig.DEBUG) {
            Log.d(TAG, "click action on $label")
        }
        delay(AFTER_TAP_MS)
        return true
    }

    private fun mentionsBooking(node: AccessibilityNodeInfo): Boolean =
        subtreeText(node).any { text -> ForbiddenWords.any { text.contains(it, ignoreCase = true) } }

    /** True when an on-screen keyboard window covers this point. */
    private fun keyboardCovers(x: Float, y: Float): Boolean {
        val r = Rect()
        return windows.any { w ->
            w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD && run {
                w.getBoundsInScreen(r)
                r.contains(x.toInt(), y.toInt())
            }
        }
    }

    private fun bringHomeViewBack() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
        )
    }

    companion object {
        private const val TAG = "RideReader"
        private const val POLL_MS = 600L
        private const val AFTER_TAP_MS = 1200L
        private const val PER_APP_TIMEOUT_MS = 25_000L
        /** After the first fare shows, wait this long for the others. */
        private const val SETTLE_MS = 4_000L
        private const val MAX_SCROLLS = 2
        private const val MAX_SCROLLS_BACK = 3
        private const val MAX_BACKS = 3

        /** The only elements the service may tap (PickMe's search box, its empty drop field and its saved Home row). */
        private val AllowedTaps = setOf("btn_search", "txt_drop_location", "btn_home_location")

        /** A tap is refused if the element or anything inside it mentions one of these. */
        private val ForbiddenWords = listOf("request", "confirm", "book", "choose", "pay", "order")

        private var instance: RideReaderService? = null

        private val enabled = MutableStateFlow(false)
        private val scanning = MutableStateFlow(false)
        private val results = MutableStateFlow<RideSnapshot?>(null)

        /** True while the service is switched on in Accessibility settings. */
        val isEnabled: StateFlow<Boolean> = enabled.asStateFlow()
        val isScanning: StateFlow<Boolean> = scanning.asStateFlow()

        /** The result of the latest scan in this process, or null if none has finished. */
        val latest: StateFlow<RideSnapshot?> = results.asStateFlow()

        /** Starts a scan. Returns false if the service is not running. */
        fun requestScan(homeLat: Double?, homeLng: Double?): Boolean {
            val service = instance ?: return false
            service.scan(homeLat, homeLng)
            return true
        }

        /** Uber's link that opens the fare list with pickup = current location and drop = Home. */
        fun uberLink(lat: Double, lng: Double): String =
            "uber://?action=setPickup&pickup=my_location" +
                "&dropoff[latitude]=$lat&dropoff[longitude]=$lng&dropoff[nickname]=Home"

        /** Opens a ride app so the user can book there (Uber with Home already filled in). */
        fun openForBooking(context: Context, provider: RideProvider, homeLat: Double?, homeLng: Double?) {
            val intent = if (provider == RideProvider.Uber && homeLat != null && homeLng != null) {
                Intent(Intent.ACTION_VIEW, Uri.parse(uberLink(homeLat, homeLng))).setPackage(provider.packageName)
            } else {
                context.packageManager.getLaunchIntentForPackage(provider.packageName) ?: return
            }
            runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }

        /** Every visible text and content description on the screen, with its bounds. */
        private fun collectTexts(root: AccessibilityNodeInfo): List<ScreenText> {
            val out = mutableListOf<ScreenText>()
            val rect = Rect()
            fun walk(node: AccessibilityNodeInfo, depth: Int) {
                if (depth > 60) return
                if (node.isVisibleToUser) {
                    node.getBoundsInScreen(rect)
                    listOfNotNull(node.text, node.contentDescription)
                        .map { it.toString() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .forEach { out += ScreenText(it, rect.left, rect.top, rect.right, rect.bottom) }
                }
                for (i in 0 until node.childCount) node.getChild(i)?.let { walk(it, depth + 1) }
            }
            walk(root, 0)
            return out
        }

        /** The first element whose content description or view id ends with [label] (PickMe's element names). */
        private fun findByLabel(root: AccessibilityNodeInfo, label: String): AccessibilityNodeInfo? {
            fun matches(n: AccessibilityNodeInfo) =
                n.contentDescription?.toString() == label || n.viewIdResourceName?.endsWith(label) == true
            fun walk(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
                if (depth > 60) return null
                if (node.isVisibleToUser && matches(node)) return node
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { child -> walk(child, depth + 1)?.let { return it } }
                }
                return null
            }
            return walk(root, 0)
        }

        private fun subtreeText(node: AccessibilityNodeInfo): List<String> {
            val out = mutableListOf<String>()
            fun walk(n: AccessibilityNodeInfo, depth: Int) {
                if (depth > 20) return
                n.text?.let { out += it.toString() }
                n.contentDescription?.let { out += it.toString() }
                for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
            }
            walk(node, 0)
            return out
        }
    }
}
