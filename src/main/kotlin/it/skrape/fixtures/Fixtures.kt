package it.skrape.fixtures

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URLConnection

/**
 * Starts a self-contained HTTP test origin. Port zero selects a free port.
 * Use [baseUrl] for all requests, then [close] to release the listener.
 * Only pass 0.0.0.0 as [bind] when exposing the listener inside a test container.
 */
public class Fixtures private constructor(port: Int, bind: String, todo: TodoMvc?) : AutoCloseable {
    @JvmOverloads
    public constructor(port: Int = 0, bind: String = "127.0.0.1") : this(port, bind, null)

    /** Also serve the supplied archive on loopback. Keep it open for the lifetime of the server. */
    public constructor(todo: TodoMvc) : this(0, "127.0.0.1", todo)

    init {
        require(bind == "127.0.0.1" || bind == "0.0.0.0") { "Use 127.0.0.1 or 0.0.0.0" }
    }

    private val server = HttpServer.create(InetSocketAddress(bind, port), 0).apply {
        createContext("/") { exchange -> exchange.use { it.serve(todo) } }
        start()
    }

    /** Local origin without a trailing slash. */
    public val baseUrl: String = "http://127.0.0.1:${server.address.port}"

    override fun close(): Unit = server.stop(0)
}

private val byPath = routes.groupBy(Route::path)

private fun HttpExchange.serve(todo: TodoMvc?) {
    responseHeaders.set("Cache-Control", "no-store")
    if (requestMethod != "GET" && requestMethod != "HEAD") {
        responseHeaders.set("Allow", "GET, HEAD")
        return sendResponseHeaders(405, -1)
    }
    val path = requestURI.rawPath
    if (todo != null && path.startsWith("/examples/")) {
        val bytes = todo.read(path) ?: return sendResponseHeaders(404, -1)
        val type = when {
            path.endsWith("/") || path.endsWith(".html") -> "text/html"
            path.endsWith(".js") || path.endsWith(".mjs") -> "text/javascript"
            path.endsWith(".css") -> "text/css"
            else -> URLConnection.guessContentTypeFromName(path) ?: "application/octet-stream"
        }
        return send(200, type, bytes)
    }
    val route = byPath[path]?.firstOrNull { route ->
        (route.query == null || requestURI.rawQuery == route.query) &&
            (route.cookie == null || hasCookie(route.cookie))
    } ?: return sendResponseHeaders(404, -1)

    for ((name, value) in route.headers) responseHeaders.add(name, value)
    if (route.body.isEmpty()) return sendResponseHeaders(route.status, -1)
    send(route.status, "${route.type}; charset=utf-8", route.body.encodeToByteArray())
}

private fun HttpExchange.send(status: Int, type: String, bytes: ByteArray) {
    responseHeaders.set("Content-Type", type)
    if (requestMethod == "HEAD") {
        responseHeaders.set("Content-Length", bytes.size.toString())
        sendResponseHeaders(status, -1)
    } else {
        sendResponseHeaders(status, bytes.size.toLong())
        responseBody.use { it.write(bytes) }
    }
}

private fun HttpExchange.hasCookie(cookie: Pair<String, String>): Boolean =
    requestHeaders["Cookie"].orEmpty().any { header ->
        header.split(';').any { it.trim() == "${cookie.first}=${cookie.second}" }
    }
