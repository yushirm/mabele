package com.danilkinkin.buckwheat.details

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

/** Enough to read a slip, and a fraction of what a camera makes. */
private const val LONGEST_SIDE = 1600

private const val A_DAY = 24 * 60 * 60 * 1000L

/** Photos of slips, in the app's own folder. A spend only knows the name of its file. */
class SlipPhotos(private val context: Context) {
    private val folder get() = File(context.filesDir, "slips").apply { mkdirs() }

    /** Null when it isn't on this phone, like after restoring a backup. */
    fun find(name: String): File? = File(folder, name).takeIf { it.exists() }

    /** Where the camera app can put a new one. */
    fun placeForCamera(): Uri {
        val file = File(File(context.cacheDir, "new_slip").apply { mkdirs() }, "slip.jpg")

        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    /** Copies it and makes it smaller. Returns its name. Fails when it isn't a picture. */
    fun keep(uri: Uri): String {
        val bitmap = read(ImageDecoder.createSource(context.contentResolver, uri))
        val name = "${UUID.randomUUID()}.jpg"

        File(folder, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }

        return name
    }

    fun open(name: String): Bitmap? = find(name)?.let { read(ImageDecoder.createSource(it)) }

    /**
     * Cleans up after spends that were removed and photos that were never saved. A day later,
     * so Undo still finds them.
     */
    fun deleteUnused(used: Set<String>, now: Long = System.currentTimeMillis()) {
        folder.listFiles().orEmpty()
            .filter { it.name !in used && now - it.lastModified() > A_DAY }
            .forEach { it.delete() }
    }

    // ImageDecoder turns it the right way up, which BitmapFactory doesn't
    private fun read(source: ImageDecoder.Source): Bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val longest = maxOf(info.size.width, info.size.height)

        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        if (longest > LONGEST_SIDE) decoder.setTargetSize(
            (info.size.width.toLong() * LONGEST_SIDE / longest).toInt().coerceAtLeast(1),
            (info.size.height.toLong() * LONGEST_SIDE / longest).toInt().coerceAtLeast(1),
        )
    }
}
