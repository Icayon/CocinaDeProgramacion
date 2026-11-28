package cocina.server.tutor

import cocina.shared.Instrucciones

/**
 * Cómo se reconoce cada instrucción en una pista: por su nombre (`inclinarMano`) o por el verbo en español
 * en cualquier forma ("inclina", "inclinar", "inclínalo"...). Son raíces que se buscan al principio de una
 * palabra. Si se cuela alguna de más no pasa nada: la pista se descarta y se usa la predefinida.
 */
private val RAICES: Map<String, List<String>> = mapOf(
    Instrucciones.MOVER_MANO to listOf("mover", "muev", "muév", "llev", "llév"),
    Instrucciones.ABRIR_MANO to listOf("abr", "ábr", "suelt", "solt"),
    Instrucciones.CERRAR_MANO to listOf("cerr", "cierr", "ciérr", "cog", "coj", "cóg", "agarr"),
    Instrucciones.LEVANTAR_MANO to listOf("levant", "sub", "súb"),
    Instrucciones.BAJAR_MANO to listOf("baj", "báj"),
    Instrucciones.INCLINAR_MANO to listOf("inclin", "inclín"),
    Instrucciones.ENDEREZAR_MANO to listOf("endere"),
    Instrucciones.ESPERAR to listOf("esper"),
)

private val PATRONES: Map<String, Regex> = RAICES.mapValues { (_, raices) ->
    // (?<!\p{L}): la raíz empieza una palabra ("abajo" no cuenta como "bajar").
    Regex("(?<!\\p{L})(" + raices.joinToString("|") { Regex.escape(it) } + ")")
}

/** Instrucciones distintas que nombra el texto. */
fun instruccionesNombradas(texto: String): Set<String> {
    val minusculas = texto.lowercase()
    return PATRONES.filterValues { it.containsMatchIn(minusculas) }.keys
}

/** Con tantas instrucciones nombradas, la pista ya se parece demasiado a la solución. */
const val MAX_INSTRUCCIONES_EN_PISTA = 2

/** Una pista más larga que esto no es una pista: es una explicación (o un programa). */
const val MAX_LONGITUD_PISTA = 400

/** Motivo por el que la pista no vale, o null si vale. */
fun motivoParaDescartar(pista: String): String? {
    val nombradas = instruccionesNombradas(pista)
    return when {
        pista.isBlank() -> "la pista está vacía"
        pista.length > MAX_LONGITUD_PISTA -> "la pista es demasiado larga (${pista.length} caracteres)"
        nombradas.size > MAX_INSTRUCCIONES_EN_PISTA ->
            "la pista nombra ${nombradas.size} instrucciones (${nombradas.joinToString()})"
        else -> null
    }
}
