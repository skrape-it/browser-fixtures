package it.skrape.fixtures

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress

/**
 * Starts a self-contained HTTP test origin. Port zero selects a free port.
 * Use [baseUrl] for all requests, then [close] to release the listener.
 * Only pass 0.0.0.0 as [bind] when exposing the listener inside a test container.
 */
public class Fixtures @JvmOverloads public constructor(port: Int = 0, bind: String = "127.0.0.1") : AutoCloseable {
    init {
        require(bind == "127.0.0.1" || bind == "0.0.0.0") { "Use 127.0.0.1 or 0.0.0.0" }
    }

    private val server = HttpServer.create(InetSocketAddress(bind, port), 0).apply {
        createContext("/") { exchange -> exchange.use { it.serve() } }
        start()
    }

    /** Local origin without a trailing slash. */
    public val baseUrl: String = "http://127.0.0.1:${server.address.port}"

    override fun close(): Unit = server.stop(0)
}

private fun HttpExchange.serve() {
    responseHeaders.set("Cache-Control", "no-store")
    if (requestMethod != "GET" && requestMethod != "HEAD") {
        responseHeaders.set("Allow", "GET, HEAD")
        return sendResponseHeaders(405, -1)
    }
    when (requestURI.rawPath) {
        "/", "/fixtures.json" -> send(manifest, type = "application/json")
        "/static" -> send("<h1 id='static'>Static fixture</h1>")
        "/plain-form" -> send(plainForm)
        "/plain-result" -> result("plain-result", "Kotlin")
        "/mobile-form" -> send(mobileForm)
        "/mobile-result" -> result("mobile-result", "mobile-javascript", status = 418)
        "/start" -> redirect("/page")
        "/page", "/csp-page" -> {
            if (requestURI.rawPath == "/csp-page") {
                responseHeaders.set("Content-Security-Policy", "script-src 'self'")
            }
            responseHeaders.add("Set-Cookie", "first=one; Path=/; HttpOnly")
            responseHeaders.add("Set-Cookie", "second=two; Path=/")
            responseHeaders.set("X-Fixture", "navigation")
            send(page, status = 418)
        }
        "/main.js" -> send(mainScript, type = "text/javascript")
        "/support.js" -> send(delayScript, type = "text/javascript")
        "/message" -> send("async fetch completed", type = "text/plain")
        "/cookies" -> {
            responseHeaders.set("Set-Cookie", "session=fixture; Path=/cookies; HttpOnly")
            redirect("/cookies/result")
        }
        "/cookies/result" -> {
            val present = requestHeaders["Cookie"].orEmpty().any { header ->
                header.split(';').any { it.trim() == "session=fixture" }
            }
            if (present) send("<p id='session'>Cookie received</p>") else send("<p>Missing cookie</p>", 403)
        }
        "/products" -> send(products)
        "/products.json" -> send("""["Coffee","Tea","Water"]""", type = "application/json")
        else -> sendResponseHeaders(404, -1)
    }
}

private fun HttpExchange.redirect(location: String) {
    responseHeaders.set("Location", location)
    sendResponseHeaders(302, -1)
}

private fun HttpExchange.result(id: String, expected: String, status: Int = 200) {
    if (requestURI.rawQuery == "q=$expected") {
        send("<h1 id='$id'>$expected</h1>", status)
    } else {
        send("<h1>Unexpected form data</h1>", status = 400)
    }
}

private fun HttpExchange.send(content: String, status: Int = 200, type: String = "text/html") {
    val bytes = content.encodeToByteArray()
    responseHeaders.set("Content-Type", "$type; charset=utf-8")
    if (requestMethod == "HEAD") {
        responseHeaders.set("Content-Length", bytes.size.toString())
        sendResponseHeaders(status, -1)
    } else {
        sendResponseHeaders(status, bytes.size.toLong())
        responseBody.write(bytes)
    }
}

private fun resource(name: String): String =
    checkNotNull(Fixtures::class.java.getResourceAsStream(name)) { "Missing $name" }
        .bufferedReader().use { it.readText() }

private val manifest = resource("fixtures.json")
private val page = resource("page.html")
private val mainScript = resource("main.js")
private val mobileForm = resource("mobile-form.html")
private val products = resource("products.html")
private const val delayScript = "export const delay = ms => new Promise(resolve => setTimeout(resolve, ms));"
private const val plainForm = """<form action="/plain-result">
    <input name="q"><button type="submit">Search</button>
</form>"""
