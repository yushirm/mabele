package com.danilkinkin.buckwheat.reminder

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.danilkinkin.buckwheat.MainActivity
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.quick.message
import com.danilkinkin.buckwheat.share.readSaid
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.timeNow
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.widget.updateWidgets
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject

private const val CHANNEL = "reminder"
private const val NOTIFICATION = 1
private const val REMIND_ACTION = "io.github.yushirm.mabele.REMIND"

private const val LOG_ACTION = "io.github.yushirm.mabele.LOG"
private const val REPLY = "reply"

private const val RECAP_CHANNEL = "recap"
private const val RECAP_NOTIFICATION = 2
private const val RECAP_ACTION = "io.github.yushirm.mabele.RECAP"

private const val BILLS_CHANNEL = "bills"
private const val BILLS_NOTIFICATION = 3
private const val BILLS_ACTION = "io.github.yushirm.mabele.BILLS"

private const val END_CHANNEL = "budgetEnd"
private const val END_NOTIFICATION = 4
private const val END_ACTION = "io.github.yushirm.mabele.BUDGET_END"

/** Early enough to still move money to the right account. */
private val BILLS_TIME = LocalTime.of(18, 0)

/** The next time it's [at] o'clock after [now]. */
fun nextReminder(now: LocalDateTime, at: LocalTime): LocalDateTime {
    val today = now.toLocalDate().atTime(at)

    return if (today > now) today else today.plusDays(1)
}

/**
 * Asks once a day, at a time you pick, and only when nothing was spent that day. Looks back every Monday,
 * and says when a bill goes off the next day.
 */
