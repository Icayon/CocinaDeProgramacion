package cocina.server

import cocina.server.intentos.conceptoDe
import cocina.server.recetas.CatalogoRecetas
import cocina.server.recetas.ErrorDeReceta
import cocina.shared.TipoError
import cocina.shared.ejecutar
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Las recetas de levels/ y la carga del catálogo. */
class RecetasTest {

    // ── Las recetas reales ───────────────────────────────────────────────

    @Test
    fun cadaRecetaTieneUnaSolucionQueCumpleYUnProgramaInicialQueFalla() {
        val niveles = catalogoDePrueba().todos
        assertTrue(niveles.isNotEmpty(), "no hay recetas en ${carpetaNiveles.path}")
        for (nivel in niveles) {
            val solucion = nivel.simular(nivel.solucion)
            assertTrue(solucion.objetivoCumplido, "la solución de ${nivel.id} falla: ${solucion.error}")
            val inicial = nivel.simular(nivel.programaInicial)
            assertFalse(inicial.objetivoCumplido, "el programa inicial de ${nivel.id} no debería funcionar")
        }
    }

    @Test
    fun verter200mlFallaPorInclinarElVasoAntesDeLlegarALaCazuela() {
        val nivel = assertNotNull(catalogoDePrueba().buscar("verter_200ml"))
        assertEquals(listOf("secuencia", "precondiciones"), nivel.conceptos)
        assertEquals(200, nivel.vaso!!.objetivo.cazuelaMl)

        val traza = ejecutar(nivel.vaso!!, nivel.programaInicial)
        assertEquals(TipoError.VASO_DERRAMADO, traza.error?.tipo)
        assertEquals(3, traza.error?.paso)

        val solucion = ejecutar(nivel.vaso!!, nivel.solucion)
        assertEquals(200, solucion.mundoFinal.cazuela.ml)
    }

    @Test
    fun medir200mlFallaPorEsperarUnSegundoDeMas() {
        val nivel = assertNotNull(catalogoDePrueba().buscar("medir_200ml"))
        assertEquals(listOf("secuencia", "medir"), nivel.conceptos)

        val traza = ejecutar(nivel.vaso!!, nivel.programaInicial)
        assertEquals(TipoError.OBJETIVO_NO_CUMPLIDO, traza.error?.tipo)
        assertEquals(250, traza.mundoFinal.cazuela.ml)
        assertEquals("medir", conceptoDe(TipoError.OBJETIVO_NO_CUMPLIDO, nivel.conceptos))

        val solucion = ejecutar(nivel.vaso!!, nivel.solucion)
        assertEquals(200, solucion.mundoFinal.cazuela.ml)
    }

    // ── Las cinco misiones de la tortilla ────────────────────────────────

    private val misiones = listOf(
        "tortilla_1_secuencia", "tortilla_2_programa", "tortilla_3_bucles", "tortilla_4_condiciones", "tortilla_5_funciones",
    )

    private fun mision(id: String) = assertNotNull(catalogoDePrueba().buscar(id), id)

    /** Error del programa inicial de cada misión: el tipo, el bloque donde falla y su concepto. */
    @Test
    fun cadaMisionEmpiezaConElErrorDeSuConcepto() {
        data class Esperado(val tipo: TipoError, val ruta: List<Int>?, val concepto: String)
        val esperados = mapOf(
            "tortilla_1_secuencia" to Esperado(TipoError.OBJETO_NO_DISPONIBLE, listOf(4), "secuencia"), // bate sin huevos
            "tortilla_2_programa" to Esperado(TipoError.LUGAR_EQUIVOCADO, listOf(4), "programa"), // aceite al suelo
            "tortilla_3_bucles" to Esperado(TipoError.COMIDA_QUEMADA, listOf(5, 0), "bucle"), // remueve 6 veces
            "tortilla_4_condiciones" to Esperado(TipoError.TORTILLA_ROTA, listOf(3), "condicion"), // vuelta sin comprobar
            "tortilla_5_funciones" to Esperado(TipoError.LUGAR_EQUIVOCADO, listOf(9), "secuencia"), // fallo en la 2.ª ración
        )
        for ((id, esperado) in esperados) {
            val nivel = mision(id)
            assertEquals("tortilla", nivel.mundo)
            val error = assertNotNull(nivel.simular(nivel.programaInicial).error, id)
            assertEquals(esperado.tipo, error.tipo, "$id: ${error.mensaje}")
            assertEquals(esperado.ruta, error.ruta, id)
            assertEquals(esperado.concepto, conceptoDe(error, nivel.conceptos), id)
        }
    }

    @Test
    fun lasMisionesSeResuelvenConPocosBloques() {
        // bloques de primer nivel (la de funciones lleva además 6 dentro de «aprender»)
        val bloques = misiones.associateWith { mision(it).solucion.instrucciones.size }
        assertEquals(mapOf(
            "tortilla_1_secuencia" to 10, "tortilla_2_programa" to 6, "tortilla_3_bucles" to 6,
            "tortilla_4_condiciones" to 6, "tortilla_5_funciones" to 4,
        ), bloques)
    }

