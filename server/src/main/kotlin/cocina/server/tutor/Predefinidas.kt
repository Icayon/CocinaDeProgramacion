package cocina.server.tutor

import cocina.server.intentos.CONCEPTO_DE_ESTRUCTURA
import cocina.shared.MUNDO_TORTILLA
import cocina.shared.MUNDO_VASO
import cocina.shared.TipoError

/**
 * Pistas que se usan cuando Gemini falla, tarda demasiado o su pista se descarta: la demo nunca se queda
 * colgada. Siguen las mismas reglas que las de Gemini: nivel 1 es una pregunta general, nivel 2 habla del
 * tipo de error y nivel 3 dice qué revisar ({donde}: «el paso 4», «el bloque 6.1» o «el final»), nombrando
 * como mucho una instrucción. Un test comprueba que las de nivel 1 y 2 no nombran ninguna y que ninguna
 * nombra 3 o más, con el filtro de su mundo.
 */
object Predefinidas {
    /** Las del vaso, y las de los errores que solo existen en la tortilla. */
    private val textos: Map<TipoError, List<String>> = mapOf(
        TipoError.VASO_DERRAMADO to listOf(
            "¿Dónde tiene que estar el vaso justo en el momento en que cae el agua?",
            "El agua se ha caído fuera de la cazuela. Piensa en el orden: ¿dónde estaba la mano cuando el vaso empezó a echar agua?",
            "Revisa {donde}: ¿la mano ya está encima de la cazuela cuando usas inclinarMano?",
        ),
        TipoError.VASO_ROTO to listOf(
            "¿Qué le pasa a un vaso de cristal que cae desde arriba?",
            "El vaso se ha caído desde arriba. Antes de que el robot deje el vaso, piensa a qué altura tiene que estar.",
            "Revisa {donde}: ¿está la mano abajo, apoyada en la mesa, cuando usas abrirMano?",
        ),
        TipoError.PRECONDICION_NO_CUMPLIDA to listOf(
            "Cada movimiento necesita que antes se cumpla algo. ¿Qué tenía que estar preparado antes de ese paso?",
            "El robot no ha podido hacer una instrucción porque faltaba algo antes. Lee el mensaje del error: ¿qué necesitaba?",
            "Revisa {donde}: piensa qué tendría que haber pasado justo antes para que el robot pueda hacerlo.",
        ),
        TipoError.OBJETIVO_NO_CUMPLIDO to listOf(
            "El robot ha terminado, pero la cocina no ha quedado como pide la receta. ¿Qué es lo que falta?",
            "Compara cómo acaba la cocina con el objetivo: cantidad de agua, dónde queda el vaso y dónde queda la mano.",
            "Mira el final de tu programa: después del último paso, ¿qué parte del objetivo sigue sin cumplirse?",
        ),
        TipoError.INSTRUCCION_DESCONOCIDA to listOf(
            "¿Todas tus instrucciones son de las que entiende el robot en esta receta?",
            "Hay una instrucción que el robot no entiende o a la que le falta un dato. Fíjate en lo que necesita cada bloque.",
            "Revisa {donde}: ¿es una instrucción que el robot conoce y tiene todos sus datos?",
        ),
        // Mundo "tortilla"
        TipoError.LUGAR_EQUIVOCADO to listOf(
            "El cocinero es muy literal: hace las cosas justo donde está. ¿Dónde estaba en ese momento?",
            "El cocinero no estaba en el sitio de esa acción. Piensa en qué mueble tiene que estar antes de hacerla.",
            "Revisa {donde}: ¿hace falta un ir_a antes de ese bloque?",
        ),
        TipoError.MANOS_OCUPADAS to listOf(
            "¿Cuántas cosas caben a la vez en las manos del cocinero?",
            "Las manos del cocinero ya estaban ocupadas. ¿Qué tendría que pasar con lo que tenía antes de tener otra cosa?",
            "Revisa {donde}: antes de ese bloque, ¿hace falta un dejar?",
        ),
        TipoError.OBJETO_NO_DISPONIBLE to listOf(
            "¿Está a mano lo que necesita el cocinero en ese momento?",
            "Lo que necesitaba el cocinero no estaba junto a él o no lo tenía en las manos. ¿Dónde estaba?",
            "Revisa {donde}: piensa dónde está ese objeto y qué tiene que pasar antes para tenerlo.",
        ),
        TipoError.COMIDA_QUEMADA to listOf(
            "¿Cómo sabe un cocinero de verdad cuándo tiene que parar de cocinar algo?",
            "Se ha quemado porque ha estado demasiado tiempo al fuego. Un número fijo de veces no mira cómo va la comida: ¿qué bloque sí puede mirarlo?",
            "Revisa {donde}: en vez de un número de veces, prueba un repetir_hasta con la condición de que esté hecho.",
        ),
        TipoError.TORTILLA_ROTA to listOf(
            "¿Qué le pasa a una tortilla que todavía está líquida por arriba?",
            "La tortilla se ha roto porque aún no había cuajado. ¿Cómo puede comprobar el cocinero si ya está lista para eso?",
            "Revisa {donde}: antes de ese bloque, comprueba o espera a que se cumpla tortilla_cuajada.",
        ),
        TipoError.BUCLE_SIN_FIN to listOf(
            "¿Puede cumplirse alguna vez la condición de tu bucle?",
            "El bucle no termina nunca: lo que pasa dentro no consigue que cambie la condición. ¿Qué falta para que cambie?",
            "Revisa {donde}: mira qué necesita la condición para cumplirse (por ejemplo, sin fuego nada se cocina) o si una receta se usa a sí misma.",
        ),
    )

