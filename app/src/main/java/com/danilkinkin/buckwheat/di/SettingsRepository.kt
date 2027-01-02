package com.danilkinkin.buckwheat.di

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.danilkinkin.buckwheat.analytics.ALL_CARDS
import com.danilkinkin.buckwheat.analytics.PickedCard
import com.danilkinkin.buckwheat.analytics.readCards
import com.danilkinkin.buckwheat.analytics.writeCards
import com.danilkinkin.buckwheat.settingsDataStore
import com.danilkinkin.buckwheat.shop.BasketItem
import com.danilkinkin.buckwheat.shop.readBasket
import com.danilkinkin.buckwheat.shop.writeBasket
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import android.net.Uri
import java.math.BigDecimal
import java.time.LocalTime
import java.util.Date

val debugStoreKey = booleanPreferencesKey("debug")
val showSpentCardByDefaultStoreKey = booleanPreferencesKey("showSpentCardByDefault")
/** The folder picked for automatic backups. Missing when they're off. */
val autoBackupFolderStoreKey = stringPreferencesKey("autoBackupFolder")
val autoBackupTimeStoreKey = longPreferencesKey("autoBackupTime")
val autoBackupFailedStoreKey = booleanPreferencesKey("autoBackupFailed")
/** Minutes after midnight. Missing when the reminder is off. */
val reminderTimeStoreKey = intPreferencesKey("reminderTime")

/** What one unit of another currency costs, as it was typed last. */
val exchangeRateStoreKey = stringPreferencesKey("exchangeRate")

/** Locks every backup. Missing when they aren't locked. It isn't in the backup itself. */
val backupPasswordStoreKey = stringPreferencesKey("backupPassword")

/** What's in the shopping basket, as JSON. Missing when it's empty. */
val basketStoreKey = stringPreferencesKey("basket")

/** What an hour of work brings in, as it was typed. Only on this phone, and not in a backup. */
val hourlyPayStoreKey = stringPreferencesKey("hourlyPay")

/** Missing for who never heard what's new. */
val seenNewsStoreKey = intPreferencesKey("seenNews")

/** See [readCards]. Missing when the summary is as it always was. */
val summaryCardsStoreKey = stringPreferencesKey("summaryCards")

/** Saving a spend from this amount asks first. Missing when it never does. */
val askFirstStoreKey = stringPreferencesKey("askFirst")

/** Whether it says how a budget went, the morning after. */
val budgetEndStoreKey = booleanPreferencesKey("budgetEnd")

val weekRecapStoreKey = booleanPreferencesKey("weekRecap")
val billReminderStoreKey = booleanPreferencesKey("billReminder")

/** No amounts on the widget, the tile and in the list of recent apps. */
val hideAmountsStoreKey = booleanPreferencesKey("hideAmounts")

/** Bills are in what's left until the day they go off. It's only about what is shown. */
val billsOnTheDayStoreKey = booleanPreferencesKey("billsOnTheDay")

val appLockStoreKey = booleanPreferencesKey("appLock")

enum class TUTORIAL_STAGE {
    NONE,
    READY_TO_SHOW,
    PASSED
}

enum class TUTORS(val key: Preferences.Key<String>) {
    // The first demo never showed with a single spend, so everyone gets to see the new one
    SWIPE_EDIT_SPENT(stringPreferencesKey("swipeDemo")),
    OPEN_WALLET(stringPreferencesKey("tutorialOpenWalletPassed")),
    OPEN_HISTORY(stringPreferencesKey("tutorialOpenHistoryPassed")),
}

/** In a class of its own, because nothing seen and nothing loaded are different. */
data class SeenNews(val code: Int?)

data class AutoBackupState(val folder: Uri, val lastSaved: Date?, val isFailing: Boolean)

