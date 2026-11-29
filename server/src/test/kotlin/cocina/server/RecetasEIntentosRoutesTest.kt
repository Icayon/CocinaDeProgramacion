package cocina.server

import cocina.server.intentos.NuevoIntento
import cocina.server.intentos.RepositorioIntentos
import cocina.server.plugins.jsonApi
import cocina.server.routes.RespuestaIntento
import cocina.server.routes.RespuestaLogin
import cocina.shared.Programa
import cocina.shared.TipoError
import cocina.shared.TrazaTortilla
import cocina.shared.jsonCocina
import io.ktor.client.HttpClient
import io.ktor.client.request.get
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
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecetasEIntentosRoutesTest {
    private val nivel = catalogoDePrueba().buscar(PATATA)!!
    private val programaQueFalla = PROGRAMA_CORTA_EN_LA_MANO
    private val solucion = jsonCocina.encodeToString(nivel.solucion)

    private fun conServidor(
        intentos: RepositorioIntentos = RepositorioIntentosEnMemoria(),
        prueba: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        application { moduloDePrueba(intentos = intentos) }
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

    private suspend fun HttpClient.getConToken(ruta: String, token: String) =
        get(ruta) { header(HttpHeaders.Authorization, "Bearer $token") }

    private suspend fun HttpClient.enviarIntento(token: String, cuerpo: String): HttpResponse =
        post("/api/intentos") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(cuerpo)
        }

    private fun intento(programa: String, recetaId: String = PATATA) =
        """{"recetaId":"$recetaId","programa":$programa}"""

    private suspend fun HttpResponse.comoIntento() = jsonApi.decodeFromString<RespuestaIntento>(bodyAsText())

    /** La traza de una misión de la tortilla, ya leída. */
    private val RespuestaIntento.trazaTortilla: TrazaTortilla get() = jsonCocina.decodeFromJsonElement(traza)

    // ── Tortilla ─────────────────────────────────────────────────────────

    @Test
    fun unIntentoDeLaTortillaGuardaElBloqueYElConceptoDelFallo() {
        val repositorio = RepositorioIntentosEnMemoria()
        conServidor(repositorio) {
            val respuesta = client.enviarIntento(
                client.tokenDe("ana"), intento(PROGRAMA_CORTA_SIN_CUCHILLO),
            ).comoIntento()
            assertFalse(respuesta.exito)
            val traza = respuesta.traza.jsonObject
            assertTrue("cocinero" in traza["mundoFinal"]!!.jsonObject) // traza del mundo tortilla
            assertEquals("objeto_no_disponible", traza["error"]!!.jsonObject["tipo"]!!.jsonPrimitive.content)
            val fallo = assertNotNull(repositorio.intentos.single().fallo)
            assertEquals(TipoError.OBJETO_NO_DISPONIBLE, fallo.tipo)
            assertEquals("5", fallo.bloque) // corta sin el cuchillo
            assertEquals("secuencia", fallo.concepto)
        }
    }

    @Test
    fun elLimiteDe200BloquesCuentaLosDeDentro() = conServidor {
        // 2 bloques de primer nivel, pero 201 en total
        val dentro = List(199) { """{"nombre":"esperar","segundos":1}""" }.joinToString(",")
        val programa = """{"instrucciones":[{"nombre":"repetir","veces":1,"cuerpo":[$dentro]},{"nombre":"esperar"}]}"""
        val respuesta = client.enviarIntento(client.tokenDe("ana"), intento(programa))
        assertEquals(HttpStatusCode.BadRequest, respuesta.status)
    }

    // ── Recetas ──────────────────────────────────────────────────────────

    @Test
    fun listaLasRecetasConIdTituloYConceptos() = conServidor {
        val respuesta = client.getConToken("/api/recetas", client.tokenDe("ana"))
        assertEquals(HttpStatusCode.OK, respuesta.status)
        val lista = jsonApi.parseToJsonElement(respuesta.bodyAsText()).jsonArray
        val receta = lista.single { it.jsonObject["id"]!!.jsonPrimitive.content == PATATA }.jsonObject
        assertEquals(setOf("id", "titulo", "conceptos", "mundo"), receta.keys)
        assertEquals("Cortar una patata", receta["titulo"]!!.jsonPrimitive.content)
        assertEquals(listOf("secuencia"), receta["conceptos"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun elProfesorTambienVeLasRecetas() = conServidor {
        assertEquals(HttpStatusCode.OK, client.getConToken("/api/recetas", client.tokenDe("profe")).status)
    }

    @Test
    fun lasRecetasNecesitanToken() = conServidor {
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/recetas").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/recetas/$PATATA").status)
    }

    @Test
    fun unaRecetaTraeRecetaYProgramaInicialPeroNuncaLaSolucion() = conServidor {
        val respuesta = client.getConToken("/api/recetas/$PATATA", client.tokenDe("ana"))
        assertEquals(HttpStatusCode.OK, respuesta.status)
        val texto = respuesta.bodyAsText()
        val cuerpo = jsonApi.parseToJsonElement(texto).jsonObject
        assertEquals(setOf("receta", "programaInicial"), cuerpo.keys)
        assertFalse("solucion" in texto)

        // La receta va tal cual (con conceptos), lista para ejecutarJson.
        val receta = cuerpo["receta"]!!.jsonObject
        assertEquals(PATATA, receta["id"]!!.jsonPrimitive.content)
        assertTrue("conceptos" in receta)
        assertEquals(nivel.programaInicial, jsonCocina.decodeFromJsonElement(Programa.serializer(), cuerpo["programaInicial"]!!))
    }

    @Test
    fun unaRecetaQueNoExisteDa404() = conServidor {
        val respuesta = client.getConToken("/api/recetas/no_existe", client.tokenDe("ana"))
        assertEquals(HttpStatusCode.NotFound, respuesta.status)
        assertEquals("""{"error":"Esa receta no existe"}""", respuesta.bodyAsText())
    }

    // ── Intentos ─────────────────────────────────────────────────────────

    @Test
    fun unIntentoQueFallaSeGuardaConSuFallo() {
        val repositorio = RepositorioIntentosEnMemoria()
        conServidor(repositorio) {
            val respuesta = client.enviarIntento(client.tokenDe("ana"), intento(programaQueFalla))
            assertEquals(HttpStatusCode.OK, respuesta.status)
            val cuerpo = respuesta.comoIntento()
            assertFalse(cuerpo.exito)
            assertEquals(1, cuerpo.fallosEnEstaReceta)
            assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, cuerpo.trazaTortilla.error?.tipo)
            assertEquals(4, cuerpo.trazaTortilla.pasos.size) // se para en el paso que falla

            val guardado = repositorio.intentos.single()
            assertEquals(cuerpo.intentoId, guardado.id.toString())
            assertEquals(PATATA, guardado.recetaId)
            assertFalse(guardado.exito)
            val fallo = assertNotNull(guardado.fallo)
            assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, fallo.tipo)
            assertEquals(3, fallo.paso) // corta con la patata en la mano
            assertEquals("secuencia", fallo.concepto)
            assertEquals(jsonCocina.decodeFromString<Programa>(programaQueFalla), jsonCocina.decodeFromString<Programa>(guardado.programaJson))
            assertTrue("\"precondicion_no_cumplida\"" in guardado.trazaJson)
        }
    }

    @Test
    fun unIntentoCorrectoSeGuardaSinFalloYNoSumaFallos() {
        val repositorio = RepositorioIntentosEnMemoria()
        conServidor(repositorio) {
            val token = client.tokenDe("ana")
            client.enviarIntento(token, intento(programaQueFalla))
            client.enviarIntento(token, intento(programaQueFalla))
            val cuerpo = client.enviarIntento(token, intento(solucion)).comoIntento()
            assertTrue(cuerpo.exito)
            assertTrue(cuerpo.trazaTortilla.objetivoCumplido)
            assertTrue(cuerpo.trazaTortilla.mundoFinal.patatas.cortadas)
            assertEquals(2, cuerpo.fallosEnEstaReceta)
            assertNull(repositorio.intentos.last().fallo)
            assertEquals(3, repositorio.intentos.size)
        }
    }

    @Test
    fun losFallosSeCuentanPorAlumno() = conServidor {
        client.enviarIntento(client.tokenDe("ana"), intento(programaQueFalla))
        val deLuis = client.enviarIntento(client.tokenDe("luis"), intento(programaQueFalla)).comoIntento()
        assertEquals(1, deLuis.fallosEnEstaReceta)
    }

    @Test
    fun elServidorNoSeFiaDeLaWeb() {
        // Aunque la web diga que ha ido bien, el servidor vuelve a ejecutar el programa.
        val repositorio = RepositorioIntentosEnMemoria()
        conServidor(repositorio) {
            val cuerpo = """{"recetaId":"$PATATA","programa":$programaQueFalla,"exito":true,"traza":{"objetivoCumplido":true}}"""
            val respuesta = client.enviarIntento(client.tokenDe("ana"), cuerpo).comoIntento()
            assertFalse(respuesta.exito)
            assertFalse(repositorio.intentos.single().exito)
        }
    }

    @Test
    fun unaInstruccionQueNoExisteEsUnFalloNoUnError400() = conServidor {
        val programa = """{"instrucciones":[{"nombre":"volar"}]}"""
        val respuesta = client.enviarIntento(client.tokenDe("ana"), intento(programa))
        assertEquals(HttpStatusCode.OK, respuesta.status)
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, respuesta.comoIntento().trazaTortilla.error?.tipo)
    }

    @Test
    fun soloLosAlumnosEnvianIntentos() = conServidor {
        assertEquals(HttpStatusCode.Unauthorized, client.post("/api/intentos").status)
        val respuesta = client.enviarIntento(client.tokenDe("profe"), intento(solucion))
        assertEquals(HttpStatusCode.Forbidden, respuesta.status)
        assertEquals("""{"error":"Solo para el rol alumno"}""", respuesta.bodyAsText())
    }

    @Test
    fun unIntentoDeUnaRecetaQueNoExisteDa404() = conServidor {
        val respuesta = client.enviarIntento(client.tokenDe("ana"), intento(solucion, recetaId = "no_existe"))
        assertEquals(HttpStatusCode.NotFound, respuesta.status)
    }

    @Test
    fun unaPeticionMalFormadaDa400() = conServidor {
        val token = client.tokenDe("ana")
        for (cuerpo in listOf(
            "esto no es json",
            """{"programa":$solucion}""",
            """{"recetaId":"$PATATA"}""",
            """{"recetaId":"$PATATA","programa":{"pasos":[]}}""",
            """{"recetaId":"$PATATA","programa":"cortar"}""",
        )) {
            assertEquals(HttpStatusCode.BadRequest, client.enviarIntento(token, cuerpo).status, cuerpo)
        }
    }

    @Test
    fun unProgramaDemasiadoLargoDa400() = conServidor {
        val instrucciones = List(201) { """{"nombre":"cortar"}""" }.joinToString(",")
        val respuesta = client.enviarIntento(client.tokenDe("ana"), intento("""{"instrucciones":[$instrucciones]}"""))
        assertEquals(HttpStatusCode.BadRequest, respuesta.status)
    }

    @Test
    fun siLaBaseDeDatosFallaDa503() {
        val caido = object : RepositorioIntentos {
            override fun guardar(intento: NuevoIntento) = error("sin conexión")
            override fun contarFallos(alumnoId: UUID, recetaId: String) = error("sin conexión")
            override fun ultimoFallido(alumnoId: UUID, recetaId: String) = error("sin conexión")
        }
        conServidor(caido) {
            val respuesta = client.enviarIntento(client.tokenDe("ana"), intento(solucion))
            assertEquals(HttpStatusCode.ServiceUnavailable, respuesta.status)
        }
    }
}
