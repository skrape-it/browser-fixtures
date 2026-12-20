package it.skrape.fixtures

/** Fixed examples only. WireMock owns all custom matching, state and verification. */
internal class Route(
    val path: String,
    val body: String = "",
    val status: Int = 200,
    val type: String = "text/html",
    val headers: List<Pair<String, String>> = emptyList(),
    val query: String? = null,
    val cookie: Pair<String, String>? = null,
)

internal fun resource(name: String): String =
    checkNotNull(Fixtures::class.java.getResourceAsStream(name)) { "Missing $name" }
        .bufferedReader().use { it.readText() }

internal val routes: List<Route> = buildList {
    fun redirect(from: String, to: String, vararg headers: Pair<String, String>) {
        add(Route(from, status = 302, headers = listOf("Location" to to, *headers)))
    }
    fun formResult(id: String, value: String, status: Int = 200) {
        add(Route("/$id", "<h1 id='$id'>$value</h1>", status, query = "q=$value"))
        add(Route("/$id", "<h1>Unexpected form data</h1>", 400))
    }

    val catalog = resource("fixtures.json")
    add(Route("/", catalog, type = "application/json"))
    add(Route("/fixtures.json", catalog, type = "application/json"))
    add(Route("/static", "<h1 id='static'>Static fixture</h1>"))
    add(Route("/plain-form", plainForm))
    formResult("plain-result", "Kotlin")
    add(Route("/mobile-form", resource("mobile-form.html")))
    formResult("mobile-result", "mobile-javascript", 418)

    redirect("/start", "/page")
    val page = resource("page.html")
    val navigation = listOf(
        "Set-Cookie" to "first=one; Path=/; HttpOnly",
        "Set-Cookie" to "second=two; Path=/",
        "X-Fixture" to "navigation",
    )
    add(Route("/page", page, 418, headers = navigation))
    add(Route("/csp-page", page, 418, headers = navigation + ("Content-Security-Policy" to "script-src 'self'")))
    add(Route("/main.js", resource("main.js"), type = "text/javascript"))
    add(Route("/support.js", delayScript, type = "text/javascript"))
    add(Route("/message", "async fetch completed", type = "text/plain"))

    redirect("/cookies", "/cookies/result", "Set-Cookie" to "session=fixture; Path=/cookies; HttpOnly")
    add(Route("/cookies/result", "<p id='session'>Cookie received</p>", cookie = "session" to "fixture"))
    add(Route("/cookies/result", "<p>Missing cookie</p>", 403))

    add(Route("/products", resource("products.html")))
    add(Route("/products.json", """["Coffee","Tea","Water"]""", type = "application/json"))

    redirect("/frames", "/frames/missing")
    add(Route("/frames/missing", resource("missing.html"), 404, headers = listOf("X-Document" to "main")))
    add(Route("/frames/child", "<h1>Child page</h1>", headers = listOf("X-Document" to "child")))
}

private const val delayScript = "export const delay = ms => new Promise(resolve => setTimeout(resolve, ms));"
private const val plainForm = """<form action="/plain-result">
    <input name="q"><button type="submit">Search</button>
</form>"""
