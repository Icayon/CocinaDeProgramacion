package cocina.shared

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer

/** Valor del campo `mundo` de una receta del mundo tortilla. Sin ese campo, la receta es del vaso. */
const val MUNDO_TORTILLA = "tortilla"
const val MUNDO_VASO = "vaso"

/**
 * Lo que tiene que cumplirse al terminar en el mundo "tortilla". Los campos que falten no se comprueban,
 * así cada misión pide solo su parte de la receta.
 */
@Serializable
data class ObjetivoTortilla(
    val patatasCortadas: Boolean? = null,
    /** Huevos batidos en el cuenco (o ya echados en la sartén). */
    val huevosBatidos: Boolean? = null,
    val neveraCerrada: Boolean? = null,
    /** true: el fuego debe acabar encendido; false: apagado. */
    val fuegoEncendido: Boolean? = null,
    val aceiteEnSarten: Boolean? = null,
    val patatasDoradas: Boolean? = null,
    val tortillaVolteada: Boolean? = null,
    val tortillaLista: Boolean? = null,
    val racionesServidas: Int? = null,
    val sinCharcos: Boolean? = null,
    /** El cocinero tiene que acabar con las manos vacías (p. ej. tras soltar el cuchillo). */
    val manosVacias: Boolean? = null,
    /** La tortilla (o el huevo del cuenco, si aún no se ha echado) tiene que llevar sal. */
    val salEnTortilla: Boolean? = null,
    /**
     * Estructuras que el programa tiene que usar (ejecutar) para cumplir la misión. Cada elemento es un
     * grupo de alternativas: `["aprender", "usar_receta"]` pide las dos; `[["si", "repetir_hasta"]]`, una de
     * las dos. Si todo lo demás está bien pero falta alguna, es `objetivo_no_cumplido`.
     */
    @Serializable(with = GruposDeEstructuras::class)
    val estructurasObligatorias: List<List<String>>? = null,
)

/** Lee cada elemento como un grupo: `"si"` es lo mismo que `["si"]`. */
object GruposDeEstructuras : JsonTransformingSerializer<List<List<String>>>(ListSerializer(ListSerializer(String.serializer()))) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        if (element is JsonArray) JsonArray(element.map { if (it is JsonPrimitive) JsonArray(listOf(it)) else it }) else element
}

@Serializable
data class RecetaTortilla(
    val id: String,
    val titulo: String,
    val mundo: String = MUNDO_TORTILLA,
    val mundoInicial: Cocina = Cocina(),
    val objetivo: ObjetivoTortilla = ObjetivoTortilla(),
    /** Acciones y estructuras que se pueden usar. Por defecto, todas. */
    val instruccionesDisponibles: List<String> = AccionesTortilla.TODAS + Estructuras.TODAS,
)
