package cocina.server

import cocina.server.intentos.IntentoFallido
import cocina.server.tutor.OrigenPista
import cocina.server.tutor.Predefinidas
import cocina.server.tutor.Tutor
import cocina.server.tutor.instruccionesNombradas
import cocina.server.tutor.motivoParaDescartar
import cocina.server.tutor.nivelDePista
import cocina.shared.Instrucciones
import cocina.shared.TipoError
import cocina.shared.jsonCocina
import kotlinx.coroutines.runBlocking
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

/** El tutor sin servidor: niveles, prompt, filtro anti-solución y pistas predefinidas. */
class TutorTest {
    private val nivel = catalogoDePrueba().buscar("verter_200ml")!!
    private val intento = IntentoFallido(
        intentoId = UUID.randomUUID(),
        programaJson = jsonCocina.encodeToString(nivel.programaInicial),
        tipo = TipoError.VASO_DERRAMADO,
        paso = 3,
        mensaje = "Has inclinado el vaso fuera de la cazuela y el agua se ha derramado.",
    )

    private fun pista(gemini: GeminiFalso, fallos: Int = 1, profesor: String? = null, tutor: Tutor = Tutor(gemini)) =
        runBlocking { tutor.pista(nivel, intento, fallos, profesor) }

    // ── Niveles ──────────────────────────────────────────────────────────

    @Test
    fun elNivelSubeConLosFallos() {
        assertEquals(listOf(1, 1, 2, 2, 3, 3, 3), listOf(1, 2, 3, 4, 5, 6, 20).map(::nivelDePista))
    }

    @Test
    fun elPromptLlevaLaRecetaElProgramaElErrorYElNivel() {
        val gemini = GeminiFalso()
        val resultado = pista(gemini, fallos = 3)
        assertEquals(2, resultado.nivel)
        assertEquals(OrigenPista.GEMINI, resultado.origen)

        val prompt = gemini.prompts.single()
        assertTrue("RECETA: Echa 200 ml de agua en la cazuela" in prompt, prompt)
        assertTrue("la cazuela con 200 ml de agua, el vaso en la mesa, la mano en reposo" in prompt, prompt)
        assertTrue("1. moverMano(vaso)" in prompt && "4. inclinarMano" in prompt, prompt)
        assertTrue("ERROR (vaso_derramado): Has inclinado el vaso fuera de la cazuela" in prompt, prompt)
        assertTrue("PASO DONDE FALLA: 4" in prompt, prompt) // el índice 3 es el paso 4 para el alumno
        assertTrue("NIVEL DE PISTA: 2" in prompt, prompt)
        assertTrue("INSTRUCCIONES DEL PROFESOR" !in prompt, "sin instrucciones no hay sección")
        // La solución nunca va en el prompt: Gemini no la necesita.
        assertTrue("5. inclinarMano" !in prompt)
    }

    @Test
    fun laInstruccionDeSistemaProhibeDarLaSolucion() {
        val gemini = GeminiFalso()
        pista(gemini)
        val sistema = gemini.sistemas.single()
        assertTrue("NUNCA escribas el programa corregido ni la secuencia de instrucciones correcta" in sistema)
        assertTrue("Como mucho puedes nombrar UNA instrucción" in sistema)
        assertTrue("secuencia, precondiciones" in sistema)
    }

    @Test
    fun lasInstruccionesDelProfesorVanEnElPrompt() {
        val gemini = GeminiFalso()
        pista(gemini, profesor = "Le cuesta leer: frases muy cortas y con ejemplos de la cocina de casa.")
        val prompt = gemini.prompts.single()
        assertTrue("INSTRUCCIONES DEL PROFESOR PARA ESTE ALUMNO:" in prompt, prompt)
        assertTrue("Le cuesta leer: frases muy cortas" in prompt, prompt)
    }

    // ── Respuestas de Gemini ─────────────────────────────────────────────

    @Test
    fun usaLaPistaYElConceptoDeGemini() {
        val gemini = GeminiFalso { """{"pista":"  ¿Qué pasa si sueltas algo en el aire?  ","concepto":"precondiciones"}""" }
        val resultado = pista(gemini)
        assertEquals("¿Qué pasa si sueltas algo en el aire?", resultado.texto)
        assertEquals("precondiciones", resultado.concepto)
        assertEquals(OrigenPista.GEMINI, resultado.origen)
    }

