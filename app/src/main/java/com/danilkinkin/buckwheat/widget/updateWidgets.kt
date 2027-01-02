package com.danilkinkin.buckwheat.widget

import android.content.Context
import com.danilkinkin.buckwheat.widget.comingUp.ComingUpWidgetReceiver
import com.danilkinkin.buckwheat.widget.extend.ExtendWidgetReceiver
import com.danilkinkin.buckwheat.widget.minimal.MinimalWidgetReceiver

/** They only look again when they're told to. */
fun updateWidgets(context: Context) = listOf(
    ExtendWidgetReceiver::class.java,
    MinimalWidgetReceiver::class.java,
    ComingUpWidgetReceiver::class.java,
).forEach { WidgetReceiver.requestUpdateData(context, it) }
