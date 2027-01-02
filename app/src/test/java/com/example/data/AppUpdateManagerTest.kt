package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// SDK 35 runs on the CI JDK 17. Robolectric SDK 36 requires JDK 21.
@Config(sdk = [35])
class AppUpdateManagerTest {

    @Test
    fun stableSemVerReleaseOverridesOlderDebugAndReleaseBuilds() {
        val json = """
            [
              {
                "tag_name": "v1.3.0",
                "name": "KeyScribe v1.3.0",
                "prerelease": false,
                "draft": false,
                "html_url": "https://github.com/diksprmn60-netizen/KeyScribe/releases/tag/v1.3.0",
                "body": "Includes in-app showcase guide and direct updater.",
                "assets": [
                  {
                    "name": "KeyScribe-v1.3.0.apk",
                    "size": 12456789,
                    "browser_download_url": "https://github.com/diksprmn60-netizen/KeyScribe/releases/download/v1.3.0/KeyScribe-v1.3.0.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        val update = AppUpdateManager.parseLatestAvailableUpdate(
            releasesJson = json,
            installedVersionName = "1.2.0-debug",
            installedVersionCode = 3,
        )

        assertNotNull(update)
        assertEquals("1.3.0", update!!.versionName)
        assertFalse(update.isPrerelease)
        assertEquals(
            "https://github.com/diksprmn60-netizen/KeyScribe/releases/download/v1.3.0/KeyScribe-v1.3.0.apk",
            update.apkDownloadUrl,
        )
        assertEquals(12456789L, update.apkSizeBytes)
    }

    @Test
    fun debugLatestPrereleaseUpdatesDebugBuildsWithHigherVersionCodeOnly() {
        val json = """
            [
              {
                "tag_name": "debug-latest",
                "name": "KeyScribe Debug Build (CI #5)",
                "prerelease": true,
                "draft": false,
                "html_url": "https://github.com/diksprmn60-netizen/KeyScribe/releases/tag/debug-latest",
                "body": "Version: 1.2.0-debug\nVersion code: 5\nCI run number: 5",
                "assets": [
                  {
                    "name": "KeyScribe-debug-latest.apk",
                    "size": 9876543,
                    "browser_download_url": "https://github.com/diksprmn60-netizen/KeyScribe/releases/download/debug-latest/KeyScribe-debug-latest.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        val newerDebug = AppUpdateManager.parseLatestAvailableUpdate(
            releasesJson = json,
            installedVersionName = "1.2.0-debug",
            installedVersionCode = 3,
        )
        assertNotNull(newerDebug)
        assertTrue(newerDebug!!.isPrerelease)
        assertEquals(5, newerDebug.versionCode)
        assertEquals("debug-latest-c5-r5", newerDebug.buildIdentifier)

        val sameDebug = AppUpdateManager.parseLatestAvailableUpdate(
            releasesJson = json,
            installedVersionName = "1.2.0-debug",
            installedVersionCode = 5,
        )
        assertNull(sameDebug)

        val releaseBuild = AppUpdateManager.parseLatestAvailableUpdate(
            releasesJson = json,
            installedVersionName = "1.2.0",
            installedVersionCode = 3,
        )
        assertNull(releaseBuild)
    }

    @Test
    fun draftReleasesAndUnsafeOrNonHttpsUrlsAreIgnored() {
        val json = """
            [
              {
                "tag_name": "v2.0.0",
                "name": "Draft Release",
                "prerelease": false,
                "draft": true,
                "assets": [
                  {
                    "name": "KeyScribe-draft.apk",
                    "size": 5000,
                    "browser_download_url": "https://github.com/diksprmn60-netizen/KeyScribe/releases/download/v2.0.0/KeyScribe-draft.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.9.0",
                "name": "Unsafe Assets",
                "prerelease": false,
                "draft": false,
                "assets": [
                  {
                    "name": "KeyScribe-http.apk",
                    "size": 5000,
                    "browser_download_url": "http://github.com/diksprmn60-netizen/KeyScribe/releases/download/v1.9.0/KeyScribe-http.apk"
                  },
                  {
                    "name": "KeyScribe-local.apk",
                    "size": 5000,
                    "browser_download_url": "https://127.0.0.1/KeyScribe-local.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        val result = AppUpdateManager.parseLatestAvailableUpdate(
            releasesJson = json,
            installedVersionName = "1.2.0-debug",
            installedVersionCode = 3,
        )
        assertNull(result)
    }
}
