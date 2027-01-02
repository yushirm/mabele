package com.danilkinkin.buckwheat.quick

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import com.danilkinkin.buckwheat.MainActivity
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.share.LINK_SCHEME

/** What Android wants for an icon that fits any shape: 108 dp, of which the middle 72 are always seen. */
private const val SIZE = 432

/** The colour of the app's own icon. */
private val BACKGROUND = Color.rgb(0xA6, 0x3D, 0x1E)

/** A link that fills this spend in. It isn't logged before someone taps Save. */
fun linkTo(spend: UsualSpend): Uri = Uri.Builder()
    .scheme(LINK_SCHEME)
    .authority("spend")
    .appendQueryParameter("amount", spend.value.toPlainString())
    .appendQueryParameter("tag", spend.comment)
    .build()

/** Asks the home screen for an icon. False when it can't have any. */
fun putOnHomeScreen(context: Context, spend: UsualSpend, label: String, emoji: String?): Boolean {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false

    val shortcut = ShortcutInfoCompat.Builder(context, "spend:${spend.value.toPlainString()}:${spend.comment}")
        .setShortLabel(label)
        .setIcon(IconCompat.createWithAdaptiveBitmap(draw(emoji ?: spend.comment.take(1).uppercase().ifEmpty { "+" })))
        .setIntent(
            Intent(Intent.ACTION_VIEW, linkTo(spend), context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
        .build()

    return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
}

private fun draw(text: String): Bitmap = createBitmap(SIZE, SIZE).also {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = SIZE * 0.34f
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
        isFakeBoldText = true
    }

    Canvas(it).apply {
        drawColor(BACKGROUND)
        drawText(text, SIZE / 2f, SIZE / 2f - (paint.ascent() + paint.descent()) / 2, paint)
    }
}
