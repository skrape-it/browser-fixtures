package it.skrape.fixtures

import com.microsoft.playwright.Browser
import com.microsoft.playwright.BrowserType
import com.microsoft.playwright.Locator
import com.microsoft.playwright.Playwright
import com.microsoft.playwright.Response
import com.microsoft.playwright.options.WaitForSelectorState
import java.nio.file.Path
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import strikt.api.expectThat
import strikt.assertions.isEqualTo

internal class ChromiumTest {
    @Test
    fun verifyManifestAgainstChromium() {
        val driver = Playwright.CreateOptions()
        val options = BrowserType.LaunchOptions().setChromiumSandbox(true)
        System.getenv("SKRAPE_CHROMIUM")?.let {
            driver.setEnv(mapOf("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD" to "1"))
            options.setExecutablePath(Path.of(it))
        }

        Playwright.create(driver).use { playwright ->
            playwright.chromium().launch(options).use { browser ->
                Fixtures().use { fixtures ->
                    for (case in fixtures.cases()) browser.verify(fixtures.baseUrl, case)
                }
            }
        }
    }

    private fun Browser.verify(origin: String, case: JsonObject) = newContext().use { context ->
        val page = context.newPage()
        page.setDefaultTimeout(5_000.0)
        var navigation: Response? = null
        page.onResponse { if (it.request().isNavigationRequest) navigation = it }
        page.navigate(origin + case.string("path"))
        for (entry in case["actions"]?.jsonArray.orEmpty()) {
            val action = entry.jsonObject
            val target = page.locator(action.string("selector"))
            when (action.string("type")) {
                "waitFor" -> target.waitFor(Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED))
                "fill" -> target.fill(action.string("value"))
                "click" -> target.click()
                else -> error("Unknown action $action")
            }
        }

        val id = case.string("id")
        val response = checkNotNull(navigation) { "Missing response for $id" }
        val destination = case["finalPath"]?.jsonPrimitive?.content ?: case.string("path")
        expectThat(page.url()).describedAs("URL for $id").isEqualTo(origin + destination)
        expectThat(response.status()).describedAs("HTTP status for $id").isEqualTo(case.string("status").toInt())
        for ((key, value) in case["headers"]?.jsonObject.orEmpty()) {
            expectThat(response.headerValue(key)).describedAs("$key header for $id")
                .isEqualTo(value.jsonPrimitive.content)
        }
        val cookies = context.cookies().associate { it.name to it.value }
        for ((key, value) in case["cookies"]?.jsonObject.orEmpty()) {
            expectThat(cookies[key]).describedAs("$key cookie for $id").isEqualTo(value.jsonPrimitive.content)
        }
        expectThat(page.locator(case.string("selector")).allTextContents()).describedAs("Texts for $id")
            .isEqualTo(case.getValue("expectedTexts").jsonArray.map { it.jsonPrimitive.content })
    }
}
