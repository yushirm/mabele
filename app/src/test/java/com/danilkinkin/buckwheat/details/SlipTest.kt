package com.danilkinkin.buckwheat.details

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.editor.EditorViewModel
import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SlipTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val photos = SlipPhotos(context)

    private fun part(amount: String, tag: String) = SlipPart(BigDecimal(amount), tag)

    private fun picture(width: Int, height: Int): Uri {
        val file = File(context.cacheDir, "picture.jpg")
        file.outputStream().use {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it)
        }
        return Uri.fromFile(file)
    }

    @Test
    fun theRestStaysWithTheFirstTag() {
        // 300 - 80.50 - 20
        assertEquals(
            listOf(part("199.50", "Groceries"), part("80.50", "Dog food"), part("20", "Coffee")),
            divideSlip(BigDecimal(300), "Groceries", listOf(part("80.50", "Dog food"), part("20", "Coffee"))),
        )
    }

    @Test
    fun itHasToAddUp() {
        val all = listOf(part("200", "Groceries"), part("100", "Dog food"))

        assertEquals(all, divideSlip(BigDecimal(300), "Other", all))
        assertNull(divideSlip(BigDecimal(299), "Other", all))
    }

    @Test
    fun keepsASmallerPhoto() {
        val name = photos.keep(picture(3200, 1600))
        val kept = photos.open(name)!!

        assertEquals(1600 to 800, kept.width to kept.height)
        assertNull(photos.find("gone.jpg"))
        assertNull(photos.open("gone.jpg"))
    }

    @Test
    fun onlyPicturesAreKept() {
        val file = File(context.cacheDir, "text.jpg").apply { writeText("not a picture") }

        assertTrue(runCatching { photos.keep(Uri.fromFile(file)) }.isFailure)
    }

    @Test
    fun cleansUpAfterADay() {
        val used = photos.keep(picture(20, 20))
        val unused = photos.keep(picture(20, 20))
        val now = System.currentTimeMillis()

        // Undo may still need it
        photos.deleteUnused(setOf(used), now)
        assertNotNull(photos.find(unused))

        photos.deleteUnused(setOf(used), now + 25 * 60 * 60 * 1000L)
        assertNull(photos.find(unused))
        assertNotNull(photos.find(used))
    }

    @Test
    fun theKeypadForgetsThemAfterSaving() {
        val editor = EditorViewModel(SavedStateHandle())
        editor.isSpread.value = true
        editor.note.value = "From the market"
        editor.photo.value = "a.jpg"

        // Fixing the amount keeps them
        editor.clearAmount()
        assertEquals(Triple(true, "From the market", "a.jpg"), Triple(editor.isSpread.value, editor.note.value, editor.photo.value))

        editor.resetEditingSpent()
        assertEquals(Triple(false, "", null), Triple(editor.isSpread.value, editor.note.value, editor.photo.value))
    }
}
