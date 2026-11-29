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
            assertEquals(DatosDemo.PATATA, intento.recetaId, alumno)
            assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, intento.fallo?.tipo, alumno)
            assertEquals(3, intento.fallo?.paso, alumno) // cortar con la patata en la mano
        }
    }

    @Test
    fun anaFallaVariasVecesYAcabaResolviendoLasTres() {
        val (paquete, e) = paquete()
        val deAna = paquete.intentos.map { it.intento }.filter { e.nombreDe(it.alumnoId) == "ana" }
        // corta con la patata en la mano, luego sin cuchillo y al final se queda con el cuchillo
        assertEquals(
            listOf(TipoError.PRECONDICION_NO_CUMPLIDA, TipoError.OBJETO_NO_DISPONIBLE, TipoError.OBJETIVO_NO_CUMPLIDO),
            deAna.filter { it.recetaId == DatosDemo.PATATA }.mapNotNull { it.fallo?.tipo },
        )
        val cocinar = deAna.filter { it.recetaId == DatosDemo.COCINAR }
        assertEquals(2, cocinar.count { it.fallo?.tipo == TipoError.PRECONDICION_NO_CUMPLIDA }) // huevo sin dorar
        assertTrue(cocinar.any { it.fallo?.tipo == TipoError.OBJETIVO_NO_CUMPLIDO && "sal" in it.fallo!!.mensaje })
        val todas = setOf(DatosDemo.PATATA, DatosDemo.HUEVOS, DatosDemo.COCINAR)
        assertEquals(todas, deAna.filter { it.exito }.map { it.recetaId }.toSet())
        assertTrue(deAna.last().exito)
    }

    @Test
    fun luisVaBienYSaraSeAtascaEnLosHuevos() {
        val (paquete, e) = paquete()
        fun de(alumno: String) = paquete.intentos.map { it.intento }.filter { e.nombreDe(it.alumnoId) == alumno }
        val todas = setOf(DatosDemo.PATATA, DatosDemo.HUEVOS, DatosDemo.COCINAR)
        assertEquals(todas, de("luis").filter { it.exito }.map { it.recetaId }.toSet())
        assertTrue(de("luis").count { it.fallo != null } <= 2)

        assertEquals(setOf(DatosDemo.PATATA), de("sara").filter { it.exito }.map { it.recetaId }.toSet())
        val saraBatiendo = de("sara").filter { it.recetaId == DatosDemo.HUEVOS }
        assertTrue(saraBatiendo.size >= 4)
        assertTrue(saraBatiendo.none { it.exito })
        val mensajes = saraBatiendo.map { it.fallo!!.mensaje }
        assertTrue(mensajes.any { "en la mano" in it }, mensajes.toString())
        assertTrue(mensajes.any { "nevera está cerrada" in it }, mensajes.toString())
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
        e.intentos.guardar(NuevoIntento(intentoViejo, e.idDe("ana"), DatosDemo.PATATA, "{}", "{}", true, null))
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


            val patata = clase.recetas.single { it.recetaId == DatosDemo.PATATA }
            assertEquals(3, patata.alumnosQueLaIntentan)
            assertEquals(3, patata.alumnosQueLaResuelven)
            val masRepetido = patata.fallosMasRepetidos.first()
            assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, masRepetido.tipo)
            assertEquals(3, masRepetido.paso)
            assertEquals(3, masRepetido.alumnos)

            val huevos = clase.recetas.single { it.recetaId == DatosDemo.HUEVOS }
            assertEquals(3, huevos.alumnosQueLaIntentan)
            assertEquals(2, huevos.alumnosQueLaResuelven) // sara sigue atascada
            val atasco = assertNotNull(huevos.fallosMasRepetidos.firstOrNull())
            assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, atasco.tipo) // batir con los huevos en la mano
            assertEquals(2, atasco.alumnos)

            val cocinar = clase.recetas.single { it.recetaId == DatosDemo.COCINAR }
            assertEquals(2, cocinar.alumnosQueLaIntentan)
            assertEquals(2, cocinar.alumnosQueLaResuelven)
            assertEquals(2, cocinar.fallosMasRepetidos.first().alumnos) // los dos echan el huevo sin dorar
        }
    }

    @Test
    fun laPistaDeLaSalNoDaLaSolucion() {
        val (paquete, e) = paquete()
        val sinSal = paquete.intentos.map { it.intento }.single {
            e.nombreDe(it.alumnoId) == "ana" && it.recetaId == DatosDemo.COCINAR && it.fallo?.tipo == TipoError.OBJETIVO_NO_CUMPLIDO
        }
        assertEquals("secuencia", sinSal.fallo?.concepto)
        val pista = paquete.pistas.single { it.pista.intentoId == sinSal.id }.pista
        assertEquals(2, pista.nivel)
        assertEquals(emptySet(), cocina.server.tutor.instruccionesNombradas(pista.texto, cocina.shared.MUNDO_TORTILLA))
    }

    private fun nombresDePrueba() = cocina.server.usuarios.UsuariosDePrueba.lista.map { it.usuario }
}
