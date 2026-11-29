package cocina.server

import cocina.server.alumno.GeneradorRepasos
import cocina.server.alumno.Repaso
import cocina.server.plugins.jsonApi
import cocina.server.profesor.ContenidoEstudio
import cocina.server.routes.DependenciasAlumno
import cocina.server.routes.MENSAJE_REPASO_MUY_SEGUIDO
import cocina.server.routes.MENSAJE_SIN_MISIONES_JUGADAS
import cocina.server.routes.MENSAJE_SIN_REPASO
import cocina.server.routes.RespuestaLogin
import cocina.server.routes.nombreArchivoRepaso
import cocina.server.tutor.FormatoRespuesta
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** «Revisar mis tareas»: el alumno pide un repaso de todas sus misiones y lo descarga en PDF. */
class AlumnoRoutesTest {

    private val repasoDeGemini = """{"resumen":"Has resuelto «Cortar una patata», pero te atascaste antes.",
        |"fortalezas":["Vas a la despensa y coges la patata sin problemas."],
        |"dificultades":["En «Cortar una patata» intentas cortar con la patata todavía en la mano."],
        |"recomendaciones":["¿Qué tiene que pasar con la patata antes de poder cortarla?"]}""".trimMargin()

    private class Entorno(espera: Duration = Duration.ZERO) {
        val usuarios = repositorioConUsuariosDePrueba()
        val intentos = RepositorioIntentosEnMemoria()
        val tutorRepo = RepositorioTutorEnMemoria()
        val gemini = GeminiFalso()
        val profesor = profesorDePrueba(usuarios, intentos, tutorRepo, GeminiFalso())
        val alumno = DependenciasAlumno(profesor.repositorio, usuarios, GeneradorRepasos(gemini), esperaEntreRepasos = espera)
    }

    private fun conServidor(entorno: Entorno = Entorno(), prueba: suspend ApplicationTestBuilder.() -> Unit) =
        testApplication {
            application {
                moduloDePrueba(
                    auth = authDePrueba(entorno.usuarios),
                    intentos = entorno.intentos,
                    tutor = tutorDePrueba(GeminiFalso(), entorno.tutorRepo),
                    profesor = entorno.profesor,
                    alumno = entorno.alumno,
                )
            }
            prueba()
        }

