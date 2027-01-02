package com.danilkinkin.buckwheat.wallet

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow

data class MenuRow(
    @DrawableRes val icon: Int,
    @StringRes val text: Int,
    /** Other words someone may look for, with spaces in between. */
    @StringRes val words: Int? = null,
    val caption: String? = null,
    val onClick: () -> Unit,
)

data class MenuGroup(@StringRes val title: Int, val rows: List<MenuRow>)

/** Every word has to be in the name, the other words or the name of the group, so the order doesn't matter. */
fun isFoundBy(query: String, vararg texts: String): Boolean = query.trim().split(" ").filter { it.isNotEmpty() }
    .all { word -> texts.any { it.contains(word, ignoreCase = true) } }

/** Everything that can be done with a budget, in groups. Typing something leaves only what fits. */
@Composable
fun BudgetMenu(groups: List<MenuGroup>) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val found = if (query.isBlank()) emptyList() else groups.flatMap { group ->
        group.rows.filter {
            isFoundBy(
                query, context.getString(it.text), context.getString(group.title),
                it.words?.let { words -> context.getString(words) }.orEmpty(),
            )
        }
    }

    Column {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.menu_search)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            trailingIcon = if (query.isEmpty()) null else {
                {
                    IconButton(onClick = { query = "" }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.menu_clear),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )
        if (query.isNotBlank()) {
            found.forEach { Row(it) }
            if (found.isEmpty()) Text(
                text = stringResource(R.string.found_nothing),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(24.dp),
            )
        } else groups.filter { it.rows.isNotEmpty() }.forEach { group ->
            Text(
                text = stringResource(group.title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp),
            )
            group.rows.forEach { Row(it) }
        }
    }
}

@Composable
private fun Row(row: MenuRow) = ButtonRow(
    icon = painterResource(row.icon),
    text = stringResource(row.text),
    endCaption = row.caption,
    onClick = row.onClick,
)
