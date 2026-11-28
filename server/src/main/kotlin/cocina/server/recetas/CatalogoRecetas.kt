package cocina.server.recetas

import cocina.shared.Programa
import cocina.shared.Receta
import cocina.shared.ejecutar
import cocina.shared.jsonCocina
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import org.slf4j.LoggerFactory
import java.io.File

/**
 * Una receta tal como está en `levels/<id>.json`.
 * - [recetaJson]: la receta tal cual viene en el archivo (con `conceptos`), para enviarla a la web
 *   sin cambios: la web se la pasa directamente a `ejecutarJson`.
 * - [solucion]: el programa correcto. NUNCA se envía a la web.
 */
class Nivel(
    val receta: Receta,
    val recetaJson: JsonObject,
    val conceptos: List<String>,
    val programaInicial: Programa,
    val solucion: Programa,
) {
    val id get() = receta.id
    override fun toString() = "Nivel(id=$id)"
}

class ErrorDeReceta(mensaje: String) : RuntimeException(mensaje)

/** Las recetas cargadas al arrancar, por id y en orden de id. */
class CatalogoRecetas(niveles: List<Nivel>) {
    private val porId: Map<String, Nivel> = niveles.sortedBy { it.id }.associateBy { it.id }

    val todos: Collection<Nivel> get() = porId.values

    fun buscar(id: String): Nivel? = porId[id]

    companion object {
        private val log = LoggerFactory.getLogger(CatalogoRecetas::class.java)

        /**
         * Lee todos los `*.json` de [carpeta]. Lanza [ErrorDeReceta] si la carpeta no existe, si un
         * archivo no se entiende o si dos recetas tienen el mismo id. Si una solución no cumple el
         * objetivo, solo avisa en el log (el error está en el archivo, no en el servidor).
         */
        fun cargar(carpeta: File): CatalogoRecetas {
            if (!carpeta.isDirectory) {
                throw ErrorDeReceta(
                    "No existe la carpeta de recetas \"${carpeta.path}\" (NIVELES_DIR). " +
                        "Arranca el servidor desde la raíz del repositorio o cambia NIVELES_DIR.",
                )
            }
            val archivos = carpeta.listFiles { f -> f.isFile && f.extension == "json" }.orEmpty().sortedBy { it.name }
            val niveles = archivos.map { leer(it) }

            niveles.groupBy { it.id }.filterValues { it.size > 1 }.keys.firstOrNull()?.let {
                throw ErrorDeReceta("Hay dos recetas con el id \"$it\" en ${carpeta.path}.")
            }
            for (nivel in niveles) {
                if (!ejecutar(nivel.receta, nivel.solucion).objetivoCumplido) {
                    log.warn("La solución de la receta {} no cumple su objetivo: revisa el archivo.", nivel.id)
                }
            }
            return CatalogoRecetas(niveles)
        }

        fun leer(archivo: File): Nivel = try {
            desdeTexto(archivo.readText(Charsets.UTF_8))
        } catch (e: ErrorDeReceta) {
            throw ErrorDeReceta("${archivo.name}: ${e.message}")
        }

        fun desdeTexto(texto: String): Nivel {
            val raiz = try {
                jsonCocina.parseToJsonElement(texto).jsonObject
            } catch (e: IllegalArgumentException) {
                throw ErrorDeReceta("no es un objeto JSON válido.")
            }
            fun objeto(campo: String) = raiz[campo] as? JsonObject
                ?: throw ErrorDeReceta("falta el objeto \"$campo\".")

            val recetaJson = objeto("receta")
            return try {
                Nivel(
                    receta = jsonCocina.decodeFromJsonElement<Receta>(recetaJson),
                    recetaJson = recetaJson,
                    conceptos = (recetaJson["conceptos"] as? JsonArray).orEmpty()
                        .mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content },
                    programaInicial = jsonCocina.decodeFromJsonElement<Programa>(objeto("programaInicial")),
                    solucion = jsonCocina.decodeFromJsonElement<Programa>(objeto("solucion")),
                )
            } catch (e: IllegalArgumentException) { // incluye SerializationException
                throw ErrorDeReceta("formato no válido (${e.message?.lineSequence()?.firstOrNull()}).")
            }
        }
    }
}