class Reminder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val spendsRepository: SpendsRepository,
) {
    /** Sets the next alarms, and cancels the ones that are off. Safe to call again. */
    suspend fun schedule() {
        val now = LocalDateTime.now()

        setAlarm(REMIND_ACTION, settingsRepository.getReminderTime().first()?.let { nextReminder(now, it) })
        setAlarm(RECAP_ACTION, if (settingsRepository.isWeekRecapOn().first()) nextRecap(now) else null)
        setAlarm(
            BILLS_ACTION,
            if (settingsRepository.isBillReminderOn().first()) nextReminder(now, BILLS_TIME) else null,
        )
        // Every morning, because a budget can get another last day
        setAlarm(END_ACTION, if (settingsRepository.isBudgetEndOn().first()) nextReminder(now, MORNING) else null)
    }

    private fun setAlarm(action: String, at: LocalDateTime?) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val alarm = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        if (at == null) {
            alarms.cancel(alarm)
        } else {
            // Android may be a few minutes late. Being exact needs a permission this isn't worth.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toDate().time, alarm)
        }
    }

    // areNotificationsEnabled is false without the permission
    @SuppressLint("MissingPermission")
    private fun notify(
        id: Int,
        channel: String,
        channelName: Int,
        title: String,
        text: String? = null,
        action: NotificationCompat.Action? = null,
    ) {
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return

        notifications.createNotificationChannel(
            NotificationChannelCompat.Builder(channel, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(channelName))
                .build()
        )
        notifications.notify(
            id,
            NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_balance_wallet)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(
                    PendingIntent.getActivity(
                        context,
                        0,
                        Intent(context, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        PendingIntent.FLAG_IMMUTABLE,
                    )
                )
                .apply { if (action != null) addAction(action) }
                // The answer to a reply replaces the question, and that's no reason to ring again
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .build(),
        )
    }

    suspend fun remind() {
        if (settingsRepository.getReminderTime().first() == null) return
        if (!spendsRepository.nothingSpentToday()) return

        notify(
            id = NOTIFICATION,
            channel = CHANNEL,
            channelName = R.string.reminder,
            title = context.getString(R.string.reminder_title),
            text = context.getString(R.string.reminder_text),
            action = reply(),
        )
    }

    /** Typing something like 45 lunch, without opening the app. */
    private suspend fun reply(): NotificationCompat.Action {
        // Android has to put the text in, so this one can't be immutable
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0

        return NotificationCompat.Action.Builder(
            R.drawable.ic_apply,
            context.getString(R.string.reminder_reply),
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, ReminderReceiver::class.java).setAction(LOG_ACTION),
                mutable or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
            .addRemoteInput(
                RemoteInput.Builder(REPLY).setLabel(context.getString(R.string.reminder_reply_hint)).build()
            )
            // Whoever locks the app doesn't want it used from the lock screen
            .setAuthenticationRequired(settingsRepository.isAppLockOn().first())
            .build()
    }

    /** Logs the reply, or says why it couldn't. */
    suspend fun log(text: String) {
        val said = readSaid(
            text = text,
            tags = spendsRepository.spendsInThisCurrency().map { it.comment }.distinct(),
            shops = spendsRepository.getShopTags().first(),
        )
        var nearLimit: String? = null
        val title = when {
            said == null -> context.getString(R.string.reply_no_amount)
            !spendsRepository.isTodayWorkedOut() -> context.getString(R.string.reply_open_first)
            else -> {
                val spend = Transaction(TransactionType.SPENT, said.amount, timeNow(), said.tag)
                val currency = spendsRepository.getCurrency().first()
                val amount = numberFormat(context, said.amount, currency).trim()

                spendsRepository.addSpent(spend)
                nearLimit = spendsRepository.nearLimit(spend)?.message(context, said.tag, currency)

                if (said.tag.isEmpty()) context.getString(R.string.reply_logged, amount)
                else context.getString(R.string.reply_logged_for, amount, said.tag)
            }
        }

        notify(NOTIFICATION, CHANNEL, R.string.reminder, title, nearLimit)
    }

    suspend fun recap() {
        if (!settingsRepository.isWeekRecapOn().first()) return

        val recap = weekRecap(spendsRepository.spendsInThisCurrency(), dayNow()) ?: return
        val currency = spendsRepository.getCurrency().first()
        val bills = spendsRepository.billsBetween(dayNow(), dayNow().plusDays(6))
        fun money(amount: BigDecimal) =
            numberFormat(context, amount.setScale(0, RoundingMode.HALF_EVEN), currency).trim()

        notify(
            id = RECAP_NOTIFICATION,
            channel = RECAP_CHANNEL,
            channelName = R.string.recap,
            title = context.getString(R.string.recap_title, money(recap.spent)),
            text = listOfNotNull(
                recap.more?.let {
                    when (it.setScale(0, RoundingMode.HALF_EVEN).signum()) {
                        0 -> context.getString(R.string.recap_same)
                        1 -> context.getString(R.string.recap_more, money(it))
                        else -> context.getString(R.string.recap_less, money(it.abs()))
                    }
                },
                recap.topTag?.let { context.getString(R.string.recap_most, it) },
                if (bills.isEmpty()) null else context.getString(
                    R.string.recap_bills, bills.joinToString { it.comment }, money(bills.total()),
                ),
            ).joinToString(" ").ifEmpty {
                context.resources.getQuantityString(R.plurals.found_spends, recap.count, recap.count)
            },
        )
    }

    /** The morning after. */
    suspend fun budgetEnd() {
        if (!settingsRepository.isBudgetEndOn().first()) return

        val ended = spendsRepository.endedOn(dayNow().minusDays(1)) ?: return
        fun money(amount: BigDecimal) =
            numberFormat(context, amount.setScale(0, RoundingMode.HALF_EVEN), ended.currency).trim()

        notify(
            id = END_NOTIFICATION,
            channel = END_CHANNEL,
            channelName = R.string.budget_over,
            title = context.getString(
                if (ended.left.signum() >= 0) R.string.budget_over_left else R.string.budget_over_over, money(ended.left.abs()),
            ),
            text = listOfNotNull(
                context.getString(R.string.budget_over_spent, money(ended.spent)),
                ended.topTag?.let { context.getString(R.string.recap_most, it) },
            ).joinToString(" "),
        )
    }

    /** The evening before. */
    suspend fun bills() {
        if (!settingsRepository.isBillReminderOn().first()) return

        val tomorrow = dayNow().plusDays(1)
        val bills = spendsRepository.billsBetween(tomorrow, tomorrow)
        if (bills.isEmpty()) return

        val amount = numberFormat(context, bills.total(), spendsRepository.getCurrency().first()).trim()

        notify(
            id = BILLS_NOTIFICATION,
            channel = BILLS_CHANNEL,
            channelName = R.string.bill_reminder,
            title = if (bills.size == 1) {
                context.getString(R.string.bill_tomorrow, bills.single().comment)
            } else {
                context.getString(R.string.bills_tomorrow, bills.joinToString { it.comment })
            },
            text = context.getString(R.string.bill_tomorrow_text, amount),
        )
    }
}

/** Alarms are lost when the phone restarts or the app updates, and are wrong after the clock changes. */
@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject
    lateinit var reminder: Reminder

    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                // First, so tomorrow's is set even if today's goes wrong
                reminder.schedule()
                when (intent.action) {
                    REMIND_ACTION -> reminder.remind()
                    RECAP_ACTION -> reminder.recap()
                    BILLS_ACTION -> reminder.bills()
                    END_ACTION -> reminder.budgetEnd()
                    LOG_ACTION -> RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REPLY)?.let {
                        reminder.log(it.toString())
                        // They only update by themselves when the app closes, and it isn't open
                        updateWidgets(context)
                    }
                }
            } finally {
                result.finish()
            }
        }
    }
}
