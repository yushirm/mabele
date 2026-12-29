package com.danilkinkin.buckwheat.analytics

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import java.io.ByteArrayOutputStream

fun ComposeContentTestRule.printScreenshot(name: String) {
    val out = ByteArrayOutputStream()
    onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, 70, out)
    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP).chunked(4000).forEachIndexed { i, part ->
        println("SHOT:$name:$i:$part")
    }
}
