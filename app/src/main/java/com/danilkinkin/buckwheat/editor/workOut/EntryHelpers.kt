package com.danilkinkin.buckwheat.editor.workOut

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.details.DetailsButton
import com.danilkinkin.buckwheat.editor.EditorSwitch
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.share.readSaid

/** Something typed can be split. With nothing typed, it can be said instead. Returns whether it shows anything. */
@Composable
fun EntryHelper(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
): Boolean {
    // currentSpent can't be watched itself, and it changes together with these
    val typed by editorViewModel.rawSpentValue.observeAsState("")
    val addends by editorViewModel.addends.observeAsState(emptyList())
    val amount = remember(typed, addends) { editorViewModel.currentSpent }

    return if (amount.signum() > 0) {
        DetailsButton(spendsViewModel, editorViewModel, appViewModel)
        Spacer(Modifier.width(8.dp))
        WorkOutButton(spendsViewModel, editorViewModel, appViewModel)
        true
    } else {
        SpeakButton(appViewModel, spendsViewModel)
    }
}

@Composable
private fun WorkOutButton(
    spendsViewModel: SpendsViewModel,
    editorViewModel: EditorViewModel,
    appViewModel: AppViewModel,
) {
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val lastRate by appViewModel.exchangeRate.observeAsState("")
    var isOpen by remember { mutableStateOf(false) }

    EditorSwitch(
        isOn = false,
        label = stringResource(R.string.work_out_button),
        icon = R.drawable.ic_people,
        onChange = { isOpen = true },
    )

    if (isOpen) WorkOutDialog(
        amount = editorViewModel.currentSpent,
        currency = currency,
        lastRate = lastRate,
        onDone = { share, rate ->
            isOpen = false
            if (rate != null) appViewModel.setExchangeRate(rate)
            editorViewModel.fillIn(UsualSpend(share, editorViewModel.currentComment.value.orEmpty()))
        },
        onClose = { isOpen = false },
    )
}

/** The phone's own app listens and turns it into text. Mabele only gets the words. */
@Composable
private fun SpeakButton(appViewModel: AppViewModel, spendsViewModel: SpendsViewModel): Boolean {
    val tags by spendsViewModel.tags.observeAsState(emptyList())
    val shops by spendsViewModel.shopTags.observeAsState(emptyList())
    val context = LocalContext.current
    val listen = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.speak_prompt))
    }
    val canListen = remember { listen.resolveActivity(context.packageManager) != null }
    val listener = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) {
            val said = it.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            val spend = readSaid(said, tags, shops)

            if (spend == null) appViewModel.showSnackbar(context.getString(R.string.speak_no_amount, said))
            else appViewModel.spendLink.value = spend
        }
    }

    if (canListen) EditorSwitch(
        isOn = false,
        label = stringResource(R.string.speak),
        icon = R.drawable.ic_mic,
        onChange = {
            runCatching { listener.launch(listen) }
                .onFailure { appViewModel.showSnackbar(context.getString(R.string.ai_failed)) }
        },
    )

    return canListen
}
