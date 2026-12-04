package ua.rienquunreve.svitlyk.data.update

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import ua.rienquunreve.svitlyk.data.provider.HttpFetcher
import ua.rienquunreve.svitlyk.data.provider.OkHttpFetcher

class UpdateCheckerTest {

    private lateinit var server: MockWebServer
    private lateinit var checker: UpdateChecker

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        checker = UpdateChecker(
            http = OkHttpFetcher(),
            apiUrl = server.url("/repos/ArtemJabko/svitlyk/releases/latest").toString(),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `SemVer parses standard tags, leading v, and prereleases`() {
        assertThat(SemVer.parse("v1.0.0")).isEqualTo(SemVer(1, 0, 0, null))
        assertThat(SemVer.parse("1.2.3")).isEqualTo(SemVer(1, 2, 3, null))
        assertThat(SemVer.parse("V2.4")).isEqualTo(SemVer(2, 4, 0, null))
        assertThat(SemVer.parse("1.0.0-debug")).isEqualTo(SemVer(1, 0, 0, "debug"))
        assertThat(SemVer.parse("1.2.0-rc.1+build.42")).isEqualTo(SemVer(1, 2, 0, "rc.1"))
        assertThat(SemVer.parse("not-a-version")).isNull()
        assertThat(SemVer.parse("")).isNull()
    }

    @Test
    fun `SemVer compares major, minor, patch, and prerelease precedence accurately`() {
        val v010 = SemVer.parse("0.1.0")!!
        val v100Debug = SemVer.parse("1.0.0-debug")!!
        val v100Rc1 = SemVer.parse("1.0.0-rc.1")!!
        val v100Rc2 = SemVer.parse("1.0.0-rc.2")!!
        val v100Rc10 = SemVer.parse("1.0.0-rc.10")!!
        val v100 = SemVer.parse("v1.0.0")!!
        val v101 = SemVer.parse("1.0.1")!!
        val v120 = SemVer.parse("1.2.0")!!
        val v1100 = SemVer.parse("1.10.0")!!
        val v200 = SemVer.parse("2.0.0")!!

        val ordered = listOf(v010, v100Debug, v100Rc1, v100Rc2, v100Rc10, v100, v101, v120, v1100, v200)
        for (i in 0 until ordered.lastIndex) {
            assertThat(ordered[i]).isLessThan(ordered[i + 1])
        }
        assertThat(SemVer.parse("v1.0.0")).isEquivalentAccordingToCompareTo(SemVer.parse("1.0.0"))
    }

    @Test
    fun `returns UpdateAvailable with direct APK download URL when newer release exists`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "tag_name": "v1.1.0",
                      "name": "Svitlyk v1.1.0",
                      "html_url": "https://github.com/ArtemJabko/svitlyk/releases/tag/v1.1.0",
                      "assets": [
                        {
                          "name": "SHA256SUMS.txt",
                          "browser_download_url": "https://github.com/ArtemJabko/svitlyk/releases/download/v1.1.0/SHA256SUMS.txt"
                        },
                        {
                          "name": "svitlyk-v1.1.0.apk",
                          "browser_download_url": "https://github.com/ArtemJabko/svitlyk/releases/download/v1.1.0/svitlyk-v1.1.0.apk"
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )

        val result = checker.checkLatest("1.0.0")
        assertThat(result).isEqualTo(
            UpdateCheckResult.UpdateAvailable(
                latestVersion = "1.1.0",
                releaseUrl = "https://github.com/ArtemJabko/svitlyk/releases/tag/v1.1.0",
                apkDownloadUrl = "https://github.com/ArtemJabko/svitlyk/releases/download/v1.1.0/svitlyk-v1.1.0.apk",
                releaseName = "Svitlyk v1.1.0",
            ),
        )

        val recorded = server.takeRequest()
        assertThat(recorded.getHeader("User-Agent")).isEqualTo(HttpFetcher.USER_AGENT)
        assertThat(recorded.getHeader("Accept")).isEqualTo("application/vnd.github+json")
    }

    @Test
    fun `returns UpToDate when remote matches or is older than current version`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"tag_name": "v1.0.0", "html_url": "https://github.com/ArtemJabko/svitlyk/releases/tag/v1.0.0"}"""),
        )
        assertThat(checker.checkLatest("1.0.0")).isEqualTo(UpdateCheckResult.UpToDate("1.0.0"))

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"tag_name": "v0.9.5", "html_url": "https://github.com/ArtemJabko/svitlyk/releases/tag/v0.9.5"}"""),
        )
        assertThat(checker.checkLatest("1.0.0")).isEqualTo(UpdateCheckResult.UpToDate("1.0.0"))
    }

    @Test
    fun `stable v1_0_0 release is detected as update over 1_0_0-debug`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"tag_name": "v1.0.0", "html_url": "https://github.com/ArtemJabko/svitlyk/releases/tag/v1.0.0"}"""),
        )
        val result = checker.checkLatest("1.0.0-debug")
        assertThat(result).isInstanceOf(UpdateCheckResult.UpdateAvailable::class.java)
        val avail = result as UpdateCheckResult.UpdateAvailable
        assertThat(avail.latestVersion).isEqualTo("1.0.0")
        assertThat(avail.apkDownloadUrl).isNull()
    }

    @Test
    fun `returns NoReleaseYet on HTTP 404`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(404)
                .setBody("""{"message": "Not Found"}"""),
        )
        assertThat(checker.checkLatest("1.0.0")).isEqualTo(UpdateCheckResult.NoReleaseYet)
    }

    @Test
    fun `returns NetworkError on HTTP 500 or malformed JSON`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        assertThat(checker.checkLatest("1.0.0")).isInstanceOf(UpdateCheckResult.NetworkError::class.java)

        server.enqueue(MockResponse().setResponseCode(200).setBody("not json"))
        assertThat(checker.checkLatest("1.0.0")).isInstanceOf(UpdateCheckResult.NetworkError::class.java)
    }
}
