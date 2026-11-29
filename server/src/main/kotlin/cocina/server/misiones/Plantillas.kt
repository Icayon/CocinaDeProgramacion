package cocina.server.misiones

import cocina.server.profesor.AgregadosAlumno

/**
 * Misiones sin IA: lo que se usa para «misión a partir del estudio» si Gemini falla. Se elige según el fallo
 * más frecuente del alumno y pasan por la misma conversión y validación que los borradores de la IA.
 */
object Plantillas {
    private fun ir(lugar: String) = PasoBorrador("ir_a", lugar = lugar)
    private fun coger(objeto: String) = PasoBorrador("coger", objeto = objeto)
    private fun dejar(lugar: String) = PasoBorrador("dejar", lugar = lugar)
    private fun echar(objeto: String) = PasoBorrador("echar", objeto = objeto)
    private fun accion(nombre: String, segundos: Int? = null) = PasoBorrador(nombre, segundos = segundos)

    /** Cortar con el cuchillo (cortar con la patata en la mano o sin cuchillo). También la de por defecto. */
    val CORTAR = BorradorMision(
        titulo = "La patata, en la tabla",
        explicacion = "Vuelve a la patata. Recuerda que el cocinero es muy literal: para cortar, la patata tiene que " +
            "estar en la tabla de cortar y el cuchillo en su mano. Y solo tiene sitio para una cosa a la vez.",
        analogia = "Precondición = lo que tiene que estar listo antes de un paso",
        fin = "¡Bien cortada! Antes de cortar has dejado la patata en la tabla y has cogido el cuchillo: cada paso " +
            "necesita que el anterior esté hecho.",
        inicio = INICIO_VACIA,
        objetivo = ObjetivoBorrador(patatasCortadas = true, manosVacias = true),
        acciones = listOf("ir_a", "coger", "dejar", "cortar"),
        solucion = listOf(
            ir("despensa"), coger("patatas"), ir("encimera"), dejar("encimera"),
            coger("cuchillo"), accion("cortar"), dejar("encimera"),
        ),
        subobjetivos = listOf(
            SubobjetivoBorrador("Ir a la despensa", oculto = true, trasPaso = 1,
                consejo = "Las patatas están en la despensa: primero tienes que ir allí."),
            SubobjetivoBorrador("Coger la patata", trasPaso = 2,
                consejo = "Estando en la despensa, coge las patatas."),
            SubobjetivoBorrador("Ir a la tabla de cortar", oculto = true, trasPaso = 3,
                consejo = "La tabla de cortar está en la encimera: ve allí con la patata."),
            SubobjetivoBorrador("Dejar la patata en la tabla", trasPaso = 4, ayuda = "¿Se puede cortar algo que tienes en la mano?",
                consejo = "Con la patata en la mano no se puede cortar: primero déjala en la encimera."),
            SubobjetivoBorrador("Coger el cuchillo", trasPaso = 5,
                consejo = "Para cortar hace falta el cuchillo, que está en la encimera. Tienes la mano libre: cógelo."),
            SubobjetivoBorrador("Cortar la patata", trasPaso = 6,
                consejo = "Con la patata en la tabla y el cuchillo en la mano, ya puedes cortar."),
            SubobjetivoBorrador("Dejar el cuchillo", trasPaso = 7,
                consejo = "Un buen pinche no se queda con el cuchillo en la mano: déjalo en la encimera."),
        ),
    )

