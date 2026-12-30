package com.danilkinkin.buckwheat.reminder

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.danilkinkin.buckwheat.MainActivity
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.util.toDate
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject

private const val CHANNEL = "reminder"
private const val NOTIFICATION = 1
private const val REMIND_ACTION = "io.github.yushirm.mabele.REMIND"

/** The next time it's [at] o'clock after [now]. */
fun nextReminder(now: LocalDateTime, at: LocalTime): LocalDateTime {
    val today = now.toLocalDate().atTime(at)

    return if (today > now) today else today.plusDays(1)
}

/** Asks once a day, at a time you pick, and only when nothing was spent that day. */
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

    // areNotificationsEnabled is false without the permission
    @SuppressLint("MissingPermission")
    suspend fun remind() {
        val notifications = NotificationManagerCompat.from(context)

        if (settingsRepository.getReminderTime().first() == null) return
        if (!notifications.areNotificationsEnabled()) return
        if (!spendsRepository.nothingSpentToday()) return

        notifications.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.reminder))
                .build()
        )
        notifications.notify(
            NOTIFICATION,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_balance_wallet)
                .setContentTitle(context.getString(R.string.reminder_title))
                .setContentText(context.getString(R.string.reminder_text))
                .setContentIntent(
                    PendingIntent.getActivity(
                        context,
                        0,
                        Intent(context, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        PendingIntent.FLAG_IMMUTABLE,
                    )
                )
                .setAutoCancel(true)
                .build(),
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
                if (intent.action == REMIND_ACTION) reminder.remind()
            } finally {
                result.finish()
            }
        }
    }
}
