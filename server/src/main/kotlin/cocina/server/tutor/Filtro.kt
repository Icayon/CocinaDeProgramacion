package cocina.server.tutor

import cocina.shared.AccionesTortilla
import cocina.shared.Instrucciones
import cocina.shared.MUNDO_TORTILLA
import cocina.shared.MUNDO_VASO

/**
 * Cómo se reconoce cada instrucción en una pista: por su nombre (`inclinarMano`, `dar_la_vuelta`) o por el
 * verbo en español en cualquier forma ("inclina", "inclinar", "inclínalo"...). Son raíces que se buscan al
 * principio de una palabra. Si se cuela alguna de más no pasa nada: la pista se descarta y se usa la
 * predefinida. Cada mundo tiene las suyas: "coge" es `cerrarMano` en el vaso y `coger` en la tortilla.
 */
private val RAICES_VASO: Map<String, List<String>> = mapOf(
    Instrucciones.MOVER_MANO to listOf("mover", "muev", "muév", "llev", "llév"),
    Instrucciones.ABRIR_MANO to listOf("abr", "ábr", "suelt", "solt"),
    Instrucciones.CERRAR_MANO to listOf("cerr", "cierr", "ciérr", "cog", "coj", "cóg", "agarr"),
    Instrucciones.LEVANTAR_MANO to listOf("levant", "sub", "súb"),
    Instrucciones.BAJAR_MANO to listOf("baj", "báj"),
    Instrucciones.INCLINAR_MANO to listOf("inclin", "inclín"),
    Instrucciones.ENDEREZAR_MANO to listOf("endere"),
    Instrucciones.ESPERAR to listOf("esper"),
)

/** Las 16 acciones de la tortilla, con los verbos del vocabulario del prototipo (`acciones.json`). */
private val RAICES_TORTILLA: Map<String, List<String>> = mapOf(
    AccionesTortilla.IR_A to listOf("ir_a", "ir a", "ve a", "vete", "vaya a", "camin", "acerc", "acérc"),
    AccionesTortilla.COGER to listOf("cog", "coj", "cóg", "agarr", "recog", "pill"),
    AccionesTortilla.DEJAR to listOf("dej", "déj", "suelt", "solt", "coloc"),
    AccionesTortilla.CORTAR to listOf("cort", "pel", "troce"),
    AccionesTortilla.BATIR to listOf("bat", "bát"),
    AccionesTortilla.ENCENDER_FUEGO to listOf("encend", "enciend", "enciénd", "prend"),
    AccionesTortilla.APAGAR_FUEGO to listOf("apag", "apág"),
    AccionesTortilla.ECHAR to listOf("ech", "éch", "viert", "vert", "añad"),
    AccionesTortilla.REMOVER to listOf("remov", "remuev", "remuév", "mene"),
    AccionesTortilla.ESPERAR to listOf("esper", "aguard"),
    AccionesTortilla.DAR_LA_VUELTA to listOf("vuelta", "volte"),
    AccionesTortilla.EMPLATAR to listOf("emplat"),
    AccionesTortilla.SERVIR to listOf("serv", "sirv"),
    AccionesTortilla.ABRIR to listOf("abr", "ábr"),
    AccionesTortilla.CERRAR to listOf("cerr", "cierr", "ciérr"),
    AccionesTortilla.LIMPIAR to listOf("limpi", "frieg", "friég"),
)

private fun patrones(raices: Map<String, List<String>>): Map<String, Regex> = raices.mapValues { (_, lista) ->
    // (?<!\p{L}): la raíz empieza una palabra ("abajo" no cuenta como "bajar").
    Regex("(?<!\\p{L})(" + lista.joinToString("|") { Regex.escape(it) } + ")")
}

private val PATRONES = mapOf(MUNDO_VASO to patrones(RAICES_VASO), MUNDO_TORTILLA to patrones(RAICES_TORTILLA))

/** Instrucciones distintas del [mundo] que nombra el texto. */
fun instruccionesNombradas(texto: String, mundo: String = MUNDO_VASO): Set<String> {
    val minusculas = texto.lowercase()
    return PATRONES.getValue(if (mundo == MUNDO_TORTILLA) MUNDO_TORTILLA else MUNDO_VASO)
        .filterValues { it.containsMatchIn(minusculas) }.keys
}

/** Con tantas instrucciones nombradas, la pista ya se parece demasiado a la solución. */
const val MAX_INSTRUCCIONES_EN_PISTA = 2

/** Una pista más larga que esto no es una pista: es una explicación (o un programa). */
const val MAX_LONGITUD_PISTA = 400

/** Motivo por el que la pista no vale, o null si vale. */
fun motivoParaDescartar(pista: String, mundo: String = MUNDO_VASO): String? {
    val nombradas = instruccionesNombradas(pista, mundo)
    return when {
        pista.isBlank() -> "la pista está vacía"
        pista.length > MAX_LONGITUD_PISTA -> "la pista es demasiado larga (${pista.length} caracteres)"
        nombradas.size > MAX_INSTRUCCIONES_EN_PISTA ->
            "la pista nombra ${nombradas.size} instrucciones (${nombradas.joinToString()})"
        else -> null
    }
}