    /** Batir los huevos (problemas al batir: huevos en la mano, nevera cerrada…). */
    val HUEVOS = BorradorMision(
        titulo = "Huevos al bol",
        explicacion = "Hoy toca batir. Piensa en todo lo que hace falta: los huevos están en la nevera, la nevera " +
            "está cerrada y el bol está en la encimera. Para batir, los huevos tienen que estar junto al bol, no " +
            "en tu mano. Y no te dejes la nevera abierta.",
        analogia = "Objetivo = qué quiero · Programa = cómo se consigue",
        fin = "¡Huevos batidos y nevera cerrada! Has partido el objetivo en todos los pasos pequeños que hacían falta.",
        inicio = INICIO_PATATAS_CORTADAS,
        objetivo = ObjetivoBorrador(huevosBatidos = true, neveraCerrada = true),
        acciones = listOf("ir_a", "coger", "dejar", "batir", "abrir", "cerrar"),
        solucion = listOf(
            ir("nevera"), accion("abrir"), coger("huevos"), accion("cerrar"),
            ir("encimera"), dejar("encimera"), accion("batir"),
        ),
        subobjetivos = listOf(
            SubobjetivoBorrador("Ir a la nevera", oculto = true, trasPaso = 1,
                consejo = "Los huevos están en la nevera: el cocinero no va solo."),
            SubobjetivoBorrador("Abrir la nevera", oculto = true, trasPaso = 2,
                consejo = "La nevera está cerrada: estando delante, ábrela."),
            SubobjetivoBorrador("Coger los huevos", trasPaso = 3,
                consejo = "Con la nevera abierta, coge los huevos."),
            SubobjetivoBorrador("Cerrar la nevera", trasPaso = 4,
                consejo = "Antes de irte, cierra la nevera: el frío se escapa."),
            SubobjetivoBorrador("Ir al bol", oculto = true, trasPaso = 5,
                consejo = "El bol está en la encimera: ve allí con los huevos."),
            SubobjetivoBorrador("Dejar los huevos junto al bol", oculto = true, trasPaso = 6,
                consejo = "Con los huevos en la mano no se puede batir: déjalos en la encimera, junto al bol."),
            SubobjetivoBorrador("Batir los huevos", trasPaso = 7,
                consejo = "Con los huevos junto al bol, ya puedes batirlos."),
        ),
    )

    /** Una cosa cada vez (manos_ocupadas): coger y soltar en orden. */
    val MANOS = BorradorMision(
        titulo = "Una cosa cada vez",
        explicacion = "El cocinero solo puede llevar una cosa en las manos. Hoy tiene que echar aceite en la sartén " +
            "y después cortar la patata. Antes de coger algo nuevo, piensa: ¿qué llevo ahora en las manos?",
        analogia = "Manos = un sitio para una sola cosa",
        fin = "¡Perfecto! Has soltado cada cosa antes de coger la siguiente: el orden de coger y dejar importa.",
        inicio = INICIO_VACIA,
        objetivo = ObjetivoBorrador(aceiteEnSarten = true, patatasCortadas = true, manosVacias = true),
        acciones = listOf("ir_a", "coger", "dejar", "echar", "cortar"),
        solucion = listOf(
            ir("despensa"), coger("aceite"), ir("fogon"), echar("aceite"), dejar("fogon"),
            ir("despensa"), coger("patatas"), ir("encimera"), dejar("encimera"),
            coger("cuchillo"), accion("cortar"), dejar("encimera"),
        ),
        subobjetivos = listOf(
            SubobjetivoBorrador("Ir a la despensa", oculto = true, trasPaso = 1,
                consejo = "El aceite está en la despensa."),
            SubobjetivoBorrador("Echar aceite a la sartén", trasPaso = 4,
                consejo = "Coge el aceite, ve al fogón, que es donde está la sartén, y échalo."),
            SubobjetivoBorrador("Soltar la botella", trasPaso = 5, ayuda = "¿Qué llevas en las manos?",
                consejo = "Con la botella en la mano no puedes coger nada más: déjala en el fogón."),
            SubobjetivoBorrador("Coger la patata", trasPaso = 7,
                consejo = "Vuelve a la despensa a por la patata. Recuerda: manos libres antes de coger."),
            SubobjetivoBorrador("Dejar la patata en la tabla", trasPaso = 9,
                consejo = "La tabla está en la encimera. Deja allí la patata para tener la mano libre."),
            SubobjetivoBorrador("Coger el cuchillo", oculto = true, trasPaso = 10,
                consejo = "Para cortar necesitas el cuchillo en la mano, y para cogerlo, la mano libre."),
            SubobjetivoBorrador("Cortar la patata", trasPaso = 11,
                consejo = "Patata en la tabla y cuchillo en la mano: ya puedes cortar."),
            SubobjetivoBorrador("Dejar el cuchillo", trasPaso = 12,
                consejo = "Termina con las manos vacías: deja el cuchillo en la encimera."),
        ),
    )

