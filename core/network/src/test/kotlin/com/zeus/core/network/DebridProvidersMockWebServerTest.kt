package com.zeus.core.network

import com.zeus.core.domain.model.Credentials
import com.zeus.core.domain.model.DebridProviderType
import com.zeus.core.domain.model.TorrentStatus
import com.zeus.core.network.interceptor.SecretLogRedactor
import com.zeus.core.network.provider.alldebrid.AllDebridProvider
import com.zeus.core.network.provider.debridlink.DebridLinkProvider
import com.zeus.core.network.provider.offcloud.OffcloudProvider
import com.zeus.core.network.provider.premiumize.PremiumizeProvider
import com.zeus.core.network.provider.realdebrid.RealDebridProvider
import com.zeus.core.network.provider.torbox.TorBoxProvider
import com.zeus.core.network.security.KeystoreSecretVault
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DebridProvidersMockWebServerTest {

    private lateinit var server: MockWebServer
    private lateinit var okHttp: OkHttpClient
    private lateinit var json: Json
    private lateinit var vault: KeystoreSecretVault

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        okHttp = OkHttpClient.Builder().build()
        json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            explicitNulls = false
        }
        vault = mockk {
            coEvery { storeSecret(any(), any()) } just runs
            every { setActiveSessionToken(any()) } just runs
            every { currentSessionToken() } returns "secret-test-key"
        }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `secret log redactor masks api keys and bearer tokens`() {
        val raw = "GET https://api.alldebrid.com/v4/user?agent=zeus&apikey=SUPER_SECRET_123 Authorization: Bearer MY_TOKEN_XYZ"
        val redacted = SecretLogRedactor.redact(raw)
        assertFalse(redacted.contains("SUPER_SECRET_123"))
        assertFalse(redacted.contains("MY_TOKEN_XYZ"))
        assertTrue(redacted.contains("***REDACTED***"))
    }

    @Test
    fun `torbox login and listTorrents parse correctly`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"success":true,"data":{"id":77,"email":"zeus@olympus.io","plan":2,"total_downloaded":4096}}""",
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """{"success":true,"data":[{"id":10,"name":"Olympus.4K.mkv","hash":"abc123","size":2048,"progress":1.0,"download_state":"cached","download_present":true,"files":[{"id":1,"name":"Olympus.4K.mkv","short_name":"Olympus.4K.mkv","size":2048}]}]}""",
            ),
        )
        val provider = TorBoxProvider(okHttp, json, vault, server.url("/").toString())
        val acct = provider.login(Credentials(DebridProviderType.TORBOX, "tb_key")).getOrThrow()
        assertEquals("torbox_77", acct.id)
        assertTrue(acct.isPremium)

        val torrents = provider.listTorrents().first()
        assertEquals(1, torrents.size)
        assertEquals(TorrentStatus.CACHED, torrents.first().status)
        assertTrue(torrents.first().files.first().isPlayable)
    }

    @Test
    fun `realdebrid login and unrestrict parse correctly`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"id":42,"username":"athena","email":"a@olympus.io","points":500,"type":"premium","premium":86400}""",
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """{"id":"u1","filename":"movie.mp4","download":"https://cdn.rd.test/movie.mp4","filesize":1024}""",
            ),
        )
        val provider = RealDebridProvider(okHttp, json, vault, server.url("/").toString())
        val acct = provider.login(Credentials(DebridProviderType.REAL_DEBRID, "rd_key")).getOrThrow()
        assertEquals("athena", acct.username)

        val link = provider.unrestrict("https://host.test/abc").getOrThrow()
        assertEquals("https://cdn.rd.test/movie.mp4", link)
    }

    @Test
    fun `alldebrid login and addMagnet parse correctly`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"status":"success","data":{"user":{"username":"apollo","email":"apollo@olympus.io","isPremium":true,"premiumUntil":1900000000,"fidelityPoints":90}}}""",
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """{"status":"success","data":{"magnets":[{"id":900,"name":"Sintel.mp4","hash":"deadbeef","size":1000,"ready":true}]}}""",
            ),
        )
        val provider = AllDebridProvider(okHttp, json, vault, server.url("/").toString())
        val acct = provider.login(Credentials(DebridProviderType.ALL_DEBRID, "ad_key")).getOrThrow()
        assertEquals("apollo", acct.username)

        val added = provider.addMagnet("magnet:?xt=urn:btih:deadbeef").getOrThrow()
        assertEquals(TorrentStatus.CACHED, added.status)
    }

    @Test
    fun `premiumize login and directdl parse correctly`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"status":"success","customer_id":"991","premium_until":1999999999,"limit_used":0.12,"space_used":5000}""",
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """{"status":"success","content":[{"path":"video.mkv","size":9000,"link":"https://pm.cdn/video.mkv"}]}""",
            ),
        )
        val provider = PremiumizeProvider(okHttp, json, vault, server.url("/").toString())
        val acct = provider.login(Credentials(DebridProviderType.PREMIUMIZE, "pm_key")).getOrThrow()
        assertEquals("pm_991", acct.id)

        val url = provider.unrestrict("https://pm.src/item").getOrThrow()
        assertEquals("https://pm.cdn/video.mkv", url)
    }

    @Test
    fun `debridlink and offcloud login parse correctly`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"success":true,"value":{"username":"hermes","email":"h@dl.io","accountType":1,"premiumLeft":3600,"pts":12}}""",
            ),
        )
        val dl = DebridLinkProvider(okHttp, json, vault, server.url("/").toString())
        val dlAcct = dl.login(Credentials(DebridProviderType.DEBRID_LINK, "dl_key")).getOrThrow()
        assertEquals("hermes", dlAcct.username)

        server.enqueue(
            MockResponse().setBody(
                """{"email":"poseidon@oc.io","userId":"oc9","isPremium":true}""",
            ),
        )
        val oc = OffcloudProvider(okHttp, json, vault, server.url("/").toString())
        val ocAcct = oc.login(Credentials(DebridProviderType.OFFCLOUD, "oc_key")).getOrThrow()
        assertEquals("oc_oc9", ocAcct.id)
    }
}
