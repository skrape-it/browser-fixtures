# Browser fixtures

Compare what browser engines extract from the same local pages. This small
Kotlin HTTP server ships seven deterministic cases with a [JSON contract](src/main/resources/it/skrape/fixtures/fixtures.json).
The pages use local resources only. A case defines the actions, final HTTP
response and exact ordered text values that a client should observe.

## Try it

Run the [versioned executable](https://github.com/skrape-it/browser-fixtures/releases/tag/v0.1.0)
with Java 17 or newer. The first line on stdout gives the origin.

```sh
java -jar browser-fixtures-0.1.0-all.jar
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
docker build -t browser-fixtures:0.1.0 .
docker run --rm --read-only --cap-drop ALL -p 127.0.0.1:8080:8080 browser-fixtures:0.1.0
```

With package access you can use the prebuilt
`ghcr.io/skrape-it/browser-fixtures:0.1.0` for Linux amd64 or arm64.
The container sets `--bind 0.0.0.0` inside its network namespace. The
server has no authentication. Keep the port local to the test environment.

## Embed in a JVM test

Add the small `browser-fixtures-0.1.0.jar` from the release to the test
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
SKRAPE_CHROMIUM=/usr/bin/google-chrome ./gradlew -Pchromium check
java -jar build/libs/browser-fixtures-0.1.0-all.jar --port 0
```

To build the image from the assembled JAR use `docker build -t browser-fixtures .`.
Release builds verify the HTTP and Chromium cases before publishing the artifacts.

## Attribution

The initial browser comparison scenarios come from the MIT-licensed
[skrape.it browser example](https://github.com/skrapeit/skrape.it/blob/05662f73/examples/browser-poc/src/jvmMain/kotlin/it/skrape/browserpoc/Fixtures.kt).
See [LICENSE](LICENSE) and [third-party notices](THIRD-PARTY-NOTICES.txt).
