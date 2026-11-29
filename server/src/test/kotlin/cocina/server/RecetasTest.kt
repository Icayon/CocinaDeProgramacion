package cocina.server

import cocina.server.intentos.conceptoDe
import cocina.server.recetas.CatalogoRecetas
import cocina.server.recetas.ErrorDeReceta
import cocina.shared.TipoError
import cocina.shared.ejecutar
import cocina.shared.jsonCocina
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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
    fun elMundoDelVasoSigueFuncionandoAunqueNoHayaMisionesDelVaso() {
        val nivel = nivelVasoDePrueba()
        assertEquals("vaso", nivel.mundo)
        assertEquals(listOf("secuencia", "precondiciones"), nivel.conceptos)

        val traza = ejecutar(nivel.vaso!!, nivel.programaInicial)
        assertEquals(TipoError.VASO_DERRAMADO, traza.error?.tipo)
        assertEquals(3, traza.error?.paso)

        val solucion = ejecutar(nivel.vaso!!, nivel.solucion)
        assertEquals(200, solucion.mundoFinal.cazuela.ml)
    }

    // ── Las tres misiones de pinche ──────────────────────────────────────

    private val misiones = listOf("pinche_1_patata", "pinche_2_huevos", "pinche_3_cocinar")

    private fun mision(id: String) = assertNotNull(catalogoDePrueba().buscar(id), id)

    private fun sinElPrimero(nivel: cocina.server.recetas.Nivel, nombre: String) =
        cocina.shared.Programa(nivel.solucion.instrucciones.toMutableList().apply { removeAt(indexOfFirst { it.nombre == nombre }) })

    @Test
    fun enLevelsSoloEstanLasTresMisionesDePinche() {
        assertEquals(misiones, catalogoDePrueba().todos.map { it.id })
        for (id in misiones) {
            val nivel = mision(id)
            assertEquals("tortilla", nivel.mundo)
            assertEquals(listOf("secuencia"), nivel.conceptos, id)
            assertTrue(nivel.programaInicial.instrucciones.isEmpty(), "$id empieza con el programa vacío")
            assertNull(nivel.tortilla!!.objetivo.estructurasObligatorias, id)
        }
    }

    /** Los errores típicos de cada misión: el tipo, el bloque donde falla y su concepto. */
    @Test
    fun cadaMisionFallaDondeSeEquivocaUnAlumno() {
        data class Caso(val nivel: cocina.server.recetas.Nivel, val mision: String, val programa: cocina.shared.Programa, val tipo: TipoError, val ruta: List<Int>?)
        val patata = mision("pinche_1_patata")
        val huevos = mision("pinche_2_huevos")
        val cocinar = mision("pinche_3_cocinar")
        val casos = listOf(
            // corta con la patata en la mano (sin dejarla ni coger el cuchillo)
            Caso(patata, "patata en la mano", jsonCocina.decodeFromString(PROGRAMA_CORTA_EN_LA_MANO), TipoError.PRECONDICION_NO_CUMPLIDA, listOf(3)),
            Caso(patata, "sin cuchillo", jsonCocina.decodeFromString(PROGRAMA_CORTA_SIN_CUCHILLO), TipoError.OBJETO_NO_DISPONIBLE, listOf(4)),
            Caso(patata, "con el cuchillo en la mano", cocina.shared.Programa(patata.solucion.instrucciones.dropLast(1)), TipoError.OBJETIVO_NO_CUMPLIDO, null),
            Caso(huevos, "bate con los huevos en la mano", sinElPrimero(huevos, "dejar"), TipoError.PRECONDICION_NO_CUMPLIDA, listOf(5)),
            Caso(huevos, "nevera cerrada", sinElPrimero(huevos, "abrir"), TipoError.OBJETO_NO_DISPONIBLE, listOf(1)),
            Caso(cocinar, "huevo sin dorar las patatas", sinElPrimero(cocinar, "esperar"), TipoError.PRECONDICION_NO_CUMPLIDA, listOf(18)),
            Caso(cocinar, "sin sal", cocina.shared.Programa(cocinar.solucion.instrucciones.drop(5)), TipoError.OBJETIVO_NO_CUMPLIDO, null),
        )
        for (caso in casos) {
            val nivel = caso.nivel
            val error = assertNotNull(nivel.simular(caso.programa).error, caso.mision)
            assertEquals(caso.tipo, error.tipo, "${caso.mision}: ${error.mensaje}")
            assertEquals(caso.ruta, error.ruta, caso.mision)
            assertEquals("secuencia", conceptoDe(error, nivel.conceptos), caso.mision)
        }
    }

    @Test
    fun losObjetivosNuevosDicenQueFalta() {
        val patata = mision("pinche_1_patata")
        val conCuchillo = patata.simular(cocina.shared.Programa(patata.solucion.instrucciones.dropLast(1))).error!!
        assertTrue("cuchillo" in conCuchillo.mensaje || "manos" in conCuchillo.mensaje, conCuchillo.mensaje)
        val cocinar = mision("pinche_3_cocinar")
        val sinSal = cocinar.simular(cocina.shared.Programa(cocinar.solucion.instrucciones.drop(5))).error!!
        assertTrue("sal" in sinSal.mensaje, sinSal.mensaje)
    }

    @Test
    fun lasMisionesSeResuelvenConLosBloquesDeLaComanda() {
        val bloques = misiones.associateWith { mision(it).solucion.instrucciones.size }
        assertEquals(mapOf("pinche_1_patata" to 7, "pinche_2_huevos" to 7, "pinche_3_cocinar" to 27), bloques)
    }

    @Test
    fun unaMisionConEstructuraObligatoriaLaExige() {
        // ya no hay misiones de bucles en levels/, pero el servidor sigue sabiendo qué concepto falta
        val bucles = nivelBuclesDePrueba()
        val repetir3 = bucles.programaInicial.instrucciones.map { if (it.nombre == "repetir") it.copy(veces = 3) else it }
        val conRepetir3 = bucles.simular(cocina.shared.Programa(repetir3))
        assertFalse(conRepetir3.objetivoCumplido)
        assertEquals(TipoError.OBJETIVO_NO_CUMPLIDO, conRepetir3.error?.tipo)
        assertEquals(listOf("repetir_hasta"), conRepetir3.error?.estructurasQueFaltan)
        assertEquals("bucle", conceptoDe(conRepetir3.error!!, bucles.conceptos))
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
