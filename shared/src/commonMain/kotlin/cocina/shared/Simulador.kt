package cocina.shared

/** Mililitros que caen a la cazuela por cada segundo de espera con el vaso inclinado encima. */
const val ML_POR_SEGUNDO = 50

/**
 * Ejecuta el programa sobre la receta, paso a paso, y devuelve la traza.
 * Es determinista: mismo programa y misma receta dan siempre la misma traza.
 * La ejecución se para en el primer error.
 */
fun ejecutar(receta: Receta, programa: Programa): Traza {
    val pasos = mutableListOf<Paso>()
    var mundo = receta.mundoInicial

    programa.instrucciones.forEachIndexed { indice, instruccion ->
        val (despues, error) = ejecutarPaso(mundo, instruccion, receta.instruccionesDisponibles)
        val errorConPaso = error?.copy(paso = indice, ruta = listOf(indice))
        pasos += Paso(indice, instruccion, mundo, despues, errorConPaso, ruta = listOf(indice))
        mundo = despues
        if (errorConPaso != null) {
            return Traza(receta.id, pasos, mundo, objetivoCumplido = false, error = errorConPaso)
        }
    }

    val fallos = comprobarObjetivo(receta.objetivo, mundo)
    val error = if (fallos.isEmpty()) null
    else ErrorSimulacion(TipoError.OBJETIVO_NO_CUMPLIDO, fallos.joinToString(" "))
    return Traza(receta.id, pasos, mundo, objetivoCumplido = error == null, error = error)
}

private fun ejecutarPaso(
    mundo: Mundo,
    instruccion: Instruccion,
    disponibles: List<String>,
): Pair<Mundo, ErrorSimulacion?> {
    val nombre = instruccion.nombre
    if (nombre !in Instrucciones.TODAS) {
        return mundo to desconocida("El robot no conoce la instrucción «$nombre».")
    }
    if (nombre !in disponibles) {
        return mundo to desconocida("En esta receta no se puede usar «$nombre».")
    }

    val mano = mundo.mano
    val despues = when (nombre) {
        Instrucciones.MOVER_MANO -> {
            val destino = lugarDesde(instruccion.destino)
                ?: return mundo to desconocida("moverMano necesita un destino: reposo, vaso, cazuela o mesa.")
            if (mano.sujeta == Sujeto.VASO && !mano.levantada) {
                return mundo to precondicion("Estás arrastrando el vaso por la mesa: levántalo antes de moverlo.")
            }
            mundo.copy(mano = mano.copy(posicion = destino))
        }

        Instrucciones.ABRIR_MANO -> {
            if (mano.sujeta == Sujeto.VASO && mano.levantada) {
                val roto = mundo.copy(
                    mano = mano.copy(abierta = true, sujeta = Sujeto.NADA),
                    vaso = mundo.vaso.copy(posicion = PosicionVaso.SUELO, ml = 0),
                )
                return roto to ErrorSimulacion(
                    TipoError.VASO_ROTO,
                    "Has abierto la mano con el vaso levantado: el vaso se ha caído y se ha roto.",
                )
            }
            val vaso = if (mano.sujeta == Sujeto.VASO) mundo.vaso.copy(posicion = PosicionVaso.MESA) else mundo.vaso
            mundo.copy(mano = mano.copy(abierta = true, sujeta = Sujeto.NADA), vaso = vaso)
        }

        Instrucciones.CERRAR_MANO -> {
            if (!mano.abierta) {
                return mundo to precondicion("La mano ya está cerrada: ábrela antes de volver a cerrarla.")
            }
            if (mano.posicion == Lugar.VASO && mundo.vaso.posicion == PosicionVaso.MESA) {
                mundo.copy(
                    mano = mano.copy(abierta = false, sujeta = Sujeto.VASO),
                    vaso = mundo.vaso.copy(posicion = PosicionVaso.MANO),
                )
            } else {
                mundo.copy(mano = mano.copy(abierta = false))
            }
        }

        Instrucciones.LEVANTAR_MANO -> mundo.copy(mano = mano.copy(levantada = true))
        Instrucciones.BAJAR_MANO -> mundo.copy(mano = mano.copy(levantada = false))

        Instrucciones.INCLINAR_MANO -> {
            if (mano.sujeta != Sujeto.VASO) {
                return mundo to precondicion("La mano no sujeta el vaso: cógelo antes de inclinarla.")
            }
            mundo.copy(mano = mano.copy(inclinada = true))
        }

        Instrucciones.ENDEREZAR_MANO -> mundo.copy(mano = mano.copy(inclinada = false))

        Instrucciones.ESPERAR -> {
            val segundos = instruccion.segundos
            if (segundos == null || segundos < 1) {
                return mundo to desconocida("esperar necesita un número de segundos mayor que 0.")
            }
            if (vierteEnCazuela(mundo)) {
                val caen = minOf(ML_POR_SEGUNDO * segundos, mundo.vaso.ml)
                mundo.copy(
                    vaso = mundo.vaso.copy(ml = mundo.vaso.ml - caen),
                    cazuela = mundo.cazuela.copy(ml = mundo.cazuela.ml + caen),
                )
            } else {
                mundo
            }
        }

        else -> return mundo to desconocida("El robot no conoce la instrucción «$nombre».")
    }

    // Regla que se comprueba tras cada paso: vaso con agua inclinado fuera de la cazuela.
    if (despues.mano.sujeta == Sujeto.VASO && despues.mano.inclinada &&
        despues.mano.posicion != Lugar.CAZUELA && despues.vaso.ml > 0
    ) {
        val derramado = despues.copy(vaso = despues.vaso.copy(ml = 0))
        return derramado to ErrorSimulacion(
            TipoError.VASO_DERRAMADO,
            "Has inclinado el vaso fuera de la cazuela y el agua se ha derramado.",
        )
    }
    return despues to null
}

