package it.skrape.fixtures

import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import com.microsoft.playwright.Browser
import com.microsoft.playwright.BrowserType
import com.microsoft.playwright.Locator
import com.microsoft.playwright.Playwright
import com.microsoft.playwright.Response
import com.microsoft.playwright.options.WaitForSelectorState
import java.nio.file.Path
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
                Fixtures().use { browser.verifyCatalog(it.baseUrl) }
                withWireMockFixtures {
                    browser.verifyCatalog(baseUrl())
                    resetRequests()
                    stubFor(get("/products.json").willReturn(okJson("""["Matcha","Oolong"]""")))
                    val products = fixtureCases().single { it.id == "delayed-products" }
                    browser.verify(baseUrl(), products.copy(expectedTexts = listOf("Matcha", "Oolong")))
                    verify(1, getRequestedFor(urlEqualTo("/products.json")))
                }
            }
        }
    }

    private fun Browser.verifyCatalog(origin: String) {
        val cases = fixtureCases(origin.request("/fixtures.json").body())
        expectThat(cases).isEqualTo(fixtureCases())
        for (case in cases) verify(origin, case)
    }

    private fun Browser.verify(origin: String, case: FixtureCase) = newContext().use { context ->
        val page = context.newPage()
        page.setDefaultTimeout(5_000.0)
        var navigation: Response? = null
        page.onResponse { response ->
            if (response.request().isNavigationRequest && response.frame() == page.mainFrame()) navigation = response
        }
        page.navigate(origin + case.path)
        for (action in case.actions) {
            val target = page.locator(action.selector)
            when (action) {
                is FixtureAction.WaitFor ->
                    target.waitFor(Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED))
                is FixtureAction.Fill -> target.fill(action.value)
                is FixtureAction.Click -> target.click()
            }
        }

        val id = case.id
        val response = checkNotNull(navigation) { "Missing response for $id" }
        expectThat(page.url()).describedAs("URL for $id").isEqualTo(origin + case.finalPath)
        expectThat(response.status()).describedAs("HTTP status for $id").isEqualTo(case.status)
        for ((key, value) in case.headers) {
            expectThat(response.headerValue(key)).describedAs("$key header for $id")
                .isEqualTo(value)
        }
        val cookies = context.cookies().associate { it.name to it.value }
        for ((key, value) in case.cookies) {
            expectThat(cookies[key]).describedAs("$key cookie for $id").isEqualTo(value)
        }
        expectThat(page.locator(case.selector).allTextContents()).describedAs("Texts for $id")
            .isEqualTo(case.expectedTexts)
    }
}
