package com.danilkinkin.buckwheat.editor.tagging

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutQuad
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.calories.CALORIES_UNIT
import com.danilkinkin.buckwheat.calories.CaloriesViewModel
import com.danilkinkin.buckwheat.calories.usualCalories
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.editor.EditMode
import com.danilkinkin.buckwheat.editor.EditStage
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.editor.FocusController
import com.danilkinkin.buckwheat.quick.isSameAs
import com.danilkinkin.buckwheat.taglook.withEmoji
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.observeLiveData

@Composable
fun TaggingToolbar(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
    caloriesViewModel: CaloriesViewModel = hiltViewModel(),
    editorFocusController: FocusController
) {
    val localDensity = LocalDensity.current

    val isMoneyIn by editorViewModel.isMoneyIn.observeAsState(false)
    val spendTags by spendsViewModel.tags.observeAsState(emptyList())
    val isCalories by editorViewModel.isCalories.observeAsState(false)
    // Tags are for spends. The others get a note instead.
    val tags = if (isMoneyIn || isCalories) emptyList() else spendTags
    val currentComment by editorViewModel.currentComment.observeAsState("")

    val context = LocalContext.current
    val calories by caloriesViewModel.lastMonth.observeAsState(emptyList())
    val spends by spendsViewModel.usualSpends.observeAsState(emptyList())
    val favourites by spendsViewModel.favourites.observeAsState(emptyList())
    // The last one is next to the keypad, so your own are
    val usualSpends = if (isCalories) usualCalories(calories) else
        spends.filter { spend -> favourites.none { it.isSameAs(spend) } } + favourites
    val moneyCurrency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val currency = if (isCalories) CALORIES_UNIT else moneyCurrency
    val mode by editorViewModel.mode.observeAsState(EditMode.ADD)
    var isIdle by remember { mutableStateOf(true) }
    var showAddComment by remember { mutableStateOf(false) }
    var isEdit by remember { mutableStateOf(false) }

    observeLiveData(editorViewModel.stage) {
        showAddComment = it === EditStage.EDIT_SPENT
        isIdle = it === EditStage.IDLE
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth - 48.dp

        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(44.dp)
                .horizontalScroll(
                    state = rememberScrollState(),
                    enabled = !isEdit,
                    reverseScrolling = true,
                )
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
        ) {
            // Before anything is typed
            if (isIdle && mode == EditMode.ADD && !isMoneyIn) usualSpends.forEach { usual ->
                Tag(
                    value = "${numberFormat(context, usual.value, currency).trim()} ${withEmoji(usual.comment)}",
                    onClick = { editorViewModel.fillIn(usual) },
                )
            }
            tags.take(5).reversed().filter { it != currentComment }.forEach { tag ->
                AnimatedVisibility(
                    visible = showAddComment,
                    enter = fadeIn(
                        tween(
                            durationMillis = 150,
                            easing = EaseInOutQuad,
                        )
                    ) + slideInHorizontally(
                        tween(
                            durationMillis = 150,
                            easing = EaseInOutQuad,
                        )
                    ) { with(localDensity) { 30.dp.toPx().toInt() } },
                    exit = fadeOut(
                        tween(
                            durationMillis = 150,
                            easing = EaseInOutQuad,
                        )
                    ) + slideOutHorizontally(
                        tween(
                            durationMillis = 150,
                            easing = EaseInOutQuad,
                        )
                    ) { with(localDensity) { 30.dp.toPx().toInt() } },
                ) {
                    Tag(value = withEmoji(tag), onClick = {
                        editorViewModel.currentComment.value = tag
                    })
                }
            }
            Spacer(modifier = Modifier.width(24.dp))
            AnimatedVisibility(
                visible = showAddComment,
                enter = fadeIn(
                    tween(
                        durationMillis = 150,
                        easing = EaseInOutQuad,
                    )
                ) + slideInHorizontally(
                    tween(
                        durationMillis = 150,
                        easing = EaseInOutQuad,
                    )
                ) { with(localDensity) { 30.dp.toPx().toInt() } },
                exit = fadeOut(
                    tween(
                        durationMillis = 150,
                        easing = EaseInOutQuad,
                    )
                ) + slideOutHorizontally(
                    tween(
                        durationMillis = 150,
                        easing = EaseInOutQuad,
                    )
                ) { with(localDensity) { 30.dp.toPx().toInt() } },
            ) {
                CustomTag(
                    onlyIcon = tags.isNotEmpty(),
                    editorFocusController = editorFocusController,
                    extendWidth = width,
                    onEdit = { isEdit = it },
                )
            }
        }
    }
}