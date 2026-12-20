package it.skrape.fixtures

import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import java.net.CookieManager
import java.net.http.HttpClient
import org.junit.jupiter.api.Test
import strikt.api.expectThat
import strikt.assertions.contains
import strikt.assertions.isEqualTo

internal class WireMockTest {
    @Test
    fun overridesOnlyTheChosenOriginAndRestoresTheOriginalResponse(): Unit = withWireMockFixtures {
        val url = baseUrl()
        val path = "/products.json"
        val replacement = stubFor(get(path).willReturn(okJson("""["Matcha"]""")))
        try {
            expectThat(url.request(path).body()).isEqualTo("""["Matcha"]""")
            verify(1, getRequestedFor(urlEqualTo(path)))
            withWireMockFixtures {
                expectThat(baseUrl().request(path).body()).contains("Coffee")
            }
        } finally {
            removeStub(replacement)
        }
        expectThat(url.request(path).body()).contains("Coffee")
        expectThat(fixtureCases(url.request("/fixtures.json").body())).isEqualTo(fixtureCases())
    }

    @Test
    fun preservesExactFormQueriesAndCookieChallenges(): Unit = withWireMockFixtures {
        val url = baseUrl()
        expectThat(url.request("/plain-result?q=Kotlin").statusCode()).isEqualTo(200)
        expectThat(url.request("/plain-result?q=Kotlin&extra=1").statusCode()).isEqualTo(400)
        expectThat(url.request("/mobile-result?q=mobile").statusCode()).isEqualTo(400)
        expectThat(url.request("/cookies/result").statusCode()).isEqualTo(403)
        val session = HttpClient.newBuilder().cookieHandler(CookieManager())
            .followRedirects(HttpClient.Redirect.NORMAL).build()
        expectThat(url.request("/cookies", http = session).body()).contains("Cookie received")
        expectThat(url.request("/page").headers().allValues("Set-Cookie").size).isEqualTo(2)
        expectThat(url.request("/page", "HEAD").statusCode()).isEqualTo(418)
    }
}
