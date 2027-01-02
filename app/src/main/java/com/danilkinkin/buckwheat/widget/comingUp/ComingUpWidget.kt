package com.danilkinkin.buckwheat.widget.comingUp

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.danilkinkin.buckwheat.MainActivity
import com.danilkinkin.buckwheat.R

val comingUpLinesKey = stringPreferencesKey("coming-up-lines")

/** The next bills and how far the goals are. */
class ComingUpWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { GlanceTheme { Content() } }
    }

    @Composable
    private fun Content() {
        val context = LocalContext.current
        val lines = readLines(currentState<Preferences>()[comingUpLinesKey])
        val color = GlanceTheme.colors.onSurface

        Column(
            GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .cornerRadius(32.dp)
                .background(ImageProvider(R.drawable.extend_widget_background))
                .clickable(actionStartActivity(Intent(context, MainActivity::class.java)))
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = context.getString(if (lines.isEmpty()) R.string.coming_up_nothing else R.string.coming_up),
                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            )
            lines.take(
                when (LocalSize.current) {
                    LARGE -> 7
                    MEDIUM -> 4
                    else -> 2
                }
            ).forEach {
                Row(GlanceModifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(
                        text = it.name,
                        maxLines = 1,
                        style = TextStyle(color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        modifier = GlanceModifier.defaultWeight(),
                    )
                    Text(
                        text = it.detail,
                        maxLines = 1,
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 15.sp),
                        modifier = GlanceModifier.padding(horizontal = 8.dp),
                    )
                    Text(text = it.amount, maxLines = 1, style = TextStyle(color = color, fontSize = 15.sp))
                }
            }
        }
    }

    private companion object {
        val SMALL = DpSize(200.dp, 84.dp)
        val MEDIUM = DpSize(200.dp, 150.dp)
        val LARGE = DpSize(200.dp, 230.dp)
    }
}
