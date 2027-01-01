package com.danilkinkin.buckwheat.buy

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal

/** Something to buy later. */
data class Wish(val name: String, val price: BigDecimal)

/** Null when there's nothing to keep. */
fun writeWishes(wishes: List<Wish>): String? = if (wishes.isEmpty()) null else JSONArray(
    wishes.map { JSONObject().put("name", it.name).put("price", it.price.toPlainString()) }
).toString()

/** Fails on anything else than a list of wishes. */
fun readWishes(text: String?): List<Wish> {
    val json = JSONArray(text ?: return emptyList())

    return (0 until json.length()).map { json.getJSONObject(it) }.map {
        Wish(
            name = it.getString("name"),
            price = it.getString("price").toBigDecimal().also { price -> require(price.signum() > 0) },
        )
    }
}
