package co.ke.bebwacabs

import co.ke.bebwacabs.plugins.configureAuth
import co.ke.bebwacabs.plugins.configureDatabase
import co.ke.bebwacabs.plugins.configureHTTP
import co.ke.bebwacabs.plugins.configureRouting
import co.ke.bebwacabs.plugins.configureSerialization
import co.ke.bebwacabs.plugins.configureStatusPages
import io.ktor.server.application.*
import io.ktor.server.netty.EngineMain
import io.ktor.server.websocket.WebSockets
import java.io.File

fun main(args: Array<String>) {
    loadLocalEnvironment()
    EngineMain.main(args)
}

/**
 * Makes values in a local .env file available to Ktor's HOCON/YAML configuration
 * when the app is launched directly from IntelliJ or with Gradle.
 *
 * Actual environment variables always take precedence, which keeps deployment
 * configuration unchanged.
 */
private fun loadLocalEnvironment() {
    val envFile = File(".env")
    if (!envFile.isFile) return

    envFile.forEachLine { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith('#')) return@forEachLine

        val separator = line.indexOf('=')
        if (separator <= 0) return@forEachLine

        val key = line.substring(0, separator).trim()
        if (!key.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) return@forEachLine

        val value = line.substring(separator + 1).trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")
        if (System.getenv(key) == null && System.getProperty(key) == null) {
            System.setProperty(key, value)
        }
    }
}

fun Application.module() {
    configureSerialization()
    configureHTTP()
    configureStatusPages()
    configureDatabase()
    configureAuth()
    install(WebSockets) {
        maxFrameSize = 4_096
    }
    configureRouting()
}
