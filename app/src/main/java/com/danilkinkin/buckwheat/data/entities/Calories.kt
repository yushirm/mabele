package com.danilkinkin.buckwheat.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Date

/** Something eaten. It has nothing to do with money, so it's kept apart from the transactions. */
@Entity(tableName = "calories")
data class Calories(
    val value: Int,
    val note: String,
    val date: Date,
) {
    @PrimaryKey(autoGenerate = true) var uid: Int = 0
}
