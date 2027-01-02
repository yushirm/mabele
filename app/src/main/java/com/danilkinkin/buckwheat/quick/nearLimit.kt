package com.danilkinkin.buckwheat.quick

import android.content.Context
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.NearLimit
import com.danilkinkin.buckwheat.util.numberFormat

fun NearLimit.message(context: Context, tag: String, currency: ExtendCurrency): String = context.getString(
    if (left.signum() >= 0) R.string.near_limit else R.string.over_limit,
    numberFormat(context, left.abs(), currency).trim(),
    tag,
)
