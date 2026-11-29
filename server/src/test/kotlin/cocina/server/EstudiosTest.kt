package cocina.server

import cocina.server.profesor.AgregadosAlumno
import cocina.server.profesor.ContenidoEstudio
import cocina.server.profesor.CuentaPaso
import cocina.server.profesor.DatosRecetaAlumno
import cocina.server.profesor.EjemploFallo
import cocina.server.profesor.GeneradorEstudios
import cocina.server.profesor.conNombre
import cocina.server.profesor.estudioDeDatos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** El estudio para el profesor: lo que falla (con su patrón), lo que hace bien y una recomendación. */
class EstudiosTest {

    private val bueno = ContenidoEstudio(
        resumen = "{alumno} falla al cortar la patata: nunca deja la patata en la tabla antes de coger el cuchillo.",
        dificultades = emptyList(),
        fortalezas = listOf("Va a la despensa y coge la patata sin problemas."),
        recomendaciones = listOf("Podrías pedirle que diga en voz alta qué lleva en la mano antes de coger una herramienta."),
    )

    @Test
    fun unEstudioComoElDelEjemploVale() {
        assertNull(GeneradorEstudios.motivoParaDescartar(bueno))
    }

    @Test
    fun unaSolaRecomendacionYPocosPuntos() {
        assertNotNull(GeneradorEstudios.motivoParaDescartar(bueno.copy(recomendaciones = List(2) { "Podrías hacer $it." })))
        assertNotNull(GeneradorEstudios.motivoParaDescartar(bueno.copy(dificultades = List(3) { "También falla en $it." })))
        assertNotNull(GeneradorEstudios.motivoParaDescartar(bueno.copy(fortalezas = List(4) { "Hace bien $it." })))
    }

    @Test
    fun conExclamacionesNoEsUnTonoSerio() {
        val motivo = GeneradorEstudios.motivoParaDescartar(bueno.copy(fortalezas = listOf("¡Muy bien con las secuencias!")))
        assertEquals("no es un tono serio (exclamaciones)", motivo)
    }

    @Test
    fun elNombreLoPoneElServidor() {
        val c = bueno.copy(fortalezas = listOf("El alumno coge la patata sin problemas.")).conNombre("Ana López")
        assertTrue(c.resumen.startsWith("Ana falla al cortar la patata"), c.resumen)
        assertEquals("Ana coge la patata sin problemas.", c.fortalezas.single())
    }

    @Test
    fun elPromptPideElPatronSinInventar() {
        val p = GeneradorEstudios.INSTRUCCION_DE_SISTEMA
        assertTrue("No inventes nada" in p)
        assertTrue("PATRÓN" in p && "ejemplosDeFallo" in p)
        assertTrue("{alumno}" in p, "Gemini no sabe el nombre: escribe la marca")
    }

    @Test
    fun sinIaDiceQueFallaComoYUnaRecomendacion() {
        val datos = AgregadosAlumno(
            intentos = 4, fallos = 2, recetasIntentadas = 1, recetasResueltas = 1,
            porReceta = listOf(DatosRecetaAlumno("pinche_1_patata", "Cortar una patata", 4, 2, true, 3)),
            porTipoDeError = emptyList(),
            porPaso = listOf(
                CuentaPaso(
                    "pinche_1_patata", 5, "manos_ocupadas", 2, bloque = "5", titulo = "Cortar una patata",
                    mensaje = "Tengo las manos ocupadas con las patatas. Primero déjalo.",
                ),
            ),
            porConcepto = emptyList(), pistasRecibidas = 0, pistasPorNivel = emptyList(), instruccionDelProfesor = null,
            ejemplosDeFallo = listOf(
                EjemploFallo(
                    "pinche_1_patata", "Cortar una patata", "5", null, 2,
                    listOf(listOf("ve a la despensa", "coge las patatas", "ve a la encimera (tabla)", "coge el cuchillo ✗")),
                ),
            ),
        )
        val e = estudioDeDatos(datos).conNombre("Ana")
        assertEquals(
            "Ana falla en «Cortar una patata», bloque 5: «Tengo las manos ocupadas con las patatas. Primero déjalo» (2 veces). " +
                "Por ejemplo: ve a la despensa → coge las patatas → ve a la encimera (tabla) → coge el cuchillo ✗.",
            e.resumen,
        )
        assertEquals(listOf("Resuelve «Cortar una patata» en 3 intentos."), e.fortalezas)
        assertEquals(1, e.recomendaciones.size)
        assertNull(GeneradorEstudios.motivoParaDescartar(e), "el estudio sin IA cumple las mismas reglas")
    }
}
