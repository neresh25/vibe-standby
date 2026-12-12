package com.diy.homeview.data.rides

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RidePriceParserTest {

    private fun t(text: String, left: Int, top: Int, right: Int, bottom: Int) = ScreenText(text, left, top, right, bottom)

    /** Uber's "Choose a trip" list as captured on the S23 (2026-11-14), bounds in screen pixels. */
    private val uberScreen = listOf(
        t("12 Sample Rd", 548, 168, 952, 224),
        t("Destination", 580, 230, 864, 290),
        t("5 mins", 1048, 752, 1232, 818),
        t("Choose a trip", 490, 1188, 950, 1268),
        t("Tuk", 391, 1416, 506, 1484),
        t("3", 580, 1424, 610, 1476),
        t("21:48 · 5 min", 391, 1520, 678, 1580),
        t("LKR 694.38", 964, 1416, 1318, 1484),
        t("Zip", 391, 1746, 488, 1814),
        t("21:48 · 4 min", 391, 1850, 678, 1910),
        t("LKR 956.51", 972, 1746, 1318, 1814),
        t("Moto", 391, 2076, 552, 2144),
        t("4 min", 391, 2180, 524, 2240),
        t("LKR 469.37", 968, 2076, 1318, 2144),
        t("Minivan", 391, 2406, 638, 2474),
        t("LKR 1,774.02", 922, 2406, 1318, 2474),
        t("Cash", 240, 2604, 366, 2664),
        t("Choose Tuk", 538, 2832, 904, 2912),
    )

    /** What Ride Reader saw on Uber on the S23 (2026-11-14, near home): one merged label per row. */
    private val uberLabels = listOf(
        t("Choose a trip", 490, 1099, 951, 1188),
        t("selected,Tuk,Fare LKR 320.00,Estimated drop-off: 21:41, driver is 4 minutes away,estimated capacity 3,Faster", 0, 1254, 1440, 1670),
        t("Moto,Fare LKR 160.00,driver is 4 minutes away,estimated capacity 1", 0, 1679, 1440, 2009),
        t("Zip,Fare LKR 322.31,Estimated drop-off: 21:46, driver is 7 minutes away,estimated capacity 3", 0, 2009, 1440, 2339),
        t("Moto Saver,Fare LKR 153.00,driver is 4 minutes away,estimated capacity 1", 0, 2339, 1440, 2669),
        t("Choose Tuk", 536, 2827, 904, 2907),
        t("A driver is 3 mins away", 603, 464, 849, 565),
        t("12 Sample Rd to Destination", 413, 125, 1028, 335),
    )

    /** PickMe's fare screen on the S23 (2026-11-14): three cards side by side, the price under the name. */
    private val pickMeCards = listOf(
        t("In 1 min", 176, 1831, 336, 1886), t("Tuk", 180, 2115, 247, 2162), t("2", 301, 2116, 324, 2141),
        t("LKR 303.00", 113, 2203, 294, 2258), t("LKR 303.00", 132, 2258, 380, 2313), t("Earn 3.0 stars", 151, 2313, 407, 2360),
        t("In 2 min", 639, 1831, 799, 1886), t("Flex", 639, 2115, 715, 2162), t("3", 769, 2116, 792, 2141),
        t("LKR 390.00", 576, 2203, 757, 2258), t("LKR 390.00", 595, 2258, 843, 2313), t("Earn 3.9 stars", 614, 2313, 870, 2360),
        t("In 3 min", 1102, 1831, 1262, 1886), t("Mini", 1102, 2115, 1178, 2162), t("3", 1232, 2116, 1255, 2141),
        t("LKR 445.00", 1039, 2203, 1221, 2258), t("LKR 445.00", 1058, 2258, 1307, 2313), t("Earn 4.5 stars", 1078, 2313, 1333, 2360),
        t("Cash", 280, 2542, 401, 2601), t("Book Now", 577, 2779, 833, 2843),
    )

    @Test
    fun uberMergedLabelsIncludingTheSelectedRow() {
        assertEquals(
            listOf(
                RideQuote(RideProvider.Uber, RideKind.Tuk, "Tuk", 320, 320, 4),
                RideQuote(RideProvider.Uber, RideKind.Car, "Zip", 322, 322, 7),
                RideQuote(RideProvider.Uber, RideKind.Bike, "Moto", 160, 160, 4),
            ),
            RidePriceParser.parse(RideProvider.Uber, uberLabels),
        )
    }

    @Test
    fun selectedRowWithoutFareDoesNotStealANeighboursPrice() {
        // Seconds later Uber dropped the fare from the selected row; Moto Saver's fare must not become the Tuk's.
        val withoutTukFare = uberLabels.map {
            if (it.text.startsWith("selected")) it.copy(text = "selected,Tuk,driver is 3 minutes away,estimated capacity 3,Faster") else it
        }
        val quotes = RidePriceParser.parse(RideProvider.Uber, withoutTukFare)
        assertNull(quotes.firstOrNull { it.kind == RideKind.Tuk })
        assertEquals(160, quotes.single { it.kind == RideKind.Bike }.lowLkr) // Moto, not Moto Saver
    }

    @Test
    fun pickMeCardsSideBySide() {
        assertEquals(
            listOf(
                RideQuote(RideProvider.PickMe, RideKind.Tuk, "Tuk", 303, 303, 1),
                RideQuote(RideProvider.PickMe, RideKind.Car, "Flex", 390, 390, 2),
            ),
            RidePriceParser.parse(RideProvider.PickMe, pickMeCards),
        )
    }

    @Test
    fun uberListGivesOneFarePerKind() {
        val quotes = RidePriceParser.parse(RideProvider.Uber, uberScreen)
        assertEquals(
            listOf(
                RideQuote(RideProvider.Uber, RideKind.Tuk, "Tuk", 694, 694, 5),
                RideQuote(RideProvider.Uber, RideKind.Car, "Zip", 957, 957, 4),
                RideQuote(RideProvider.Uber, RideKind.Bike, "Moto", 469, 469, 4),
            ),
            quotes,
        )
    }

    @Test
    fun minivanIsNotAnEconomyCar() {
        val quotes = RidePriceParser.parse(RideProvider.Uber, uberScreen)
        assertTrue(quotes.none { it.product == "Minivan" })
    }

    @Test
    fun mergedLabelWithRangeAndRs() {
        val quotes = RidePriceParser.parse(
            RideProvider.PickMe,
            listOf(t("Flex, Rs. 900 - 1,100, 7 min", 0, 100, 1000, 200)),
        )
        assertEquals(listOf(RideQuote(RideProvider.PickMe, RideKind.Car, "Flex", 900, 1100, 7)), quotes)
    }

    @Test
    fun betterRankedProductWinsForTheSameKind() {
        // PickMe shows Mini above Flex: Flex is the one compared.
        val quotes = RidePriceParser.parse(
            RideProvider.PickMe,
            listOf(
                t("Mini", 100, 100, 300, 160), t("Rs 1,050", 900, 100, 1300, 160),
                t("Flex", 100, 400, 300, 460), t("Rs 980", 900, 400, 1300, 460),
            ),
        )
        assertEquals("Flex", quotes.single().product)
        assertEquals(980, quotes.single().lowLkr)
    }

    @Test
    fun addressesAndCashDoNotCountAsProducts() {
        // "Car" must not match "Cash", and a price with no product on its row is ignored.
        val quotes = RidePriceParser.parse(
            RideProvider.Uber,
            listOf(t("Cash", 100, 100, 300, 160), t("LKR 500", 900, 100, 1300, 160)),
        )
        assertTrue(quotes.isEmpty())
    }

    @Test
    fun hasPricesWaitsForTheList() {
        assertFalse(RidePriceParser.hasPrices(listOf(t("Where are you going?", 0, 0, 10, 10))))
        assertTrue(RidePriceParser.hasPrices(uberScreen))
    }

    @Test
    fun pricesWithoutCommas() {
        val quotes = RidePriceParser.parse(
            RideProvider.PickMe,
            listOf(t("Bike", 100, 100, 300, 160), t("Rs 1050", 900, 100, 1300, 160)),
        )
        assertEquals(1050, quotes.single().lowLkr)
    }

    @Test
    fun missingEtaIsNull() {
        val quotes = RidePriceParser.parse(
            RideProvider.PickMe,
            listOf(t("Tuk", 100, 100, 300, 160), t("LKR 640", 900, 100, 1300, 160)),
        )
        assertNull(quotes.single().etaMin)
    }
}
