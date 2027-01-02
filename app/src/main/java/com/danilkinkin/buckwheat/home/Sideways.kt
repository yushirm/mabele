package com.danilkinkin.buckwheat.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.analytics.VIEWER_HISTORY_SHEET
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.editor.Editor
import com.danilkinkin.buckwheat.keyboard.Keyboard
import com.danilkinkin.buckwheat.ui.colorBackground
import com.danilkinkin.buckwheat.ui.colorEditor
import com.danilkinkin.buckwheat.ui.colorOnEditor

/** A phone on its side: the amount on the left and the keypad on the right, because neither fits above the other. */
@Composable
fun Sideways(appViewModel: AppViewModel = viewModel()) = Box(
    Modifier
        .fillMaxSize()
        .background(colorBackground)
        // The camera and the buttons can be on either side, and the phone's own keyboard comes from below
        .windowInsetsPadding(WindowInsets.safeDrawing)
) {
    Row(Modifier.fillMaxSize()) {
        Card(
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(containerColor = colorEditor, contentColor = colorOnEditor),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) { Editor() }
        // While a tag is typed, the phone's own keyboard takes half the screen already
        if (WindowInsets.ime.getBottom(LocalDensity.current) == 0) Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            // There's no list to pull down here
            TextButton(
                onClick = { appViewModel.openSheet(PathState(VIEWER_HISTORY_SHEET)) },
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(horizontal = 16.dp),
            ) { Text(stringResource(R.string.all_spends)) }
            Keyboard(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
    }
    SnackbarHost()
}
