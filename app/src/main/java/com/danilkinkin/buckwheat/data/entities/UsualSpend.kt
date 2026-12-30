package com.danilkinkin.buckwheat.data.entities

import java.math.BigDecimal

/** Something bought often, always for the same amount. */
data class UsualSpend(val value: BigDecimal, val comment: String)
