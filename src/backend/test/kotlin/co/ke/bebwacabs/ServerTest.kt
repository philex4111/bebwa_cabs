package co.ke.bebwacabs

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.testing.*
import co.ke.bebwacabs.models.User
import co.ke.bebwacabs.services.JwtTokenService
import kotlin.test.*

class ServerTest {

    @Test
    fun `test root endpoint`() = withTestJwtSecret {
        testApplication {
            environment { config = testConfig() }
            application { module() }
            val response = client.get("/")
            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals("Bebwa Cabs API - Hello, World!", response.bodyAsText())
        }
    }

    @Test
    fun `test health endpoint`() = withTestJwtSecret {
        testApplication {
            environment { config = testConfig() }
            application { module() }
            val response = client.get("/health")
            assertEquals(HttpStatusCode.OK, response.status)
            val body = response.bodyAsText()
            assertTrue(body.contains("status"))
        }
    }

    @Test
    fun `test cities list endpoint`() = withTestJwtSecret {
        testApplication {
            environment { config = testConfig() }
            application { module() }
            val response = client.get("/api/cities")
            assertEquals(HttpStatusCode.OK, response.status)
        }
    }

    @Test
    fun `M-Pesa payment initiation requires rider authentication`() = withTestJwtSecret {
        testApplication {
            environment { config = testConfig() }
            application { module() }
            val response = client.post("/api/trips/1/payment/mpesa")
            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }
    }

    @Test
    fun `M-Pesa payment status requires rider authentication`() = withTestJwtSecret {
        testApplication {
            environment { config = testConfig() }
            application { module() }
            val response = client.get("/api/trips/1/payment/mpesa")
            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }
    }

    @Test
    fun `M-Pesa payment reconciliation requires rider authentication`() = withTestJwtSecret {
        testApplication {
            environment { config = testConfig() }
            application { module() }
            val response = client.post("/api/trips/1/payment/mpesa/reconcile")
            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }
    }

    @Test
    fun `scheduled bookings require rider authentication`() = withTestJwtSecret {
        testApplication {
            environment { config = testConfig() }
            application { module() }
            val response = client.get("/api/scheduled-trips")
            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }
    }

    @Test
    fun `M-Pesa status lookup only returns attempts owned by the authenticated rider`() = withTestJwtSecret {
        testApplication {
            environment { config = testConfig() }
            application { module() }
            val token = JwtTokenService(TEST_JWT_SECRET, "bebwa-cabs", "bebwa-cabs-api")
                .createAccessToken(User(id = 1, phone = "+254700000000", email = null, fullName = "Test Rider", role = "RIDER"))
                .value
            val response = client.get("/api/trips/1/payment/mpesa") {
                bearerAuth(token)
            }
            assertEquals(HttpStatusCode.NotFound, response.status)
        }
    }

    @Test
    fun `M-Pesa callback acknowledges unknown checkout without settlement`() = withTestJwtSecret {
        testApplication {
            environment { config = testConfig() }
            application { module() }
            val response = client.post("/api/payments/mpesa/callback") {
                contentType(ContentType.Application.Json)
                setBody(
                    """{"Body":{"stkCallback":{"MerchantRequestID":"unknown","CheckoutRequestID":"unknown","ResultCode":0,"ResultDesc":"Success"}}}"""
                )
            }
            assertEquals(HttpStatusCode.OK, response.status)
            assertTrue(response.bodyAsText().contains("Accepted"))
        }
    }

    private fun withTestJwtSecret(block: () -> Unit) {
        val previous = System.getProperty("JWT_SECRET")
        System.setProperty("JWT_SECRET", TEST_JWT_SECRET)
        try {
            block()
        } finally {
            if (previous == null) System.clearProperty("JWT_SECRET")
            else System.setProperty("JWT_SECRET", previous)
        }
    }

    private fun testConfig() = MapApplicationConfig(
        "jwt.issuer" to "bebwa-cabs",
        "jwt.audience" to "bebwa-cabs-api"
    )

    private companion object {
        const val TEST_JWT_SECRET = "test-only-secret-that-is-never-used-in-production-0123456789"
    }
}
