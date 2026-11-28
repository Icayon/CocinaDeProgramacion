package cocina.shared

/** Nombres de las acciones del mundo "tortilla", como en `acciones.json`. */
object AccionesTortilla {
    const val IR_A = "ir_a"
    const val COGER = "coger"
    const val DEJAR = "dejar"
    const val CORTAR = "cortar"
    const val BATIR = "batir"
    const val ENCENDER_FUEGO = "encender_fuego"
    const val APAGAR_FUEGO = "apagar_fuego"
    const val ECHAR = "echar"
    const val REMOVER = "remover"
    const val ESPERAR = "esperar"
    const val DAR_LA_VUELTA = "dar_la_vuelta"
    const val EMPLATAR = "emplatar"
    const val SERVIR = "servir"
    const val ABRIR = "abrir"
    const val CERRAR = "cerrar"
    const val LIMPIAR = "limpiar"

    val TODAS = listOf(
        IR_A, COGER, DEJAR, CORTAR, BATIR, ENCENDER_FUEGO, APAGAR_FUEGO, ECHAR,
        REMOVER, ESPERAR, DAR_LA_VUELTA, EMPLATAR, SERVIR, ABRIR, CERRAR, LIMPIAR,
    )
}

/** Bloques con estructura (`estructuras` de `acciones.json`). */
object Estructuras {
    const val REPETIR = "repetir"
    const val REPETIR_HASTA = "repetir_hasta"
    const val SI = "si"
    const val APRENDER = "aprender"
    const val USAR_RECETA = "usar_receta"

    val TODAS = listOf(REPETIR, REPETIR_HASTA, SI, APRENDER, USAR_RECETA)
}

/** Condiciones de `si` y `repetir_hasta` (`condiciones` de `acciones.json`). */
object Condiciones {
    const val MANOS_VACIAS = "manos_vacias"
    const val PATATAS_DORADAS = "patatas_doradas"
    const val TORTILLA_CUAJADA = "tortilla_cuajada"
    const val TORTILLA_LISTA = "tortilla_lista"
    const val FUEGO_ENCENDIDO = "fuego_encendido"
    const val FUEGO_APAGADO = "fuego_apagado"
    /** Necesita `objeto`. */
    const val TENGO_OBJETO = "tengo_objeto"

    val TODAS = listOf(
        MANOS_VACIAS, PATATAS_DORADAS, TORTILLA_CUAJADA, TORTILLA_LISTA,
        FUEGO_ENCENDIDO, FUEGO_APAGADO, TENGO_OBJETO,
    )
}

/** Límites para que ningún programa cuelgue el simulador. */
object Limites {
    const val VECES_MIN = 1
    const val VECES_MAX = 10
    /** Comprobaciones de un `repetir_hasta` sin que se cumpla antes de dar `bucle_sin_fin`. */
    const val VUELTAS_MAX = 20
    /** Recetas dentro de recetas (`usar_receta` anidados). */
    const val PROFUNDIDAD_MAX = 5
    /** Pasos de una traza. Al llegar aquí la ejecución se para con `bucle_sin_fin`. */
    const val PASOS_MAX = 500
    const val SEGUNDOS_MAX = 15
}

/** La ruta como la ve el alumno, contando desde 1: `[2, 0]` → `"3.1"`. */
fun rutaComoTexto(ruta: List<Int>): String = ruta.joinToString(".") { (it + 1).toString() }

/** Bloques del programa contando también los que van dentro de otros. */
fun Programa.contarBloques(): Int = instrucciones.sumOf { it.contarBloques() }

fun Instruccion.contarBloques(): Int = 1 + (cuerpo?.sumOf { it.contarBloques() } ?: 0)
