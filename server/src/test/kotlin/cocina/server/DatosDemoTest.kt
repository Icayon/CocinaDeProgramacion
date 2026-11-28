package cocina.server

import cocina.server.demo.CargadorDemo
import cocina.server.demo.DatosDemo
import cocina.server.demo.PaqueteDemo
import cocina.server.demo.RepositorioDemo
import cocina.server.demo.ResultadoCarga
import cocina.server.demo.TABLAS_DE_ACTIVIDAD
import cocina.server.intentos.NuevoIntento
import cocina.server.plugins.jsonApi
import cocina.server.profesor.Estudio
import cocina.server.profesor.InstruccionProfesor
import cocina.server.profesor.OrigenEstudio
import cocina.server.profesor.ResumenClase
import cocina.server.routes.RespuestaLogin
import cocina.server.tutor.OrigenPista
import cocina.shared.TipoError
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Datos de demo: la historia, que la carga es idempotente y que la limpieza nunca borra usuarios. */
class DatosDemoTest {
    private val ahora = Instant.parse("2026-11-28T18:00:00Z")

    /** La demo sobre los mismos repositorios en memoria que usan las rutas (como en Tiger, mismas tablas). */
    private class RepositorioDemoEnMemoria(
        val intentos: RepositorioIntentosEnMemoria,
        val tutor: RepositorioTutorEnMemoria,
        val profesor: RepositorioProfesorEnMemoria,
    ) : RepositorioDemo {
        var guardados = 0

        override fun existeIntento(id: UUID) = intentos.intentos.any { it.id == id }

        override fun guardar(paquete: PaqueteDemo) {
            guardados++
            paquete.intentos.forEach { (intento, creadoEn) ->
                intentos.fechas[intento.id] = creadoEn
                intentos.intentos += intento
            }
            paquete.pistas.forEach { (pista, creadoEn) ->
                tutor.fechasPistas[pista.id] = creadoEn
                tutor.pistas += pista
            }
        }

        override fun borrarActividad(): Map<String, Int> {
            val filas = mapOf(
                "pistas" to tutor.pistas.size,
                "fallos" to intentos.intentos.count { it.fallo != null },
                "intentos" to intentos.intentos.size,
                "estudios" to profesor.estudiosGuardados.size,
                "instrucciones_profesor" to profesor.historialInstrucciones.size,
            )
            tutor.pistas.clear(); tutor.fechasPistas.clear(); tutor.instrucciones.clear()
            intentos.intentos.clear(); intentos.fechas.clear()
            profesor.estudiosGuardados.clear(); profesor.historialInstrucciones.clear()
            return filas
        }
    }

    private class Entorno {
        val usuarios = repositorioConUsuariosDePrueba()
        val intentos = RepositorioIntentosEnMemoria()
        val tutor = RepositorioTutorEnMemoria()
        val profesor = profesorDePrueba(usuarios, intentos, tutor)
        val repoProfesor = profesor.repositorio as RepositorioProfesorEnMemoria
        val demo = RepositorioDemoEnMemoria(intentos, tutor, repoProfesor)
        val cargador = CargadorDemo(demo, usuarios, catalogoDePrueba())
        fun idDe(usuario: String) = usuarios.buscarPorNombreUsuario(usuario)!!.id
        fun nombreDe(id: UUID) = usuarios.buscarPorId(id)!!.nombreUsuario
    }

    private fun paquete() = Entorno().let { e ->
        DatosDemo.generar(DatosDemo.ALUMNOS.associateWith { e.idDe(it) }, catalogoDePrueba(), ahora) to e
    }

    // ── La historia ──────────────────────────────────────────────────────

    @Test
    fun losTresAlumnosFallanEnElMismoPasoAlEmpezar() {
        val (paquete, e) = paquete()
        val primeros = paquete.intentos.map { it.intento }.groupBy { e.nombreDe(it.alumnoId) }.mapValues { it.value.first() }
        assertEquals(setOf("ana", "luis", "sara"), primeros.keys)
        for ((alumno, intento) in primeros) {
            assertEquals(TipoError.VASO_DERRAMADO, intento.fallo?.tipo, alumno)
            assertEquals(3, intento.fallo?.paso, alumno)
        }
    }

    @Test
    fun anaFallaPorPrecondicionesYAcabaResolviendo() {
        val (paquete, e) = paquete()
        val deAna = paquete.intentos.map { it.intento }.filter { e.nombreDe(it.alumnoId) == "ana" }
        assertTrue(deAna.count { it.fallo?.concepto == "precondiciones" } >= 4)
        assertTrue(deAna.last().exito)
    }

