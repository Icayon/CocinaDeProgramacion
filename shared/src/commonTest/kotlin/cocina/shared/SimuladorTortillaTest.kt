package cocina.shared

import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SimuladorTortillaTest {

    // --- Bloques -------------------------------------------------------------

    private fun irA(lugar: String) = Instruccion(AccionesTortilla.IR_A, lugar = lugar)
    private fun coger(objeto: String? = null) = Instruccion(AccionesTortilla.COGER, objeto = objeto)
    private fun echar(objeto: String? = null) = Instruccion(AccionesTortilla.ECHAR, objeto = objeto)
    private fun esperar(segundos: Int? = null) = Instruccion(AccionesTortilla.ESPERAR, segundos = segundos)
    private fun accion(nombre: String) = Instruccion(nombre)
    private val dejar = accion(AccionesTortilla.DEJAR)
    private val cortar = accion(AccionesTortilla.CORTAR)
    private val batir = accion(AccionesTortilla.BATIR)
    private val abrir = accion(AccionesTortilla.ABRIR)
    private val cerrar = accion(AccionesTortilla.CERRAR)
    private val encender = accion(AccionesTortilla.ENCENDER_FUEGO)
    private val apagar = accion(AccionesTortilla.APAGAR_FUEGO)
    private val remover = accion(AccionesTortilla.REMOVER)
    private val darLaVuelta = accion(AccionesTortilla.DAR_LA_VUELTA)
    private val emplatar = accion(AccionesTortilla.EMPLATAR)
    private val servir = accion(AccionesTortilla.SERVIR)
    private val limpiar = accion(AccionesTortilla.LIMPIAR)

    private fun repetir(veces: Int?, vararg cuerpo: Instruccion) =
        Instruccion(Estructuras.REPETIR, veces = veces, cuerpo = cuerpo.toList())

    private fun hasta(condicion: String, vararg cuerpo: Instruccion, negada: Boolean? = null) =
        Instruccion(Estructuras.REPETIR_HASTA, condicion = condicion, negada = negada, cuerpo = cuerpo.toList())

    private fun si(condicion: String, vararg cuerpo: Instruccion, negada: Boolean? = null, objeto: String? = null) =
        Instruccion(Estructuras.SI, condicion = condicion, negada = negada, objeto = objeto, cuerpo = cuerpo.toList())

    private fun aprender(nombre: String, vararg cuerpo: Instruccion) =
        Instruccion(Estructuras.APRENDER, receta = nombre, cuerpo = cuerpo.toList())

    private fun usar(nombre: String) = Instruccion(Estructuras.USAR_RECETA, receta = nombre)

    private fun correr(
        vararg bloques: Instruccion,
        mundo: Cocina = Cocina(),
        objetivo: ObjetivoTortilla = ObjetivoTortilla(),
        disponibles: List<String> = AccionesTortilla.TODAS + Estructuras.TODAS,
    ) = ejecutarTortilla(
        RecetaTortilla("prueba", "Prueba", mundoInicial = mundo, objetivo = objetivo, instruccionesDisponibles = disponibles),
        Programa(bloques.toList()),
    )

    private fun TrazaTortilla.tipoError() = error?.tipo

    // --- Estados de partida ----------------------------------------------------

    private fun en(lugar: LugarCocina, base: Cocina = Cocina()) = base.copy(cocinero = base.cocinero.copy(lugar = lugar))

    /** Patatas cortadas recién echadas en la sartén con aceite, con el fuego encendido (misión de bucles). */
    private val patatasFriendo = Cocina(
        cocinero = Cocinero(LugarCocina.FOGON),
        patatas = Patatas(PosicionObjeto.SARTEN, cortadas = true),
        aceite = Aceite(PosicionObjeto.FOGON),
        fuegoEncendido = true,
        sarten = Sarten(aceite = true, patatas = true, coccionPatatas = 0),
    )

    /** Huevo recién echado sobre las patatas doradas, con un plato en la mano (misión de condiciones). */
    private val huevoRecienEchado = patatasFriendo.copy(
        cocinero = Cocinero(LugarCocina.FOGON, manos = Cosa.PLATO),
        cuenco = Cuenco(PosicionObjeto.ENCIMERA),
        huevos = Huevos(PosicionObjeto.USADO),
        plato = Plato(PosicionObjeto.MANOS),
        sarten = Sarten(aceite = true, patatas = true, coccionPatatas = 6, huevo = true, cuajado = 0),
    )

    /** Tortilla lista con el fuego apagado (misión de funciones). */
    private val tortillaLista = huevoRecienEchado.copy(
        cocinero = Cocinero(LugarCocina.FOGON),
        plato = Plato(PosicionObjeto.ARMARIO),
        fuegoEncendido = false,
        sarten = Sarten(aceite = true, patatas = true, coccionPatatas = 6, huevo = true, cuajado = 4, volteada = true, coccionVuelta = 3),
    )

    // --- Las cinco misiones con pocos bloques --------------------------------------

    // --- Pinche (levels/pinche_*.json) ---------------------------------------------

    private fun dejarEn(lugar: String) = Instruccion(AccionesTortilla.DEJAR, lugar = lugar)

    private val pinche1 = listOf(
        irA("despensa"), coger("patatas"), irA("encimera"), dejarEn("encimera"),
        coger("cuchillo"), cortar, dejarEn("encimera"),
    )
    private val objetivoPinche1 = ObjetivoTortilla(patatasCortadas = true, manosVacias = true)

    @Test
    fun pinche1CortarUnaPatataEn7Pasos() {
        val traza = correr(*pinche1.toTypedArray(), objetivo = objetivoPinche1)
        assertTrue(traza.objetivoCumplido, traza.error?.mensaje)
        assertEquals(7, traza.pasos.size)
        assertEquals(PosicionObjeto.ENCIMERA, traza.mundoFinal.cuchillo.posicion)
    }

    @Test
    fun pinche1CortarConLaPatataEnLaManoFalla() {
        val traza = correr(irA("despensa"), coger("patatas"), irA("encimera"), cortar)
        assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, traza.tipoError())
        assertEquals(listOf(3), traza.error?.ruta)
    }

    @Test
    fun pinche1CortarSinCuchilloFalla() {
        val traza = correr(*pinche1.take(4).toTypedArray(), cortar)
        assertEquals(TipoError.OBJETO_NO_DISPONIBLE, traza.tipoError())
        assertEquals("¿Con qué? Para cortar necesito el cuchillo en la mano.", traza.error?.mensaje)
    }

    @Test
    fun pinche1SinSoltarElCuchilloNoCumple() {
        val traza = correr(*pinche1.dropLast(1).toTypedArray(), objetivo = objetivoPinche1)
        assertFalse(traza.objetivoCumplido)
        assertEquals(TipoError.OBJETIVO_NO_CUMPLIDO, traza.tipoError())
        assertEquals("Al terminar hay que soltar lo que llevas en las manos.", traza.error?.mensaje)
    }

    private val pinche2Inicio = Cocina(patatas = Patatas(PosicionObjeto.ENCIMERA, cortadas = true))
    private val pinche2 = listOf(
        irA("nevera"), abrir, coger("huevos"), cerrar, irA("encimera"), dejarEn("encimera"), batir,
    )

    @Test
    fun pinche2BatirLosHuevos() {
        val traza = correr(*pinche2.toTypedArray(), mundo = pinche2Inicio, objetivo = ObjetivoTortilla(huevosBatidos = true))
        assertTrue(traza.objetivoCumplido, traza.error?.mensaje)
        assertEquals(PosicionObjeto.USADO, traza.mundoFinal.huevos.posicion)
    }

    @Test
    fun pinche2BatirConLosHuevosEnLaManoFalla() {
        val traza = correr(irA("nevera"), abrir, coger("huevos"), irA("encimera"), batir, mundo = pinche2Inicio)
        assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, traza.tipoError())
        assertEquals("Tengo los huevos en la mano: así no puedo batirlos. Primero déjalos junto al cuenco.", traza.error?.mensaje)
    }

    @Test
    fun pinche2BatirAntesDeTraerLosHuevosFalla() {
        val traza = correr(irA("encimera"), batir, mundo = pinche2Inicio)
        assertEquals(TipoError.OBJETO_NO_DISPONIBLE, traza.tipoError())
        assertEquals("Aquí no hay huevos.", traza.error?.mensaje)
    }

    private val pinche3Inicio = Cocina(
        patatas = Patatas(PosicionObjeto.ENCIMERA, cortadas = true),
        huevos = Huevos(PosicionObjeto.USADO),
        cuenco = Cuenco(PosicionObjeto.ENCIMERA, batido = true),
    )
    private val objetivoPinche3 = ObjetivoTortilla(tortillaLista = true, salEnTortilla = true, fuegoEncendido = false)
    private val salAlBol = listOf(irA("despensa"), coger("sal"), irA("encimera"), echar("sal"), dejarEn("encimera"))
    private val cocinar = listOf(
        irA("despensa"), coger("aceite"), irA("fogon"), encender, echar("aceite"), dejarEn("fogon"),
        irA("encimera"), coger("patatas"), irA("fogon"), echar("patatas"), esperar(5),
        irA("encimera"), coger("cuenco"), irA("fogon"), echar("huevos"), dejarEn("fogon"),
        irA("armario"), coger("plato"), irA("fogon"), darLaVuelta, esperar(2), apagar,
    )

    @Test
    fun pinche3CocinarLaTortillaConSal() {
        val traza = correr(*(salAlBol + cocinar).toTypedArray(), mundo = pinche3Inicio, objetivo = objetivoPinche3)
        assertTrue(traza.objetivoCumplido, traza.error?.mensaje)
        assertTrue(traza.mundoFinal.sarten.sal)
        assertFalse(traza.mundoFinal.fuegoEncendido)
    }

    @Test
    fun pinche3SinSalNoCumple() {
        val traza = correr(*cocinar.toTypedArray(), mundo = pinche3Inicio, objetivo = objetivoPinche3)
        assertFalse(traza.objetivoCumplido)
        assertEquals("A la tortilla le falta sal: había que echarla en el cuenco con el huevo.", traza.error?.mensaje)
    }

    @Test
    fun pinche3LaSalFueraDelBolCaeAlSuelo() {
        val traza = correr(irA("despensa"), coger("sal"), irA("fogon"), echar("sal"), mundo = pinche3Inicio)
        assertEquals(TipoError.LUGAR_EQUIVOCADO, traza.tipoError())
        assertEquals(listOf(Charco(TipoCharco.SAL, LugarCocina.FOGON)), traza.mundoFinal.charcos)
    }

    @Test
    fun pinche3ElHuevoAntesDeDorarLasPatatasFalla() {
        val sinEsperar = cocinar.filter { it.nombre != AccionesTortilla.ESPERAR }
        val traza = correr(*(salAlBol + sinEsperar).toTypedArray(), mundo = pinche3Inicio, objetivo = objetivoPinche3)
        assertEquals("Las patatas aún no están doradas. Espera un poco.", traza.error?.mensaje)
    }

    private val objetivo2 = ObjetivoTortilla(fuegoEncendido = true, aceiteEnSarten = true, sinCharcos = true)

    @Test
    fun mision2ProgramaSeResuelveEn6Bloques() {
        val traza = correr(irA("fogon"), encender, irA("despensa"), coger("aceite"), irA("fogon"), echar("aceite"), objetivo = objetivo2)
        assertTrue(traza.objetivoCumplido, traza.error?.mensaje)
        assertTrue(traza.mundoFinal.sarten.aceite)
    }

    @Test
    fun mision2EcharElAceiteSinIrAlFogonLoTiraAlSuelo() {
        val traza = correr(irA("fogon"), encender, irA("despensa"), coger("aceite"), echar("aceite"), objetivo = objetivo2)
        assertEquals(TipoError.LUGAR_EQUIVOCADO, traza.tipoError())
        val ultimo = traza.pasos.last()
        assertEquals(listOf(Charco(TipoCharco.ACEITE, LugarCocina.DESPENSA)), ultimo.despues.charcos)
        assertFalse(ultimo.despues.sarten.aceite)
    }

    @Test
    fun mision3BuclesRepetirHastaDoradasSeResuelveConUnBloque() {
        val traza = correr(hasta(Condiciones.PATATAS_DORADAS, remover), mundo = patatasFriendo, objetivo = ObjetivoTortilla(patatasDoradas = true))
        assertTrue(traza.objetivoCumplido, traza.error?.mensaje)
        // comprobar, remover × 3, y la cuarta comprobación ya se cumple
        assertEquals(listOf(false, null, false, null, false, null, true), traza.pasos.map { it.resultado })
        assertEquals(listOf(1, 1, 2, 2, 3, 3, 4), traza.pasos.map { it.vuelta })
        assertEquals(listOf(0, 0), traza.pasos[1].ruta)
        assertEquals(6, traza.mundoFinal.sarten.coccionPatatas)
    }

    @Test
    fun mision3RemoverUnNumeroFijoDeVecesQuemaLasPatatas() {
        val traza = correr(repetir(6, remover), mundo = patatasFriendo, objetivo = ObjetivoTortilla(patatasDoradas = true))
        assertEquals(TipoError.COMIDA_QUEMADA, traza.tipoError())
        assertEquals(listOf(0, 0), traza.error?.ruta)
        assertEquals(6, traza.pasos.last().vuelta)
        assertTrue(traza.pasos.last().despues.sarten.quemada)
    }

    @Test
    fun mision3RemoverPocasVecesLasDejaCrudas() {
        val traza = correr(repetir(2, remover), mundo = patatasFriendo, objetivo = ObjetivoTortilla(patatasDoradas = true))
        assertEquals(TipoError.OBJETIVO_NO_CUMPLIDO, traza.tipoError())
        assertEquals("Las patatas aún no están doradas.", traza.error?.mensaje)
    }

    private val objetivo4 = ObjetivoTortilla(tortillaLista = true)

    @Test
    fun mision4CondicionesEsperarHastaCuajadaYDarLaVuelta() {
        val traza = correr(
            hasta(Condiciones.TORTILLA_CUAJADA), darLaVuelta, hasta(Condiciones.TORTILLA_LISTA),
            mundo = huevoRecienEchado, objetivo = objetivo4,
        )
        assertTrue(traza.objetivoCumplido, traza.error?.mensaje)
        assertTrue(traza.mundoFinal.sarten.volteada)
    }

    @Test
    fun mision4ConSiTrasEsperarTambienVale() {
        val traza = correr(
            hasta(Condiciones.TORTILLA_CUAJADA), si(Condiciones.TORTILLA_CUAJADA, darLaVuelta), esperar(3),
            mundo = huevoRecienEchado, objetivo = objetivo4,
        )
        assertTrue(traza.objetivoCumplido, traza.error?.mensaje)
    }

    @Test
    fun mision4DarLaVueltaSinComprobarRompeLaTortilla() {
        val traza = correr(esperar(2), darLaVuelta, hasta(Condiciones.TORTILLA_LISTA), mundo = huevoRecienEchado, objetivo = objetivo4)
        assertEquals(TipoError.TORTILLA_ROTA, traza.tipoError())
        assertEquals(listOf(1), traza.error?.ruta)
        assertTrue(traza.pasos.last().despues.sarten.rota)
    }

    @Test
    fun siConLaCondicionFalsaSeSaltaElCuerpo() {
        val traza = correr(si(Condiciones.TORTILLA_CUAJADA, darLaVuelta), mundo = huevoRecienEchado, objetivo = objetivo4)
        assertEquals(1, traza.pasos.size)
        assertEquals(false, traza.pasos[0].resultado)
        assertEquals(TipoError.OBJETIVO_NO_CUMPLIDO, traza.tipoError())
    }

    private val racion = arrayOf(irA("armario"), coger("plato"), irA("fogon"), emplatar, irA("mesa"), servir)
    private val objetivo5 = ObjetivoTortilla(racionesServidas = 2)

    @Test
    fun mision5DosRacionesAMano() {
        val traza = correr(*racion, *racion, mundo = tortillaLista, objetivo = objetivo5)
        assertTrue(traza.objetivoCumplido, traza.error?.mensaje)
        assertEquals(PosicionObjeto.MESA, traza.mundoFinal.plato.posicion)
        assertEquals(PosicionObjeto.MESA, traza.mundoFinal.plato2.posicion)
        assertFalse(traza.mundoFinal.sarten.huevo) // con la segunda ración la sartén queda vacía
    }

    @Test
    fun mision5FalloEnLaSegundaRacion() {
        // en la segunda se olvida de ir al armario
        val traza = correr(*racion, *racion.drop(1).toTypedArray(), mundo = tortillaLista, objetivo = objetivo5)
        assertEquals(TipoError.OBJETO_NO_DISPONIBLE, traza.tipoError())
        assertEquals("Aquí no hay platos.", traza.error?.mensaje)
    }

    @Test
    fun mision5ConAprenderYUsarReceta() {
        val traza = correr(aprender("racion", *racion), usar("racion"), usar("racion"), mundo = tortillaLista, objetivo = objetivo5)
        assertTrue(traza.objetivoCumplido, traza.error?.mensaje)
        // aprender + (usar + 6) × 2
        assertEquals(15, traza.pasos.size)
        val segundaLlamada = traza.pasos.drop(8)
        assertEquals(listOf(2), segundaLlamada.first().ruta)
        assertTrue(segundaLlamada.drop(1).all { it.llamada == listOf(2) })
        assertEquals((0..5).map { listOf(0, it) }, segundaLlamada.drop(1).map { it.ruta })
        assertNull(traza.pasos[0].instruccion.cuerpo) // los pasos no repiten el cuerpo del bloque
    }

    // --- Estructuras obligatorias ---------------------------------------------------

    @Test
    fun enLaMisionDeBuclesRepetir3VecesYaNoVale() {
        val objetivo = ObjetivoTortilla(patatasDoradas = true, estructurasObligatorias = listOf(listOf(Estructuras.REPETIR_HASTA)))
        val traza = correr(repetir(3, remover), mundo = patatasFriendo, objetivo = objetivo)
        assertTrue(patatasDoradasEn(traza)) // las patatas están bien...
        assertEquals(TipoError.OBJETIVO_NO_CUMPLIDO, traza.tipoError()) // ...pero no se ha usado el bucle que toca
        assertEquals(
            "La receta sale bien, pero esta misión es para practicar los bucles: usa «repetir hasta».",
            traza.error?.mensaje,
        )
        assertEquals(listOf(Estructuras.REPETIR_HASTA), traza.error?.estructurasQueFaltan)
        assertTrue(correr(hasta(Condiciones.PATATAS_DORADAS, remover), mundo = patatasFriendo, objetivo = objetivo).objetivoCumplido)
    }

    private fun patatasDoradasEn(traza: TrazaTortilla) = traza.mundoFinal.sarten.coccionPatatas >= Tiempos.PATATAS_DORADAS

    @Test
    fun siOtraParteDelObjetivoFallaSeDiceEsoPrimero() {
        val objetivo = ObjetivoTortilla(patatasDoradas = true, estructurasObligatorias = listOf(listOf(Estructuras.REPETIR_HASTA)))
        val traza = correr(repetir(2, remover), mundo = patatasFriendo, objetivo = objetivo)
        assertEquals("Las patatas aún no están doradas.", traza.error?.mensaje)
        assertNull(traza.error?.estructurasQueFaltan)
    }

    @Test
    fun unGrupoDeAlternativasSeCumpleConCualquieraDeEllas() {
        val objetivo = ObjetivoTortilla(tortillaLista = true, estructurasObligatorias = listOf(listOf(Estructuras.SI, Estructuras.REPETIR_HASTA)))
        assertTrue(correr(hasta(Condiciones.TORTILLA_CUAJADA), darLaVuelta, esperar(3), mundo = huevoRecienEchado, objetivo = objetivo).objetivoCumplido)
        assertTrue(correr(esperar(4), si(Condiciones.TORTILLA_CUAJADA, darLaVuelta), esperar(3), mundo = huevoRecienEchado, objetivo = objetivo).objetivoCumplido)
        val sinNinguna = correr(esperar(4), darLaVuelta, esperar(3), mundo = huevoRecienEchado, objetivo = objetivo)
        assertEquals(
            "La receta sale bien, pero esta misión es para practicar las condiciones y los bucles: usa «si» o «repetir hasta».",
            sinNinguna.error?.mensaje,
        )
    }

    @Test
    fun lasEstructurasTienenQueEjecutarseNoBastaConPonerlas() {
        val objetivo = ObjetivoTortilla(racionesServidas = 2, estructurasObligatorias = listOf(listOf(Estructuras.APRENDER), listOf(Estructuras.USAR_RECETA)))
        // guarda la receta pero no la usa
        val traza = correr(aprender("racion", *racion), *racion, *racion, mundo = tortillaLista, objetivo = objetivo)
        assertEquals(listOf(Estructuras.USAR_RECETA), traza.error?.estructurasQueFaltan)
        assertEquals("La receta sale bien, pero esta misión es para practicar las funciones: usa «usar receta».", traza.error?.mensaje)
        val nada = correr(*racion, *racion, mundo = tortillaLista, objetivo = objetivo)
        assertEquals(listOf(Estructuras.APRENDER, Estructuras.USAR_RECETA), nada.error?.estructurasQueFaltan)
        assertTrue("usa «aprender» y «usar receta»" in nada.error!!.mensaje)
    }

    @Test
    fun estructurasObligatoriasSeLeenComoTextoOComoGrupo() {
        val json = """{"patatasDoradas":true,"estructurasObligatorias":["aprender",["si","repetir_hasta"]]}"""
        val objetivo = jsonCocina.decodeFromString<ObjetivoTortilla>(json)
        assertEquals(listOf(listOf("aprender"), listOf("si", "repetir_hasta")), objetivo.estructurasObligatorias)
        assertEquals("3.1", rutaComoTexto(listOf(2, 0)))
    }

    // --- Reglas del cocinero literal --------------------------------------------

    @Test
    fun cortarLejosDeLaEncimeraEsLugarEquivocado() {
        val traza = correr(irA("despensa"), coger("patatas"), cortar)
        assertEquals(TipoError.LUGAR_EQUIVOCADO, traza.tipoError())
        assertEquals("Aquí no está la tabla de cortar.", traza.error?.mensaje)
        assertEquals(traza.pasos.last().antes, traza.pasos.last().despues)
    }

    @Test
    fun cogerLoQueNoEstaAquiNoEstaDisponible() {
        val traza = correr(irA("encimera"), coger("huevos"))
        assertEquals(TipoError.OBJETO_NO_DISPONIBLE, traza.tipoError())
        assertEquals("Aquí no hay huevos.", traza.error?.mensaje)
    }

    @Test
    fun conLaNeveraCerradaNoSeCogenLosHuevos() {
        val traza = correr(irA("nevera"), coger("huevos"))
        assertEquals(TipoError.OBJETO_NO_DISPONIBLE, traza.tipoError())
        assertEquals("La nevera está cerrada.", traza.error?.mensaje)
    }

    @Test
    fun cogerConLasManosOcupadas() {
        val traza = correr(irA("despensa"), coger("aceite"), coger("patatas"))
        assertEquals(TipoError.MANOS_OCUPADAS, traza.tipoError())
        assertEquals("Tengo las manos ocupadas con el aceite. Primero déjalo.", traza.error?.mensaje)
    }

    @Test
    fun cogerLoQueYaSeLlevaNoEsUnError() {
        val traza = correr(irA("despensa"), coger("aceite"), coger("aceite"))
        assertNull(traza.error)
        assertEquals(Cosa.ACEITE, traza.mundoFinal.cocinero.manos)
        assertEquals(PosicionObjeto.MANOS, traza.mundoFinal.aceite.posicion)
    }

    @Test
    fun cogerSinObjetoConVariasCosasPregunta() {
        val traza = correr(irA("despensa"), coger())
        assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, traza.tipoError())
        assertEquals("¿Qué cojo? Aquí hay las patatas y el aceite y el salero.", traza.error?.mensaje)
        val soloUno = correr(irA("encimera"), coger(), mundo = Cocina(cuenco = Cuenco(batido = true), cuchillo = Cuchillo(PosicionObjeto.ARMARIO)))
        assertEquals(Cosa.CUENCO, soloUno.mundoFinal.cocinero.manos)
    }

    @Test
    fun dejarEnElMuebleDondeEsta() {
        val traza = correr(irA("despensa"), coger("aceite"), irA("fogon"), dejar)
        assertNull(traza.error)
        assertEquals(PosicionObjeto.FOGON, traza.mundoFinal.aceite.posicion)
        assertNull(traza.mundoFinal.cocinero.manos)
        val enOtroSitio = correr(irA("despensa"), coger("aceite"), Instruccion(AccionesTortilla.DEJAR, lugar = "mesa"))
        assertEquals(TipoError.LUGAR_EQUIVOCADO, enOtroSitio.tipoError())
    }

    @Test
    fun echarElHuevoFueraDelFogonDejaUnCharcoYVaciaElCuenco() {
        val mundo = en(LugarCocina.ENCIMERA, Cocina(cuenco = Cuenco(batido = true), huevos = Huevos(PosicionObjeto.USADO)))
        val traza = correr(coger("cuenco"), echar("huevos"), mundo = mundo)
        assertEquals(TipoError.LUGAR_EQUIVOCADO, traza.tipoError())
        val despues = traza.pasos.last().despues
        assertEquals(listOf(Charco(TipoCharco.HUEVO, LugarCocina.ENCIMERA)), despues.charcos)
        assertFalse(despues.cuenco.batido)
    }

    @Test
    fun echarLasPatatasLejosLasTiraAlSuelo() {
        val mundo = en(LugarCocina.ENCIMERA, Cocina(patatas = Patatas(PosicionObjeto.ENCIMERA, cortadas = true)))
        val traza = correr(coger("patatas"), echar(), mundo = mundo)
        assertEquals(TipoError.LUGAR_EQUIVOCADO, traza.tipoError())
        assertEquals(PosicionObjeto.SUELO, traza.pasos.last().despues.patatas.posicion)
    }

    @Test
    fun echarLasPatatasSinAceiteNoSePuede() {
        val mundo = en(LugarCocina.FOGON, Cocina(cocinero = Cocinero(manos = Cosa.PATATAS), patatas = Patatas(PosicionObjeto.MANOS, cortadas = true)))
        val traza = correr(echar("patatas"), mundo = mundo)
        assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, traza.tipoError())
        assertEquals("Sin aceite se pegarían. Echa aceite primero.", traza.error?.mensaje)
    }

    @Test
    fun echarAlgoQueNoSeLlevaEnLasManos() {
        val traza = correr(irA("fogon"), echar("aceite"))
        assertEquals(TipoError.OBJETO_NO_DISPONIBLE, traza.tipoError())
        assertEquals("No llevo el aceite en las manos.", traza.error?.mensaje)
    }

    @Test
    fun losHuevosNoSeEchanAntesDeQueLasPatatasEstenDoradas() {
        val mundo = patatasFriendo.copy(
            cocinero = Cocinero(LugarCocina.FOGON, manos = Cosa.CUENCO),
            cuenco = Cuenco(PosicionObjeto.MANOS, batido = true),
            huevos = Huevos(PosicionObjeto.USADO),
        )
        val traza = correr(echar("huevos"), mundo = mundo)
        assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, traza.tipoError())
    }

    @Test
    fun abrirYCerrarLaNevera() {
        assertEquals(TipoError.LUGAR_EQUIVOCADO, correr(irA("mesa"), abrir).tipoError())
        assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, correr(irA("nevera"), cerrar).tipoError())
        val traza = correr(irA("nevera"), abrir)
        assertTrue(traza.mundoFinal.neveraAbierta)
        assertEquals(TipoError.OBJETIVO_NO_CUMPLIDO, correr(irA("nevera"), abrir, objetivo = ObjetivoTortilla(neveraCerrada = true)).tipoError())
    }

    @Test
    fun encenderElFuegoSoloEnElFogon() {
        assertEquals(TipoError.LUGAR_EQUIVOCADO, correr(irA("mesa"), encender).tipoError())
        assertEquals("Aquí no está el fogón.", correr(encender).error?.mensaje)
        assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, correr(irA("fogon"), apagar).tipoError())
    }

    @Test
    fun limpiarQuitaLosCharcosDeAqui() {
        val mundo = en(
            LugarCocina.DESPENSA,
            Cocina(charcos = listOf(Charco(TipoCharco.ACEITE, LugarCocina.DESPENSA), Charco(TipoCharco.HUEVO, LugarCocina.MESA))),
        )
        val traza = correr(limpiar, mundo = mundo)
        assertEquals(listOf(Charco(TipoCharco.HUEVO, LugarCocina.MESA)), traza.mundoFinal.charcos)
        assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, correr(limpiar, limpiar, mundo = mundo).tipoError())
    }

    @Test
    fun servirNecesitaLaMesaYElFuegoApagado() {
        val conRacion = tortillaLista.copy(cocinero = Cocinero(LugarCocina.FOGON, manos = Cosa.PLATO), plato = Plato(PosicionObjeto.MANOS, racion = true))
        assertEquals(TipoError.LUGAR_EQUIVOCADO, correr(servir, mundo = conRacion).tipoError())
        val conFuego = conRacion.copy(cocinero = Cocinero(LugarCocina.MESA, manos = Cosa.PLATO), fuegoEncendido = true)
        assertEquals("Antes apaga el fuego, que no se queme nada.", correr(servir, mundo = conFuego).error?.mensaje)
        // dejar un plato con su ración en la mesa también es servir
        val traza = correr(dejar, mundo = conFuego.copy(fuegoEncendido = false))
        assertEquals(1, traza.mundoFinal.racionesServidas)
    }

    @Test
    fun emplatarNecesitaUnPlatoYLaTortillaLista() {
        assertEquals(TipoError.OBJETO_NO_DISPONIBLE, correr(emplatar, mundo = tortillaLista).tipoError())
        assertEquals(TipoError.PRECONDICION_NO_CUMPLIDA, correr(irA("fogon"), emplatar).tipoError())
    }

    @Test
    fun darLaVueltaSinPlato() {
        val sinPlato = huevoRecienEchado.copy(cocinero = Cocinero(LugarCocina.FOGON), plato = Plato(), sarten = huevoRecienEchado.sarten.copy(cuajado = 4))
        assertEquals(TipoError.OBJETO_NO_DISPONIBLE, correr(darLaVuelta, mundo = sinPlato).tipoError())
    }

    // --- Tiempo -------------------------------------------------------------------

    @Test
    fun lasPatatasSeDoranALos6TicsYSeQuemanALos12() {
        val doradas = correr(esperar(6), mundo = patatasFriendo)
        assertEquals(6, doradas.mundoFinal.sarten.coccionPatatas)
        assertEquals(6, doradas.mundoFinal.tic)
        assertNull(doradas.error)
        val quemadas = correr(esperar(6), esperar(6), mundo = patatasFriendo)
        assertEquals(TipoError.COMIDA_QUEMADA, quemadas.tipoError())
        assertEquals(1, quemadas.error?.paso)
    }

    @Test
    fun sinFuegoNoSeCocinaNada() {
        val traza = correr(esperar(15), mundo = patatasFriendo.copy(fuegoEncendido = false))
        assertEquals(0, traza.mundoFinal.sarten.coccionPatatas)
        assertEquals(15, traza.mundoFinal.tic)
    }

    @Test
    fun cadaAccionDuraUnTicYEsperarSusSegundos() {
        val traza = correr(irA("despensa"), esperar(), esperar(5))
        assertEquals(listOf(1, 4, 9), traza.pasos.map { it.despues.tic })
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(esperar(16)).tipoError())
    }

    @Test
    fun laTortillaSeQuemaSiNoSeLeDaLaVuelta() {
        val traza = correr(esperar(15), mundo = huevoRecienEchado)
        assertEquals(TipoError.COMIDA_QUEMADA, traza.tipoError())
        assertEquals(Tiempos.TORTILLA_CUAJADA + Tiempos.MARGEN_QUEMADO, traza.mundoFinal.sarten.cuajado)
    }

    // --- Estructuras y límites ------------------------------------------------------

    @Test
    fun repetirAnidadoLlevaRutaYVuelta() {
        val traza = correr(irA("fogon"), repetir(2, repetir(3, esperar(1))))
        assertEquals(7, traza.pasos.size)
        assertTrue(traza.pasos.drop(1).all { it.ruta == listOf(1, 0, 0) })
        assertEquals(listOf(1, 2, 3, 1, 2, 3), traza.pasos.drop(1).map { it.vuelta })
    }

    @Test
    fun repetirFueraDeLimitesEsInstruccionDesconocida() {
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(repetir(0, esperar(1))).tipoError())
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(repetir(11, esperar(1))).tipoError())
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(repetir(null, esperar(1))).tipoError())
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(repetir(3)).tipoError())
    }

    @Test
    fun repetirHastaQueNuncaSeCumpleEsBucleSinFin() {
        // sin fuego las patatas nunca se doran
        val traza = correr(hasta(Condiciones.PATATAS_DORADAS), mundo = patatasFriendo.copy(fuegoEncendido = false))
        assertEquals(TipoError.BUCLE_SIN_FIN, traza.tipoError())
        // 20 vueltas de (comprobar + esperar) y la comprobación 21 lleva el error
        assertEquals(41, traza.pasos.size)
        assertEquals(Limites.VUELTAS_MAX + 1, traza.pasos.last().vuelta)
        assertEquals(listOf(0), traza.error?.ruta)
    }

    @Test
    fun repetirHastaNegadoEsUnMientras() {
        val traza = correr(
            hasta(Condiciones.PATATAS_DORADAS, remover, negada = true),
            mundo = patatasFriendo.copy(sarten = patatasFriendo.sarten.copy(coccionPatatas = 6)),
        )
        // «hasta que no estén doradas»: ya lo están, así que remueve hasta quemarlas
        assertEquals(TipoError.COMIDA_QUEMADA, traza.tipoError())
    }

    @Test
    fun siNegadoYTengoObjeto() {
        val mundo = en(LugarCocina.FOGON)
        val traza = correr(si(Condiciones.FUEGO_ENCENDIDO, encender, negada = true), mundo = mundo)
        assertTrue(traza.mundoFinal.fuegoEncendido)
        val conPlato = correr(si(Condiciones.TENGO_OBJETO, darLaVuelta, objeto = "plato"), mundo = huevoRecienEchado)
        assertEquals(true, conPlato.pasos[0].resultado)
        assertEquals(TipoError.TORTILLA_ROTA, conPlato.tipoError())
        assertEquals(listOf(0, 0), conPlato.error?.ruta)
    }

    @Test
    fun condicionesQueNoExistenOSinObjeto() {
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(si("cielo_azul", esperar(1))).tipoError())
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(si(Condiciones.TENGO_OBJETO, esperar(1))).tipoError())
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(Instruccion(Estructuras.REPETIR_HASTA)).tipoError())
    }

    @Test
    fun usarUnaRecetaQueNoExiste() {
        val traza = correr(usar("servir"), aprender("servir", esperar(1)))
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, traza.tipoError())
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(aprender("", esperar(1))).tipoError())
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(aprender("vacia")).tipoError())
    }

    @Test
    fun unaRecetaQueSeUsaASiMismaEsBucleSinFin() {
        val traza = correr(aprender("eterna", esperar(1), usar("eterna")), usar("eterna"))
        assertEquals(TipoError.BUCLE_SIN_FIN, traza.tipoError())
        assertEquals(listOf(0, 1), traza.error?.ruta)
    }

    @Test
    fun dosRecetasQueSeUsanEntreEllasEsBucleSinFin() {
        val traza = correr(aprender("a", usar("b")), aprender("b", usar("a")), usar("a"))
        assertEquals(TipoError.BUCLE_SIN_FIN, traza.tipoError())
    }

    @Test
    fun demasiadasRecetasDentroDeRecetas() {
        val recetas = (1..6).map { i -> if (i < 6) aprender("r$i", usar("r${i + 1}")) else aprender("r6", esperar(1)) }
        val traza = correr(*recetas.toTypedArray(), usar("r1"))
        assertEquals(TipoError.BUCLE_SIN_FIN, traza.tipoError())
        assertTrue(traza.error!!.mensaje.startsWith("Demasiadas recetas"))
        // con 5 niveles sí funciona
        val cinco = (1..5).map { i -> if (i < 5) aprender("r$i", usar("r${i + 1}")) else aprender("r5", esperar(1)) }
        assertNull(correr(*cinco.toTypedArray(), usar("r1")).error)
    }

    @Test
    fun hayUnMaximoDePasosEnLaTraza() {
        val traza = correr(repetir(10, repetir(10, repetir(10, esperar(1)))))
        assertEquals(TipoError.BUCLE_SIN_FIN, traza.tipoError())
        assertEquals(Limites.PASOS_MAX + 1, traza.pasos.size)
        assertEquals(Limites.PASOS_MAX, traza.error?.paso)
        assertEquals(traza.pasos.last().antes, traza.pasos.last().despues)
    }

    @Test
    fun bloquesDesconocidosONoDisponibles() {
        assertEquals("El cocinero no conoce «volar».", correr(accion("volar")).error?.mensaje)
        val traza = correr(repetir(2, esperar(1)), disponibles = AccionesTortilla.TODAS)
        assertEquals("En esta receta no se puede usar «repetir».", traza.error?.mensaje)
        // las acciones del vaso no existen en la tortilla
        assertEquals(TipoError.INSTRUCCION_DESCONOCIDA, correr(Instruccion(Instrucciones.MOVER_MANO, destino = "vaso")).tipoError())
    }

    @Test
    fun contarBloquesCuentaLosDeDentro() {
        val p = Programa(listOf(aprender("x", irA("mesa"), repetir(2, esperar(1))), usar("x")))
        assertEquals(5, p.contarBloques())
    }

    // --- JSON y elección del mundo -----------------------------------------------------

    private val recetaTortillaJson = """
        {"id":"bucles","titulo":"Fríe las patatas","mundo":"tortilla","conceptos":["bucle"],
         "mundoInicial":{"cocinero":{"lugar":"fogon"},"fuegoEncendido":true,
                         "patatas":{"posicion":"sarten","cortadas":true},
                         "sarten":{"aceite":true,"patatas":true}},
         "objetivo":{"patatasDoradas":true}}
    """.trimIndent()

    @Test
    fun ejecutarJsonEligeElMundoTortilla() {
        val programa = """{"instrucciones":[{"nombre":"repetir_hasta","condicion":"patatas_doradas","cuerpo":[{"nombre":"remover"}]}]}"""
        val traza = jsonCocina.parseToJsonElement(ejecutarJson(recetaTortillaJson, programa)).jsonObject
        assertEquals("true", traza["objetivoCumplido"].toString())
        assertEquals("fogon", traza["mundoFinal"]!!.jsonObject["cocinero"]!!.jsonObject["lugar"]!!.jsonPrimitive.content)
        val segundo = traza["pasos"]!!.jsonArray[1].jsonObject
        assertEquals(listOf(0, 0), segundo["ruta"]!!.jsonArray.map { it.jsonPrimitive.int })
        assertEquals(1, segundo["vuelta"]!!.jsonPrimitive.int)
        assertEquals("false", traza["pasos"]!!.jsonArray[0].jsonObject["resultado"].toString())
        assertFalse("cuerpo" in traza["pasos"]!!.jsonArray[0].jsonObject["instruccion"]!!.jsonObject)
    }

    @Test
    fun ejecutarJsonSinMundoUsaElVaso() {
        val traza = jsonCocina.parseToJsonElement(
            ejecutarJson("""{"id":"v","titulo":"V"}""", """{"instrucciones":[{"nombre":"abrirMano"}]}"""),
        ).jsonObject
        assertTrue("mano" in traza["mundoFinal"]!!.jsonObject)
        assertEquals(listOf(0), traza["pasos"]!!.jsonArray[0].jsonObject["ruta"]!!.jsonArray.map { it.jsonPrimitive.int })
    }

    @Test
    fun ejecutarJsonConMundoDesconocidoOProgramaMalo() {
        val desconocido = ejecutarJson("""{"id":"x","titulo":"X","mundo":"luna"}""", """{"instrucciones":[]}""")
        assertTrue("instruccion_desconocida" in desconocido)
        val malo = jsonCocina.parseToJsonElement(ejecutarJson(recetaTortillaJson, "no es json")).jsonObject
        assertEquals("bucles", malo["recetaId"]!!.jsonPrimitive.content)
        assertTrue("cocinero" in malo["mundoFinal"]!!.jsonObject)
    }

    @Test
    fun simularDevuelveLoMismoQueLaTraza() {
        val receta = jsonCocina.parseToJsonElement(recetaTortillaJson).jsonObject
        val s = simular(receta, Programa(listOf(repetir(6, remover))))
        assertFalse(s.objetivoCumplido)
        assertEquals(TipoError.COMIDA_QUEMADA, s.error?.tipo)
        assertEquals(listOf(0, 0), s.error?.ruta)
        assertEquals("bucles", s.recetaId)
    }
}
