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
        val expectedPackage = "com.oistars.billings"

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

        // Ensure Google Services plugin selected the com.oistars.billings client entry
        val googleAppIdRes = context.resources.getIdentifier(
            "google_app_id",
            "string",
            context.packageName
        )
        assertTrue("google_app_id string resource must be generated", googleAppIdRes != 0)
        assertEquals(
            "1:491783800500:android:5a578002e2f76fdf1d39e1",
            context.getString(googleAppIdRes)
        )

        val webClientIdRes = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        assertTrue("default_web_client_id must be generated for Google Sign-In", webClientIdRes != 0)
        assertTrue(context.getString(webClientIdRes).endsWith(".apps.googleusercontent.com"))

        // Verify google-services.json contains the published com.oistars.billings client entry
        val gsFile = java.io.File("google-services.json").takeIf { it.exists() }
            ?: java.io.File("app/google-services.json")
        assertTrue("app/google-services.json must exist", gsFile.exists())
        val gsJson = org.json.JSONObject(gsFile.readText())
        val clients = gsJson.getJSONArray("client")
        var foundPublishingClient = false
        for (i in 0 until clients.length()) {
            val client = clients.getJSONObject(i)
            val clientInfo = client.getJSONObject("client_info")
            val pkg = clientInfo
                .getJSONObject("android_client_info")
                .getString("package_name")
            if (pkg == expectedPackage &&
                clientInfo.getString("mobilesdk_app_id") == "1:491783800500:android:5a578002e2f76fdf1d39e1"
            ) {
                foundPublishingClient = true
            }
        }
        assertTrue(
            "google-services.json must contain the $expectedPackage Android app entry",
            foundPublishingClient
        )
    }
}
