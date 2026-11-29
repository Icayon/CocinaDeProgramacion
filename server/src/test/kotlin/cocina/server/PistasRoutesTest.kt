package cocina.server

import cocina.server.plugins.jsonApi
import cocina.server.routes.RespuestaLogin
import cocina.server.routes.RespuestaPista
import cocina.server.tutor.OrigenPista
import cocina.server.tutor.Predefinidas
import cocina.shared.MUNDO_TORTILLA
import cocina.shared.TipoError
import cocina.shared.jsonCocina
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PistasRoutesTest {
    private val nivel = catalogoDePrueba().buscar(PATATA)!!
    private val programaQueFalla = PROGRAMA_CORTA_EN_LA_MANO
    private val solucion = jsonCocina.encodeToString(nivel.solucion)

    private class Entorno {
        val usuarios = repositorioConUsuariosDePrueba()
        val gemini = GeminiFalso()
        val tutor = RepositorioTutorEnMemoria()
        val intentos = RepositorioIntentosEnMemoria()
        fun idDe(usuario: String) = usuarios.buscarPorNombreUsuario(usuario)!!.id
    }

    private fun conServidor(entorno: Entorno = Entorno(), prueba: suspend ApplicationTestBuilder.() -> Unit) =
        testApplication {
            application {
                moduloDePrueba(
                    auth = authDePrueba(entorno.usuarios),
                    intentos = entorno.intentos,
                    tutor = tutorDePrueba(entorno.gemini, entorno.tutor),
                )
            }
            prueba()
        }

    private suspend fun HttpClient.tokenDe(usuario: String): String {
        val contrasena = if (usuario == "profe") "Cocina-Profe-2026" else "Cocina-Alumno-2026"
        val respuesta = post("/api/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"usuario":"$usuario","contrasena":"$contrasena"}""")
        }
        return jsonApi.decodeFromString<RespuestaLogin>(respuesta.bodyAsText()).token
    }

    private suspend fun HttpClient.postConToken(ruta: String, token: String, cuerpo: String): HttpResponse =
        post(ruta) {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(cuerpo)
        }

    private suspend fun HttpClient.fallar(token: String, veces: Int) = repeat(veces) {
        postConToken("/api/intentos", token, """{"recetaId":"$PATATA","programa":$programaQueFalla}""")
    }

    private suspend fun HttpClient.pedirPista(token: String, recetaId: String = PATATA) =
        postConToken("/api/pistas", token, """{"recetaId":"$recetaId"}""")

    private suspend fun HttpResponse.comoPista() = jsonApi.decodeFromString<RespuestaPista>(bodyAsText())

    @Test
    fun conUnFalloDaUnaPistaDeNivel1YLaGuarda() {
        val entorno = Entorno()
        conServidor(entorno) {
            val token = client.tokenDe("ana")
            client.fallar(token, 1)
            val respuesta = client.pedirPista(token)
            assertEquals(HttpStatusCode.OK, respuesta.status)
            val pista = respuesta.comoPista()
            assertEquals(1, pista.nivel)
            assertEquals(OrigenPista.GEMINI, pista.origen)
            assertEquals("secuencia", pista.concepto)
            assertTrue(""""origen":"gemini"""" in respuesta.bodyAsText())

            val guardada = entorno.tutor.pistas.single()
            assertEquals(entorno.idDe("ana"), guardada.alumnoId)
            assertEquals(PATATA, guardada.recetaId)
            assertEquals(entorno.intentos.intentos.single().id, guardada.intentoId)
            assertEquals(pista.pista, guardada.texto)
            assertEquals(OrigenPista.GEMINI, guardada.origen)
        }
    }

    @Test
    fun elNivelSubeA2Y3ConLosFallos() = conServidor {
        val token = client.tokenDe("ana")
        client.fallar(token, 3)
        assertEquals(2, client.pedirPista(token).comoPista().nivel)
        client.fallar(token, 2)
        assertEquals(3, client.pedirPista(token).comoPista().nivel)
    }

    @Test
    fun usaElUltimoIntentoFallidoAunqueDespuesHayaAcertado() {
        val entorno = Entorno()
        conServidor(entorno) {
            val token = client.tokenDe("ana")
            client.fallar(token, 1)
            client.postConToken("/api/intentos", token, """{"recetaId":"$PATATA","programa":$solucion}""")
            assertEquals(HttpStatusCode.OK, client.pedirPista(token).status)
            assertTrue("ERROR (precondicion_no_cumplida)" in entorno.gemini.prompts.single())
            assertEquals(entorno.intentos.intentos.first().id, entorno.tutor.pistas.single().intentoId)
        }
    }

    @Test
    fun lasInstruccionesDelProfesorLleganAGemini() {
        val entorno = Entorno()
        entorno.tutor.instrucciones[entorno.idDe("ana")] = "Ana va muy rápido: pídele que lea el error en voz alta."
        conServidor(entorno) {
            val token = client.tokenDe("ana")
            client.fallar(token, 1)
            client.pedirPista(token)
            assertTrue("Ana va muy rápido: pídele que lea el error en voz alta." in entorno.gemini.prompts.single())
        }
    }

    @Test
    fun unaPistaConLaSolucionSeDescartaYSeGuardaLaPredefinida() {
        val entorno = Entorno()
        entorno.gemini.respuesta = {
            """{"pista":"Deja la patata en la encimera, coge el cuchillo y corta.","concepto":"secuencia"}"""
        }
        conServidor(entorno) {
            val token = client.tokenDe("ana")
            client.fallar(token, 1)
            val pista = client.pedirPista(token).comoPista()
            assertEquals(OrigenPista.PREDEFINIDA, pista.origen)
            assertEquals(Predefinidas.para(TipoError.PRECONDICION_NO_CUMPLIDA, 1, 3, MUNDO_TORTILLA, "4"), pista.pista)
            assertEquals(OrigenPista.PREDEFINIDA, entorno.tutor.pistas.single().origen)
        }
    }

    @Test
    fun siGeminiFallaLaDemoSigue() {
        val entorno = Entorno()
        entorno.gemini.respuesta = { throw RuntimeException("Gemini no responde") }
        conServidor(entorno) {
            val token = client.tokenDe("ana")
            client.fallar(token, 1)
            val respuesta = client.pedirPista(token)
            assertEquals(HttpStatusCode.OK, respuesta.status)
            assertEquals(OrigenPista.PREDEFINIDA, respuesta.comoPista().origen)
        }
    }

    @Test
    fun sinIntentosFallidosDa409() = conServidor {
        val token = client.tokenDe("ana")
        client.postConToken("/api/intentos", token, """{"recetaId":"$PATATA","programa":$solucion}""")
        val respuesta = client.pedirPista(token)
        assertEquals(HttpStatusCode.Conflict, respuesta.status)
        assertTrue("ningún intento fallido" in respuesta.bodyAsText())
    }

    @Test
    fun losFallosDeOtroAlumnoNoCuentan() = conServidor {
        client.fallar(client.tokenDe("luis"), 5)
        assertEquals(HttpStatusCode.Conflict, client.pedirPista(client.tokenDe("ana")).status)
    }

    @Test
    fun elProfesorNoPidePistas() = conServidor {
        assertEquals(HttpStatusCode.Unauthorized, client.post("/api/pistas").status)
        val respuesta = client.pedirPista(client.tokenDe("profe"))
        assertEquals(HttpStatusCode.Forbidden, respuesta.status)
        assertEquals("""{"error":"Solo para el rol alumno"}""", respuesta.bodyAsText())
    }

    @Test
    fun recetaQueNoExiste404YPeticionMal400() = conServidor {
        val token = client.tokenDe("ana")
        assertEquals(HttpStatusCode.NotFound, client.pedirPista(token, recetaId = "no_existe").status)
        assertEquals(HttpStatusCode.BadRequest, client.postConToken("/api/pistas", token, "{}").status)
        assertEquals(HttpStatusCode.BadRequest, client.postConToken("/api/pistas", token, "no es json").status)
    }
}
