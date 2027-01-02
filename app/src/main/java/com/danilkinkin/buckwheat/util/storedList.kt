package com.danilkinkin.buckwheat.util

import org.json.JSONArray
import org.json.JSONObject

/** A short list kept as text in the DataStore. Null when there's nothing to keep. */
fun <T> writeList(items: List<T>, write: JSONObject.(T) -> Unit): String? =
    if (items.isEmpty()) null else JSONArray(items.map { JSONObject().apply { write(it) } }).toString()

/** Fails on anything else than such a list, and on whatever [read] fails on. */
fun <T> readList(text: String?, read: JSONObject.() -> T): List<T> {
    val json = JSONArray(text ?: return emptyList())

    return (0 until json.length()).map { json.getJSONObject(it).read() }
}
