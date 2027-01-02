package com.danilkinkin.buckwheat.wallet

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class WriteCSVTest {
    @Test
    fun hasMoneyInAndRefunds() {
        val out = StringBuilder()
        val date = LocalDateTime.of(2027, 1, 5, 14, 30).toDate()
        writeCSV(
            out,
            listOf(
                Transaction(TransactionType.SPENT, "25".toBigDecimal(), date, "Bread, milk", refunded = "15".toBigDecimal(), note = "Market"),
                Transaction(TransactionType.MONEY_IN, "500".toBigDecimal(), date, "Gift"),
            ),
        )
        val rows = out.lines().filter { it.isNotEmpty() }

        assertEquals("amount,comment,commit_time,type,refunded,note", rows[0])
        assertEquals("25,\"Bread, milk\",2027-01-05 14:30,spend,15,Market", rows[1])
        assertEquals("500,Gift,2027-01-05 14:30,money in,0,", rows[2])
        assertEquals(3, rows.size)
    }
}
