package cocina.server

import cocina.server.misiones.BorradorMision
import cocina.server.misiones.BorradorNoValido
import cocina.server.misiones.ConversorMision
import cocina.server.misiones.GeneradorMisiones
import cocina.server.misiones.ObjetivoBorrador
import cocina.server.misiones.PasoBorrador
import cocina.server.misiones.Plantillas
import cocina.server.misiones.ResultadoMision
import cocina.server.plugins.jsonApi
import cocina.server.profesor.AgregadosAlumno
import cocina.server.profesor.Cuenta
import cocina.server.profesor.CuentaPaso
import cocina.server.tutor.FormatoRespuesta
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MisionesTest {
    private val ejemplo = GeneradorMisiones.EJEMPLO
    private fun json(texto: String) = jsonApi.parseToJsonElement(texto)

    // ── Conversión ───────────────────────────────────────────────────────

    @Test
    fun pinche1ComoBorradorCalculaLosCuandoSimulandoLaSolucion() {
        val mision = ConversorMision.convertir(ejemplo, "personal_0123abcd")
        val receta = mision.nivelJson.getValue("receta").jsonObject
        assertEquals("personal_0123abcd", receta.getValue("id").jsonPrimitive.content)
        assertEquals("personal", receta.getValue("rango").jsonPrimitive.content)
        assertEquals("tortilla", receta.getValue("mundo").jsonPrimitive.content)
        assertEquals(json("""["secuencia"]"""), receta.getValue("conceptos"))
        assertEquals(json("""["ir_a","coger","dejar","cortar"]"""), receta.getValue("instruccionesDisponibles"))
        assertEquals(json("""{"patatasCortadas":true,"manosVacias":true}"""), receta.getValue("objetivo"))
        assertEquals(JsonObject(emptyMap()), receta.getValue("mundoInicial"))
        assertEquals(json("""{"instrucciones":[]}"""), mision.nivelJson.getValue("programaInicial"))

        val cuando = receta.getValue("subobjetivos").jsonArray.map { it.jsonObject.getValue("cuando") }
        assertEquals(
            listOf(
                json("""{"cocinero.lugar":"despensa"}"""),
                json("""{"cocinero.manos":"patatas","patatas.posicion":"manos"}"""),
                json("""{"cocinero.lugar":"encimera"}"""),
                json("""{"cocinero.manos":{"no":"patatas"},"patatas.posicion":"encimera"}"""),
                json("""{"cocinero.manos":"cuchillo","cuchillo.posicion":"manos"}"""),
                json("""{"patatas.cortadas":true}"""),
                JsonPrimitive("objetivo"),
            ),
            cuando,
        )
        val primero = receta.getValue("subobjetivos").jsonArray[0].jsonObject
        assertEquals("paso_1", primero.getValue("id").jsonPrimitive.content)
        assertEquals("ve a la despensa", primero.getValue("ayuda").jsonPrimitive.content)
        assertFalse("oculto" in primero)
        assertEquals("true", receta.getValue("subobjetivos").jsonArray[2].jsonObject.getValue("oculto").jsonPrimitive.content)
        assertTrue(mision.nivel.simular(mision.nivel.solucion).objetivoCumplido)
    }

    @Test
    fun losNumerosSonMinimosYSiNadaCambiaSeUsaElSitio() {
        val mision = ConversorMision.convertir(Plantillas.DORAR, "personal_00000001")
        val subs = mision.nivelJson.getValue("receta").jsonObject.getValue("subobjetivos").jsonArray.map { it.jsonObject }
        val dorar = subs.first { it.getValue("texto").jsonPrimitive.content == "Dorar las patatas" }
        assertEquals(json("""{"sarten.coccionPatatas":{"min":6}}"""), dorar.getValue("cuando"))

        val conEspera = ejemplo.copy(
            acciones = ejemplo.acciones + "esperar",
            solucion = listOf(PasoBorrador("ir_a", lugar = "despensa"), PasoBorrador("esperar", segundos = 1)) + ejemplo.solucion.drop(1),
            subobjetivos = ejemplo.subobjetivos.map { it.copy(trasPaso = it.trasPaso + 1) } +
                ejemplo.subobjetivos[0].copy(texto = "Esperar", trasPaso = 2),
        )
        val espera = ConversorMision.convertir(conEspera, "personal_00000002").nivelJson
            .getValue("receta").jsonObject.getValue("subobjetivos").jsonArray.map { it.jsonObject }
            .first { it.getValue("texto").jsonPrimitive.content == "Esperar" }
        assertEquals(json("""{"cocinero.lugar":"despensa"}"""), espera.getValue("cuando"))
    }

    @Test
    fun siFaltaElUltimoVisibleSeAnadeConElObjetivo() {
        val sinFinal = ejemplo.copy(subobjetivos = ejemplo.subobjetivos.dropLast(1))
        val subs = ConversorMision.convertir(sinFinal, "personal_00000003").nivelJson
            .getValue("receta").jsonObject.getValue("subobjetivos").jsonArray
        assertEquals(7, subs.size)
        assertEquals(JsonPrimitive("objetivo"), subs.last().jsonObject.getValue("cuando"))
        assertEquals(ejemplo.titulo, subs.last().jsonObject.getValue("texto").jsonPrimitive.content)
    }

    @Test
    fun todasLasPlantillasSonValidas() {
        Plantillas.TODAS.forEach { ConversorMision.convertir(it, "personal_abcdef01") }
    }

    // ── Validación ───────────────────────────────────────────────────────

    private fun motivo(b: BorradorMision) =
        assertFailsWith<BorradorNoValido> { ConversorMision.convertir(b, "personal_00000000") }.message!!

    @Test
    fun rechazaUnaSolucionQueNoCumpleElObjetivo() {
        // Sin el último «dejar»: el cuchillo se queda en la mano.
        val m = motivo(ejemplo.copy(solucion = ejemplo.solucion.dropLast(1), subobjetivos = ejemplo.subobjetivos.dropLast(1)))
        assertTrue("no cumple el objetivo" in m, m)
    }

    @Test
    fun rechazaUnaSolucionQueFallaEnElSimulador() {
        // Corta con la patata en la mano.
        val m = motivo(ejemplo.copy(solucion = ejemplo.solucion.take(3) + PasoBorrador("cortar"), subobjetivos = ejemplo.subobjetivos.take(3)))
        assertTrue("paso 4 (cortar)" in m, m)
    }

    @Test
    fun rechazaBorradoresMalHechos() {
        assertTrue("estructura" in motivo(ejemplo.copy(acciones = ejemplo.acciones + "repetir")))
        assertTrue("no está en «acciones»" in motivo(ejemplo.copy(acciones = listOf("ir_a", "coger", "dejar"))))
        assertTrue("objetivo está vacío" in motivo(ejemplo.copy(objetivo = ObjetivoBorrador())))
        assertTrue("sin hacer nada" in motivo(ejemplo.copy(objetivo = ObjetivoBorrador(manosVacias = true))))
        assertTrue("«titulo» está vacío" in motivo(ejemplo.copy(titulo = "  ")))
        assertTrue("demasiado largo" in motivo(ejemplo.copy(titulo = "x".repeat(200))))
        assertTrue("inicio" in motivo(ejemplo.copy(inicio = "cocina_llena")))
        assertTrue("trasPaso" in motivo(ejemplo.copy(subobjetivos = ejemplo.subobjetivos + ejemplo.subobjetivos[0].copy(trasPaso = 99))))
        assertTrue("máximo 40" in motivo(ejemplo.copy(solucion = List(41) { PasoBorrador("ir_a", lugar = "mesa") })))
    }

    // ── Generador ────────────────────────────────────────────────────────

    private val sinFallos = AgregadosAlumno(0, 0, 0, 0, emptyList(), emptyList(), emptyList(), emptyList(), 0, emptyList(), null)

    private fun generador(gemini: GeminiFalso) = GeneradorMisiones(gemini, catalogoDePrueba())

    @Test
    fun siElBorradorFallaSeLePideAGeminiQueLoCorrija() = runBlocking {
        val respuestas = ArrayDeque(
            listOf(
                jsonApi.encodeToString(BorradorMision.serializer(), ejemplo.copy(solucion = ejemplo.solucion.dropLast(1))),
                jsonApi.encodeToString(BorradorMision.serializer(), ejemplo),
            ),
        )
        val gemini = GeminiFalso { respuestas.removeFirst() }
        val r = generador(gemini).desdeDescripcion("Una misión para cortar la patata", "personal_11111111")
        assertIs<ResultadoMision.Hecha>(r)
        assertTrue(r.conIa)
        assertEquals(2, gemini.prompts.size)
        assertTrue("Tu borrador falla: " in gemini.prompts[1], gemini.prompts[1])
        assertTrue("Corrígelo" in gemini.prompts[1])
        assertEquals(listOf(FormatoRespuesta.MISION, FormatoRespuesta.MISION), gemini.formatos.toList())
        assertTrue("EJEMPLO COMPLETO" in gemini.sistemas[0])
    }

    @Test
    fun siGeminiNuncaLoConsigueNoEsValida() = runBlocking {
        val gemini = GeminiFalso { """{"titulo":"x"}""" }
        val r = generador(gemini).desdeDescripcion("Una misión para cortar la patata", "personal_11111111")
        assertIs<ResultadoMision.NoValida>(r)
        assertEquals(4, gemini.prompts.size) // 1 + 3 correcciones
    }

    @Test
    fun sinGeminiLaDescripcionNoSePuedeHacer() = runBlocking {
        val r = generador(GeminiFalso { throw RuntimeException("sin red") }).desdeDescripcion("Cortar la patata", "personal_1")
        assertEquals(ResultadoMision.SinIa, r)
    }

    @Test
    fun sinGeminiElEstudioUsaLaPlantillaDeSuFalloMasFrecuente() = runBlocking {
        val datos = sinFallos.copy(
            fallos = 3,
            porTipoDeError = listOf(Cuenta("manos_ocupadas", 3)),
            porPaso = listOf(CuentaPaso("pinche_1_patata", 2, "manos_ocupadas", 3, "2")),
        )
        val r = generador(GeminiFalso { throw RuntimeException("sin red") }).desdeEstudio(datos, "personal_22222222")
        assertIs<ResultadoMision.Hecha>(r)
        assertFalse(r.conIa)
        assertEquals(Plantillas.MANOS, r.borrador)
    }

    @Test
    fun cadaFalloTieneSuPlantilla() {
        fun con(tipo: String, receta: String) = sinFallos.copy(porPaso = listOf(CuentaPaso(receta, 1, tipo, 1)))
        assertEquals(Plantillas.CORTAR, Plantillas.para(sinFallos))
        assertEquals(Plantillas.CORTAR, Plantillas.para(con("precondicion_no_cumplida", "pinche_1_patata")))
        assertEquals(Plantillas.HUEVOS, Plantillas.para(con("precondicion_no_cumplida", "pinche_2_huevos")))
        assertEquals(Plantillas.MANOS, Plantillas.para(con("manos_ocupadas", "pinche_2_huevos")))
        assertEquals(Plantillas.LUGAR, Plantillas.para(con("lugar_equivocado", "pinche_3_cocinar")))
        assertEquals(Plantillas.DORAR, Plantillas.para(con("precondicion_no_cumplida", "pinche_3_cocinar")))
    }
}
