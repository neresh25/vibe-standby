package com.diy.homeview.data.rides

/** One piece of text on another app's screen, with its position in screen pixels. */
data class ScreenText(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerY: Int get() = (top + bottom) / 2
}

/**
 * Turns the text on a ride app's price screen into [RideQuote]s. Every app-specific rule (product names, price
 * format) lives in this file, so when Uber or PickMe change their screens only this file needs fixing.
 *
 * How a fare is found: either one label holds both the product and the price (Uber on the S23:
 * "Zip,Fare LKR 322.31,driver is 7 minutes away"), or a product name sits alone and takes the nearest price
 * (a list with prices on the right, or PickMe's cards side by side with the price under the name). The pickup time
 * is the "N min" in the same label, or the nearest one.
 */
object RidePriceParser {

    /**
     * Product names per app and kind, best first. When an app shows several products of one kind (Zip and UberX
     * are both economy cars) the earliest name in the list wins.
     */
    private val products: Map<RideProvider, List<Pair<RideKind, String>>> = mapOf(
        RideProvider.Uber to listOf(
            RideKind.Tuk to "Tuk",
            RideKind.Car to "Zip",
            RideKind.Car to "UberX",
            RideKind.Car to "Uber X",
            RideKind.Car to "Car",
            RideKind.Bike to "Moto",
            RideKind.Bike to "Bike",
        ),
        RideProvider.PickMe to listOf(
            RideKind.Tuk to "Tuk",
            RideKind.Car to "Flex",
            RideKind.Car to "Mini",
            RideKind.Car to "Car",
            RideKind.Bike to "Bike",
            RideKind.Bike to "Moto",
        ),
    )

    /** "1,245.50" or "1245.50": with thousands commas, or plain digits. */
    private const val NUMBER = """\d{1,3}(?:,\d{3})+(?:\.\d+)?|\d+(?:\.\d+)?"""
    private val price = Regex(
        """(?:LKR|Rs\.?)\s*($NUMBER)(?:\s*[-–]\s*(?:LKR|Rs\.?)?\s*($NUMBER))?""",
        RegexOption.IGNORE_CASE,
    )
    private val minutes = Regex("""(\d{1,3})\s*min""", RegexOption.IGNORE_CASE)

    /** A name and the price (or pickup time) that goes with it are at most this far apart vertically (pixels). */
    private const val NEAR_PX = 420

    /**
     * How far apart two texts are, for pairing a name with its price. Vertical distance counts fully, horizontal
     * half: in a list (Uber) the price sits to the right of its name on the same line; in cards side by side
     * (PickMe) the price sits under its name in the same column.
     */
    private fun distance(a: ScreenText, b: ScreenText): Int {
        val dx = kotlin.math.abs((a.left + a.right) / 2 - (b.left + b.right) / 2)
        return kotlin.math.abs(a.centerY - b.centerY) + dx / 2
    }

    private fun near(a: ScreenText, b: ScreenText) = a !== b && kotlin.math.abs(a.centerY - b.centerY) <= NEAR_PX

    fun parse(provider: RideProvider, texts: List<ScreenText>): List<RideQuote> {
        val names = products.getValue(provider)
        val found = mutableListOf<Pair<Int, RideQuote>>() // (product priority, quote)

        fun etaNear(anchor: ScreenText): Int? = texts
            .filter { near(it, anchor) }
            .mapNotNull { other -> minutes.find(other.text)?.let { other to it.groupValues[1].toInt() } }
            .minByOrNull { (other, _) -> distance(other, anchor) }
            ?.second

        fun add(index: Int, priceText: ScreenText, eta: Int?) {
            val match = price.find(priceText.text) ?: return
            val low = toLkr(match.groupValues[1]) ?: return
            val high = match.groupValues[2].takeIf { it.isNotEmpty() }?.let(::toLkr) ?: low
            val (kind, product) = names[index]
            found += index to RideQuote(provider, kind, product, minOf(low, high), maxOf(low, high), eta)
        }

        // 1. One label holding both name and price ("Zip,Fare LKR 322.31,driver is 7 minutes away").
        val merged = texts.filter { price.containsMatchIn(it.text) && productIndex(names, it.text) != null }
        for (t in merged) add(productIndex(names, t.text)!!, t, minutes.find(t.text)?.groupValues?.get(1)?.toIntOrNull())

        // 2. A name on its own: it takes the nearest price that is not part of another label.
        // Only prices that stand alone ("LKR 303.00", "Fare LKR 320"), not one inside another product's label.
        val loosePrices = texts.filter { t ->
            val m = price.find(t.text)
            m != null && t !in merged && t.text.trim().length <= m.value.length + 8
        }
        for (nameText in texts) {
            if (price.containsMatchIn(nameText.text)) continue
            val index = productIndex(names, nameText.text) ?: continue
            val priceText = loosePrices.filter { near(it, nameText) }.minByOrNull { distance(it, nameText) } ?: continue
            add(index, priceText, minutes.find(nameText.text)?.groupValues?.get(1)?.toIntOrNull() ?: etaNear(priceText))
        }

        // One quote per kind: the best-ranked product, and the first of any duplicates.
        return RideKind.entries.mapNotNull { kind ->
            found.filter { it.second.kind == kind }.minByOrNull { it.first }?.second
        }
    }

    /** True when the screen shows at least one fare (used to wait until the price list has loaded). */
    fun hasPrices(texts: List<ScreenText>): Boolean = texts.any { price.containsMatchIn(it.text) }

    /** Uber starts the chosen row's label with "selected,". */
    private val selectedPrefix = Regex("""^\s*(?:currently\s+)?selected\s*,\s*""", RegexOption.IGNORE_CASE)

    /**
     * Index into [names] of the product this text names, or null. The name must be the start of the text
     * ("Tuk", "Zip", "Tuk,Fare LKR 694") so a word inside an address does not count, and must end there: "Moto
     * Saver" is a different product from "Moto".
     */
    private fun productIndex(names: List<Pair<RideKind, String>>, text: String): Int? {
        val trimmed = text.replace(selectedPrefix, "").trim()
        return names.indexOfFirst { (_, name) ->
            trimmed.startsWith(name, ignoreCase = true) && trimmed.drop(name.length).let { rest ->
                rest.isEmpty() || rest.first() == ',' || rest.first() == '·' ||
                    (rest.first().isWhitespace() && rest.trimStart().firstOrNull()?.isLetter() != true)
            }
        }.takeIf { it >= 0 }
    }

    /** "1,245.50" -> 1246 (whole rupees, rounded). */
    private fun toLkr(number: String): Int? = number.replace(",", "").toDoubleOrNull()?.let { Math.round(it).toInt() }
}
