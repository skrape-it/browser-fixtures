package it.skrape.fixtures

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One browser-independent journey and the values observable after its last action. */
@Serializable
public data class FixtureCase(
    public val id: String,
    public val path: String,
    public val status: Int,
    public val selector: String,
    public val expectedTexts: List<String>,
    public val finalPath: String = path,
    public val actions: List<FixtureAction> = emptyList(),
    public val headers: Map<String, String> = emptyMap(),
    public val cookies: Map<String, String> = emptyMap(),
)

/** Actions are data. Each backend supplies its own implementation. */
@Serializable
public sealed interface FixtureAction {
    public val selector: String

    @Serializable
    @SerialName("waitFor")
    public data class WaitFor(override val selector: String) : FixtureAction

    @Serializable
    @SerialName("fill")
    public data class Fill(override val selector: String, public val value: String) : FixtureAction

    @Serializable
    @SerialName("click")
    public data class Click(override val selector: String) : FixtureAction
}

@Serializable
private class Catalog(val schemaVersion: Int, val cases: List<FixtureCase>)

/**
 * Read the bundled catalog or decode a response from GET /fixtures.json.
 * Requires kotlinx-serialization-json. No server starts when reading the catalog.
 */
public fun fixtureCases(json: String = resource("fixtures.json")): List<FixtureCase> {
    val catalog = Json.decodeFromString<Catalog>(json)
    require(catalog.schemaVersion == 1) { "Unsupported fixture schema ${catalog.schemaVersion}" }
    return catalog.cases
}