private fun vierteEnCazuela(mundo: Mundo): Boolean =
    mundo.mano.sujeta == Sujeto.VASO && mundo.mano.inclinada && mundo.mano.posicion == Lugar.CAZUELA

private fun comprobarObjetivo(objetivo: Objetivo, mundo: Mundo): List<String> = buildList {
    objetivo.cazuelaMl?.let {
        if (mundo.cazuela.ml != it) add("La cazuela tiene ${mundo.cazuela.ml} ml y debía tener $it ml.")
    }
    objetivo.vasoPosicion?.let {
        if (mundo.vaso.posicion != it) add("El vaso debía acabar en ${nombreDe(it)}.")
    }
    objetivo.manoPosicion?.let {
        if (mundo.mano.posicion != it) add("La mano debía acabar en ${nombreDe(it)}.")
    }
}

private fun lugarDesde(texto: String?): Lugar? = when (texto) {
    "reposo" -> Lugar.REPOSO
    "vaso" -> Lugar.VASO
    "cazuela" -> Lugar.CAZUELA
    "mesa" -> Lugar.MESA
    else -> null
}

private fun nombreDe(lugar: Lugar): String = when (lugar) {
    Lugar.REPOSO -> "reposo"
    Lugar.VASO -> "el vaso"
    Lugar.CAZUELA -> "la cazuela"
    Lugar.MESA -> "la mesa"
}

private fun nombreDe(posicion: PosicionVaso): String = when (posicion) {
    PosicionVaso.MESA -> "la mesa"
    PosicionVaso.MANO -> "la mano"
    PosicionVaso.SUELO -> "el suelo"
}

private fun desconocida(mensaje: String) = ErrorSimulacion(TipoError.INSTRUCCION_DESCONOCIDA, mensaje)
private fun precondicion(mensaje: String) = ErrorSimulacion(TipoError.PRECONDICION_NO_CUMPLIDA, mensaje)
