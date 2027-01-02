package com.danilkinkin.buckwheat.reminder

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.bills.Bill
import com.danilkinkin.buckwheat.bills.HowOften
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.GetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.di.finishPeriodDateStoreKey
import com.danilkinkin.buckwheat.di.lastChangeDailyBudgetDateStoreKey
import com.danilkinkin.buckwheat.di.startPeriodDateStoreKey
import com.danilkinkin.buckwheat.settingsDataStore
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rZA-w360dp-h733dp-xhdpi")
class ReminderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val spends = SpendsRepository(
        context,
        Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
            .allowMainThreadQueries()
            .build()
            .transactionDao(),
        GetCurrentDateUseCase(),
    )
    private val settings = SettingsRepository(context)
    private val reminder = Reminder(context, settings, spends)
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))

    // On at 20:00, with 1000 for 10 days
    @Before
    fun setUp() = runBlocking {
        context.budgetDataStore.edit { it.clear() }
        context.settingsDataStore.edit { it.clear() }
        settings.setReminderTime(LocalTime.of(20, 0))
        spends.setBudget(BigDecimal(1000), LocalDate.now().plusDays(9).toDate())
    }

    private suspend fun spend(date: Date) =
        spends.addSpent(Transaction(TransactionType.SPENT, BigDecimal(40), date))

    @Test
    fun nextOneIsTodayOrTomorrow() {
        val noon = LocalDateTime.of(2026, 3, 31, 12, 0)

        assertEquals(LocalDateTime.of(2026, 3, 31, 20, 0), nextReminder(noon, LocalTime.of(20, 0)))
        assertEquals(LocalDateTime.of(2026, 4, 1, 9, 0), nextReminder(noon, LocalTime.of(9, 0)))
        // The one going off right now doesn't go off twice
        assertEquals(LocalDateTime.of(2026, 4, 1, 12, 0), nextReminder(noon, LocalTime.of(12, 0)))
    }

    @Test
    fun setsOneAlarmAndCancelsIt() = runBlocking {
        reminder.schedule()
        reminder.schedule()
        val alarm = Date(alarms.scheduledAlarms.single().triggerAtMs).toLocalDateTime()
        assertEquals(LocalTime.of(20, 0), alarm.toLocalTime())

        settings.setReminderTime(null)
        reminder.schedule()
        assertEquals(0, alarms.scheduledAlarms.size)
    }

    @Test
    fun remindsWhenNothingIsLogged() = runBlocking {
        // Logged for yesterday, so today is still empty
        spend(LocalDate.now().minusDays(1).toDate())
        reminder.remind()

        assertEquals(1, notifications.size())
    }

    @Test
    fun staysQuietAfterASpend() = runBlocking {
        spend(Date())
        reminder.remind()

        assertEquals(0, notifications.size())
    }

    @Test
    fun staysQuietWithoutABudgetOrWhenOff() = runBlocking {
        settings.setReminderTime(null)
        reminder.remind()

        settings.setReminderTime(LocalTime.of(20, 0))
        context.budgetDataStore.edit { it.clear() }
        reminder.remind()

        assertEquals(0, notifications.size())
    }

    // Instead of Android's question
    private val permission = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                dispatchResult(requestCode, isAllowed)
            }
        }
    }
    private var isAllowed = true

    private fun eventually(check: () -> Unit) {
        for (attempt in 1..200) {
            compose.waitForIdle()
            if (runCatching(check).isSuccess) return
            Thread.sleep(25)
        }
        check()
    }

    private fun showRow() {
        runBlocking { settings.setReminderTime(null) }
        val viewModel = ReminderViewModel(settings, reminder)
        val app = AppViewModel(SavedStateHandle(), settings)
        compose.setContent { BuckwheatTheme { ReminderRow(permission, viewModel, app) } }
        eventually { compose.onNode(isToggleable()).assertIsOff() }
    }

    @Test
    fun turnsOnAndOff() {
        showRow()
        compose.onNode(isToggleable()).performClick()
        eventually {
            compose.onNode(isToggleable()).assertIsOn()
            assertEquals(1, alarms.scheduledAlarms.size)
        }

        compose.onNode(isToggleable()).performClick()
        eventually {
            compose.onNode(isToggleable()).assertIsOff()
            assertEquals(0, alarms.scheduledAlarms.size)
        }
    }

    @Test
    fun staysOffWithoutPermission() {
        notifications.setNotificationsEnabled(false)
        isAllowed = false
        showRow()
        compose.onNodeWithText("Evening reminder").performClick()
        compose.waitForIdle()

        assertNull(runBlocking { settings.getReminderTime().first() })
    }

    private fun title() = shadowOf(notifications.allNotifications.single()).contentTitle.toString()

    @Test
    fun logsTheReply() = runBlocking {
        spends.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
        reminder.log("45 rand for lunch")

        // 1000 / 10 days - 45
        assertEquals(BigDecimal("55.00"), spends.leftToday())
        assertEquals("Lunch", spends.spendsInThisCurrency().single().comment)
        assertEquals("Logged R45 for Lunch", title())

        reminder.log("nothing")
        assertEquals(1, spends.spendsInThisCurrency().size)
        assertEquals("There's no clear amount in that. Nothing is logged.", title())
    }

    @Test
    fun noReplyBeforeTodayIsWorkedOut() = runBlocking {
        context.budgetDataStore.edit { it[lastChangeDailyBudgetDateStoreKey] = LocalDate.now().minusDays(1).toDate().time }
        reminder.log("45 lunch")

        assertEquals(0, spends.spendsInThisCurrency().size)
        assertEquals("Open Mabele first, to sort out today's budget. Nothing is logged.", title())
    }

    @Test
    fun theRecapHasItsOwnAlarm() = runBlocking {
        settings.setReminderTime(null)
        settings.setWeekRecap(true)
        reminder.schedule()
        reminder.schedule()

        val alarm = Date(alarms.scheduledAlarms.single().triggerAtMs).toLocalDateTime()
        assertEquals(DayOfWeek.MONDAY to LocalTime.of(9, 0), alarm.dayOfWeek to alarm.toLocalTime())

        settings.setWeekRecap(false)
        reminder.schedule()
        assertEquals(0, alarms.scheduledAlarms.size)
    }

    @Test
    fun looksBackAtTheWeek() = runBlocking {
        spends.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
        val monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        spend(monday.minusDays(3).toDate())
        spend(monday.minusDays(7).toDate())
        spend(monday.minusDays(8).toDate())
        reminder.recap()
        // Off until it's turned on
        assertEquals(0, notifications.size())

        settings.setWeekRecap(true)
        reminder.recap()
        // 40 + 40, and 40 the week before
        assertEquals("You spent R80 last week", title())
        assertEquals(
            "That's R40 more than the week before.",
            shadowOf(notifications.allNotifications.single()).contentText.toString(),
        )
    }

    @Test
    fun saysWhenABillGoesOffTomorrow() = runBlocking {
        val tomorrow = LocalDate.now().plusDays(1)
        spends.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
        spends.addBill(Bill("Rent", BigDecimal(300), tomorrow, HowOften.MONTH))
        spends.addBill(Bill("Gym", BigDecimal(50), tomorrow.plusDays(1), HowOften.MONTH))
        reminder.bills()
        // Off until it's turned on
        assertEquals(0, notifications.size())

        settings.setBillReminder(true)
        reminder.bills()
        assertEquals("Rent goes off tomorrow", title())

        spends.addBill(Bill("Phone", BigDecimal(20), tomorrow, HowOften.ONCE))
        reminder.bills()
        assertEquals("Rent, Phone go off tomorrow", title())

        settings.setReminderTime(null)
        reminder.schedule()
        assertEquals(
            LocalTime.of(18, 0),
            Date(alarms.scheduledAlarms.single().triggerAtMs).toLocalDateTime().toLocalTime(),
        )
        settings.setBillReminder(false)
        reminder.schedule()
        assertEquals(0, alarms.scheduledAlarms.size)
    }

    @Test
    fun saysHowABudgetWent() = runBlocking {
        val yesterday = LocalDate.now().minusDays(1)
        spends.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
        spends.addSpent(Transaction(TransactionType.SPENT, BigDecimal(300), yesterday.toDate(), "Groceries"))
        spends.addSpent(Transaction(TransactionType.SPENT, BigDecimal(40), yesterday.toDate(), "Lunch"))
        settings.setBudgetEnd(true)
        reminder.budgetEnd()
        // It isn't over
        assertEquals(0, notifications.size())

        context.budgetDataStore.edit {
            it[startPeriodDateStoreKey] = yesterday.minusDays(5).toDate().time
            it[finishPeriodDateStoreKey] = yesterday.plusDays(1).toDate().time - 1000
        }
        reminder.budgetEnd()
        // 1000 - 300 - 40
        assertEquals("Your budget is over, with R660 left", title())
        assertEquals(
            "You spent R340. Most of it went to Groceries.",
            shadowOf(notifications.allNotifications.single()).contentText.toString(),
        )

        // The same when the next one started before anyone looked
        context.getSystemService(NotificationManager::class.java).cancelAll()
        spends.setBudget(BigDecimal(500), LocalDate.now().plusDays(9).toDate())
        reminder.budgetEnd()
        assertEquals("Your budget is over, with R660 left", title())

        settings.setBudgetEnd(false)
        context.getSystemService(NotificationManager::class.java).cancelAll()
        reminder.budgetEnd()
        assertEquals(0, notifications.size())
    }

    @Test
    fun theEndOfABudgetIsLookedForInTheMorning() = runBlocking {
        settings.setReminderTime(null)
        settings.setBudgetEnd(true)
        reminder.schedule()

        assertEquals(LocalTime.of(9, 0), Date(alarms.scheduledAlarms.single().triggerAtMs).toLocalDateTime().toLocalTime())
    }
}
