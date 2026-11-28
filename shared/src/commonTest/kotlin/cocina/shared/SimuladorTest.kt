package cocina.shared

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SimuladorTest {

    private val receta = Receta(
        id = "verter_200ml",
        titulo = "Echa 200 ml de agua en la cazuela",
        mundoInicial = Mundo(vaso = Vaso(ml = 250), cazuela = Cazuela(ml = 0)),
        objetivo = Objetivo(cazuelaMl = 200, vasoPosicion = PosicionVaso.MESA, manoPosicion = Lugar.REPOSO),
    )

    private fun mover(destino: String) = Instruccion(Instrucciones.MOVER_MANO, destino = destino)
    private fun esperar(segundos: Int) = Instruccion(Instrucciones.ESPERAR, segundos = segundos)
    private val abrir = Instruccion(Instrucciones.ABRIR_MANO)
    private val cerrar = Instruccion(Instrucciones.CERRAR_MANO)
    private val levantar = Instruccion(Instrucciones.LEVANTAR_MANO)
    private val bajar = Instruccion(Instrucciones.BAJAR_MANO)
    private val inclinar = Instruccion(Instrucciones.INCLINAR_MANO)
    private val enderezar = Instruccion(Instrucciones.ENDEREZAR_MANO)

    /** Coger el vaso, levantarlo y llevarlo a la cazuela. */
    private val cogerYLlevarALaCazuela = listOf(mover("vaso"), cerrar, levantar, mover("cazuela"))

    private val programaCorrecto = cogerYLlevarALaCazuela + listOf(
        inclinar, esperar(4), enderezar,
        mover("mesa"), bajar, abrir, mover("reposo"),
    )

    private fun correr(vararg instrucciones: Instruccion, en: Receta = receta) =
        ejecutar(en, Programa(instrucciones.toList()))

    private fun correr(instrucciones: List<Instruccion>, en: Receta = receta) =
        ejecutar(en, Programa(instrucciones))

    // --- Programa correcto -------------------------------------------------

    @Test
    fun elProgramaCorrectoVierte200mlYCumpleElObjetivo() {
        val traza = correr(programaCorrecto)

        assertTrue(traza.objetivoCumplido)
        assertNull(traza.error)
        assertEquals(programaCorrecto.size, traza.pasos.size)
        assertTrue(traza.pasos.all { it.error == null })
        assertEquals(200, traza.mundoFinal.cazuela.ml)
        assertEquals(50, traza.mundoFinal.vaso.ml)
        assertEquals(PosicionVaso.MESA, traza.mundoFinal.vaso.posicion)
        assertEquals(Lugar.REPOSO, traza.mundoFinal.mano.posicion)
        // Cada paso empieza donde acabó el anterior.
        traza.pasos.zipWithNext().forEach { (a, b) -> assertEquals(a.despues, b.antes) }
        assertEquals(receta.mundoInicial, traza.pasos.first().antes)
    }

    // --- Instrucciones -----------------------------------------------------

    @Test
    fun cerrarLaManoEnElVasoLoCoge() {
        val despues = correr(mover("vaso"), cerrar).mundoFinal
        assertEquals(Sujeto.VASO, despues.mano.sujeta)
        assertFalse(despues.mano.abierta)
        assertEquals(PosicionVaso.MANO, despues.vaso.posicion)
    }

    @Test
    fun cerrarLaManoLejosDelVasoNoCogeNada() {
        val traza = correr(mover("mesa"), cerrar)
        assertNull(traza.pasos.last().error)
        assertEquals(Sujeto.NADA, traza.mundoFinal.mano.sujeta)
        assertFalse(traza.mundoFinal.mano.abierta)
    }

    @Test
    fun cerrarLaManoYaCerradaEsPrecondicionNoCumplida() {
        val traza = correr(mover("vaso"), cerrar, cerrar)
        assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, traza.error?.tipo)
        assertEquals(2, traza.error?.paso)
    }

    @Test
    fun inclinarSinSujetarElVasoEsPrecondicionNoCumplida() {
        val traza = correr(mover("cazuela"), inclinar)
        assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, traza.error?.tipo)
        assertFalse(traza.mundoFinal.mano.inclinada)
    }

    @Test
    fun moverElVasoSinLevantarloEsArrastrarlo() {
        val traza = correr(mover("vaso"), cerrar, mover("cazuela"))
        assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, traza.error?.tipo)
        assertEquals("Estás arrastrando el vaso por la mesa: levántalo antes de moverlo.", traza.error?.mensaje)
        assertEquals(Lugar.VASO, traza.mundoFinal.mano.posicion)
    }

    @Test
    fun moverLaManoVaciaSinLevantarlaSePuede() {
        val traza = correr(mover("cazuela"), mover("vaso"))
        assertNull(traza.pasos.last().error)
        assertEquals(Lugar.VASO, traza.mundoFinal.mano.posicion)
    }

    @Test
    fun esperarConElVasoInclinadoSobreLaCazuelaVierte50mlPorSegundo() {
        val traza = correr(cogerYLlevarALaCazuela + listOf(inclinar, esperar(3)))
        assertEquals(150, traza.mundoFinal.cazuela.ml)
        assertEquals(100, traza.mundoFinal.vaso.ml)
    }

    @Test
    fun esperarNoVierteMasDeLoQueTieneElVaso() {
        val traza = correr(cogerYLlevarALaCazuela + listOf(inclinar, esperar(10)))
        assertEquals(250, traza.mundoFinal.cazuela.ml)
        assertEquals(0, traza.mundoFinal.vaso.ml)
    }

    @Test
    fun esperarSinInclinarNoVierteNada() {
        val traza = correr(cogerYLlevarALaCazuela + esperar(4))
        assertEquals(0, traza.mundoFinal.cazuela.ml)
        assertEquals(250, traza.mundoFinal.vaso.ml)
    }

    @Test
    fun dejarElVasoBajadoLoPoneEnLaMesa() {
        val despues = correr(mover("vaso"), cerrar, abrir).mundoFinal
        assertEquals(PosicionVaso.MESA, despues.vaso.posicion)
        assertEquals(Sujeto.NADA, despues.mano.sujeta)
    }

    // --- Fallos que paran la ejecución -------------------------------------

    @Test
    fun inclinarElVasoFueraDeLaCazuelaLoDerrama() {
        val traza = correr(mover("vaso"), cerrar, levantar, inclinar, mover("reposo"))
        assertEquals(TipoError.VASO_DERRAMADO, traza.error?.tipo)
        assertEquals(3, traza.error?.paso)
        assertEquals(4, traza.pasos.size) // el último paso no llega a ejecutarse
        assertEquals(0, traza.mundoFinal.vaso.ml)
    }

    @Test
    fun moverElVasoInclinadoFueraDeLaCazuelaLoDerrama() {
        val traza = correr(cogerYLlevarALaCazuela + listOf(inclinar, esperar(1), mover("mesa")))
        assertEquals(TipoError.VASO_DERRAMADO, traza.error?.tipo)
        assertEquals(50, traza.mundoFinal.cazuela.ml)
        assertEquals(0, traza.mundoFinal.vaso.ml)
    }

    @Test
    fun abrirLaManoConElVasoLevantadoLoRompe() {
        val traza = correr(cogerYLlevarALaCazuela + listOf(abrir, mover("reposo")))
        assertEquals(TipoError.VASO_ROTO, traza.error?.tipo)
        assertEquals(PosicionVaso.SUELO, traza.mundoFinal.vaso.posicion)
        assertEquals(Sujeto.NADA, traza.mundoFinal.mano.sujeta)
        assertEquals(5, traza.pasos.size)
        assertFalse(traza.objetivoCumplido)
    }

    @Test
    fun unaPrecondicionNoCumplidaParaLaEjecucionSinCambiarElMundo() {
        val traza = correr(mover("cazuela"), inclinar, mover("reposo"))
        assertEquals(2, traza.pasos.size)
        assertEquals(traza.pasos.last().antes, traza.pasos.last().despues)
    }

    // --- Instrucciones desconocidas ----------------------------------------

    @Test
    fun unaInstruccionQueNoExisteEsDesconocida() {
        val traza = correr(Instruccion("verter"))
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, traza.error?.tipo)
        assertEquals(0, traza.error?.paso)
    }

    @Test
    fun unaInstruccionNoPermitidaEnLaRecetaEsDesconocida() {
        val sinEsperar = receta.copy(instruccionesDisponibles = Instrucciones.TODAS - Instrucciones.ESPERAR)
        val traza = correr(esperar(1), en = sinEsperar)
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, traza.error?.tipo)
    }

    @Test
    fun moverManoSinDestinoValidoEsDesconocida() {
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(mover("nevera")).error?.tipo)
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(Instruccion(Instrucciones.MOVER_MANO)).error?.tipo)
    }

    @Test
    fun esperarSinSegundosValidosEsDesconocida() {
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(esperar(0)).error?.tipo)
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(Instruccion(Instrucciones.ESPERAR)).error?.tipo)
    }

    // --- Objetivo ----------------------------------------------------------

    @Test
    fun siNoSeCumpleElObjetivoLaTrazaLoDice() {
        val pocaAgua = programaCorrecto.map { if (it.nombre == Instrucciones.ESPERAR) esperar(3) else it }
        val traza = correr(pocaAgua)
        assertFalse(traza.objetivoCumplido)
        assertEquals(TipoError.OBJETIVO_NO_CUMPLIDO, traza.error?.tipo)
        assertNull(traza.error?.paso)
        assertEquals("La cazuela tiene 150 ml y debía tener 200 ml.", traza.error?.mensaje)
    }

    @Test
    fun elObjetivoCompruebaDondeAcabanElVasoYLaMano() {
        val sinVolver = programaCorrecto.dropLast(1) // la mano se queda en la mesa
        val traza = correr(sinVolver)
        assertEquals(TipoError.OBJETIVO_NO_CUMPLIDO, traza.error?.tipo)
        assertEquals("La mano debía acabar en reposo.", traza.error?.mensaje)
    }

    // --- JSON (lo que usa la web) -------------------------------------------

    private val recetaJson = """
        {
          "id": "verter_200ml",
          "titulo": "Echa 200 ml de agua en la cazuela",
          "mundoInicial": { "vaso": { "ml": 250 }, "cazuela": { "ml": 0 } },
          "objetivo": { "cazuelaMl": 200, "vasoPosicion": "mesa", "manoPosicion": "reposo" },
          "instruccionesDisponibles": ["moverMano", "abrirMano", "cerrarMano", "levantarMano",
            "bajarMano", "inclinarMano", "enderezarMano", "esperar"],
          "conceptos": ["secuencia", "precondiciones"]
        }
    """.trimIndent()

    private val programaJson = """
        { "instrucciones": [
          { "nombre": "moverMano", "destino": "vaso" },
          { "nombre": "cerrarMano" },
          { "nombre": "levantarMano" },
          { "nombre": "moverMano", "destino": "cazuela" },
          { "nombre": "inclinarMano" },
          { "nombre": "esperar", "segundos": 4 },
          { "nombre": "enderezarMano" },
          { "nombre": "moverMano", "destino": "mesa" },
          { "nombre": "bajarMano" },
          { "nombre": "abrirMano" },
          { "nombre": "moverMano", "destino": "reposo" }
        ] }
    """.trimIndent()

    @Test
    fun ejecutarJsonDevuelveLaTrazaEnJsonConNombresEnEspanol() {
        val traza = Json.parseToJsonElement(ejecutarJson(recetaJson, programaJson)).jsonObject

        assertEquals("verter_200ml", traza["recetaId"]?.jsonPrimitive?.content)
        assertTrue(traza["objetivoCumplido"]!!.jsonPrimitive.boolean)
        assertNull(traza["error"])
        assertEquals(200, traza["mundoFinal"]!!.jsonObject["cazuela"]!!.jsonObject["ml"]!!.jsonPrimitive.int)

        val pasos = traza["pasos"]!!.jsonArray
        assertEquals(11, pasos.size)
        val primero = pasos[0].jsonObject
        assertEquals("moverMano", primero["instruccion"]!!.jsonObject["nombre"]!!.jsonPrimitive.content)
        assertEquals("vaso", primero["despues"]!!.jsonObject["mano"]!!.jsonObject["posicion"]!!.jsonPrimitive.content)
        assertEquals("nada", primero["antes"]!!.jsonObject["mano"]!!.jsonObject["sujeta"]!!.jsonPrimitive.content)
    }

    @Test
    fun ejecutarJsonDevuelveElTipoDeErrorEnMinusculas() {
        val programa = """{ "instrucciones": [ { "nombre": "abrirMano" }, { "nombre": "inclinarMano" } ] }"""
        val error = Json.parseToJsonElement(ejecutarJson(recetaJson, programa))
            .jsonObject["error"]!!.jsonObject
        assertEquals("precondicion_no_cumplida", error["tipo"]!!.jsonPrimitive.content)
        assertEquals(1, error["paso"]!!.jsonPrimitive.int)
    }

    @Test
    fun ejecutarJsonNoLanzaExcepcionesConJsonMalFormado() {
        val traza = jsonCocina.decodeFromString<Traza>(ejecutarJson(recetaJson, "esto no es json"))
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, traza.error?.tipo)
        assertTrue(traza.pasos.isEmpty())

        val sinReceta = jsonCocina.decodeFromString<Traza>(ejecutarJson("{}", programaJson))
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, sinReceta.error?.tipo)
    }

    @Test
    fun laTrazaSeLeeIgualQueSeEscribe() {
        val traza = correr(programaCorrecto)
        assertEquals(traza, jsonCocina.decodeFromString<Traza>(jsonCocina.encodeToString(traza)))
    }
}
