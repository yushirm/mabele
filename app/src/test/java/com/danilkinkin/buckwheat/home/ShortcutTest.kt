package com.danilkinkin.buckwheat.home

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.XmlResourceParser
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.MainActivity
import com.danilkinkin.buckwheat.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val ANDROID = "http://schemas.android.com/apk/res/android"

@RunWith(RobolectricTestRunner::class)
class ShortcutTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun theIconsShortcutsAreTheOnesTheAppKnows() {
        val actions = mutableListOf<String>()
        context.resources.getXml(R.xml.shortcuts).use { xml ->
            while (xml.next() != XmlResourceParser.END_DOCUMENT) {
                if (xml.eventType != XmlResourceParser.START_TAG || xml.name != "intent") continue

                actions += xml.getAttributeValue(ANDROID, "action")
                assertEquals(context.packageName, xml.getAttributeValue(ANDROID, "targetPackage"))
                assertEquals(MainActivity::class.java.name, xml.getAttributeValue(ANDROID, "targetClass"))
            }
        }

        assertEquals(Shortcut.entries.map { it.action }, actions)
    }

    @Test
    fun otherIntentsAreNotShortcuts() {
        assertEquals(null, Intent(Intent.ACTION_MAIN).shortcut())
        assertEquals(Shortcut.FIND, Intent(Shortcut.FIND.action).shortcut())
    }

    @Test
    fun textFromOtherAppsCanBeSentHere() {
        for (action in listOf(Intent.ACTION_SEND, Intent.ACTION_PROCESS_TEXT)) {
            val apps = context.packageManager.queryIntentActivities(
                Intent(action).setType("text/plain").setPackage(context.packageName),
                PackageManager.MATCH_DEFAULT_ONLY,
            )

            assertTrue(action, apps.isNotEmpty())
        }
    }
}
