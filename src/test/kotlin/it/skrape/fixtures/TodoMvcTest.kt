package it.skrape.fixtures

import java.io.File
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import org.junit.jupiter.api.io.TempDir
import strikt.api.expectThat
import strikt.assertions.contains
import strikt.assertions.isEqualTo
import strikt.assertions.isNull

internal class TodoMvcTest {
    @Test
    fun rejectsAnUnexpectedArchiveBeforeOpeningIt(@TempDir dir: File) {
        val file = dir.resolve("examples.zip").apply { writeText("not the pinned distribution") }
        assertThrows<IllegalArgumentException> { TodoMvc(file) }
    }

    @Test
    @EnabledIfSystemProperty(named = "todo.archive", matches = ".+")
    fun exposesTheSameThirteenEntryPagesOverHttpAndInProcess() {
        TodoMvc(File(System.getProperty("todo.archive"))).use { archive ->
            expectThat(TodoMvc.apps.size).isEqualTo(13)
            expectThat(archive.read("/README.md")).isNull()
            expectThat(archive.read("/examples/missing.js")).isNull()
            Fixtures(archive).use { site ->
                for (path in TodoMvc.apps.values) {
                    val html = checkNotNull(archive.read(path + "index.html")).decodeToString()
                    val response = site.baseUrl.request("$path?v=1")
                    expectThat(response.statusCode()).isEqualTo(200)
                    expectThat(response.headers().firstValue("Content-Type").get()).contains("text/html")
                    expectThat(response.body()).isEqualTo(html)
                }
                expectThat(site.baseUrl.request("/examples/missing.js").statusCode()).isEqualTo(404)
            }
        }
    }
}
