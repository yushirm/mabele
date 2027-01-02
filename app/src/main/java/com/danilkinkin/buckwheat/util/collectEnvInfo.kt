package com.danilkinkin.buckwheat.util

import android.content.Context
import com.danilkinkin.buckwheat.BuildConfig
import com.danilkinkin.buckwheat.appLocale
import com.danilkinkin.buckwheat.systemLocale

fun collectEnvInfo(context: Context): String {
    return """
        ---- Mabele --------------------------------
        Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})
        ---- Device info ---------------------------
        Device: ${android.os.Build.DEVICE}
        Model: ${android.os.Build.MODEL}
        Product: ${android.os.Build.PRODUCT}
        Android version: ${android.os.Build.VERSION.RELEASE}
        SDK: ${android.os.Build.VERSION.SDK_INT}
        ---- Locale info ---------------------------
        App locale: ${context.appLocale}
        System locale: ${context.systemLocale}
    """.trimIndent()
}