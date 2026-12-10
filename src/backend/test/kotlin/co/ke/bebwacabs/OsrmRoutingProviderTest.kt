package co.ke.bebwacabs

import co.ke.bebwacabs.services.GeoCoordinate
import co.ke.bebwacabs.services.OsrmRoutingProvider
import co.ke.bebwacabs.services.RouteEstimate
import java.net.InetSocketAddress
import java.net.URI
import com.sun.net.httpserver.HttpServer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking

class OsrmRoutingProviderTest {
    @Test
    fun `OSRM route response becomes a road distance and duration`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var requestedPath = ""
        server.createContext("/route/v1/driving/") { exchange ->
            requestedPath = exchange.requestURI.toString()
            val body = """{"code":"Ok","routes":[{"distance":1245.6,"duration":300.4}]}"""
            val bytes = body.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val provider = OsrmRoutingProvider(
                URI("http://127.0.0.1:${server.address.port}"),
                allowInsecureLoopback = true
            )
            val result = provider.estimateRoute(
                GeoCoordinate(-1.286389, 36.817223),
                GeoCoordinate(-1.300000, 36.830000)
            )

            assertEquals(RouteEstimate(distanceMeters = 1_246, durationSeconds = 300), result)
            assertEquals(
                "/route/v1/driving/36.817223,-1.286389;36.83,-1.3?overview=false&steps=false",
                requestedPath
            )
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `non HTTPS OSRM endpoint is rejected outside development`() {
        assertFailsWith<IllegalArgumentException> {
            OsrmRoutingProvider(URI("http://router.example.test"))
        }
    }
}
