package com.danilkinkin.buckwheat.taglook

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.analytics.categoriesChart.baseColors

@Composable
fun TagLookFields(look: TagLook, onChange: (TagLook) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(
        value = look.emoji,
        onValueChange = { onChange(look.copy(emoji = lastEmoji(it))) },
        label = { Text(stringResource(R.string.tag_emoji)) },
        supportingText = { Text(stringResource(R.string.tag_emoji_hint)) },
        singleLine = true,
    )
    Text(stringResource(R.string.tag_color), style = MaterialTheme.typography.labelMedium)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        baseColors.forEachIndexed { index, color ->
            val isPicked = look.color == index
            val name = stringResource(R.string.tag_color_number, index + 1)

            Surface(
                // Again takes it off
                onClick = { onChange(look.copy(color = index.takeIf { !isPicked })) },
                shape = CircleShape,
                color = color,
                border = if (isPicked) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
                modifier = Modifier
                    .size(36.dp)
                    .semantics {
                        contentDescription = name
                        selected = isPicked
                    },
            ) {}
        }
    }
}
