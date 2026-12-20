package it.skrape.fixtures

import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.request
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration.options

/**
 * Install the catalog on this WireMock instance. User stubs at the default
 * priority win. No global client, catch-all route or server lifecycle changes.
 * Reinstall after resetting the server. Requires WireMock 3 on the test classpath.
 */
public fun WireMockServer.installBrowserFixtures() {
    for (route in routes) {
        val url = route.query?.let { urlEqualTo("${route.path}?$it") } ?: urlPathEqualTo(route.path)
        val priority = if (route.query != null || route.cookie != null) 10 else 20
        val response = aResponse().withStatus(route.status).withHeader("Cache-Control", "no-store")
        for ((key, value) in route.headers) response.withHeader(key, value)
        if (route.body.isNotEmpty()) {
            response.withHeader("Content-Type", "${route.type}; charset=utf-8").withBody(route.body)
        }
        for (method in listOf("GET", "HEAD")) {
            val mapping = request(method, url).atPriority(priority)
            route.cookie?.let { (name, value) -> mapping.withCookie(name, equalTo(value)) }
            stubFor(mapping.willReturn(response))
        }
    }
}

/** Start an isolated loopback server and stop it even when the caller fails. */
public fun <T> withWireMockFixtures(block: WireMockServer.() -> T): T {
    val server = WireMockServer(
        options().bindAddress("127.0.0.1").dynamicPort().usingFilesUnderClasspath("it/skrape/fixtures"),
    )
    server.start()
    return try {
        server.installBrowserFixtures()
        server.block()
    } finally {
        server.stop()
    }
}