    @Test
    fun cadaMisionExigeLaEstructuraQueEnsena() {
        // bucles: repetir 3 veces dora las patatas, pero no es lo que se practica
        val bucles = mision("tortilla_3_bucles")
        val repetir3 = bucles.programaInicial.instrucciones.map { if (it.nombre == "repetir") it.copy(veces = 3) else it }
        val conRepetir3 = bucles.simular(cocina.shared.Programa(repetir3))
        assertFalse(conRepetir3.objetivoCumplido)
        assertEquals(TipoError.OBJETIVO_NO_CUMPLIDO, conRepetir3.error?.tipo)
        assertEquals("La receta sale bien, pero esta misión es para practicar los bucles: usa «repetir hasta».", conRepetir3.error?.mensaje)
        assertEquals("bucle", conceptoDe(conRepetir3.error!!, bucles.conceptos))

        // condiciones: esperar a ojo funciona, pero hay que usar «si» o «repetir hasta»
        val condiciones = mision("tortilla_4_condiciones")
        val aOjo = condiciones.programaInicial.instrucciones.toMutableList()
            .apply { add(3, cocina.shared.Instruccion("esperar", segundos = 1)) }
        val conEspera = condiciones.simular(cocina.shared.Programa(aOjo)).error
        assertEquals(listOf("si", "repetir_hasta"), conEspera?.estructurasQueFaltan)

        // funciones: las dos raciones a mano, sin «aprender» ni «usar receta»
        val funciones = mision("tortilla_5_funciones")
        val aMano = funciones.programaInicial.instrucciones.toMutableList()
            .apply { add(9, cocina.shared.Instruccion("ir_a", lugar = "fogon")) }
        val sinFuncion = funciones.simular(cocina.shared.Programa(aMano)).error
        assertEquals(listOf("aprender", "usar_receta"), sinFuncion?.estructurasQueFaltan)
        assertEquals("funcion", conceptoDe(sinFuncion!!, funciones.conceptos))
    }

    /**
     * Título y textos del chef, copiados de `prototipos/cocina-palabras/niveles.json`. Se emparejan por
     * concepto, no por posición: el prototipo puede tener misiones que el servidor aún no tiene (variables).
     */
    @Test
    fun lasMisionesTienenElTituloYLosTextosDeNivelesJson() {
        val archivo = carpetaNiveles.resolve("../prototipos/cocina-palabras/niveles.json")
        val niveles = cocina.shared.jsonCocina.parseToJsonElement(archivo.readText()).let {
            (it as kotlinx.serialization.json.JsonObject)["niveles"] as kotlinx.serialization.json.JsonArray
        }.map { it as kotlinx.serialization.json.JsonObject }
        fun texto(o: kotlinx.serialization.json.JsonObject, campo: String) =
            (o[campo] as kotlinx.serialization.json.JsonPrimitive).content
        for (id in misiones) {
            val receta = mision(id).recetaJson
            val esperado = niveles.singleOrNull { texto(it, "concepto") == texto(receta, "concepto") }
            assertNotNull(esperado, "$id: su concepto no está en niveles.json")
            assertEquals(texto(esperado, "titulo"), texto(receta, "titulo"), id)
            val chef = receta["chef"] as kotlinx.serialization.json.JsonObject
            for (campo in listOf("explicacion", "analogia", "fin")) assertEquals(texto(esperado, campo), texto(chef, campo), "$id $campo")
        }
    }

    // ── Carga del catálogo ───────────────────────────────────────────────

    private fun carpetaCon(vararg archivos: Pair<String, String>): File =
        Files.createTempDirectory("niveles").toFile().apply {
            deleteOnExit()
            archivos.forEach { (nombre, texto) -> resolve(nombre).apply { writeText(texto); deleteOnExit() } }
        }

    private val nivelMinimo = """
        { "receta": { "id": "uno", "titulo": "Uno" },
          "programaInicial": { "instrucciones": [] },
          "solucion": { "instrucciones": [] } }
    """.trimIndent()

    @Test
    fun cargaLosJsonDeLaCarpetaEIgnoraElResto() {
        val catalogo = CatalogoRecetas.cargar(carpetaCon("uno.json" to nivelMinimo, "LEEME.txt" to "hola"))
        assertEquals(listOf("uno"), catalogo.todos.map { it.id })
        assertEquals(emptyList(), catalogo.todos.single().conceptos)
    }

    @Test
    fun unaCarpetaQueNoExisteDaUnErrorClaro() {
        val error = assertFailsWith<ErrorDeReceta> { CatalogoRecetas.cargar(File("no-existe-esta-carpeta")) }
        assertTrue("NIVELES_DIR" in error.message!!)
    }

    @Test
    fun unArchivoMalFormadoDiceCualEs() {
        val error = assertFailsWith<ErrorDeReceta> {
            CatalogoRecetas.cargar(carpetaCon("roto.json" to "{ esto no es json"))
        }
        assertTrue(error.message!!.startsWith("roto.json"), error.message)
    }

    @Test
    fun unaRecetaSinSolucionNoSeCarga() {
        val error = assertFailsWith<ErrorDeReceta> {
            CatalogoRecetas.cargar(
                carpetaCon("uno.json" to """{ "receta": { "id": "uno", "titulo": "Uno" }, "programaInicial": { "instrucciones": [] } }"""),
            )
        }
        assertTrue("solucion" in error.message!!, error.message)
    }

    @Test
    fun dosRecetasConElMismoIdNoSeCargan() {
        val error = assertFailsWith<ErrorDeReceta> {
            CatalogoRecetas.cargar(carpetaCon("a.json" to nivelMinimo, "b.json" to nivelMinimo))
        }
        assertTrue("\"uno\"" in error.message!!, error.message)
    }
}
