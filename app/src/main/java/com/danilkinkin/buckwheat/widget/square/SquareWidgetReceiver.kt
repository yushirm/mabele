package com.danilkinkin.buckwheat.widget.square

import com.danilkinkin.buckwheat.widget.WidgetReceiver
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class SquareWidgetReceiver : WidgetReceiver() {
    override val glanceAppWidget = SquareWidget()
}