    @Test
    fun luisVaBienYSaraSeAtascaEnLaSegundaReceta() {
        val (paquete, e) = paquete()
        fun de(alumno: String) = paquete.intentos.map { it.intento }.filter { e.nombreDe(it.alumnoId) == alumno }
        val vaso = setOf(DatosDemo.VERTER, DatosDemo.MEDIR)
        val luisEnElVaso = de("luis").filter { it.recetaId in vaso }
        assertEquals(vaso, luisEnElVaso.filter { it.exito }.map { it.recetaId }.toSet())
        assertTrue(luisEnElVaso.count { it.fallo != null } <= 2)

        val saraMidiendo = de("sara").filter { it.recetaId == DatosDemo.MEDIR }
        assertTrue(saraMidiendo.size >= 4)
        assertTrue(saraMidiendo.none { it.exito })
        assertTrue(saraMidiendo.all { it.fallo?.tipo == TipoError.OBJETIVO_NO_CUMPLIDO && it.fallo?.concepto == "medir" })
    }

    @Test
    fun lasFechasSonDeLosUltimosDiasYLasPistasPredefinidas() {
        val (paquete, _) = paquete()
        assertTrue(paquete.intentos.all { it.creadoEn.isBefore(ahora) && it.creadoEn.isAfter(ahora.minus(Duration.ofDays(6))) })
        assertTrue(paquete.intentos.map { it.creadoEn }.toSet().size == paquete.intentos.size, "dos intentos con la misma fecha")
        assertTrue(paquete.pistas.isNotEmpty())
        assertTrue(paquete.pistas.all { it.pista.origen == OrigenPista.PREDEFINIDA })
        val idsFallidos = paquete.intentos.filter { it.intento.fallo != null }.map { it.intento.id }.toSet()
        assertTrue(paquete.pistas.all { it.pista.intentoId in idsFallidos })
        assertEquals(setOf(1, 2, 3), paquete.pistas.map { it.pista.nivel }.toSet()) // pistas que van a más
    }

    @Test
    fun generarDosVecesDaLosMismosIds() {
        val (uno, e) = paquete()
        val dos = DatosDemo.generar(DatosDemo.ALUMNOS.associateWith { e.idDe(it) }, catalogoDePrueba(), ahora.plusSeconds(86_400))
        assertEquals(uno.intentos.map { it.intento.id }, dos.intentos.map { it.intento.id })
        assertEquals(DatosDemo.ID_MARCA, uno.intentos.first().intento.id)
    }

    // ── Carga idempotente ────────────────────────────────────────────────

    @Test
    fun cargarDosVecesNoDuplicaNada() {
        val e = Entorno()
        val primera = assertIs<ResultadoCarga.Cargada>(e.cargador.cargarSiFalta(ahora))
        val intentos = e.intentos.intentos.size
        val pistas = e.tutor.pistas.size
        assertEquals(primera.intentos, intentos)

        assertEquals(ResultadoCarga.YaEstaba, e.cargador.cargarSiFalta(ahora.plusSeconds(3_600)))
        assertEquals(intentos, e.intentos.intentos.size)
        assertEquals(pistas, e.tutor.pistas.size)
        assertEquals(1, e.demo.guardados)
    }

    @Test
    fun sinLosUsuariosDePruebaNoCargaNada() {
        val e = Entorno()
        e.usuarios.borrar("sara")
        assertEquals(ResultadoCarga.FaltanUsuarios(listOf("sara")), e.cargador.cargarSiFalta(ahora))
        assertTrue(e.intentos.intentos.isEmpty())
    }

    // ── Limpieza ─────────────────────────────────────────────────────────

    @Test
    fun laLimpiezaNuncaTocaLaTablaDeUsuarios() {
        assertFalse("usuarios" in TABLAS_DE_ACTIVIDAD)
        assertEquals(setOf("pistas", "fallos", "intentos", "estudios", "instrucciones_profesor"), TABLAS_DE_ACTIVIDAD.toSet())
    }

    @Test
    fun recargarBorraLasPruebasAnterioresPeroNoLosUsuarios() {
        val e = Entorno()
        val usuariosAntes = nombresDePrueba().map { e.usuarios.buscarPorNombreUsuario(it) }
        // Filas de pruebas de fases anteriores: un intento suelto, la instrucción de ana y un estudio.
        val intentoViejo = UUID.randomUUID()
        e.intentos.guardar(NuevoIntento(intentoViejo, e.idDe("ana"), DatosDemo.VERTER, "{}", "{}", true, null))
        e.repoProfesor.guardarInstruccion(InstruccionProfesor(e.idDe("ana"), e.idDe("profe"), "Frases cortas", ahora))
        e.repoProfesor.guardarEstudio(
            Estudio(UUID.randomUUID(), e.idDe("ana"), e.idDe("profe"), OrigenEstudio.DATOS, "r", listOf(), listOf(), listOf("x"), ahora),
            "{}",
        )
        e.cargador.cargarSiFalta(ahora)

        val (borradas, resultado) = e.cargador.recargar(ahora.plusSeconds(86_400))

        assertIs<ResultadoCarga.Cargada>(resultado)
        assertEquals(1, borradas["instrucciones_profesor"])
        assertEquals(1, borradas["estudios"])
        assertTrue(e.intentos.intentos.none { it.id == intentoViejo })
        assertTrue(e.repoProfesor.instruccionesActuales().isEmpty())
        assertNull(e.tutor.instruccionesDe(e.idDe("ana")))
        assertTrue(e.repoProfesor.estudios(e.idDe("ana")).isEmpty())
        // Los usuarios siguen todos, con el mismo id y la misma contraseña.
        assertEquals(usuariosAntes, nombresDePrueba().map { e.usuarios.buscarPorNombreUsuario(it) })
        // Y la demo está otra vez, una sola vez.
        assertEquals(resultado.intentos, e.intentos.intentos.size)
    }

