package cocina.server

import cocina.server.misiones.BorradorMision
import cocina.server.misiones.GeneradorMisiones
import cocina.server.misiones.Plantillas
import cocina.server.plugins.jsonApi
import cocina.server.routes.RespuestaLogin
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MisionesRoutesTest {
    private val ejemplo = GeneradorMisiones.EJEMPLO
    private fun borrador(b: BorradorMision) = jsonApi.encodeToString(BorradorMision.serializer(), b)

    private class Entorno {
        val usuarios = repositorioConUsuariosDePrueba()
        val intentos = RepositorioIntentosEnMemoria()
        val tutorRepo = RepositorioTutorEnMemoria()
        val geminiMisiones = GeminiFalso()
        val repoMisiones = RepositorioMisionesEnMemoria()
        val misiones = misionesDePrueba(geminiMisiones, repoMisiones)
        fun idDe(usuario: String) = usuarios.buscarPorNombreUsuario(usuario)!!.id
    }

    private fun conServidor(entorno: Entorno = Entorno(), prueba: suspend ApplicationTestBuilder.() -> Unit) =
        testApplication {
            application {
                moduloDePrueba(
                    auth = authDePrueba(entorno.usuarios),
                    intentos = entorno.intentos,
                    tutor = tutorDePrueba(repositorio = entorno.tutorRepo),
                    profesor = profesorDePrueba(entorno.usuarios, entorno.intentos, entorno.tutorRepo),
                    misiones = entorno.misiones,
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

    private suspend fun HttpClient.obtener(token: String, ruta: String) =
        get(ruta) { header(HttpHeaders.Authorization, "Bearer $token") }

    private suspend fun HttpClient.postJson(token: String, ruta: String, cuerpo: String = "{}") =
        post(ruta) {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(cuerpo)
        }

    private suspend fun HttpResponse.objeto() = jsonApi.parseToJsonElement(bodyAsText()).jsonObject

    private fun JsonObject.texto(campo: String) = getValue(campo).jsonPrimitive.content

    private suspend fun HttpClient.crearDescrita(profe: String, alumnoId: Any) = postJson(
        profe, "/api/profesor/alumnos/$alumnoId/misiones",
        """{"descripcion":"Que corte la patata: primero dejarla en la tabla y luego coger el cuchillo."}""",
    )

    @Test
    fun crearRetocarPublicarYJugarUnaMisionDescrita() {
        val entorno = Entorno()
        entorno.geminiMisiones.respuesta = { borrador(ejemplo) }
        conServidor(entorno) {
            val profe = client.tokenDe("profe")
            val ana = client.tokenDe("ana")
            val anaId = entorno.idDe("ana")

            val creada = client.crearDescrita(profe, anaId)
            assertEquals(HttpStatusCode.Created, creada.status, creada.bodyAsText())
            val mision = creada.objeto()
            val id = mision.texto("id")
            assertTrue(Regex("personal_[0-9a-f]{8}").matches(id), id)
            assertEquals(anaId.toString(), mision.texto("alumnoId"))
            assertEquals("profesor", mision.texto("origen"))
            assertEquals("borrador", mision.texto("estado"))
            assertEquals("Cortar una patata", mision.texto("titulo"))
            assertFalse("publicadaEn" in mision)
            assertEquals(id, mision.getValue("receta").jsonObject.texto("id"))
            assertEquals(7, mision.getValue("solucion").jsonObject.getValue("instrucciones").jsonArray.size)
            assertTrue("Que corte la patata" in entorno.geminiMisiones.prompts.last())

            // Borrador: el alumno aún no la ve.
            assertFalse(id in client.obtener(ana, "/api/recetas").bodyAsText())
            assertEquals(HttpStatusCode.NotFound, client.obtener(ana, "/api/recetas/$id").status)
            // El profesor sí.
            assertEquals(HttpStatusCode.OK, client.obtener(profe, "/api/recetas/$id").status)

            // Retocar.
            entorno.geminiMisiones.respuesta = { borrador(ejemplo.copy(titulo = "La patata de Ana")) }
            val retocada = client.postJson(profe, "/api/profesor/misiones/$id/retocar", """{"peticion":"Cambia el título"}""")
            assertEquals(HttpStatusCode.OK, retocada.status, retocada.bodyAsText())
            assertEquals("La patata de Ana", retocada.objeto().texto("titulo"))
            assertEquals("borrador", retocada.objeto().texto("estado"))
            assertEquals(id, retocada.objeto().texto("id"))
            assertTrue("BORRADOR ACTUAL" in entorno.geminiMisiones.prompts.last())
            assertTrue("Cambia el título" in entorno.geminiMisiones.prompts.last())

            // Publicar.
            val publicada = client.postJson(profe, "/api/profesor/misiones/$id/publicar")
            assertEquals(HttpStatusCode.OK, publicada.status)
            assertEquals("publicada", publicada.objeto().texto("estado"))
            assertTrue("publicadaEn" in publicada.objeto())

            // Ya publicada: no se retoca.
            val tarde = client.postJson(profe, "/api/profesor/misiones/$id/retocar", """{"peticion":"Otro cambio"}""")
            assertEquals(HttpStatusCode.Conflict, tarde.status)
            assertTrue("error" in tarde.objeto())

            // El alumno la ve después del catálogo, con personal = true.
            val lista = jsonApi.parseToJsonElement(client.obtener(ana, "/api/recetas").bodyAsText()).jsonArray.map { it.jsonObject }
            assertEquals(id, lista.last().texto("id"))
            assertEquals("true", lista.last().texto("personal"))
            assertEquals("La patata de Ana", lista.last().texto("titulo"))
            assertTrue(lista.dropLast(1).none { "personal" in it })
            val detalle = client.obtener(ana, "/api/recetas/$id")
            assertEquals(HttpStatusCode.OK, detalle.status)
            assertFalse("solucion" in detalle.bodyAsText())

            // Juega: un fallo y la solución.
            val programaMal = """{"instrucciones":[{"nombre":"ir_a","lugar":"despensa"},{"nombre":"cortar"}]}"""
            val fallo = client.postJson(ana, "/api/intentos", """{"recetaId":"$id","programa":$programaMal}""")
            assertEquals(HttpStatusCode.OK, fallo.status, fallo.bodyAsText())
            assertEquals("false", fallo.objeto().texto("exito"))
            val solucion = mision.getValue("solucion").toString()
            val bien = client.postJson(ana, "/api/intentos", """{"recetaId":"$id","programa":$solucion}""")
            assertEquals("true", bien.objeto().texto("exito"))
            assertEquals(HttpStatusCode.OK, client.postJson(ana, "/api/pistas", """{"recetaId":"$id"}""").status)

            // El profesor ve el título de la misión en el detalle del alumno.
            val datos = client.obtener(profe, "/api/profesor/alumnos/$anaId").objeto().getValue("resumen").jsonObject
            val porReceta = datos.getValue("porReceta").jsonArray.map { it.jsonObject }
            assertEquals("La patata de Ana", porReceta.first { it.texto("recetaId") == id }.texto("titulo"))

            // Lista del profesor.
            val suyas = jsonApi.parseToJsonElement(client.obtener(profe, "/api/profesor/alumnos/$anaId/misiones").bodyAsText()).jsonArray
            assertEquals(listOf(id), suyas.map { it.jsonObject.texto("id") })

            // Borrar.
            val borrada = client.delete("/api/profesor/misiones/$id") { header(HttpHeaders.Authorization, "Bearer $profe") }
            assertEquals(HttpStatusCode.NoContent, borrada.status)
            assertEquals(HttpStatusCode.NotFound, client.obtener(ana, "/api/recetas/$id").status)
            assertEquals(HttpStatusCode.NotFound, client.postJson(profe, "/api/profesor/misiones/$id/publicar").status)
        }
    }

    @Test
    fun otroAlumnoNoVeNiJuegaLaMision() {
        val entorno = Entorno()
        entorno.geminiMisiones.respuesta = { borrador(ejemplo) }
        conServidor(entorno) {
            val profe = client.tokenDe("profe")
            val id = client.crearDescrita(profe, entorno.idDe("ana")).objeto().texto("id")
            client.postJson(profe, "/api/profesor/misiones/$id/publicar")

            val luis = client.tokenDe("luis")
            assertFalse(id in client.obtener(luis, "/api/recetas").bodyAsText())
            assertEquals(HttpStatusCode.NotFound, client.obtener(luis, "/api/recetas/$id").status)
            val intento = client.postJson(luis, "/api/intentos", """{"recetaId":"$id","programa":{"instrucciones":[]}}""")
            assertEquals(HttpStatusCode.NotFound, intento.status)
            assertEquals(HttpStatusCode.NotFound, client.postJson(luis, "/api/pistas", """{"recetaId":"$id"}""").status)
            assertTrue(entorno.intentos.intentos.isEmpty())
            // Un alumno no entra en las rutas del profesor.
            assertEquals(HttpStatusCode.Forbidden, client.postJson(luis, "/api/profesor/misiones/$id/publicar").status)
        }
    }

    @Test
    fun sinGeminiLaMisionDescritaDa503() {
        val entorno = Entorno()
        entorno.geminiMisiones.respuesta = { throw RuntimeException("Gemini no responde") }
        conServidor(entorno) {
            val respuesta = client.crearDescrita(client.tokenDe("profe"), entorno.idDe("ana"))
            assertEquals(HttpStatusCode.ServiceUnavailable, respuesta.status)
            assertTrue("IA" in respuesta.objeto().texto("error"))
            assertTrue(entorno.repoMisiones.misiones.isEmpty())
        }
    }

    @Test
    fun siGeminiNoConsigueUnBorradorValidoDa422() {
        val entorno = Entorno()
        entorno.geminiMisiones.respuesta = { borrador(ejemplo.copy(solucion = ejemplo.solucion.dropLast(1))) }
        conServidor(entorno) {
            val respuesta = client.crearDescrita(client.tokenDe("profe"), entorno.idDe("ana"))
            assertEquals(HttpStatusCode.UnprocessableEntity, respuesta.status)
            assertTrue("objetivo" in respuesta.objeto().texto("error"))
            assertEquals(4, entorno.geminiMisiones.prompts.size)
        }
    }

    @Test
    fun descripcionNoValidaDa400() {
        val entorno = Entorno()
        conServidor(entorno) {
            val profe = client.tokenDe("profe")
            val id = entorno.idDe("ana")
            assertEquals(HttpStatusCode.BadRequest, client.postJson(profe, "/api/profesor/alumnos/$id/misiones", """{"descripcion":"corta"}""").status)
            assertEquals(HttpStatusCode.BadRequest, client.postJson(profe, "/api/profesor/alumnos/$id/misiones", "no es json").status)
            assertEquals(HttpStatusCode.NotFound, client.postJson(profe, "/api/profesor/alumnos/${entorno.idDe("profe")}/misiones/desde-estudio").status)
            assertTrue(entorno.geminiMisiones.prompts.isEmpty())
        }
    }

    @Test
    fun desdeElEstudioUsaLaPlantillaSiGeminiFalla() {
        val entorno = Entorno()
        entorno.geminiMisiones.respuesta = { throw RuntimeException("Gemini no responde") }
        conServidor(entorno) {
            val ana = client.tokenDe("ana")
            val conManosOcupadas = """{"instrucciones":[{"nombre":"ir_a","lugar":"encimera"},{"nombre":"coger","objeto":"cuchillo"},""" +
                """{"nombre":"ir_a","lugar":"despensa"},{"nombre":"coger","objeto":"patatas"}]}"""
            repeat(2) { client.postJson(ana, "/api/intentos", """{"recetaId":"$PATATA","programa":$conManosOcupadas}""") }

            val profe = client.tokenDe("profe")
            val respuesta = client.postJson(profe, "/api/profesor/alumnos/${entorno.idDe("ana")}/misiones/desde-estudio")
            assertEquals(HttpStatusCode.Created, respuesta.status, respuesta.bodyAsText())
            val mision = respuesta.objeto()
            assertEquals("plantilla", mision.texto("origen"))
            assertEquals("borrador", mision.texto("estado"))
            assertEquals(Plantillas.MANOS.titulo, mision.texto("titulo"))
            assertTrue("manos_ocupadas" in entorno.geminiMisiones.prompts.single(), "Gemini recibe los datos agregados")
        }
    }

    @Test
    fun desdeElEstudioConGemini() {
        val entorno = Entorno()
        entorno.geminiMisiones.respuesta = { borrador(ejemplo) }
        conServidor(entorno) {
            val respuesta = client.postJson(client.tokenDe("profe"), "/api/profesor/alumnos/${entorno.idDe("ana")}/misiones/desde-estudio")
            assertEquals(HttpStatusCode.Created, respuesta.status)
            assertEquals("estudio", respuesta.objeto().texto("origen"))
            assertTrue("pinche_1_patata" in entorno.geminiMisiones.prompts.single())
        }
    }

    @Test
    fun lasMisionesDeOtroProfesorNoSeTocan() {
        val entorno = Entorno()
        entorno.geminiMisiones.respuesta = { borrador(ejemplo) }
        conServidor(entorno) {
            val id = client.crearDescrita(client.tokenDe("profe"), entorno.idDe("ana")).objeto().texto("id")
            val otro = entorno.repoMisiones.misiones.getValue(id).copy(profesorId = entorno.idDe("ana"))
            entorno.repoMisiones.misiones[id] = otro
            val profe = client.tokenDe("profe")
            assertEquals(HttpStatusCode.NotFound, client.postJson(profe, "/api/profesor/misiones/$id/retocar", """{"peticion":"Cambia algo"}""").status)
            assertEquals(HttpStatusCode.NotFound, client.postJson(profe, "/api/profesor/misiones/$id/publicar").status)
            assertNull(entorno.repoMisiones.misiones.getValue(id).publicadaEn)
        }
    }
}