    /** Cada cosa en su sitio (lugar_equivocado): ir al sitio correcto antes de cada acción. */
    val LUGAR = BorradorMision(
        titulo = "Cada cosa en su sitio",
        explicacion = "El cocinero hace las cosas justo donde está. Si echa la sal lejos del bol, ¡cae al suelo! " +
            "Hoy tiene que echar sal al bol de huevo batido y aceite a la sartén. Antes de cada acción, piensa " +
            "dónde tiene que estar.",
        analogia = "Cada instrucción ocurre donde está el cocinero",
        fin = "¡Ni una gota en el suelo! Has llevado al cocinero al sitio correcto antes de cada acción.",
        inicio = INICIO_HUEVOS_BATIDOS,
        objetivo = ObjetivoBorrador(salEnTortilla = true, aceiteEnSarten = true, manosVacias = true, sinCharcos = true),
        acciones = listOf("ir_a", "coger", "dejar", "echar"),
        solucion = listOf(
            ir("despensa"), coger("sal"), ir("encimera"), echar("sal"), dejar("encimera"),
            ir("despensa"), coger("aceite"), ir("fogon"), echar("aceite"), dejar("fogon"),
        ),
        subobjetivos = listOf(
            SubobjetivoBorrador("Coger la sal", oculto = true, trasPaso = 2,
                consejo = "La sal está en la despensa: ve allí y coge la sal."),
            SubobjetivoBorrador("Echar sal al bol", trasPaso = 4, ayuda = "¿Dónde está el bol?",
                consejo = "El bol está en la encimera: ve allí antes de echar la sal."),
            SubobjetivoBorrador("Dejar el salero", oculto = true, trasPaso = 5,
                consejo = "Suelta el salero para tener las manos libres."),
            SubobjetivoBorrador("Echar aceite a la sartén", trasPaso = 9, ayuda = "¿Dónde está la sartén?",
                consejo = "El aceite está en la despensa y la sartén en el fogón: ve al fogón antes de echarlo."),
            SubobjetivoBorrador("Dejar la botella", trasPaso = 10,
                consejo = "Termina con las manos vacías: deja la botella en el fogón."),
        ),
    )

    /** Dorar las patatas sin quemarlas (fallos al cocinar). */
    val DORAR = BorradorMision(
        titulo = "Patatas doradas",
        explicacion = "Hoy solo hay que dorar las patatas. La sartén necesita aceite y fuego, y las patatas tienen " +
            "que estar un rato al fuego: ni poco, que quedan crudas, ni mucho, que se queman. Al terminar, apaga el fuego.",
        analogia = "Esperar también es una instrucción",
        fin = "¡Doradas y sin quemar! Has puesto cada paso en su orden y has esperado lo justo.",
        inicio = INICIO_LISTA_PARA_COCINAR,
        objetivo = ObjetivoBorrador(patatasDoradas = true, fuegoEncendido = false),
        acciones = listOf("ir_a", "coger", "dejar", "echar", "encender_fuego", "apagar_fuego", "esperar", "remover"),
        solucion = listOf(
            ir("despensa"), coger("aceite"), ir("fogon"), accion("encender_fuego"), echar("aceite"), dejar("fogon"),
            ir("encimera"), coger("patatas"), ir("fogon"), echar("patatas"), accion("esperar", 5), accion("apagar_fuego"),
        ),
        subobjetivos = listOf(
            SubobjetivoBorrador("Encender el fuego", oculto = true, trasPaso = 4,
                consejo = "Sin fuego no se cocina nada: en el fogón, enciende el fuego."),
            SubobjetivoBorrador("Echar aceite a la sartén", trasPaso = 5,
                consejo = "El aceite está en la despensa y la sartén en el fogón."),
            SubobjetivoBorrador("Echar las patatas", trasPaso = 10,
                consejo = "Suelta la botella, coge las patatas cortadas de la encimera y échalas en la sartén."),
            SubobjetivoBorrador("Dorar las patatas", trasPaso = 11, ayuda = "Las patatas necesitan tiempo",
                consejo = "Las patatas tienen que estar unos segundos al fuego: espera 5."),
            SubobjetivoBorrador("Apagar el fuego", trasPaso = 12,
                consejo = "Ya están doradas: apaga el fuego antes de que se quemen."),
        ),
    )

    val TODAS = listOf(CORTAR, HUEVOS, MANOS, LUGAR, DORAR)

    /** La plantilla para el fallo más frecuente del alumno ([CORTAR] si no hay fallos que la decidan). */
    fun para(datos: AgregadosAlumno): BorradorMision {
        val principal = datos.porPaso.firstOrNull()
        val tipo = principal?.tipoError ?: datos.porTipoDeError.firstOrNull()?.clave
        val receta = principal?.recetaId
        return when {
            tipo == "manos_ocupadas" -> MANOS
            tipo == "lugar_equivocado" -> LUGAR
            tipo == "comida_quemada" || tipo == "tortilla_rota" || receta == "pinche_3_cocinar" -> DORAR
            receta == "pinche_2_huevos" -> HUEVOS
            else -> CORTAR
        }
    }
}
