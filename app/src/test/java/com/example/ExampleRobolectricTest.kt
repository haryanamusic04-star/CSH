package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name and AdMob configuration from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("CSC Seva Haryana", context.getString(R.string.app_name))
        assertEquals("https://cscsevaharyana.blogspot.com/", context.getString(R.string.portal_url))
        assertTrue(context.getString(R.string.admob_app_id).startsWith("ca-app-pub-"))
        assertTrue(context.getString(R.string.admob_banner_unit_id).startsWith("ca-app-pub-"))
        assertTrue(context.getString(R.string.admob_interstitial_unit_id).startsWith("ca-app-pub-"))
    }

    @Test
    fun `main activity launches without crashing`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
    }
}