    /** En la tortilla, los errores que comparte con el vaso hablan del cocinero y de la misión. */
    private val textosTortilla: Map<TipoError, List<String>> = mapOf(
        TipoError.PRECONDICION_NO_CUMPLIDA to listOf(
            "Cada acción necesita que antes se cumpla algo. ¿Qué tenía que estar preparado antes de ese bloque?",
            "El cocinero no ha podido hacer una acción porque faltaba algo antes. Lee el mensaje: ¿qué necesitaba?",
            "Revisa {donde}: piensa qué tendría que haber pasado justo antes para que el cocinero pueda hacerlo.",
        ),
        TipoError.OBJETIVO_NO_CUMPLIDO to listOf(
            "El cocinero ha terminado, pero la cocina no ha quedado como pide la misión. ¿Qué es lo que falta?",
            "Compara cómo acaba la cocina con lo que pide la misión: lee el mensaje y fíjate en qué parte no se cumple.",
            "Mira el final de tu programa: ¿qué falta para que se cumpla lo que pide la misión? A veces hay que esperar a que algo esté hecho.",
        ),
        TipoError.INSTRUCCION_DESCONOCIDA to listOf(
            "¿Todos tus bloques son de los que entiende el cocinero en esta misión?",
            "Hay un bloque que el cocinero no entiende o al que le falta un dato: un sitio, un objeto, un número o una condición.",
            "Revisa {donde}: ¿es un bloque de esta misión y tiene todos sus datos?",
        ),
    )

    /**
     * El programa sale bien pero no usa la estructura que practica la misión. Explican el concepto,
     * nunca dicen dónde ponerla ni qué bloques llevar dentro.
     */
    private val textosEstructura: Map<String, List<String>> = mapOf(
        "bucle" to listOf(
            "Tu cocina ha salido bien, pero esta misión va de bucles. ¿Hay algo en tu programa que dependa de cómo va la comida y no de un número fijo?",
            "Un bucle repite unos bloques sin escribirlos otra vez. Unos se repiten un número de veces y otros hasta que algo se cumple, como un cocinero que mira la sartén hasta que todo está en su punto.",
            "Piensa qué condición dice que la comida ya está en su punto y busca un bucle que se repita hasta que esa condición se cumpla.",
        ),
        "condicion" to listOf(
            "Tu cocina ha salido bien, pero esta misión va de condiciones. ¿Cómo puede el cocinero decidir qué hacer según lo que está pasando en la sartén?",
            "Una condición hace que unos bloques solo ocurran si algo es verdad; si no lo es, el cocinero se los salta. Así el programa no depende de la suerte ni de contar el tiempo exacto.",
            "Busca el momento de tu programa en el que hay que comprobar cómo está la tortilla antes de seguir, y usa ahí una condición o un bucle con condición.",
        ),
        "funcion" to listOf(
            "Tu cocina ha salido bien, pero esta misión va de funciones. ¿Hay algún trozo de tu programa que se repita igual dos veces?",
            "Una función es un grupo de bloques con un nombre: se guarda una vez y después basta con usar su nombre para que el cocinero haga todo el grupo.",
            "Busca los bloques que se repiten en tu programa: una función los guarda una sola vez con un nombre. Piensa cuántas veces necesitas usar ese nombre.",
        ),
    )

    /**
     * La pista predefinida para el tipo de error y el nivel (1–3). [paso] es el índice (0, 1, 2...);
     * [bloque] ("6.1"), si lo hay, se prefiere al paso. Con [estructurasQueFaltan] (objetivo cumplido pero
     * sin la estructura de la misión) la pista explica el concepto de esa estructura.
     */
    fun para(
        tipo: TipoError,
        nivel: Int,
        paso: Int?,
        mundo: String = MUNDO_VASO,
        bloque: String? = null,
        estructurasQueFaltan: List<String>? = null,
    ): String {
        val i = nivel.coerceIn(1, 3) - 1
        val concepto = estructurasQueFaltan.orEmpty().firstNotNullOfOrNull { CONCEPTO_DE_ESTRUCTURA[it] }
        textosEstructura[concepto]?.let { return it[i] }
        val lista = (if (mundo == MUNDO_TORTILLA) textosTortilla[tipo] else null) ?: textos.getValue(tipo)
        val donde = bloque?.let { "el bloque $it" } ?: paso?.let { "el paso ${it + 1}" } ?: "el final"
        return lista[i].replace("{donde}", donde)
    }

    /** Conceptos con pistas propias para cuando falta una estructura (para los tests). */
    val conceptosDeEstructura: Set<String> get() = textosEstructura.keys
}