    // ── Lo que ve el profesor ────────────────────────────────────────────

    @Test
    fun conLaDemoCargadaElResumenDeClaseMuestraElPasoEnElQueFallanTodos() {
        val e = Entorno()
        e.cargador.cargarSiFalta(ahora)
        testApplication {
            application {
                moduloDePrueba(auth = authDePrueba(e.usuarios), intentos = e.intentos, tutor = tutorDePrueba(repositorio = e.tutor), profesor = e.profesor)
            }
            val login = client.post("/api/auth/login") {
                contentType(ContentType.Application.Json)
                setBody("""{"usuario":"profe","contrasena":"Cocina-Profe-2026"}""")
            }
            val token = jsonApi.decodeFromString<RespuestaLogin>(login.bodyAsText()).token
            val clase = jsonApi.decodeFromString<ResumenClase>(
                client.get("/api/profesor/clase") { header(HttpHeaders.Authorization, "Bearer $token") }.bodyAsText(),
            )

            val verter = clase.recetas.single { it.recetaId == DatosDemo.VERTER }
            assertEquals(3, verter.alumnosQueLaIntentan)
            assertEquals(3, verter.alumnosQueLaResuelven)
            val masRepetido = verter.fallosMasRepetidos.first()
            assertEquals(TipoError.VASO_DERRAMADO, masRepetido.tipo)
            assertEquals(3, masRepetido.paso)
            assertEquals(3, masRepetido.alumnos)

            val medir = clase.recetas.single { it.recetaId == DatosDemo.MEDIR }
            assertEquals(2, medir.alumnosQueLaIntentan)
            assertEquals(1, medir.alumnosQueLaResuelven)
            val atasco = assertNotNull(medir.fallosMasRepetidos.firstOrNull())
            assertEquals(TipoError.OBJETIVO_NO_CUMPLIDO, atasco.tipo)
            assertEquals(2, atasco.alumnos)
        }
    }

    @Test
    fun enLaTortillaLosTresQuemanLasPatatasEnElMismoBloque() {
        val e = Entorno()
        e.cargador.cargarSiFalta(ahora)
        val clase = cocina.server.profesor.resumirClase(
            e.usuarios.listarAlumnos().map { it.id }.toSet(),
            e.repoProfesor.intentos(null), e.repoProfesor.fallos(null), catalogoDePrueba(),
        )
        val bucles = clase.recetas.single { it.recetaId == DatosDemo.T3 }
        assertEquals(3, bucles.alumnosQueLaIntentan)
        assertEquals(2, bucles.alumnosQueLaResuelven) // sara sigue atascada
        val atasco = bucles.fallosMasRepetidos.first()
        assertEquals(TipoError.COMIDA_QUEMADA, atasco.tipo)
        assertEquals("6.1", atasco.bloque)
        assertEquals(3, atasco.alumnos)
        assertTrue(atasco.veces >= 4)
        // las cinco misiones salen en el panel con algún intento
        for (id in listOf(DatosDemo.T1, DatosDemo.T2, DatosDemo.T3, DatosDemo.T4, DatosDemo.T5)) {
            assertTrue(clase.recetas.single { it.recetaId == id }.alumnosQueLaIntentan > 0, id)
        }
    }

    @Test
    fun laPistaDeRepetir3VecesExplicaLosBuclesSinDarLaSolucion() {
        val (paquete, e) = paquete()
        val repetir3 = paquete.intentos.map { it.intento }.single {
            e.nombreDe(it.alumnoId) == "ana" && it.recetaId == DatosDemo.T3 && it.fallo?.tipo == TipoError.OBJETIVO_NO_CUMPLIDO
        }
        assertEquals("bucle", repetir3.fallo?.concepto)
        val pista = paquete.pistas.single { it.pista.intentoId == repetir3.id }.pista
        assertTrue("bucles" in pista.texto, pista.texto)
        assertEquals(emptySet(), cocina.server.tutor.instruccionesNombradas(pista.texto, cocina.shared.MUNDO_TORTILLA))
    }

    private fun nombresDePrueba() = cocina.server.usuarios.UsuariosDePrueba.lista.map { it.usuario }
}
