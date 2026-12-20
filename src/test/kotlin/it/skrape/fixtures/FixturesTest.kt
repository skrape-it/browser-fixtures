package it.skrape.fixtures

import java.net.CookieManager
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import strikt.api.expectThat
import strikt.assertions.contains
import strikt.assertions.isEqualTo
import strikt.assertions.isTrue

internal fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content

private val client = HttpClient.newHttpClient()

private fun Fixtures.request(path: String, method: String = "GET", http: HttpClient = client): HttpResponse<String> {
    val request = HttpRequest.newBuilder(URI.create(baseUrl + path))
        .timeout(Duration.ofSeconds(5))
        .method(method, HttpRequest.BodyPublishers.noBody())
        .build()
    return http.send(request, HttpResponse.BodyHandlers.ofString())
}

internal fun Fixtures.cases(): List<JsonObject> {
    val response = request("/fixtures.json")
    expectThat(response.statusCode()).isEqualTo(200)
    expectThat(response.headers().firstValue("Content-Type").get()).contains("application/json")
    val manifest = Json.parseToJsonElement(response.body()).jsonObject
    expectThat(manifest.string("schemaVersion")).isEqualTo("1")
    return manifest.getValue("cases").jsonArray.map { it.jsonObject }
}

internal class FixturesTest {
    @Test
    fun allCasesHaveDistinctIdsAndLocalTargets() {
        Fixtures().use { fixtures ->
            val cases = fixtures.cases()
            expectThat(cases.map { it.string("id") }.distinct().size).isEqualTo(7)
            expectThat(cases.size).isEqualTo(7)
            for (case in cases) {
                val path = case.string("path")
                expectThat(path.startsWith('/') && !path.startsWith("//")).isTrue()
                expectThat(fixtures.request(path).statusCode() != 404).isTrue()
                expectThat(case.getValue("expectedTexts").jsonArray.isNotEmpty()).isTrue()
            }
        }
    }

    @Test
    fun redirectsAndFinalNavigationPreserveHeadersAndCookies() {
        Fixtures().use {
            val redirect = it.request("/start")
            expectThat(redirect.statusCode()).isEqualTo(302)
            expectThat(redirect.headers().firstValue("Location").get()).isEqualTo("/page")
            val page = it.request("/page")
            expectThat(page.statusCode()).isEqualTo(418)
            expectThat(page.headers().allValues("Set-Cookie").toSet())
                .isEqualTo(setOf("first=one; Path=/; HttpOnly", "second=two; Path=/"))
            expectThat(page.headers().firstValue("X-Fixture").get()).isEqualTo("navigation")
            expectThat(it.request("/csp-page").headers().firstValue("Content-Security-Policy").get())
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
            val result = it.request("/cookies", http = session)
            expectThat(result.statusCode()).isEqualTo(200)
            expectThat(result.body()).contains("Cookie received")
            expectThat(it.request("/cookies/result").statusCode()).isEqualTo(403)
        }
    }

    @Test
    fun formTargetsRequireTheExpectedQuery() {
        Fixtures().use {
            expectThat(it.request("/plain-result?q=Kotlin").statusCode()).isEqualTo(200)
            expectThat(it.request("/mobile-result?q=mobile-javascript").statusCode()).isEqualTo(418)
            expectThat(it.request("/plain-result?q=Kotlin&extra=1").statusCode()).isEqualTo(400)
            expectThat(it.request("/mobile-result?q=mobile").statusCode()).isEqualTo(400)
        }
    }

    @Test
    fun onlyDocumentedRoutesAndMethodsAreServed() {
        assertThrows<IllegalArgumentException> { Fixtures(bind = "example.org") }
        Fixtures().use {
            expectThat(it.request("/static/unknown").statusCode()).isEqualTo(404)
            expectThat(it.request("/static", "POST").statusCode()).isEqualTo(405)
            val headers = it.request("/static", "HEAD")
            expectThat(headers.statusCode()).isEqualTo(200)
            expectThat(headers.body()).isEqualTo("")
            expectThat(headers.headers().firstValue("Content-Length").get())
                .isEqualTo(it.request("/static").body().length.toString())
        }
    }
}
