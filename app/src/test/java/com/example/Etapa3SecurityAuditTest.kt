package com.example

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.ai.configureAppCheck
import com.example.data.learn.WikimediaCommonsClient
import com.example.data.learn.YouTubePronunciationClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Etapa3SecurityAuditTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun `manifest disables cleartext traffic and exposes only MainActivity`() {
        val appInfo = context.applicationInfo
        val cleartextAllowed = (appInfo.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0
        assertFalse("usesCleartextTraffic must be false in AndroidManifest", cleartextAllowed)

        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_ACTIVITIES or
                PackageManager.GET_SERVICES or
                PackageManager.GET_RECEIVERS or
                PackageManager.GET_PROVIDERS
        )

        val exportedAppActivities = packageInfo.activities
            ?.filter { it.exported && it.name.startsWith("com.example") }
            ?.map { it.name }
            .orEmpty()
        assertEquals(listOf("com.example.MainActivity"), exportedAppActivities)

        val exportedAppServices = packageInfo.services
            ?.filter { it.exported && it.name.startsWith("com.example") }
            .orEmpty()
        assertTrue("No app services should be exported", exportedAppServices.isEmpty())

        val exportedAppProviders = packageInfo.providers
            ?.filter { it.exported && it.name.startsWith("com.example") }
            .orEmpty()
        assertTrue("No app content providers should be exported", exportedAppProviders.isEmpty())
    }

    @Test
    fun `network security config disables cleartext traffic globally`() {
        val tags = readXmlTags(R.xml.network_security_config)
        val baseConfig = tags.firstOrNull { it.first == "base-config" }
        assertNotNull("network_security_config.xml must declare base-config", baseConfig)
        assertEquals("false", baseConfig?.second?.get("cleartextTrafficPermitted"))
    }

    @Test
    fun `backup and data extraction rules enforce encryption and exclude sensitive stores`() {
        val sensitivePrefs = setOf(
            "vozviva_prefs.xml",
            "vozviva_auth_prefs.xml",
            "vozviva_cloud_sync_map.xml"
        )

        val backupTags = readXmlTags(R.xml.backup_rules)
        val includes = backupTags.filter { it.first == "include" }
        assertTrue("backup_rules.xml must include database and datastore", includes.size >= 2)
        assertTrue(
            "Every backup_rules <include> must require clientSideEncryption",
            includes.all { it.second["requireFlags"] == "clientSideEncryption" }
        )

        val backupExcludedPaths = backupTags
            .filter { it.first == "exclude" }
            .mapNotNull { it.second["path"] }
            .toSet()
        assertTrue(backupExcludedPaths.containsAll(sensitivePrefs + "sherpa_vits_models"))

        val extractionTags = readXmlTags(R.xml.data_extraction_rules)
        val cloudBackup = extractionTags.firstOrNull { it.first == "cloud-backup" }
        assertNotNull(cloudBackup)
        assertEquals("true", cloudBackup?.second?.get("disableIfNoEncryptionCapabilities"))

        val extractionExcludedCounts = extractionTags
            .filter { it.first == "exclude" }
            .mapNotNull { it.second["path"] }
            .groupingBy { it }
            .eachCount()

        (sensitivePrefs + "sherpa_vits_models").forEach { sensitivePath ->
            assertEquals(
                "Path $sensitivePath must be excluded from both cloud-backup and device-transfer",
                2,
                extractionExcludedCounts[sensitivePath]
            )
        }
    }

    @Test
    fun `app check site key is configured and initializer handles startup cleanly`() {
        val resId = context.resources.getIdentifier("recaptcha_site_key", "string", context.packageName)
        assertTrue("recaptcha_site_key string resource must exist", resId != 0)
        val siteKey = context.getString(resId)
        assertTrue("recaptcha_site_key must not be blank", siteKey.isNotBlank())

        // Must never crash startup even under JVM/Robolectric environment
        configureAppCheck(context, null)
    }

    @Test
    fun `external media response parsers reject insecure http urls and malicious video ids`() {
        val maliciousWikimediaResponse = """
        {
          "query": {
            "pages": {
              "1": {
                "title": "File:Morning coffee cup.jpg",
                "imageinfo": [{
                  "url": "http://insecure.example/coffee.jpg",
                  "thumburl": "javascript:alert(1)",
                  "descriptionurl": "http://insecure.example/desc",
                  "mime": "image/jpeg",
                  "width": 1600,
                  "height": 1066,
                  "extmetadata": {
                    "LicenseShortName": {"value": "CC BY-SA 4.0"},
                    "Artist": {"value": "Author"}
                  }
                }]
              }
            }
          }
        }
        """.trimIndent()
        assertNull(WikimediaCommonsClient.parseFirstValidPhoto(maliciousWikimediaResponse, emptySet()))

        val fallbackSourceWikimedia = """
        {
          "query": {
            "pages": {
              "2": {
                "title": "File:Morning_coffee_cup.jpg",
                "imageinfo": [{
                  "url": "https://upload.wikimedia.org/coffee.jpg",
                  "thumburl": "https://upload.wikimedia.org/coffee_thumb.jpg",
                  "descriptionurl": "http://insecure.example/desc",
                  "mime": "image/jpeg",
                  "width": 1600,
                  "height": 1066,
                  "extmetadata": {
                    "LicenseShortName": {"value": "CC BY 4.0"},
                    "Artist": {"value": "Author"}
                  }
                }]
              }
            }
          }
        }
        """.trimIndent()
        val sanitizedPhoto = WikimediaCommonsClient.parseFirstValidPhoto(fallbackSourceWikimedia, emptySet())
        assertNotNull(sanitizedPhoto)
        assertEquals(
            "https://commons.wikimedia.org/wiki/File:Morning_coffee_cup.jpg",
            sanitizedPhoto?.sourceUrl
        )

        val maliciousYouTubeJson = """
        {
          "items": [
            {
              "id": {"videoId": "bad/id?redirect=evil"},
              "snippet": {"title": "Bad", "channelTitle": "Evil"}
            },
            {
              "id": {"videoId": "valid_Vid-1"},
              "snippet": {
                "title": "Valid pronunciation",
                "channelTitle": "Coach",
                "thumbnails": {"high": {"url": "http://insecure.example/thumb.jpg"}}
              }
            }
          ]
        }
        """.trimIndent()
        val parsedVideo = YouTubePronunciationClient.parseFirstVideoResult(maliciousYouTubeJson)
        assertNotNull(parsedVideo)
        assertEquals("valid_Vid-1", parsedVideo?.videoId)
        assertEquals("https://i.ytimg.com/vi/valid_Vid-1/hqdefault.jpg", parsedVideo?.thumbnailUrl)
        assertEquals("https://www.youtube.com/watch?v=valid_Vid-1", parsedVideo?.watchUrl)
    }

    private fun readXmlTags(xmlResId: Int): List<Pair<String, Map<String, String>>> {
        val result = mutableListOf<Pair<String, Map<String, String>>>()
        val parser = context.resources.getXml(xmlResId)
        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    val attrs = mutableMapOf<String, String>()
                    for (i in 0 until parser.attributeCount) {
                        attrs[parser.getAttributeName(i)] = parser.getAttributeValue(i)
                    }
                    result += parser.name to attrs
                }
                event = parser.next()
            }
        } finally {
            parser.close()
        }
        return result
    }
}
