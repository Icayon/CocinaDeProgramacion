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
            val solucion = ejecutar(nivel.receta, nivel.solucion)
            assertTrue(solucion.objetivoCumplido, "la solución de ${nivel.id} falla: ${solucion.error}")
            val inicial = ejecutar(nivel.receta, nivel.programaInicial)
            assertFalse(inicial.objetivoCumplido, "el programa inicial de ${nivel.id} no debería funcionar")
        }
    }

    @Test
    fun verter200mlFallaPorInclinarElVasoAntesDeLlegarALaCazuela() {
        val nivel = assertNotNull(catalogoDePrueba().buscar("verter_200ml"))
        assertEquals(listOf("secuencia", "precondiciones"), nivel.conceptos)
        assertEquals(200, nivel.receta.objetivo.cazuelaMl)

        val traza = ejecutar(nivel.receta, nivel.programaInicial)
        assertEquals(TipoError.VASO_DERRAMADO, traza.error?.tipo)
        assertEquals(3, traza.error?.paso)

        val solucion = ejecutar(nivel.receta, nivel.solucion)
        assertEquals(200, solucion.mundoFinal.cazuela.ml)
    }

    @Test
    fun medir200mlFallaPorEsperarUnSegundoDeMas() {
        val nivel = assertNotNull(catalogoDePrueba().buscar("medir_200ml"))
        assertEquals(listOf("secuencia", "medir"), nivel.conceptos)

        val traza = ejecutar(nivel.receta, nivel.programaInicial)
        assertEquals(TipoError.OBJETIVO_NO_CUMPLIDO, traza.error?.tipo)
        assertEquals(250, traza.mundoFinal.cazuela.ml)
        assertEquals("medir", conceptoDe(TipoError.OBJETIVO_NO_CUMPLIDO, nivel.conceptos))

        val solucion = ejecutar(nivel.receta, nivel.solucion)
        assertEquals(200, solucion.mundoFinal.cazuela.ml)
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
