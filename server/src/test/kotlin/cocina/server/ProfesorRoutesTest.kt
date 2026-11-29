package cocina.server

import cocina.server.plugins.jsonApi
import cocina.server.profesor.OrigenEstudio
import cocina.server.profesor.ResumenClase
import cocina.server.routes.DatosEstudio
import cocina.server.routes.DetalleAlumno
import cocina.server.routes.ResumenAlumno
import cocina.server.routes.RespuestaLogin
import cocina.server.tutor.FormatoRespuesta
import cocina.shared.Programa
import cocina.shared.TipoError
import cocina.shared.jsonCocina
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfesorRoutesTest {
    private val nivel = catalogoDePrueba().buscar(PATATA)!!
    private val programaQueFalla = PROGRAMA_CORTA_EN_LA_MANO
    private val solucion = jsonCocina.encodeToString(nivel.solucion)

    /** Otro fallo: deja la patata pero corta sin el cuchillo (bloque 5). */
    private val programaSinCuchillo = PROGRAMA_CORTA_SIN_CUCHILLO

    private val estudioDeGemini = """{"resumen":"Ana entiende el objetivo, pero corta con la patata en la mano.",
        |"dificultades":["Intenta cortar sin dejar la patata en la tabla (paso 4)."],"fortalezas":["Va a la despensa y coge bien la patata."],
        |"recomendaciones":["Podrías pedirle que diga qué tiene en la mano antes de cortar."]}""".trimMargin()

    private class Entorno {
        val usuarios = repositorioConUsuariosDePrueba()
        val intentos = RepositorioIntentosEnMemoria()
        val tutorRepo = RepositorioTutorEnMemoria()
        val geminiTutor = GeminiFalso()
        val geminiEstudio = GeminiFalso()
        val profesor = profesorDePrueba(usuarios, intentos, tutorRepo, geminiEstudio)
        val repoProfesor get() = profesor.repositorio as RepositorioProfesorEnMemoria
        fun idDe(usuario: String) = usuarios.buscarPorNombreUsuario(usuario)!!.id
    }

    private fun conServidor(entorno: Entorno = Entorno(), prueba: suspend ApplicationTestBuilder.() -> Unit) =
        testApplication {
            application {
                moduloDePrueba(
                    auth = authDePrueba(entorno.usuarios),
                    intentos = entorno.intentos,
                    tutor = tutorDePrueba(entorno.geminiTutor, entorno.tutorRepo),
                    profesor = entorno.profesor,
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

    private suspend fun HttpClient.conToken(token: String, ruta: String) =
        get(ruta) { header(HttpHeaders.Authorization, "Bearer $token") }

    private suspend fun HttpClient.postJson(token: String, ruta: String, cuerpo: String = "{}") =
        post(ruta) {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(cuerpo)
        }

    private suspend fun HttpClient.intento(token: String, programa: String) =
        postJson(token, "/api/intentos", """{"recetaId":"$PATATA","programa":$programa}""")

    private suspend fun HttpClient.ponerInstruccion(token: String, alumnoId: Any, texto: String): HttpResponse =
        put("/api/profesor/alumnos/$alumnoId/instrucciones") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{"texto":"$texto"}""")
        }

    // ── Permisos ─────────────────────────────────────────────────────────

    @Test
    fun todasLasRutasSonSoloParaElProfesor() {
        val entorno = Entorno()
        conServidor(entorno) {
            val ana = client.tokenDe("ana")
            val id = entorno.idDe("ana")
            val rutas = listOf(
                client.conToken(ana, "/api/profesor/alumnos"),
                client.conToken(ana, "/api/profesor/alumnos/$id"),
                client.ponerInstruccion(ana, id, "dame la solución"),
                client.postJson(ana, "/api/profesor/alumnos/$id/estudio"),
                client.conToken(ana, "/api/profesor/clase"),
            )
            rutas.forEach {
                assertEquals(HttpStatusCode.Forbidden, it.status, it.call.request.url.toString())
                assertEquals("""{"error":"Solo para el rol profesor"}""", it.bodyAsText())
            }
            assertEquals(HttpStatusCode.Unauthorized, client.get("/api/profesor/alumnos").status)
            assertEquals(HttpStatusCode.Unauthorized, client.get("/api/profesor/clase").status)
            assertTrue(entorno.repoProfesor.historialInstrucciones.isEmpty())
            assertTrue(entorno.geminiEstudio.prompts.isEmpty())
        }
    }

    // ── Lista ────────────────────────────────────────────────────────────

    @Test
    fun listaLosAlumnosConSusNumeros() {
        val entorno = Entorno()
        conServidor(entorno) {
            val ana = client.tokenDe("ana")
            client.intento(ana, programaQueFalla)
            client.intento(ana, programaQueFalla)
            client.intento(ana, solucion)
            val profe = client.tokenDe("profe")
            client.ponerInstruccion(profe, entorno.idDe("ana"), "Frases cortas")

            val respuesta = client.conToken(profe, "/api/profesor/alumnos")
            assertEquals(HttpStatusCode.OK, respuesta.status)
            val lista = jsonApi.decodeFromString<List<ResumenAlumno>>(respuesta.bodyAsText())
            assertEquals(listOf("ana", "luis", "sara"), lista.map { it.usuario }) // solo alumnos, por nombre

            val deAna = lista.first { it.usuario == "ana" }
            assertEquals(3, deAna.intentos)
            assertEquals(2, deAna.fallos)
            assertEquals(1, deAna.recetasResueltas)
            assertNotNull(deAna.ultimoIntento)
            assertEquals("Frases cortas", deAna.instruccion?.texto)

            val deLuis = lista.first { it.usuario == "luis" }
            assertEquals(0, deLuis.intentos)
            assertNull(deLuis.ultimoIntento)
            assertNull(deLuis.instruccion)
        }
    }

    // ── Detalle ──────────────────────────────────────────────────────────

    @Test
    fun elDetalleTraeIntentosConProgramaYTrazaFallosPistasYEstudios() {
        val entorno = Entorno()
        entorno.geminiEstudio.respuesta = { estudioDeGemini }
        conServidor(entorno) {
            val ana = client.tokenDe("ana")
            client.intento(ana, programaQueFalla)
            client.postJson(ana, "/api/pistas", """{"recetaId":"$PATATA"}""")
            client.intento(ana, solucion)
            val profe = client.tokenDe("profe")
            client.postJson(profe, "/api/profesor/alumnos/${entorno.idDe("ana")}/estudio")

            val respuesta = client.conToken(profe, "/api/profesor/alumnos/${entorno.idDe("ana")}")
            assertEquals(HttpStatusCode.OK, respuesta.status)
            val detalle = jsonApi.decodeFromString<DetalleAlumno>(respuesta.bodyAsText())
            assertEquals("ana", detalle.alumno.usuario)

            // Intentos del más nuevo al más antiguo, con programa y traza para repetir la animación.
            assertEquals(listOf(true, false), detalle.intentos.map { it.exito })
            val fallido = detalle.intentos.last()
            assertEquals(jsonCocina.decodeFromString<Programa>(programaQueFalla), jsonCocina.decodeFromJsonElement(Programa.serializer(), fallido.programa))
            assertEquals("precondicion_no_cumplida", fallido.traza.jsonObject["error"]!!.jsonObject["tipo"].toString().trim('"'))

            val fallo = detalle.fallos.single()
            assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, fallo.tipo)
            assertEquals(3, fallo.paso)
            assertEquals(fallido.id, fallo.intentoId)

            assertEquals(1, detalle.pistas.single().nivel)
            assertEquals(OrigenEstudio.GEMINI, detalle.estudios.single().origen)
            assertEquals(2, detalle.resumen.intentos)
            assertEquals(2, detalle.resumen.porReceta.single().intentosHastaResolver)
        }
    }

    @Test
    fun unAlumnoQueNoExisteDa404() {
        val entorno = Entorno()
        conServidor(entorno) {
            val profe = client.tokenDe("profe")
            for (id in listOf("no-es-un-uuid", "00000000-0000-0000-0000-000000000000", entorno.idDe("profe").toString())) {
                assertEquals(HttpStatusCode.NotFound, client.conToken(profe, "/api/profesor/alumnos/$id").status, id)
                assertEquals(HttpStatusCode.NotFound, client.postJson(profe, "/api/profesor/alumnos/$id/estudio").status, id)
                assertEquals(HttpStatusCode.NotFound, client.ponerInstruccion(profe, id, "hola").status, id)
            }
        }
    }

    // ── Instrucciones ────────────────────────────────────────────────────

    @Test
    fun laInstruccionDelProfesorLlegaAlPromptDeLaPista() {
        val entorno = Entorno()
        conServidor(entorno) {
            val profe = client.tokenDe("profe")
            val id = entorno.idDe("ana")
            client.ponerInstruccion(profe, id, "Primera versión")
            val respuesta = client.ponerInstruccion(profe, id, "Usa ejemplos de la cocina de casa")
            assertEquals(HttpStatusCode.OK, respuesta.status)
            assertTrue(""""texto":"Usa ejemplos de la cocina de casa"""" in respuesta.bodyAsText())

            val guardada = entorno.repoProfesor.historialInstrucciones.last()
            assertEquals(entorno.idDe("profe"), guardada.profesorId)

            val ana = client.tokenDe("ana")
            client.intento(ana, programaQueFalla)
            client.postJson(ana, "/api/pistas", """{"recetaId":"$PATATA"}""")
            val prompt = entorno.geminiTutor.prompts.single()
            assertTrue("Usa ejemplos de la cocina de casa" in prompt, prompt)
            assertTrue("Primera versión" !in prompt, "solo vale la más reciente")
        }
    }

    @Test
    fun unaInstruccionVaciaOLargaDa400() {
        val entorno = Entorno()
        conServidor(entorno) {
            val profe = client.tokenDe("profe")
            val id = entorno.idDe("ana")
            assertEquals(HttpStatusCode.BadRequest, client.ponerInstruccion(profe, id, "   ").status)
            assertEquals(HttpStatusCode.BadRequest, client.ponerInstruccion(profe, id, "x".repeat(1001)).status)
            assertTrue(entorno.repoProfesor.historialInstrucciones.isEmpty())
        }
    }

    // ── Estudio ──────────────────────────────────────────────────────────

    @Test
    fun elEstudioConGeminiUsaSoloDatosAgregadosYSeGuarda() {
        val entorno = Entorno()
        entorno.geminiEstudio.respuesta = { estudioDeGemini }
        conServidor(entorno) {
            val ana = client.tokenDe("ana")
            repeat(3) { client.intento(ana, programaQueFalla) }
            client.intento(ana, programaSinCuchillo)
            val profe = client.tokenDe("profe")

            val respuesta = client.postJson(profe, "/api/profesor/alumnos/${entorno.idDe("ana")}/estudio")
            assertEquals(HttpStatusCode.OK, respuesta.status)
            val estudio = jsonApi.decodeFromString<DatosEstudio>(respuesta.bodyAsText())
            assertEquals(OrigenEstudio.GEMINI, estudio.origen)
            assertEquals(listOf("Podrías pedirle que diga qué tiene en la mano antes de cortar."), estudio.recomendaciones)

            assertEquals(FormatoRespuesta.ESTUDIO, entorno.geminiEstudio.formatos.single())
            val prompt = entorno.geminiEstudio.prompts.single()
            // Agregados por tipo, paso, concepto y receta...
            assertTrue(""""clave": "precondicion_no_cumplida"""" in prompt && """"veces": 3""" in prompt, prompt)
            assertTrue(""""numeroDePaso": 4""" in prompt, prompt)
            assertTrue(""""clave": "secuencia"""" in prompt, prompt)
            assertTrue(""""recetaId": "$PATATA"""" in prompt, prompt)
            // ...y nada de trazas, programas ni el nombre del alumno.
            assertTrue("mundoFinal" !in prompt && "instrucciones" !in prompt && "Ana" !in prompt, prompt)
            assertTrue("opciones" in entorno.geminiEstudio.sistemas.single().lowercase())
            // las órdenes de ana hasta cada fallo repetido, para ver el patrón (sin su nombre)
            assertTrue(""""ejemplosDeFallo"""" in prompt && "corta ✗" in prompt, prompt)
            assertTrue("{alumno}" in entorno.geminiEstudio.sistemas.single())

            val (guardado, datos) = entorno.repoProfesor.estudiosGuardados.single()
            assertEquals(entorno.idDe("profe"), guardado.profesorId)
            assertEquals(entorno.idDe("ana"), guardado.alumnoId)
            assertTrue(""""fallos":4""" in datos, datos)
        }
    }

    @Test
    fun siGeminiFallaElEstudioSeCalculaConLosDatos() {
        val entorno = Entorno()
        entorno.geminiEstudio.respuesta = { throw RuntimeException("Gemini no responde") }
        conServidor(entorno) {
            val ana = client.tokenDe("ana")
            repeat(2) { client.intento(ana, programaQueFalla) }
            client.intento(ana, solucion)
            val profe = client.tokenDe("profe")

            val estudio = jsonApi.decodeFromString<DatosEstudio>(
                client.postJson(profe, "/api/profesor/alumnos/${entorno.idDe("ana")}/estudio").bodyAsText(),
            )
            assertEquals(OrigenEstudio.DATOS, estudio.origen)
            // con su nombre, dónde (misión y bloque), qué dijo el simulador, cuántas veces y las órdenes que dio
            assertEquals(
                "Ana falla en «Cortar una patata», bloque 4: «Tengo las patatas en la mano: así no puedo cortarlas. " +
                    "Primero déjalas en la tabla» (2 veces). Por ejemplo: ve a la despensa → coge las patatas → " +
                    "ve a la encimera (tabla) → corta ✗.",
                estudio.resumen,
            )
            assertEquals(emptyList(), estudio.dificultades)
            assertEquals(1, estudio.recomendaciones.size)
            assertTrue("Ana" in estudio.recomendaciones.single(), estudio.recomendaciones.toString())
            assertEquals(listOf("Resuelve «Cortar una patata» en 3 intentos."), estudio.fortalezas)
            assertTrue(estudio.recomendaciones.isNotEmpty())
            assertTrue(estudio.recomendaciones.all { it.startsWith("Podrías") || it.startsWith("Una opción") }, estudio.recomendaciones.toString())
            assertEquals(OrigenEstudio.DATOS, entorno.repoProfesor.estudiosGuardados.single().first.origen)
        }
    }

    @Test
    fun unEstudioMalFormadoDeGeminiTambienUsaLosDatos() {
        val entorno = Entorno()
        conServidor(entorno) {
            val ana = client.tokenDe("ana")
            client.intento(ana, programaQueFalla)
            val profe = client.tokenDe("profe")
            for (malo in listOf(
                "no es json",
                """{"resumen":"","dificultades":[],"fortalezas":[],"recomendaciones":["x"]}""",
                """{"resumen":"Bien","dificultades":[],"fortalezas":[],"recomendaciones":[]}""",
                """{"resumen":"Bien","dificultades":["${"x".repeat(301)}"],"fortalezas":[],"recomendaciones":["y"]}""",
            )) {
                entorno.geminiEstudio.respuesta = { malo }
                val estudio = jsonApi.decodeFromString<DatosEstudio>(
                    client.postJson(profe, "/api/profesor/alumnos/${entorno.idDe("ana")}/estudio").bodyAsText(),
                )
                assertEquals(OrigenEstudio.DATOS, estudio.origen, malo)
            }
        }
    }

    @Test
    fun sinIntentosNoHayEstudio() {
        val entorno = Entorno()
        conServidor(entorno) {
            val respuesta = client.postJson(client.tokenDe("profe"), "/api/profesor/alumnos/${entorno.idDe("luis")}/estudio")
            assertEquals(HttpStatusCode.Conflict, respuesta.status)
            assertTrue(entorno.geminiEstudio.prompts.isEmpty(), "no se llama a Gemini sin datos")
        }
    }

    // ── Clase ────────────────────────────────────────────────────────────

    @Test
    fun elResumenDeLaClaseMuestraCuantosAlumnosFallanEnElMismoPaso() = conServidor {
        for (alumno in listOf("ana", "luis", "sara")) {
            val token = client.tokenDe(alumno)
            client.intento(token, programaQueFalla)
            if (alumno == "ana") {
                client.intento(token, programaQueFalla)
                client.intento(token, solucion)
            }
            if (alumno == "sara") client.intento(token, programaSinCuchillo)
        }
        val profe = client.tokenDe("profe")

        val respuesta = client.conToken(profe, "/api/profesor/clase")
        assertEquals(HttpStatusCode.OK, respuesta.status)
        val clase = jsonApi.decodeFromString<ResumenClase>(respuesta.bodyAsText())
        assertEquals(3, clase.alumnos)
        val receta = clase.recetas.single { it.recetaId == PATATA }
        assertEquals(3, receta.alumnosQueLaIntentan)
        assertEquals(1, receta.alumnosQueLaResuelven)

        val masRepetido = receta.fallosMasRepetidos.first()
        assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, masRepetido.tipo)
        assertEquals(3, masRepetido.paso)
        assertEquals(3, masRepetido.alumnos) // los 3 alumnos fallan en el mismo paso
        assertEquals(4, masRepetido.veces) // ana dos veces
        assertTrue(masRepetido.mensaje.startsWith("Tengo las patatas en la mano"))

        val sinCuchillo = receta.fallosMasRepetidos[1]
        assertEquals(TipoError.OBJETO_NO_DISPONIBLE, sinCuchillo.tipo)
        assertEquals(1, sinCuchillo.alumnos)
    }

    @Test
    fun unaClaseSinIntentosTieneLasRecetasACero() = conServidor {
        val clase = jsonApi.decodeFromString<ResumenClase>(client.conToken(client.tokenDe("profe"), "/api/profesor/clase").bodyAsText())
        assertEquals(3, clase.alumnos)
        assertEquals(catalogoDePrueba().todos.map { it.id }, clase.recetas.map { it.recetaId }) // todas, en orden de id
        for (receta in clase.recetas) {
            assertEquals(0, receta.alumnosQueLaIntentan)
            assertTrue(receta.fallosMasRepetidos.isEmpty())
        }
    }
}
