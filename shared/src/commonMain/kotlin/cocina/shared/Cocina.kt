package cocina.shared

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Mundo "tortilla": la cocina del prototipo `cocina-palabras` (hoy integrado en `web/`), con los mismos nombres
// que su `acciones.json` para que la web anime sin traducir nada.

/** Los seis sitios de la cocina. El cocinero solo actúa donde está (es literal). */
@Serializable
enum class LugarCocina {
    @SerialName("nevera") NEVERA,
    @SerialName("despensa") DESPENSA,
    @SerialName("encimera") ENCIMERA,
    @SerialName("fogon") FOGON,
    @SerialName("armario") ARMARIO,
    @SerialName("mesa") MESA,
}

/** Dónde está un objeto: en un mueble, en las manos, en el suelo, en la sartén o ya usado. */
@Serializable
enum class PosicionObjeto {
    @SerialName("nevera") NEVERA,
    @SerialName("despensa") DESPENSA,
    @SerialName("encimera") ENCIMERA,
    @SerialName("fogon") FOGON,
    @SerialName("armario") ARMARIO,
    @SerialName("mesa") MESA,
    @SerialName("manos") MANOS,
    @SerialName("suelo") SUELO,
    @SerialName("sarten") SARTEN,
    /** Los huevos, una vez batidos en el cuenco. */
    @SerialName("usado") USADO,
}

/** Objetos que se pueden llevar en las manos. */
@Serializable
enum class Cosa {
    @SerialName("patatas") PATATAS,
    @SerialName("huevos") HUEVOS,
    @SerialName("aceite") ACEITE,
    @SerialName("cuenco") CUENCO,
    @SerialName("plato") PLATO,
    @SerialName("plato2") PLATO2,
    /** El cuchillo: para cortar hay que tenerlo en la mano (misiones de Pinche). */
    @SerialName("cuchillo") CUCHILLO,
    /** El salero. La sal se echa en el cuenco con los huevos. */
    @SerialName("sal") SAL,
}

@Serializable
enum class TipoCharco {
    @SerialName("aceite") ACEITE,
    @SerialName("huevo") HUEVO,
    @SerialName("sal") SAL,
}

@Serializable
data class Cocinero(
    /** Null: en medio de la cocina, junto a ningún mueble (así empieza el prototipo). */
    val lugar: LugarCocina? = null,
    /** Lo que lleva en las manos. Ese objeto tiene además `posicion: "manos"`. */
    val manos: Cosa? = null,
)

@Serializable
data class Patatas(val posicion: PosicionObjeto = PosicionObjeto.DESPENSA, val cortadas: Boolean = false)

@Serializable
data class Huevos(val posicion: PosicionObjeto = PosicionObjeto.NEVERA)

@Serializable
data class Cuenco(
    val posicion: PosicionObjeto = PosicionObjeto.ENCIMERA,
    val batido: Boolean = false,
    /** Lleva sal (se echa en el cuenco y pasa a la sartén con el huevo). */
    val sal: Boolean = false,
)

@Serializable
data class Cuchillo(val posicion: PosicionObjeto = PosicionObjeto.ENCIMERA)

@Serializable
data class Salero(val posicion: PosicionObjeto = PosicionObjeto.DESPENSA)

@Serializable
data class Aceite(val posicion: PosicionObjeto = PosicionObjeto.DESPENSA)

@Serializable
data class Plato(val posicion: PosicionObjeto = PosicionObjeto.ARMARIO, val racion: Boolean = false)

/**
 * La sartén del fogón. Las cocciones se cuentan en tics (ver [Tiempos]).
 * - `coccionPatatas`: tics friéndose; doradas desde [Tiempos.PATATAS_DORADAS].
 * - `cuajado`: tics del huevo por el primer lado; se le puede dar la vuelta desde [Tiempos.TORTILLA_CUAJADA].
 * - `coccionVuelta`: tics por el segundo lado; lista desde [Tiempos.TORTILLA_LISTA].
 * - `racionesSacadas`: raciones ya emplatadas (la tortilla da dos; con la segunda la sartén se vacía).
 * - `rota` y `quemada`: solo para animar el fallo (`tortilla_rota`, `comida_quemada`).
 */
@Serializable
data class Sarten(
    val aceite: Boolean = false,
    val patatas: Boolean = false,
    val coccionPatatas: Int = 0,
    val huevo: Boolean = false,
    /** El huevo que se echó llevaba sal. */
    val sal: Boolean = false,
    val cuajado: Int = 0,
    val volteada: Boolean = false,
    val coccionVuelta: Int = 0,
    val racionesSacadas: Int = 0,
    val rota: Boolean = false,
    val quemada: Boolean = false,
)

/** Un charco en el suelo, junto a un mueble (o en medio de la cocina si `lugar` falta). */
@Serializable
data class Charco(val tipo: TipoCharco, val lugar: LugarCocina? = null)

/** Estado completo de la cocina del mundo "tortilla" en un instante. */
@Serializable
data class Cocina(
    val cocinero: Cocinero = Cocinero(),
    val patatas: Patatas = Patatas(),
    val huevos: Huevos = Huevos(),
    val cuenco: Cuenco = Cuenco(),
    val aceite: Aceite = Aceite(),
    val plato: Plato = Plato(),
    val plato2: Plato = Plato(),
    val cuchillo: Cuchillo = Cuchillo(),
    val sal: Salero = Salero(),
    val neveraAbierta: Boolean = false,
    val fuegoEncendido: Boolean = false,
    val sarten: Sarten = Sarten(),
    val charcos: List<Charco> = emptyList(),
    val racionesServidas: Int = 0,
    /** Tics que han pasado desde el principio. */
    val tic: Int = 0,
)

/** Tiempos de cocción, en tics. Cada acción dura 1 tic; `esperar(s)`, s tics; `remover` fríe 1 tic más. */
object Tiempos {
    const val PATATAS_DORADAS = 6
    const val PATATAS_QUEMADAS = 12
    const val TORTILLA_CUAJADA = 4
    const val TORTILLA_LISTA = 3
    /** Tics de más al fuego, una vez cuajada o lista, antes de quemarse. */
    const val MARGEN_QUEMADO = 8
}
