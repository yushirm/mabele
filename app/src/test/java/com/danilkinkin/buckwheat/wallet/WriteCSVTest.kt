package com.danilkinkin.buckwheat.wallet

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Date

class WriteCSVTest {
    @Test
    fun hasMoneyInAndRefunds() {
        val out = StringBuilder()
        writeCSV(
            out,
            listOf(
                Transaction(TransactionType.SPENT, "25".toBigDecimal(), Date(0), "Bread, milk", refunded = "15".toBigDecimal()),
                Transaction(TransactionType.MONEY_IN, "500".toBigDecimal(), Date(0), "Gift"),
            ),
        )
        val rows = out.lines().filter { it.isNotEmpty() }

        assertEquals("amount,comment,commit_time,type,refunded", rows[0])
        assertEquals("25,\"Bread, milk\"", rows[1].take(16))
        assertEquals("spend,15", rows[1].takeLast(8))
        assertEquals("500,Gift", rows[2].take(8))
        assertEquals("money in,0", rows[2].takeLast(10))
        assertEquals(3, rows.size)
    }
}