    @Test
    fun unConceptoQueNoEsDeLaRecetaSeCambiaPorElDelError() {
        val resultado = pista(GeminiFalso { """{"pista":"¿Dónde cae el agua?","concepto":"bucles"}""" })
        assertEquals("secuencia", resultado.concepto)
        assertEquals(OrigenPista.GEMINI, resultado.origen)
    }

    @Test
    fun unaPistaConLaSolucionSeDescarta() {
        val solucion = "Primero mueve la mano a la cazuela, después inclina el vaso, espera 4 segundos y endereza."
        val resultado = pista(GeminiFalso { """{"pista":"$solucion","concepto":"secuencia"}""" }, fallos = 5)
        assertEquals(OrigenPista.PREDEFINIDA, resultado.origen)
        assertEquals(Predefinidas.para(TipoError.VASO_DERRAMADO, 3, 3), resultado.texto)
        assertEquals(3, resultado.nivel)
    }

    @Test
    fun siGeminiFallaSaleLaPredefinida() {
        val resultado = pista(GeminiFalso { error("503 UNAVAILABLE") })
        assertEquals(OrigenPista.PREDEFINIDA, resultado.origen)
        assertEquals(Predefinidas.para(TipoError.VASO_DERRAMADO, 1, 3), resultado.texto)
        assertEquals("secuencia", resultado.concepto)
    }

    @Test
    fun siGeminiTardaDemasiadoSaleLaPredefinida() {
        val lento = GeminiFalso {
            Thread.sleep(5_000)
            """{"pista":"tarde","concepto":"secuencia"}"""
        }
        val inicio = System.nanoTime()
        val resultado = pista(lento, tutor = Tutor(lento, tiempoMaximo = 200.milliseconds))
        val ms = (System.nanoTime() - inicio) / 1_000_000
        assertEquals(OrigenPista.PREDEFINIDA, resultado.origen)
        assertTrue(ms < 2_000, "no debe esperar a Gemini: ha tardado $ms ms")
    }

    @Test
    fun unaRespuestaQueNoEsJsonOVaciaSaleLaPredefinida() {
        for (respuesta in listOf("esto no es json", """{"pista":"   ","concepto":"secuencia"}""", """{"concepto":"secuencia"}""")) {
            assertEquals(OrigenPista.PREDEFINIDA, pista(GeminiFalso { respuesta }).origen, respuesta)
        }
    }

    // ── Filtro anti-solución ─────────────────────────────────────────────

    @Test
    fun reconoceLasInstruccionesPorNombreYPorVerbo() {
        assertEquals(setOf(Instrucciones.INCLINAR_MANO), instruccionesNombradas("Revisa el paso 4: ¿usas inclinarMano demasiado pronto?"))
        assertEquals(
            setOf(Instrucciones.MOVER_MANO, Instrucciones.INCLINAR_MANO, Instrucciones.ESPERAR),
            instruccionesNombradas("Lleva el vaso, inclínalo y espera."),
        )
        assertEquals(setOf(Instrucciones.LEVANTAR_MANO), instruccionesNombradas("¿Lo has LEVANTADO antes?"))
        // "abajo" no es "bajar", "cazuela" y "vaso" no son instrucciones.
        assertEquals(emptySet(), instruccionesNombradas("¿Está el vaso abajo, en la cazuela?"))
    }

    @Test
    fun descartaLasPistasQueNombranTresInstruccionesOMas() {
        assertNull(motivoParaDescartar("Revisa el paso 4: ¿la mano ya está sobre la cazuela cuando inclinas el vaso?"))
        assertNull(motivoParaDescartar("Antes de inclinar, ¿has movido la mano?"))
        assertNotNull(motivoParaDescartar("Coge el vaso, súbelo e inclínalo sobre la cazuela."))
        assertNotNull(motivoParaDescartar("moverMano, inclinarMano, esperar"))
        assertNotNull(motivoParaDescartar("x".repeat(401)))
    }

    @Test
    fun lasPredefinidasExistenParaCadaErrorYNivelYPasanElFiltro() {
        for (tipo in TipoError.entries) {
            for (nivelPista in 1..3) {
                val texto = Predefinidas.para(tipo, nivelPista, paso = 3)
                assertTrue(texto.isNotBlank())
                assertNull(motivoParaDescartar(texto), "$tipo nivel $nivelPista: $texto")
                if (nivelPista < 3) assertEquals(emptySet(), instruccionesNombradas(texto), "$tipo nivel $nivelPista: $texto")
                assertTrue("{paso}" !in texto)
            }
        }
        assertTrue("paso 4" in Predefinidas.para(TipoError.VASO_ROTO, 3, paso = 3))
    }
}
