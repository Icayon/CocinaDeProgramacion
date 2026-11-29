package cocina.server.profesor

import cocina.shared.Instruccion
import cocina.shared.Programa
import cocina.shared.jsonCocina
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Cómo llega el alumno a un fallo repetido: las órdenes que dio, en orden, hasta la que falla (marcada con ✗).
 * Con varios ejemplos del mismo fallo se ve el patrón («siempre coge el cuchillo antes de dejar la patata»).
 * Solo lleva órdenes del programa del alumno: nada de su nombre ni de la traza completa.
 */
@Serializable
data class EjemploFallo(
    val recetaId: String,
    val titulo: String,
    val bloque: String?,
    val mensaje: String?,
    val veces: Int,
    /** Hasta 3 intentos fallidos, del más reciente al más antiguo: las órdenes hasta la que falla. */
    val ordenes: List<List<String>>,
)

/** Máximo de fallos repetidos con ejemplos y de ejemplos por fallo (el prompt tiene que ser corto). */
private const val FALLOS_CON_EJEMPLOS = 3
private const val EJEMPLOS_POR_FALLO = 3

/** Órdenes que se enseñan antes de la que falla (las de antes no cuentan para el patrón). */
private const val ORDENES_ANTES = 7

/** Los ejemplos de los fallos más repetidos ([porPaso] viene ordenado de más a menos veces). */
fun ejemplosDeFallo(porPaso: List<CuentaPaso>, intentos: List<IntentoCompleto>): List<EjemploFallo> {
    val fallidos = intentos.filter { !it.exito }.sortedByDescending { it.creadoEn }.mapNotNull(::leerIntento)
    return porPaso.take(FALLOS_CON_EJEMPLOS).mapNotNull { p ->
        val ordenes = fallidos
            .filter { it.recetaId == p.recetaId && it.bloque == p.bloque && p.bloque != null }
            .take(EJEMPLOS_POR_FALLO)
            .map { it.ordenes }
        if (ordenes.isEmpty()) null
        else EjemploFallo(p.recetaId, p.titulo ?: p.recetaId, p.bloque, p.mensaje, p.veces, ordenes)
    }
}

private class IntentoLeido(val recetaId: String, val bloque: String, val ordenes: List<String>)

/** El programa y dónde falló según su traza; null si no se puede leer o no falló en un bloque. */
private fun leerIntento(i: IntentoCompleto): IntentoLeido? = try {
    val programa = jsonCocina.decodeFromString<Programa>(i.programaJson)
    val error = jsonCocina.parseToJsonElement(i.trazaJson).jsonObject["error"] as? JsonObject
    val ruta = (error?.get("ruta") as? JsonArray)?.map { it.jsonPrimitive.int }
    if (ruta.isNullOrEmpty()) {
        null
    } else {
        val arriba = ruta.first()
        val hasta = programa.instrucciones.take(arriba + 1)
        val desde = (hasta.size - ORDENES_ANTES - 1).coerceAtLeast(0)
        val ordenes = hasta.drop(desde).mapIndexed { k, b ->
            val texto = describirOrden(b)
            if (desde + k == arriba) "$texto ✗" else texto
        }
        IntentoLeido(i.recetaId, ruta.joinToString(".") { (it + 1).toString() }, if (desde > 0) listOf("…") + ordenes else ordenes)
    }
} catch (e: IllegalArgumentException) { // JSON roto o con otra forma: ese intento no da ejemplo
    null
}

private val LUGAR = mapOf(
    "nevera" to "la nevera", "despensa" to "la despensa", "encimera" to "la encimera (tabla)", "fogon" to "el fogón",
    "armario" to "el armario", "mesa" to "la mesa",
)
private val OBJETO = mapOf(
    "patatas" to "las patatas", "huevos" to "los huevos", "cuenco" to "el bol", "aceite" to "el aceite",
    "plato" to "un plato", "plato2" to "un plato", "cuchillo" to "el cuchillo", "sal" to "la sal",
)

/** Una orden como la diría el alumno: «coge el cuchillo», «ve a la despensa»… */
fun describirOrden(b: Instruccion): String {
    val lugar = b.lugar?.let { LUGAR[it] ?: it }
    val objeto = b.objeto?.let { OBJETO[it] ?: it }
    return when (b.nombre) {
        "ir_a" -> "ve a ${lugar ?: "?"}"
        "coger" -> "coge ${objeto ?: "(sin decir qué)"}"
        "dejar" -> if (lugar != null) "deja lo que lleva en $lugar" else "deja lo que lleva"
        "echar" -> "echa ${objeto ?: "(sin decir qué)"}"
        "cortar" -> "corta"
        "batir" -> "bate"
        "abrir" -> "abre la nevera"
        "cerrar" -> "cierra la nevera"
        "encender_fuego" -> "enciende el fuego"
        "apagar_fuego" -> "apaga el fuego"
        "esperar" -> "espera ${b.segundos ?: 3} s"
        "remover" -> "remueve"
        "dar_la_vuelta" -> "da la vuelta a la tortilla"
        "emplatar" -> "emplata"
        "servir" -> "sirve"
        "limpiar" -> "limpia"
        "repetir" -> "repite ${b.veces ?: "?"} veces (…)"
        "repetir_hasta" -> "repite hasta que ${b.condicion ?: "?"} (…)"
        "si" -> "si ${b.condicion ?: "?"} (…)"
        "aprender" -> "guarda la receta «${b.receta ?: "?"}»"
        "usar_receta" -> "usa la receta «${b.receta ?: "?"}»"
        "moverMano" -> "mueve la mano a ${b.destino ?: "?"}"
        else -> b.nombre
    }
}