    private suspend fun HttpClient.tokenDe(usuario: String): String {
        val contrasena = if (usuario == "profe") "Cocina-Profe-2026" else "Cocina-Alumno-2026"
        val r = post("/api/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"usuario":"$usuario","contrasena":"$contrasena"}""")
        }
        return jsonApi.decodeFromString<RespuestaLogin>(r.bodyAsText()).token
    }

    private suspend fun HttpClient.postJson(token: String, ruta: String, cuerpo: String = "{}") = post(ruta) {
        header(HttpHeaders.Authorization, "Bearer $token")
        contentType(ContentType.Application.Json)
        setBody(cuerpo)
    }

    private suspend fun HttpClient.intento(token: String, programa: String) =
        postJson(token, "/api/intentos", """{"recetaId":"$PATATA","programa":$programa}""")

    private suspend fun HttpClient.pdf(token: String) = get("/api/alumno/repaso/pdf") {
        header(HttpHeaders.Authorization, "Bearer $token")
    }

    @Test
    fun conGeminiDevuelveLoQueHaceBienLoQueLeCuestaYUnConsejo() {
        val entorno = Entorno()
        entorno.gemini.respuesta = { repasoDeGemini }
        conServidor(entorno) {
            val ana = client.tokenDe("ana")
            repeat(2) { client.intento(ana, PROGRAMA_CORTA_EN_LA_MANO) }
            val r = client.postJson(ana, "/api/alumno/repaso")
            assertEquals(HttpStatusCode.OK, r.status)
            val repaso = jsonApi.decodeFromString<Repaso>(r.bodyAsText())
            assertEquals("gemini", repaso.origen)
            assertEquals(listOf("Vas a la despensa y coges la patata sin problemas."), repaso.loQueHacesBien)
            assertEquals(1, repaso.loQueTeCuesta.size)
            assertEquals("¿Qué tiene que pasar con la patata antes de poder cortarla?", repaso.consejo)

            // Gemini recibe sus órdenes hasta fallar, pero ni su nombre ni las notas del profesor
            val prompt = entorno.gemini.prompts.single()
            assertTrue("ejemplosDeFallo" in prompt && "corta ✗" in prompt, prompt)
            assertTrue("Ana" !in prompt && "instruccionDelProfesor\": \"" !in prompt, prompt)
            assertEquals(FormatoRespuesta.ESTUDIO, entorno.gemini.formatos.single())
            assertTrue("NUNCA le des la solución" in entorno.gemini.sistemas.single())
        }
    }

    @Test
    fun siGeminiDaLaSolucionSeCalculaConLosDatos() {
        val entorno = Entorno()
        entorno.gemini.respuesta = {
            """{"resumen":"Vas bien.","fortalezas":[],"dificultades":["Te falta orden."],
               |"recomendaciones":["Escribe: ve a la despensa, coge las patatas, ve a la encimera, deja las patatas, coge el cuchillo y corta."]}""".trimMargin()
        }
        conServidor(entorno) {
            val ana = client.tokenDe("ana")
            client.intento(ana, PROGRAMA_CORTA_EN_LA_MANO)
            val repaso = jsonApi.decodeFromString<Repaso>(client.postJson(ana, "/api/alumno/repaso").bodyAsText())
            assertEquals("datos", repaso.origen)
            assertTrue(repaso.loQueTeCuesta.single().startsWith("En «Cortar una patata» te has atascado"), repaso.loQueTeCuesta.toString())
            assertTrue("Todavía has jugado poco" in repaso.resumen, repaso.resumen)
        }
    }

    @Test
    fun sinMisionesJugadas409YElProfesorNoPuede() = conServidor {
        val ana = client.tokenDe("ana")
        val r = client.postJson(ana, "/api/alumno/repaso")
        assertEquals(HttpStatusCode.Conflict, r.status)
        assertTrue(MENSAJE_SIN_MISIONES_JUGADAS in r.bodyAsText())
        assertEquals(HttpStatusCode.Forbidden, client.postJson(client.tokenDe("profe"), "/api/alumno/repaso").status)
    }

    @Test
    fun noSePuedePedirOtroEnSeguida() {
        val entorno = Entorno(espera = Duration.ofMinutes(5))
        conServidor(entorno) {
            val ana = client.tokenDe("ana")
            client.intento(ana, PROGRAMA_CORTA_EN_LA_MANO)
            assertEquals(HttpStatusCode.OK, client.postJson(ana, "/api/alumno/repaso").status)
            val otra = client.postJson(ana, "/api/alumno/repaso")
            assertEquals(HttpStatusCode.TooManyRequests, otra.status)
            assertTrue(MENSAJE_REPASO_MUY_SEGUIDO in otra.bodyAsText())
        }
    }

    @Test
    fun elPdfEsElUltimoRepasoConNombreYFecha() = conServidor {
        val ana = client.tokenDe("ana")
        assertEquals(HttpStatusCode.NotFound, client.pdf(ana).status, MENSAJE_SIN_REPASO)
        client.intento(ana, PROGRAMA_CORTA_EN_LA_MANO)
        client.postJson(ana, "/api/alumno/repaso")

        val r = client.pdf(ana)
        assertEquals(HttpStatusCode.OK, r.status)
        assertEquals(ContentType.Application.Pdf, r.headers[HttpHeaders.ContentType]?.let(ContentType::parse))
        val disposicion = assertNotNull(r.headers[HttpHeaders.ContentDisposition])
        assertTrue(Regex("""attachment; filename="?Repaso_Ana_\d{4}-\d{2}-\d{2}\.pdf"?""").matches(disposicion), disposicion)
        val bytes = r.bodyAsBytes()
        val texto = String(bytes, Charsets.ISO_8859_1)
        assertTrue(texto.startsWith("%PDF-1.4") && texto.trimEnd().endsWith("%%EOF"))
        assertTrue("(Repaso de tus misiones)" in texto && "Lo que te cuesta" in texto, "el texto va sin comprimir")
        assertTrue("Cortar una patata" in texto)
        // otro alumno no tiene el repaso de ana
        assertEquals(HttpStatusCode.NotFound, client.pdf(client.tokenDe("luis")).status)
    }

    @Test
    fun nombreDelArchivoSinTildesNiSimbolos() {
        assertEquals("Repaso_Ana_Lopez_2026-11-29.pdf", nombreArchivoRepaso("Ana López", "2026-11-29"))
        assertEquals("Repaso_alumno_2026-11-29.pdf", nombreArchivoRepaso("¿?", "2026-11-29"))
    }

    @Test
    fun elFiltroRechazaLaSolucionYLasFlechas() {
        val bueno = ContenidoEstudio(
            "Has resuelto una misión.", listOf("Te atascas al cortar."), listOf("Coges bien la patata."),
            listOf("¿Qué tiene que tener el cocinero en la mano para cortar?"),
        )
        assertNull(GeneradorRepasos.motivoParaDescartar(bueno))
        assertNotNull(GeneradorRepasos.motivoParaDescartar(bueno.copy(dificultades = listOf("ve a la despensa → coge las patatas ✗"))))
        assertNotNull(GeneradorRepasos.motivoParaDescartar(bueno.copy(recomendaciones = listOf("a", "b"))))
    }
}
