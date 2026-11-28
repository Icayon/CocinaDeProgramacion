package cocina.server

import cocina.server.intentos.NuevoIntento
import cocina.server.intentos.RepositorioIntentos
import cocina.server.plugins.jsonApi
import cocina.server.routes.RespuestaIntento
import cocina.server.routes.RespuestaLogin
import cocina.shared.Programa
import cocina.shared.TipoError
import cocina.shared.Traza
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
    private val nivel = catalogoDePrueba().buscar("verter_200ml")!!
    private val programaInicial = jsonCocina.encodeToString(nivel.programaInicial)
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

    private fun intento(programa: String, recetaId: String = "verter_200ml") =
        """{"recetaId":"$recetaId","programa":$programa}"""

    private suspend fun HttpResponse.comoIntento() = jsonApi.decodeFromString<RespuestaIntento>(bodyAsText())

    /** La traza de una receta del vaso, ya leída. */
    private val RespuestaIntento.trazaVaso: Traza get() = jsonCocina.decodeFromJsonElement(traza)

    // ── Tortilla ─────────────────────────────────────────────────────────

    @Test
    fun unIntentoDeLaTortillaGuardaElBloqueYElConceptoDelFallo() {
        val repositorio = RepositorioIntentosEnMemoria()
        val bucles = catalogoDePrueba().buscar("tortilla_3_bucles")!!
        conServidor(repositorio) {
            val respuesta = client.enviarIntento(
                client.tokenDe("ana"), intento(jsonCocina.encodeToString(bucles.programaInicial), "tortilla_3_bucles"),
            ).comoIntento()
            assertFalse(respuesta.exito)
            val traza = respuesta.traza.jsonObject
            assertTrue("cocinero" in traza["mundoFinal"]!!.jsonObject) // traza del mundo tortilla
            assertEquals("comida_quemada", traza["error"]!!.jsonObject["tipo"]!!.jsonPrimitive.content)
            val fallo = assertNotNull(repositorio.intentos.single().fallo)
            assertEquals(TipoError.COMIDA_QUEMADA, fallo.tipo)
            assertEquals("6.1", fallo.bloque)
            assertEquals("bucle", fallo.concepto)
        }
    }

    @Test
    fun elLimiteDe200BloquesCuentaLosDeDentro() = conServidor {
        // 2 bloques de primer nivel, pero 201 en total
        val dentro = List(199) { """{"nombre":"esperar","segundos":1}""" }.joinToString(",")
        val programa = """{"instrucciones":[{"nombre":"repetir","veces":1,"cuerpo":[$dentro]},{"nombre":"esperar"}]}"""
        val respuesta = client.enviarIntento(client.tokenDe("ana"), intento(programa, "tortilla_3_bucles"))
        assertEquals(HttpStatusCode.BadRequest, respuesta.status)
    }

    // ── Recetas ──────────────────────────────────────────────────────────

    @Test
    fun listaLasRecetasConIdTituloYConceptos() = conServidor {
        val respuesta = client.getConToken("/api/recetas", client.tokenDe("ana"))
        assertEquals(HttpStatusCode.OK, respuesta.status)
        val lista = jsonApi.parseToJsonElement(respuesta.bodyAsText()).jsonArray
        val receta = lista.single { it.jsonObject["id"]!!.jsonPrimitive.content == "verter_200ml" }.jsonObject
        assertEquals(setOf("id", "titulo", "conceptos", "mundo"), receta.keys)
        assertEquals("Echa 200 ml de agua en la cazuela", receta["titulo"]!!.jsonPrimitive.content)
        assertEquals(listOf("secuencia", "precondiciones"), receta["conceptos"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun elProfesorTambienVeLasRecetas() = conServidor {
        assertEquals(HttpStatusCode.OK, client.getConToken("/api/recetas", client.tokenDe("profe")).status)
    }

    @Test
    fun lasRecetasNecesitanToken() = conServidor {
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/recetas").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/recetas/verter_200ml").status)
    }

    @Test
    fun unaRecetaTraeRecetaYProgramaInicialPeroNuncaLaSolucion() = conServidor {
        val respuesta = client.getConToken("/api/recetas/verter_200ml", client.tokenDe("ana"))
        assertEquals(HttpStatusCode.OK, respuesta.status)
        val texto = respuesta.bodyAsText()
        val cuerpo = jsonApi.parseToJsonElement(texto).jsonObject
        assertEquals(setOf("receta", "programaInicial"), cuerpo.keys)
        assertFalse("solucion" in texto)

        // La receta va tal cual (con conceptos), lista para ejecutarJson.
        val receta = cuerpo["receta"]!!.jsonObject
        assertEquals("verter_200ml", receta["id"]!!.jsonPrimitive.content)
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
            val respuesta = client.enviarIntento(client.tokenDe("ana"), intento(programaInicial))
            assertEquals(HttpStatusCode.OK, respuesta.status)
            val cuerpo = respuesta.comoIntento()
            assertFalse(cuerpo.exito)
            assertEquals(1, cuerpo.fallosEnEstaReceta)
            assertEquals(TipoError.VASO_DERRAMADO, cuerpo.trazaVaso.error?.tipo)
            assertEquals(4, cuerpo.trazaVaso.pasos.size) // se para en el paso que falla

            val guardado = repositorio.intentos.single()
            assertEquals(cuerpo.intentoId, guardado.id.toString())
            assertEquals("verter_200ml", guardado.recetaId)
            assertFalse(guardado.exito)
            val fallo = assertNotNull(guardado.fallo)
            assertEquals(TipoError.VASO_DERRAMADO, fallo.tipo)
            assertEquals(3, fallo.paso)
            assertEquals("secuencia", fallo.concepto)
            assertEquals(nivel.programaInicial, jsonCocina.decodeFromString<Programa>(guardado.programaJson))
            assertTrue("\"vaso_derramado\"" in guardado.trazaJson)
        }
    }

    @Test
    fun unIntentoCorrectoSeGuardaSinFalloYNoSumaFallos() {
        val repositorio = RepositorioIntentosEnMemoria()
        conServidor(repositorio) {
            val token = client.tokenDe("ana")
            client.enviarIntento(token, intento(programaInicial))
            client.enviarIntento(token, intento(programaInicial))
            val cuerpo = client.enviarIntento(token, intento(solucion)).comoIntento()
            assertTrue(cuerpo.exito)
            assertTrue(cuerpo.trazaVaso.objetivoCumplido)
            assertEquals(200, cuerpo.trazaVaso.mundoFinal.cazuela.ml)
            assertEquals(2, cuerpo.fallosEnEstaReceta)
            assertNull(repositorio.intentos.last().fallo)
            assertEquals(3, repositorio.intentos.size)
        }
    }

    @Test
    fun losFallosSeCuentanPorAlumno() = conServidor {
        client.enviarIntento(client.tokenDe("ana"), intento(programaInicial))
        val deLuis = client.enviarIntento(client.tokenDe("luis"), intento(programaInicial)).comoIntento()
        assertEquals(1, deLuis.fallosEnEstaReceta)
    }

    @Test
    fun elServidorNoSeFiaDeLaWeb() {
        // Aunque la web diga que ha ido bien, el servidor vuelve a ejecutar el programa.
        val repositorio = RepositorioIntentosEnMemoria()
        conServidor(repositorio) {
            val cuerpo = """{"recetaId":"verter_200ml","programa":$programaInicial,"exito":true,"traza":{"objetivoCumplido":true}}"""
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
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, respuesta.comoIntento().trazaVaso.error?.tipo)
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
            """{"recetaId":"verter_200ml"}""",
            """{"recetaId":"verter_200ml","programa":{"pasos":[]}}""",
            """{"recetaId":"verter_200ml","programa":"moverMano"}""",
        )) {
            assertEquals(HttpStatusCode.BadRequest, client.enviarIntento(token, cuerpo).status, cuerpo)
        }
    }

    @Test
    fun unProgramaDemasiadoLargoDa400() = conServidor {
        val instrucciones = List(201) { """{"nombre":"bajarMano"}""" }.joinToString(",")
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