class SettingsRepository @Inject constructor(
    @ApplicationContext val context: Context,
){
    fun isDebug() = context.settingsDataStore.data.map { it[debugStoreKey] ?: false }
    fun isShowSpentCardByDefault() = context.settingsDataStore.data.map {
        it[showSpentCardByDefaultStoreKey] ?: false
    }
    fun getTutorialStage(name: TUTORS) = context.settingsDataStore.data.map {
        it[name.key]?.let { value ->
            TUTORIAL_STAGE.valueOf(value)
        } ?: TUTORIAL_STAGE.NONE
    }

    suspend fun switchDebug(isDebug: Boolean) {
        context.settingsDataStore.edit {
            it[debugStoreKey] = isDebug
        }
    }

    suspend fun switchShowSpentCardByDefault(isShow: Boolean) {
        context.settingsDataStore.edit {
            it[showSpentCardByDefaultStoreKey] = isShow
        }
    }

    suspend fun activateTutorial(name: TUTORS) {
        context.settingsDataStore.edit {
            if (it[name.key] == TUTORIAL_STAGE.PASSED.name) return@edit

            it[name.key] = TUTORIAL_STAGE.READY_TO_SHOW.name
        }
    }

    suspend fun passTutorial(name: TUTORS) {
        context.settingsDataStore.edit {
            it[name.key] = TUTORIAL_STAGE.PASSED.name
        }
    }

    fun getExchangeRate() = context.settingsDataStore.data.map { it[exchangeRateStoreKey] ?: "" }

    suspend fun setExchangeRate(rate: String) {
        context.settingsDataStore.edit { it[exchangeRateStoreKey] = rate }
    }

    fun isLockingBackups() = context.settingsDataStore.data.map { it[backupPasswordStoreKey] != null }

    /** Null leaves the next ones open. */
    suspend fun setBackupPassword(password: String?) {
        context.settingsDataStore.edit {
            if (password == null) it.remove(backupPasswordStoreKey) else it[backupPasswordStoreKey] = password
        }
    }

    fun getBasket() = context.settingsDataStore.data.map { readBasket(it[basketStoreKey]) }

    /** Reads and writes in one go, so two taps quickly after each other both count. */
    suspend fun changeBasket(change: (List<BasketItem>) -> List<BasketItem>) {
        context.settingsDataStore.edit {
            val text = writeBasket(change(readBasket(it[basketStoreKey])))
            if (text == null) it.remove(basketStoreKey) else it[basketStoreKey] = text
        }
    }

    fun getHourlyPay() = context.settingsDataStore.data.map { it[hourlyPayStoreKey]?.toBigDecimal() }

    /** Null forgets it. */
    suspend fun setHourlyPay(pay: BigDecimal?) {
        context.settingsDataStore.edit {
            if (pay == null) it.remove(hourlyPayStoreKey) else it[hourlyPayStoreKey] = pay.toPlainString()
        }
    }

    /** The last version that said what's new. */
    fun getSeenNews() = context.settingsDataStore.data.map { SeenNews(it[seenNewsStoreKey]) }

    suspend fun setSeenNews(versionCode: Int) {
        context.settingsDataStore.edit { it[seenNewsStoreKey] = versionCode }
    }

    fun getSummaryCards() = context.settingsDataStore.data.map { readCards(it[summaryCardsStoreKey]) }

    suspend fun setSummaryCards(cards: List<PickedCard>) {
        context.settingsDataStore.edit {
            if (cards == ALL_CARDS) it.remove(summaryCardsStoreKey) else it[summaryCardsStoreKey] = writeCards(cards)
        }
    }

    /** From this amount, saving asks first. Null when it never does. */
    fun getAskFirst() = context.settingsDataStore.data.map { it[askFirstStoreKey]?.toBigDecimal() }

    suspend fun setAskFirst(amount: BigDecimal?) {
        context.settingsDataStore.edit {
            if (amount == null) it.remove(askFirstStoreKey) else it[askFirstStoreKey] = amount.toPlainString()
        }
    }

    fun isBudgetEndOn() = context.settingsDataStore.data.map { it[budgetEndStoreKey] ?: false }

    suspend fun setBudgetEnd(on: Boolean) {
        context.settingsDataStore.edit { it[budgetEndStoreKey] = on }
    }

    fun isBillReminderOn() = context.settingsDataStore.data.map { it[billReminderStoreKey] ?: false }

    suspend fun setBillReminder(on: Boolean) {
        context.settingsDataStore.edit { it[billReminderStoreKey] = on }
    }

    fun isWeekRecapOn() = context.settingsDataStore.data.map { it[weekRecapStoreKey] ?: false }

    suspend fun setWeekRecap(on: Boolean) {
        context.settingsDataStore.edit { it[weekRecapStoreKey] = on }
    }

    fun isHidingAmounts() = context.settingsDataStore.data.map { it[hideAmountsStoreKey] ?: false }

    suspend fun setHidingAmounts(on: Boolean) {
        context.settingsDataStore.edit { it[hideAmountsStoreKey] = on }
    }

    fun isBillsOnTheDay() = context.settingsDataStore.data.map { it[billsOnTheDayStoreKey] ?: false }

    suspend fun setBillsOnTheDay(on: Boolean) {
        context.settingsDataStore.edit { it[billsOnTheDayStoreKey] = on }
    }

    fun isAppLockOn() = context.settingsDataStore.data.map { it[appLockStoreKey] ?: false }

    suspend fun setAppLock(on: Boolean) {
        context.settingsDataStore.edit { it[appLockStoreKey] = on }
    }

    fun getReminderTime() = context.settingsDataStore.data.map {
        it[reminderTimeStoreKey]?.let { minutes -> LocalTime.of(minutes / 60, minutes % 60) }
    }

    /** Null turns it off. */
    suspend fun setReminderTime(time: LocalTime?) {
        context.settingsDataStore.edit {
            if (time == null) {
                it.remove(reminderTimeStoreKey)
            } else {
                it[reminderTimeStoreKey] = time.hour * 60 + time.minute
            }
        }
    }

    fun getAutoBackup() = context.settingsDataStore.data.map {
        it[autoBackupFolderStoreKey]?.let { folder ->
            AutoBackupState(
                folder = Uri.parse(folder),
                lastSaved = it[autoBackupTimeStoreKey]?.let { time -> Date(time) },
                isFailing = it[autoBackupFailedStoreKey] ?: false,
            )
        }
    }

    /** Null turns automatic backups off. */
    suspend fun setAutoBackupFolder(folder: Uri?) {
        context.settingsDataStore.edit {
            it.remove(autoBackupTimeStoreKey)
            it.remove(autoBackupFailedStoreKey)
            if (folder == null) {
                it.remove(autoBackupFolderStoreKey)
            } else {
                it[autoBackupFolderStoreKey] = folder.toString()
            }
        }
    }

    /** [savedAt] is null when it failed. The time of the last good one stays. */
    suspend fun autoBackupRan(savedAt: Date?) {
        context.settingsDataStore.edit {
            it[autoBackupFailedStoreKey] = savedAt == null
            if (savedAt != null) it[autoBackupTimeStoreKey] = savedAt.time
        }
    }
}
