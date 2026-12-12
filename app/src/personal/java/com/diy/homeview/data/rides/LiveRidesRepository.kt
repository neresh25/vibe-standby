package com.diy.homeview.data.rides

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Live fares read by [RideReaderService]. The last result is kept on disk, so the screen shows it straight away
 * with its age ("checked 6 min ago") until the next refresh.
 *
 * [homeLat]/[homeLng] come from `home.location` in local.properties; null when it is not set.
 */
class LiveRidesRepository(
    context: Context,
    private val homeLat: Double?,
    private val homeLng: Double?,
) : RidesRepository {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences("rides", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val stored = MutableStateFlow(load() ?: RideSnapshot())
    private val state = MutableStateFlow(stored.value)

    override val rides: StateFlow<RideSnapshot> = state.asStateFlow()
    override val readerEnabled: StateFlow<Boolean> = RideReaderService.isEnabled

    init {
        scope.launch {
            RideReaderService.latest.filterNotNull().collect { fresh ->
                if (fresh != stored.value) {
                    stored.value = fresh
                    save(fresh)
                }
            }
        }
        scope.launch {
            combine(stored, RideReaderService.isScanning) { snapshot, scanning -> snapshot.copy(scanning = scanning) }
                .collect { state.value = it }
        }
    }

    override fun refresh() {
        if (!RideReaderService.requestScan(homeLat, homeLng)) {
            stored.value = stored.value.copy(status = RideProvider.entries.associateWith { ProviderStatus.ServiceOff })
        }
    }

    override fun openForBooking(context: Context, provider: RideProvider) =
        RideReaderService.openForBooking(context, provider, homeLat, homeLng)

    override fun close() = scope.cancel()

    private fun save(s: RideSnapshot) {
        val json = JSONObject()
            .put("checkedAt", s.checkedAtMillis ?: 0L)
            .put("status", JSONObject().apply { s.status.forEach { (p, st) -> put(p.name, st.name) } })
            .put(
                "quotes",
                JSONArray().apply {
                    s.quotes.forEach { q ->
                        put(
                            JSONObject()
                                .put("provider", q.provider.name)
                                .put("kind", q.kind.name)
                                .put("product", q.product)
                                .put("low", q.lowLkr)
                                .put("high", q.highLkr)
                                .put("eta", q.etaMin ?: -1),
                        )
                    }
                },
            )
        prefs.edit().putString(KEY_LAST, json.toString()).apply()
    }

    private fun load(): RideSnapshot? = runCatching {
        val json = JSONObject(prefs.getString(KEY_LAST, null) ?: return null)
        val quotes = json.getJSONArray("quotes").let { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RideQuote(
                    provider = RideProvider.valueOf(o.getString("provider")),
                    kind = RideKind.valueOf(o.getString("kind")),
                    product = o.getString("product"),
                    lowLkr = o.getInt("low"),
                    highLkr = o.getInt("high"),
                    etaMin = o.getInt("eta").takeIf { it >= 0 },
                )
            }
        }
        val status = json.getJSONObject("status").let { o ->
            RideProvider.entries.associateWith { p ->
                runCatching { ProviderStatus.valueOf(o.getString(p.name)) }.getOrDefault(ProviderStatus.Idle)
            }
        }
        RideSnapshot(quotes, json.getLong("checkedAt").takeIf { it > 0 }, status)
    }.getOrNull()

    private companion object {
        const val KEY_LAST = "last_snapshot"
    }
}
