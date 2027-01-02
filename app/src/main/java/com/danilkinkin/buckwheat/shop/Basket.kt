package com.danilkinkin.buckwheat.shop

import com.danilkinkin.buckwheat.util.readList
import com.danilkinkin.buckwheat.util.writeList
import java.math.BigDecimal

/** Something in the basket. Not a spend yet. */
data class BasketItem(val name: String, val price: BigDecimal, val count: Int = 1) {
    val total get() = price * count.toBigDecimal()
}

fun List<BasketItem>.total(): BigDecimal = fold(BigDecimal.ZERO) { sum, it -> sum + it.total }

/** The same thing for the same price goes on top of the one that's there. Without a name, nobody knows if it's the same. */
fun List<BasketItem>.with(item: BasketItem): List<BasketItem> {
    val same = indexOfFirst {
        item.name.isNotEmpty() && it.name.equals(item.name, ignoreCase = true) && it.price.compareTo(item.price) == 0
    }

    return if (same < 0) this + item else withCount(same, this[same].count + item.count)
}

/** Zero takes it out. */
fun List<BasketItem>.withCount(index: Int, count: Int): List<BasketItem> = when {
    index !in indices -> this
    count <= 0 -> filterIndexed { i, _ -> i != index }
    else -> mapIndexed { i, it -> if (i == index) it.copy(count = count) else it }
}

fun writeBasket(items: List<BasketItem>): String? = writeList(items) {
    put("name", it.name).put("price", it.price.toPlainString()).put("count", it.count)
}

fun readBasket(text: String?): List<BasketItem> = readList(text) {
    BasketItem(getString("name"), getString("price").toBigDecimal(), getInt("count"))
}
