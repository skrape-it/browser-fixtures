# Browser fixtures

Compare what browser engines extract from the same local pages. This small
Kotlin HTTP server ships eight deterministic cases with a [JSON contract](src/main/resources/it/skrape/fixtures/fixtures.json).
The pages use local resources only. A case defines the actions, final HTTP
response and exact ordered text values that a client should observe.

## Try it

Run the [versioned executable](https://github.com/skrape-it/browser-fixtures/releases/tag/v0.2.0)
with Java 17 or newer. The first line on stdout gives the origin.

```sh
java -jar browser-fixtures-0.2.0-all.jar
```

Open [the catalog](http://127.0.0.1:8080/fixtures.json) or try
[the delayed product list](http://127.0.0.1:8080/products). The HTML source
contains a stale item. After fetching JSON the script replaces it with
Coffee, Tea and Water. A client reading too early fails this case.

Pass `--port 0` for an unused port. The default listener accepts local
connections only.

## Run in Docker

From a checkout of this release, build the same executable JAR and image
locally. This works without access to the organization's private package
registry. Bind the container port to loopback on the host.

```sh
./gradlew standalone
docker build -t browser-fixtures:0.2.0 .
docker run --rm --read-only --cap-drop ALL -p 127.0.0.1:8080:8080 browser-fixtures:0.2.0
```

With package access you can use the prebuilt
`ghcr.io/skrape-it/browser-fixtures:0.2.0` for Linux amd64 or arm64.
The container sets `--bind 0.0.0.0` inside its network namespace. The
server has no authentication. Keep the port local to the test environment.

## Embed in a JVM test

Add the small `browser-fixtures-0.2.0.jar` from the release to the test
classpath with the Kotlin standard library. The JDK supplies `jdk.httpserver`.
Each instance owns one port and releases it on close.

```kotlin
import it.skrape.fixtures.Fixtures
import java.net.URI

fun main() {
    Fixtures().use { site ->
        val url = URI.create("${site.baseUrl}/static").toURL()
        check("Static fixture" in url.readText())
    }
}
```

Use the thin JAR for embedding. The `-all.jar` also contains the Kotlin
standard library. Releases include `SHA256SUMS` for both artifacts.

## Override responses with WireMock

For dynamic responses add `org.wiremock:wiremock-standalone` to the test
classpath alongside the thin JAR. This project tests with 3.13.2. The
example changes the product feed while the page, timer and Fetch logic
stay the same.

```kotlin
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import it.skrape.fixtures.withWireMockFixtures
import java.net.URI

fun main() = withWireMockFixtures {
    val items = """["Matcha","Oolong"]"""
    stubFor(get("/products.json").willReturn(okJson(items)))
    val result = URI.create(baseUrl() + "/products.json").toURL().readText()
    check(result == items)
    verify(1, getRequestedFor(urlEqualTo("/products.json")))
}
```

Each block owns a fresh loopback server and request journal. Open
`/products` in your browser test to exercise the page itself. See the
[Chromium test](src/chromium/kotlin/it/skrape/fixtures/ChromiumTest.kt).
Use `server.installBrowserFixtures()` on an existing WireMock server.
Default user stubs take precedence over catalog mappings at priorities
10 and 20. Remove an override with `removeStub(mapping)` or reinstall
the catalog after a full reset. WireMock owns unmatched requests and
its admin API. Use it only with trusted test pages.

The regular CLI and container serve fixed responses. They expose no
admin endpoint and need no WireMock on their runtime classpath.

## Share cases and TodoMVC inputs

Add `org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0` to the test
classpath for `fixtureCases()`. It reads the bundled manifest without
starting a server. Pass the JSON from another server to `fixtureCases(json)`
to decode the same schema. The sealed actions describe what to do. Each
adapter implements the actual browser operations and assertions.

For TodoMVC, supply the [pinned upstream ZIP](https://codeload.github.com/tastejs/todomvc/zip/ff43b02e59dfa604386bb382034b2cd07c2bcd8a).
The 13 app distributions stay upstream. The reader verifies SHA-256
and inflates only the entries requested. It needs only the thin JAR
and the Kotlin standard library.

```kotlin
import it.skrape.fixtures.Fixtures
import it.skrape.fixtures.TodoMvc
import java.io.File

fun main() = TodoMvc(File("todo.zip")).use { archive ->
    Fixtures(archive).use { site ->
        for ((name, path) in TodoMvc.apps) {
            checkNotNull(archive.read(path))
            println("$name ${site.baseUrl}$path")
        }
    }
}
```

Use `archive.read(path)` directly for an in-process renderer. Run HTTP
clients inside the `Fixtures(archive).use` block.

## Contract v1

Read `GET /fixtures.json`. Check `schemaVersion` and use a fresh browser
context per entry of `cases`. Concatenate the local origin and `path`, then
follow redirects and process the optional `actions` in order.

| Action | Required behaviour |
| --- | --- |
| `waitFor` | Wait for a node matching `selector` to be attached, even if it is invisible. |
| `fill` | Replace the matching field content with `value`. |
| `click` | Click the matched element and wait for any resulting navigation. |

Check the final URL against `finalPath` including the query, or `path`
if absent. Compare `status` with the final document response. When present,
verify the specified response `headers` and stored `cookies`, including
HTTP-only cookies. Compare the ordered list of `textContent` strings for
the top-level `selector` against `expectedTexts` with exact equality.
The [Chromium test](src/chromium/kotlin/it/skrape/fixtures/ChromiumTest.kt)
implements this procedure.

| Case | What it checks |
| --- | --- |
| `static` | HTML with no JavaScript |
| `delayed-products` | Timer, Fetch, list replacement and DOM order |
| `plain-form` | GET form submission and final query |
| `mobile-form` | Delayed marker followed by a GET form and a 418 response |
| `redirect-module-fetch` | Redirect, custom header, cookies, module imports, top-level await and Fetch |
| `csp-submit` | External scripts under a same-origin policy and a JavaScript-handled submit |
| `cookie-redirect` | Carry an HTTP-only cookie to the redirected endpoint |
| `redirect-frame` | Preserve a redirected main document's 404 and header while a child frame succeeds |

Responses with status 418 are intentional. The cookie challenge returns
403 if the cookie is missing, and form destinations reject incorrect
queries with 400. Each fixture is stateless on the server. No database,
external assets or recorded website contents are required.

## Build and verify

Use JDK 25 for the build. The generated JARs target Java 17.
The default check uses loopback HTTP. The optional Chromium check uses
Playwright for Java. Set `SKRAPE_CHROMIUM` to an installed executable
to skip browser downloads.

```sh
./gradlew check assemble
./gradlew -PtodoArchive=todo.zip check
SKRAPE_CHROMIUM=/usr/bin/google-chrome ./gradlew -Pchromium check
java -jar build/libs/browser-fixtures-0.2.0-all.jar --port 0
```

To build the image from the assembled JAR use `docker build -t browser-fixtures .`.
Release builds verify both HTTP adapters in Chromium and check the archive before publishing the artifacts.

## Attribution

The initial browser comparison scenarios come from the MIT-licensed
[skrape.it browser example](https://github.com/skrapeit/skrape.it/blob/05662f73/examples/browser-poc/src/jvmMain/kotlin/it/skrape/browserpoc/Fixtures.kt).
See [LICENSE](LICENSE) and [third-party notices](THIRD-PARTY-NOTICES.txt).
