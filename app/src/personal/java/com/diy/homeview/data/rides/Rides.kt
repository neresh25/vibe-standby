package com.diy.homeview.data.rides

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The two ride apps compared on the Ride Home screen. */
enum class RideProvider(val label: String, val packageName: String) {
    Uber("Uber", "com.ubercab"),
    PickMe("PickMe", "com.pickme.passenger"),
}

/** The vehicle types compared side by side. */
enum class RideKind(val label: String) {
    Tuk("Tuk"),
    Car("Car"),
    Bike("Bike"),
}

/** One fare read off a ride app. Fixed prices have [lowLkr] == [highLkr]. */
data class RideQuote(
    val provider: RideProvider,
    val kind: RideKind,
    /** The app's own name for it, e.g. "Zip" or "Flex". */
    val product: String,
    val lowLkr: Int,
    val highLkr: Int = lowLkr,
    /** Minutes until pickup, when the app shows it. */
    val etaMin: Int? = null,
)

/** How the last read of one app went. */
enum class ProviderStatus(val message: String?) {
    /** Never checked yet. */
    Idle(null),
    Ok(null),
    NotInstalled("App not installed"),
    /** The Ride Reader accessibility service is off, so nothing can be read. */
    ServiceOff("Ride Reader is off"),
    /** Home is not set up (no location in local.properties, or no saved Home in PickMe). */
    NeedsHome("Save Home first"),
    CouldNotRead("Couldn't read prices"),
}

data class RideSnapshot(
    val quotes: List<RideQuote> = emptyList(),
    /** When the last scan finished (System.currentTimeMillis), or null if never. */
    val checkedAtMillis: Long? = null,
    val status: Map<RideProvider, ProviderStatus> = RideProvider.entries.associateWith { ProviderStatus.Idle },
    val scanning: Boolean = false,
) {
    fun quote(provider: RideProvider, kind: RideKind): RideQuote? =
        quotes.firstOrNull { it.provider == provider && it.kind == kind }

    fun statusOf(provider: RideProvider): ProviderStatus = status[provider] ?: ProviderStatus.Idle
}

/** Screens only talk to this interface. */
interface RidesRepository {
    val rides: StateFlow<RideSnapshot>

    /** True when prices can be read live (the accessibility service is on). Sample data is always "on". */
    val readerEnabled: StateFlow<Boolean>

    /** Reads fresh prices from both apps. Does nothing while a scan is running. */
    fun refresh()

    /** Opens the ride app so the trip can be booked there (Uber with Home already filled in). */
    fun openForBooking(context: Context, provider: RideProvider) =
        RideReaderService.openForBooking(context, provider, null, null)

    fun close() {}
}

/** Made-up fares, used offline and in previews. Refresh just stamps a new time. */
class SampleRidesRepository : RidesRepository {
    private val state = MutableStateFlow(sampleSnapshot())
    override val rides: StateFlow<RideSnapshot> = state.asStateFlow()
    override val readerEnabled: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()

    override fun refresh() {
        state.value = sampleSnapshot()
    }

    companion object {
        fun sampleSnapshot() = RideSnapshot(
            quotes = listOf(
                RideQuote(RideProvider.Uber, RideKind.Tuk, "Tuk", 694, etaMin = 5),
                RideQuote(RideProvider.Uber, RideKind.Car, "Zip", 957, etaMin = 4),
                RideQuote(RideProvider.Uber, RideKind.Bike, "Moto", 469, etaMin = 4),
                RideQuote(RideProvider.PickMe, RideKind.Tuk, "Tuk", 640, etaMin = 6),
                RideQuote(RideProvider.PickMe, RideKind.Car, "Flex", 1010, etaMin = 7),
                RideQuote(RideProvider.PickMe, RideKind.Bike, "Bike", 455, etaMin = 3),
            ),
            checkedAtMillis = System.currentTimeMillis(),
            status = RideProvider.entries.associateWith { ProviderStatus.Ok },
        )
    }
}
