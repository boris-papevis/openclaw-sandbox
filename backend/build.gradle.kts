plugins {
    kotlin("jvm") version "2.1.21"
    application
}

group = "com.openclawsandbox"
version = "0.1.0"

application {
    mainClass.set("com.openclawsandbox.MainKt")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation("io.ktor:ktor-server-core:3.1.3")
    implementation("io.ktor:ktor-server-netty:3.1.3")
    implementation("io.ktor:ktor-server-websockets:3.1.3")
    implementation("io.ktor:ktor-server-content-negotiation:3.1.3")
    implementation("io.ktor:ktor-serialization-kotlinx-json:3.1.3")
    implementation("org.xerial:sqlite-jdbc:3.49.1.0")
    implementation("ch.qos.logback:logback-classic:1.5.18")

    testImplementation(kotlin("test"))
    testImplementation("io.ktor:ktor-server-test-host:3.1.3")
}

tasks.test {
    useJUnitPlatform()
    // Google Drive/Windows sometimes locks Gradle's binary test-results directory.
    // Keep the transient binary test output out of the synced project tree.
    binaryResultsDirectory.set(file("${System.getProperty("java.io.tmpdir")}/openclaw-sandbox/backend-test-results"))
}
