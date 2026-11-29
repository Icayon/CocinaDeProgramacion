package cocina.server

import cocina.server.intentos.IntentoFallido
import cocina.server.tutor.OrigenPista
import cocina.server.tutor.Predefinidas
import cocina.server.tutor.Tutor
import cocina.server.tutor.instruccionesNombradas
import cocina.server.tutor.motivoParaDescartar
import cocina.server.tutor.nivelDePista
import cocina.shared.AccionesTortilla
import cocina.shared.Instrucciones
import cocina.shared.MUNDO_TORTILLA
import cocina.shared.MUNDO_VASO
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
    private val nivel = nivelVasoDePrueba()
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
        // En la tortilla no hay vaso: sus errores nunca salen allí.
        val porMundo = mapOf(
            MUNDO_VASO to TipoError.entries,
            MUNDO_TORTILLA to TipoError.entries.filterNot { it == TipoError.VASO_ROTO || it == TipoError.VASO_DERRAMADO },
        )
        for ((mundo, tipos) in porMundo) {
            for (tipo in tipos) {
                for (nivelPista in 1..3) {
                    val texto = Predefinidas.para(tipo, nivelPista, paso = 3, mundo = mundo, bloque = "6.1".takeIf { mundo == MUNDO_TORTILLA })
                    assertTrue(texto.isNotBlank())
                    assertNull(motivoParaDescartar(texto, mundo), "$mundo $tipo nivel $nivelPista: $texto")
                    if (nivelPista < 3) assertEquals(emptySet(), instruccionesNombradas(texto, mundo), "$mundo $tipo nivel $nivelPista: $texto")
                    assertTrue("{donde}" !in texto)
                }
            }
        }
        assertTrue("paso 4" in Predefinidas.para(TipoError.VASO_ROTO, 3, paso = 3))
        assertTrue("el bloque 6.1" in Predefinidas.para(TipoError.COMIDA_QUEMADA, 3, paso = 9, mundo = MUNDO_TORTILLA, bloque = "6.1"))
        assertTrue("cocinero" in Predefinidas.para(TipoError.OBJETIVO_NO_CUMPLIDO, 1, null, MUNDO_TORTILLA))
    }

    @Test
    fun lasPistasDeEstructuraExplicanElConceptoSinDarLaSolucion() {
        val casos = mapOf("bucle" to listOf("repetir_hasta"), "condicion" to listOf("si", "repetir_hasta"), "funcion" to listOf("aprender", "usar_receta"))
        assertEquals(casos.keys, Predefinidas.conceptosDeEstructura)
        for ((concepto, faltan) in casos) {
            val textos = (1..3).map { Predefinidas.para(TipoError.OBJETIVO_NO_CUMPLIDO, it, null, MUNDO_TORTILLA, null, faltan) }
            val palabra = mapOf("bucle" to "bucle", "condicion" to "condici", "funcion" to "funci")
            assertTrue(textos.all { palabra.getValue(concepto) in it.lowercase() }, "$concepto: $textos")
            // ninguna nombra acciones (ni da bloques que poner)
            textos.forEach { assertEquals(emptySet(), instruccionesNombradas(it, MUNDO_TORTILLA), it) }
            assertTrue(textos.none { "{" in it })
        }
    }

    @Test
    fun elFiltroReconoceLasAccionesDeLaTortilla() {
        assertEquals(
            setOf(AccionesTortilla.IR_A, AccionesTortilla.COGER, AccionesTortilla.ECHAR),
            instruccionesNombradas("Ve a la despensa, coge el aceite y échalo.", MUNDO_TORTILLA),
        )
        assertEquals(setOf(AccionesTortilla.DAR_LA_VUELTA), instruccionesNombradas("¿Está cuajada antes de voltearla?", MUNDO_TORTILLA))
        assertEquals(setOf(AccionesTortilla.REMOVER), instruccionesNombradas("¿Cuántas veces remueves?", MUNDO_TORTILLA))
        assertNotNull(motivoParaDescartar("Ve al fogón, enciende el fuego, coge el aceite y échalo.", MUNDO_TORTILLA))
        assertNull(motivoParaDescartar("¿Dónde está el cocinero cuando usa echar?", MUNDO_TORTILLA))
        // en el vaso, las raíces son las de antes
        assertEquals(emptySet(), instruccionesNombradas("¿Cuántas veces remueves?"))
    }

    @Test
    fun elPromptDeLaTortillaNumeraLosBloquesYDiceDondeFalla() {
        val bucles = nivelBuclesDePrueba()
        val fallo = IntentoFallido(
            intentoId = UUID.randomUUID(),
            programaJson = jsonCocina.encodeToString(bucles.programaInicial),
            tipo = TipoError.COMIDA_QUEMADA,
            paso = 10,
            mensaje = "Las patatas han estado demasiado tiempo al fuego y se han quemado.",
        )
        val gemini = GeminiFalso { """{"pista":"¿Cómo sabe el cocinero cuándo parar?","concepto":"bucle"}""" }
        val resultado = runBlocking { Tutor(gemini).pista(bucles, fallo, 1, null) }
        val prompt = gemini.prompts.single()
        assertTrue("6. repetir(6 veces)" in prompt && "   6.1. remover" in prompt, prompt)
        assertTrue("BLOQUE DONDE FALLA: 6.1 (en la vuelta 6 del bucle)" in prompt, prompt)
        assertTrue("acabar con las patatas doradas, usando repetir_hasta" in prompt, prompt)
        assertEquals(OrigenPista.GEMINI, resultado.origen)
        assertEquals("bucle", resultado.concepto)
        // con 5 fallos y Gemini sin responder, la predefinida de nivel 3 dice qué bloque revisar
        val predefinida = runBlocking { Tutor(GeminiFalso { "no" }).pista(bucles, fallo, 5, null) }
        assertTrue("el bloque 6.1" in predefinida.texto, predefinida.texto)
        assertTrue("bloques dentro de otros" in gemini.sistemas.single())
    }

    @Test
    fun elPromptDeLaPatataDiceQueHayQueAcabarConLasManosVacias() {
        val patata = catalogoDePrueba().buscar(PATATA)!!
        val fallo = IntentoFallido(
            UUID.randomUUID(), PROGRAMA_CORTA_EN_LA_MANO, TipoError.PRECONDICION_NO_CUMPLIDA, 3,
            "Tengo las patatas en la mano: así no puedo cortarlas. Primero déjalas en la tabla.",
        )
        val gemini = GeminiFalso()
        runBlocking { Tutor(gemini).pista(patata, fallo, 1, null) }
        val prompt = gemini.prompts.single()
        assertTrue("acabar con las patatas cortadas, las manos vacías" in prompt, prompt)
        assertTrue("4. cortar" in prompt, prompt)
    }

    @Test
    fun siFaltaLaEstructuraElPromptLoDiceYLaPredefinidaExplicaElConcepto() {
        val bucles = nivelBuclesDePrueba()
        val repetir3 = bucles.programaInicial.instrucciones.map { if (it.nombre == "repetir") it.copy(veces = 3) else it }
        val fallo = IntentoFallido(
            UUID.randomUUID(), jsonCocina.encodeToString(cocina.shared.Programa(repetir3)), TipoError.OBJETIVO_NO_CUMPLIDO, null,
            "La receta sale bien, pero esta misión es para practicar los bucles: usa «repetir hasta».",
        )
        val gemini = GeminiFalso { "esto no es json" } // Gemini falla: sale la predefinida
        val resultado = runBlocking { Tutor(gemini).pista(bucles, fallo, 1, null) }
        assertTrue("FALTA USAR: repetir_hasta" in gemini.prompts.single())
        assertEquals(OrigenPista.PREDEFINIDA, resultado.origen)
        assertEquals(Predefinidas.para(TipoError.OBJETIVO_NO_CUMPLIDO, 1, null, MUNDO_TORTILLA, null, listOf("repetir_hasta")), resultado.texto)
        assertTrue("bucles" in resultado.texto)
        assertEquals("bucle", resultado.concepto)
    }
}
