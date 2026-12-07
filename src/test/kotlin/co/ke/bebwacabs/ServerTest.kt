package co.ke.bebwacabs

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlin.test.*

class ServerTest {

    @Test
    fun `test root endpoint`() = testApplication {
        application {
            module()
        }
        val response = client.get("/")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("Bebwa Cabs API - Hello, World!", response.bodyAsText())
    }

    @Test
    fun `test health endpoint`() = testApplication {
        application {
            module()
        }
        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("status"))
    }

    @Test
    fun `test cities list endpoint`() = testApplication {
        application {
            module()
        }
        val response = client.get("/api/cities")
        assertEquals(HttpStatusCode.OK, response.status)
    }
}
