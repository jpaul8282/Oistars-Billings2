package com.oistars.billings

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PublishingPackageConfigTest {

    @Test
    fun `publishing applicationId, packageName, and launcher activity are aligned`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val expectedPackage = "com.oistars.oistarsbillings2"

        assertEquals(expectedPackage, BuildConfig.APPLICATION_ID)
        assertEquals(expectedPackage, context.packageName)

        // Ensure AndroidManifest registers the real FragmentActivity implementation
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(expectedPackage)
        }
        val resolved = context.packageManager.resolveActivity(launcherIntent, 0)
        assertNotNull("Launcher activity must resolve for $expectedPackage", resolved)
        assertEquals("com.example.MainActivity", resolved!!.activityInfo.name)

        // Ensure FileProvider authority matches publishing applicationId
        val provider = context.packageManager.resolveContentProvider(
            "$expectedPackage.fileprovider",
            0
        )
        assertNotNull("FileProvider must use $expectedPackage.fileprovider", provider)

        // Ensure Google Services plugin selected the com.oistars.oistarsbillings2 client entry
        val googleAppIdRes = context.resources.getIdentifier(
            "google_app_id",
            "string",
            context.packageName
        )
        assertTrue("google_app_id string resource must be generated", googleAppIdRes != 0)
        assertEquals(
            "1:491783800500:android:9c366d9a2d91c2a21d39e1",
            context.getString(googleAppIdRes)
        )
    }
}
