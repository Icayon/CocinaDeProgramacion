package cocina.server.tutor

import cocina.shared.TipoError

/**
 * Pistas que se usan cuando Gemini falla, tarda demasiado o su pista se descarta: la demo nunca se queda
 * colgada. Siguen las mismas reglas que las de Gemini: nivel 1 es una pregunta general, nivel 2 habla del
 * tipo de error y nivel 3 dice qué paso revisar ({paso}), nombrando como mucho una instrucción.
 * Un test comprueba que ninguna nombra 3 o más instrucciones.
 */
object Predefinidas {
    private val textos: Map<TipoError, List<String>> = mapOf(
        TipoError.VASO_DERRAMADO to listOf(
            "¿Dónde tiene que estar el vaso justo en el momento en que cae el agua?",
            "El agua se ha caído fuera de la cazuela. Piensa en el orden: ¿dónde estaba la mano cuando el vaso empezó a echar agua?",
            "Revisa el paso {paso}: ¿la mano ya está encima de la cazuela cuando usas inclinarMano?",
        ),
        TipoError.VASO_ROTO to listOf(
            "¿Qué le pasa a un vaso de cristal que cae desde arriba?",
            "El vaso se ha caído desde arriba. Antes de que el robot deje el vaso, piensa a qué altura tiene que estar.",
            "Revisa el paso {paso}: ¿está la mano abajo, apoyada en la mesa, cuando usas abrirMano?",
        ),
        TipoError.PRECONDICION_NO_CUMPLIDA to listOf(
            "Cada movimiento necesita que antes se cumpla algo. ¿Qué tenía que estar preparado antes de ese paso?",
            "El robot no ha podido hacer una instrucción porque faltaba algo antes. Lee el mensaje del error: ¿qué necesitaba?",
            "Revisa el paso {paso}: piensa qué tendría que haber pasado justo antes para que el robot pueda hacerlo.",
        ),
        TipoError.OBJETIVO_NO_CUMPLIDO to listOf(
            "El robot ha terminado, pero la cocina no ha quedado como pide la receta. ¿Qué es lo que falta?",
            "Compara cómo acaba la cocina con el objetivo: cantidad de agua, dónde queda el vaso y dónde queda la mano.",
            "Mira el final de tu programa: después del último paso, ¿qué parte del objetivo sigue sin cumplirse?",
        ),
        TipoError.INSTRUCCION_DESCONOCIDA to listOf(
            "¿Todas tus instrucciones son de las que entiende el robot en esta receta?",
            "Hay una instrucción que el robot no entiende o a la que le falta un dato. Fíjate en lo que necesita cada bloque.",
            "Revisa el paso {paso}: ¿es una instrucción que el robot conoce y tiene todos sus datos?",
        ),
    )

    /** La pista predefinida para el tipo de error y el nivel (1–3). [paso] es el índice (0, 1, 2...). */
    fun para(tipo: TipoError, nivel: Int, paso: Int?): String {
        val plantilla = textos.getValue(tipo)[nivel.coerceIn(1, 3) - 1]
        val numero = paso?.let { (it + 1).toString() } ?: "final"
        return plantilla.replace("{paso}", numero)
    }
}
