package cocina.shared

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Sitios a los que se puede mover la mano. `vaso` es "donde esté el vaso". */
@Serializable
enum class Lugar {
    @SerialName("reposo") REPOSO,
    @SerialName("vaso") VASO,
    @SerialName("cazuela") CAZUELA,
    @SerialName("mesa") MESA,
}

/** Lo que sujeta la mano. */
@Serializable
enum class Sujeto {
    @SerialName("nada") NADA,
    @SerialName("vaso") VASO,
}

/** Dónde está el vaso: en la mesa, en la mano o en el suelo (roto). */
@Serializable
enum class PosicionVaso {
    @SerialName("mesa") MESA,
    @SerialName("mano") MANO,
    @SerialName("suelo") SUELO,
}

@Serializable
data class Mano(
    val posicion: Lugar = Lugar.REPOSO,
    val abierta: Boolean = true,
    val sujeta: Sujeto = Sujeto.NADA,
    val levantada: Boolean = false,
    val inclinada: Boolean = false,
)

@Serializable
data class Vaso(
    val posicion: PosicionVaso = PosicionVaso.MESA,
    val ml: Int = 250,
)

@Serializable
data class Cazuela(
    val ml: Int = 0,
)

/** Estado completo de la cocina en un instante. */
@Serializable
data class Mundo(
    val mano: Mano = Mano(),
    val vaso: Vaso = Vaso(),
    val cazuela: Cazuela = Cazuela(),
)
