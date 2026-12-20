package it.skrape.fixtures

import java.io.File
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.HexFormat
import java.util.zip.ZipFile

/**
 * Read the pinned TodoMVC distribution directly from a local ZIP. Validates the
 * archive before use, never extracts files and never downloads missing assets.
 */
public class TodoMvc(archive: File) : AutoCloseable {
    private val zip: ZipFile

    init {
        require(archive.length() in 1..32_000_000) { "Missing or oversized TodoMVC archive: $archive" }
        val digest = MessageDigest.getInstance("SHA-256")
        DigestInputStream(archive.inputStream(), digest).use { it.transferTo(OutputStream.nullOutputStream()) }
        require(HexFormat.of().formatHex(digest.digest()) == SHA256) { "Expected TodoMVC $REVISION" }
        zip = ZipFile(archive)
    }

    /** Resolve an origin-relative URL under /examples/, or return null on a miss. */
    public fun read(path: String): ByteArray? {
        val name = path.substringBefore('#').substringBefore('?')
        if (!name.startsWith("/examples/")) return null
        val file = if (name.endsWith('/')) name + "index.html" else name
        val entry = zip.getEntry("todomvc-$REVISION$file") ?: return null
        return zip.getInputStream(entry).use { it.readBytes() }
    }

    override fun close(): Unit = zip.close()

    public companion object {
        public const val REVISION: String = "ff43b02e59dfa604386bb382034b2cd07c2bcd8a"
        private const val SHA256 = "84191ea0f12d060ee7d95414a06e3b4e54c28854cf9c9c3799b0c854593a9de8"

        private val names = listOf(
            "backbone", "emberjs", "javascript-es5", "javascript-es6", "jquery", "preact", "react", "react-redux",
            "angular", "lit", "svelte", "vue", "web-components",
        )

        /** App names and paths in comparison order. */
        public val apps: Map<String, String> = buildMap {
            names.associateWithTo(this) { app ->
                when (app) {
                    "angular" -> "/examples/angular/dist/browser/"
                    "emberjs" -> "/examples/emberjs/todomvc/dist/"
                    else -> "/examples/$app/dist/"
                }
            }
        }
    }
}
