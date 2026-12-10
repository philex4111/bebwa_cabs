plugins {
    kotlin("jvm") version "2.1.10"
    id("io.ktor.plugin") version "3.0.3"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.1.10"
    application
}

group = "co.ke.bebwacabs"
version = "0.0.1"

kotlin {
    jvmToolchain(21)

    // Keep the Ktor service under src/backend while preserving this root Gradle build.
    sourceSets {
        named("main") {
            kotlin.srcDir("src/backend/main/kotlin")
        }
        named("test") {
            kotlin.srcDir("src/backend/test/kotlin")
        }
    }
}

sourceSets {
    named("main") {
        resources.srcDir("src/backend/main/resources")
    }
    named("test") {
        resources.srcDir("src/backend/test/resources")
    }
}

application {
    mainClass.set("co.ke.bebwacabs.ApplicationKt")
}

repositories {
    mavenCentral()
}

dependencies {
    // Ktor Server
    implementation("io.ktor:ktor-server-core-jvm:3.0.3")
    implementation("io.ktor:ktor-server-netty-jvm:3.0.3")
    implementation("io.ktor:ktor-server-config-yaml-jvm:3.0.3")
    implementation("io.ktor:ktor-server-content-negotiation-jvm:3.0.3")
    implementation("io.ktor:ktor-server-cors-jvm:3.0.3")
    implementation("io.ktor:ktor-server-auth-jvm:3.0.3")
    implementation("io.ktor:ktor-server-auth-jwt-jvm:3.0.3")
    implementation("io.ktor:ktor-server-status-pages-jvm:3.0.3")
    implementation("io.ktor:ktor-server-call-logging-jvm:3.0.3")
    implementation("io.ktor:ktor-server-swagger-jvm:3.0.3")
    implementation("io.ktor:ktor-server-websockets-jvm:3.0.3")
    implementation("io.ktor:ktor-server-request-validation-jvm:3.0.3")
    implementation("io.ktor:ktor-serialization-kotlinx-json-jvm:3.0.3")

    // Exposed ORM (JDBC)
    implementation("org.jetbrains.exposed:exposed-core:0.59.0")
    implementation("org.jetbrains.exposed:exposed-jdbc:0.59.0")
    implementation("org.jetbrains.exposed:exposed-java-time:0.59.0")

    // Database
    implementation("com.h2database:h2:2.3.232")
    implementation("org.postgresql:postgresql:42.7.5")
    implementation("com.zaxxer:HikariCP:6.2.1")

    // Auth
    implementation("com.auth0:java-jwt:4.4.0")
    implementation("org.mindrot:jbcrypt:0.4")

    // Rate Limiting
    implementation("io.github.flaxoos:ktor-server-rate-limiting:2.3.0")

    // Phone number validation
    implementation("com.googlecode.libphonenumber:libphonenumber:8.13.55")

    // Logging
    implementation("ch.qos.logback:logback-classic:1.5.16")

    // Testing
    testImplementation("io.ktor:ktor-server-test-host-jvm:3.0.3")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit:2.1.10")
}
