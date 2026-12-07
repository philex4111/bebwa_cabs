package co.ke.bebwacabs

import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.*

class ServerTest {

    @Test
    fun `test root endpoint`() = testApplication {
        // loads default configuration from application.yaml
        environment.config.property("ktor.deployment.port").getInt()
        configure()
        // verify server root returns 200
        assertEquals(HttpStatusCode.OK, client.get("/").status)
    }

    @Test
    fun `test health endpoint`() = testApplication {
        configure()
        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("status"))
    }

    @Test
    fun `test cities list endpoint`() = testApplication {
        configure()
        val response = client.get("/api/cities")
        assertEquals(HttpStatusCode.OK, response.status)
    }
}