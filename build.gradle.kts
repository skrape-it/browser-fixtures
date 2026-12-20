import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.5.0"
    kotlin("plugin.serialization") version "2.5.0"
}

group = "it.skrape"
version = "0.2.0"

repositories { mavenCentral() }

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("io.strikt:strikt-core:0.35.1")
    // Optional integrations. Neither dependency travels with the plain HTTP server.
    val wiremock = "org.wiremock:wiremock-standalone:3.13.2"
    val json = "org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0"
    compileOnly(wiremock)
    compileOnly(json)
    testImplementation(wiremock)
    testImplementation(json)
}

kotlin {
    explicitApi()
    jvmToolchain(25)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xjdk-release=17")
    }
}

tasks.compileJava { options.release.set(17) }
tasks.compileTestJava { options.release.set(17) }
tasks.test {
    useJUnitPlatform()
    providers.gradleProperty("todoArchive").orNull?.let { archive ->
        inputs.file(archive)
        systemProperty("todo.archive", file(archive).absolutePath)
    }
}

tasks.withType<Jar>().configureEach {
    from("LICENSE") { into("META-INF/browser-fixtures") }
}

val standalone = tasks.register<Jar>("standalone") {
    archiveClassifier.set("all")
    manifest.attributes("Main-Class" to "it.skrape.fixtures.MainKt")
    from(sourceSets.main.map { it.output })
    from(configurations.runtimeClasspath.map { classpath ->
        zipTree(classpath.single { it.name.startsWith("kotlin-stdlib-") })
    }) {
        exclude("META-INF/MANIFEST.MF", "META-INF/versions/*/module-info.class")
    }
    from(listOf("LICENSE-APACHE-2.0", "THIRD-PARTY-NOTICES.txt")) { into("META-INF/browser-fixtures") }
}

tasks.assemble { dependsOn(standalone) }

if (providers.gradleProperty("chromium").isPresent) {
    kotlin.sourceSets.test { kotlin.srcDir("src/chromium/kotlin") }
    dependencies { testImplementation("com.microsoft.playwright:playwright:1.65.2") }
}
