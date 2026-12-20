package it.skrape.fixtures

import java.net.CookieManager
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.assertThrows
import strikt.api.expectThat
import strikt.assertions.contains
import strikt.assertions.isEqualTo
import strikt.assertions.isTrue

private val client = HttpClient.newHttpClient()

internal fun String.request(path: String, method: String = "GET", http: HttpClient = client): HttpResponse<String> {
    val request = HttpRequest.newBuilder(URI.create(this + path))
        .timeout(Duration.ofSeconds(5))
        .method(method, HttpRequest.BodyPublishers.noBody())
        .build()
    return http.send(request, HttpResponse.BodyHandlers.ofString())
}

internal class FixturesTest {
    @Test
    fun allCasesHaveDistinctIdsAndLocalTargets() {
        Fixtures().use { fixtures ->
            val response = fixtures.baseUrl.request("/fixtures.json")
            expectThat(response.statusCode()).isEqualTo(200)
            expectThat(response.headers().firstValue("Content-Type").get()).contains("application/json")
            val cases = fixtureCases(response.body())
            expectThat(cases).isEqualTo(fixtureCases())
            expectThat(cases.size).isEqualTo(8)
            expectThat(cases.distinctBy { it.id }.size).isEqualTo(cases.size)
            for (case in cases) {
                val path = case.path
                expectThat(path.startsWith('/') && !path.startsWith("//")).isTrue()
                expectThat(fixtures.baseUrl.request(path).statusCode() != 404).isTrue()
                expectThat(case.expectedTexts.isNotEmpty()).isTrue()
            }
        }
    }

    @Test
    fun rejectsAnUnknownCatalogVersion() {
        assertThrows<IllegalArgumentException> { fixtureCases("""{"schemaVersion":2,"cases":[]}""") }
    }

    @Test
    fun redirectsAndFinalNavigationPreserveHeadersAndCookies() {
        Fixtures().use {
            val redirect = it.baseUrl.request("/start")
            expectThat(redirect.statusCode()).isEqualTo(302)
            expectThat(redirect.headers().firstValue("Location").get()).isEqualTo("/page")
            val page = it.baseUrl.request("/page")
            expectThat(page.statusCode()).isEqualTo(418)
            expectThat(page.headers().allValues("Set-Cookie").toSet())
                .isEqualTo(setOf("first=one; Path=/; HttpOnly", "second=two; Path=/"))
            expectThat(page.headers().firstValue("X-Fixture").get()).isEqualTo("navigation")
            expectThat(it.baseUrl.request("/csp-page").headers().firstValue("Content-Security-Policy").get())
                .isEqualTo("script-src 'self'")
        }
    }

    @Test
    fun cookieChallengeRequiresTheClientToStoreAndSendTheCookie() {
        val session = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .cookieHandler(CookieManager())
            .build()
        Fixtures().use {
            val result = it.baseUrl.request("/cookies", http = session)
            expectThat(result.statusCode()).isEqualTo(200)
            expectThat(result.body()).contains("Cookie received")
            expectThat(it.baseUrl.request("/cookies/result").statusCode()).isEqualTo(403)
        }
    }

    @Test
    fun formTargetsRequireTheExpectedQuery() {
        Fixtures().use {
            expectThat(it.baseUrl.request("/plain-result?q=Kotlin").statusCode()).isEqualTo(200)
            expectThat(it.baseUrl.request("/mobile-result?q=mobile-javascript").statusCode()).isEqualTo(418)
            expectThat(it.baseUrl.request("/plain-result?q=Kotlin&extra=1").statusCode()).isEqualTo(400)
            expectThat(it.baseUrl.request("/mobile-result?q=mobile").statusCode()).isEqualTo(400)
        }
    }

    @Test
    fun onlyDocumentedRoutesAndMethodsAreServed() {
        assertThrows<IllegalArgumentException> { Fixtures(bind = "example.org") }
        Fixtures().use {
            expectThat(it.baseUrl.request("/static/unknown").statusCode()).isEqualTo(404)
            expectThat(it.baseUrl.request("/static", "POST").statusCode()).isEqualTo(405)
            val headers = it.baseUrl.request("/static", "HEAD")
            expectThat(headers.statusCode()).isEqualTo(200)
            expectThat(headers.body()).isEqualTo("")
            expectThat(headers.headers().firstValue("Content-Length").get())
                .isEqualTo(it.baseUrl.request("/static").body().length.toString())
        }
    }
}
