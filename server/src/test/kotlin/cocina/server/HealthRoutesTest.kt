package cocina.server

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HealthRoutesTest {
    private val web = "http://localhost:5173"

    @Test
    fun healthDevuelveOk() = testApplication {
        application { modulo(web, authDePrueba()) { } }
        val respuesta = client.get("/api/health")
        assertEquals(HttpStatusCode.OK, respuesta.status)
        assertEquals("""{"status":"ok"}""", respuesta.bodyAsText())
    }

    @Test
    fun healthDbDevuelveUpSiLaBaseDeDatosResponde() = testApplication {
        application { modulo(web, authDePrueba()) { } }
        val respuesta = client.get("/api/health/db")
        assertEquals(HttpStatusCode.OK, respuesta.status)
        assertEquals("""{"status":"ok","db":"up"}""", respuesta.bodyAsText())
    }

    @Test
    fun healthDbDevuelve503SiLaBaseDeDatosNoResponde() = testApplication {
        application { modulo(web, authDePrueba()) { error("sin conexión") } }
        val respuesta = client.get("/api/health/db")
        assertEquals(HttpStatusCode.ServiceUnavailable, respuesta.status)
        assertTrue(""""db":"down"""" in respuesta.bodyAsText())
    }

    @Test
    fun corsPermiteLaWeb() = testApplication {
        application { modulo(web, authDePrueba()) { } }
        val respuesta = client.get("/api/health") { header(HttpHeaders.Origin, web) }
        assertEquals(web, respuesta.headers[HttpHeaders.AccessControlAllowOrigin])
    }

    @Test
    fun corsRechazaOtrosOrigenes() = testApplication {
        application { modulo(web, authDePrueba()) { } }
        val respuesta = client.get("/api/health") { header(HttpHeaders.Origin, "http://malo.example") }
        assertNull(respuesta.headers[HttpHeaders.AccessControlAllowOrigin])
    }
}
