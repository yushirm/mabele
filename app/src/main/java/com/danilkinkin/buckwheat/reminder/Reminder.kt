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
import com.danilkinkin.buckwheat.share.readSaid
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.widget.extend.ExtendWidgetReceiver
import com.danilkinkin.buckwheat.widget.minimal.MinimalWidgetReceiver
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Date
import javax.inject.Inject

private const val CHANNEL = "reminder"
private const val NOTIFICATION = 1
private const val REMIND_ACTION = "io.github.yushirm.mabele.REMIND"

private const val LOG_ACTION = "io.github.yushirm.mabele.LOG"
private const val REPLY = "reply"

private const val RECAP_CHANNEL = "recap"
private const val RECAP_NOTIFICATION = 2
private const val RECAP_ACTION = "io.github.yushirm.mabele.RECAP"

/** The next time it's [at] o'clock after [now]. */
fun nextReminder(now: LocalDateTime, at: LocalTime): LocalDateTime {
    val today = now.toLocalDate().atTime(at)

    return if (today > now) today else today.plusDays(1)
}

/** Asks once a day, at a time you pick, and only when nothing was spent that day. Looks back every Monday. */
class Reminder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val spendsRepository: SpendsRepository,
) {
    /** Sets the next alarm, or cancels it when the reminder is off. Safe to call again. */
    suspend fun schedule() {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val remind = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java).setAction(REMIND_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val at = settingsRepository.getReminderTime().first()

        scheduleRecap(alarms)
        if (at == null) {
            alarms.cancel(remind)
        } else {
            // Android may be a few minutes late. Being exact needs a permission this isn't worth.
            alarms.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                nextReminder(LocalDateTime.now(), at).toDate().time,
                remind,
            )
        }
    }

    /** The same for the look back on Monday. */
    private suspend fun scheduleRecap(alarms: AlarmManager) {
        val recap = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java).setAction(RECAP_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        if (settingsRepository.isWeekRecapOn().first()) {
            alarms.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                nextRecap(LocalDateTime.now()).toDate().time,
                recap,
            )
        } else {
            alarms.cancel(recap)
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
        val said = readSaid(text, spendsRepository.spendsInThisCurrency().map { it.comment }.distinct())
        val title = when {
            said == null -> context.getString(R.string.reply_no_amount)
            spendsRepository.leftToday() == null -> context.getString(R.string.reply_open_first)
            else -> {
                spendsRepository.addSpent(Transaction(TransactionType.SPENT, said.amount, Date(), said.tag))
                val amount = numberFormat(context, said.amount, spendsRepository.getCurrency().first()).trim()

                if (said.tag.isEmpty()) context.getString(R.string.reply_logged, amount)
                else context.getString(R.string.reply_logged_for, amount, said.tag)
            }
        }

        notify(NOTIFICATION, CHANNEL, R.string.reminder, title)
    }

    suspend fun recap() {
        if (!settingsRepository.isWeekRecapOn().first()) return

        val recap = weekRecap(spendsRepository.spendsInThisCurrency(), LocalDate.now()) ?: return
        val currency = spendsRepository.getCurrency().first()
        val bills = spendsRepository.billsBetween(LocalDate.now(), LocalDate.now().plusDays(6))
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
                    LOG_ACTION -> RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REPLY)?.let {
                        reminder.log(it.toString())
                        // They only update by themselves when the app closes, and it isn't open
                        ExtendWidgetReceiver.requestUpdateData(context)
                        MinimalWidgetReceiver.requestUpdateData(context)
                    }
                }
            } finally {
                result.finish()
            }
        }
    }
}
