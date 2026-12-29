package com.danilkinkin.buckwheat.analytics

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Base64
import java.io.ByteArrayOutputStream

/** For looking at a screen from the CI log. See AGENTS.md. Take calls out before merging. */
fun printScreenshot(name: String, activity: Activity) {
    val view = activity.window.decorView
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    view.draw(Canvas(bitmap))
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 75, out)
    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP).chunked(4000).forEachIndexed { i, part ->
        println("SHOT:$name:$i:$part")
    }
}
