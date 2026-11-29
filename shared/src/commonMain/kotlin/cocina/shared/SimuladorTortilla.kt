package cocina.shared

/**
 * Ejecuta un programa del mundo "tortilla" y devuelve la traza. Determinista y parado en el primer error,
 * como el del vaso. Reglas del "cocinero literal" del prototipo: cada acción ocurre donde está el
 * cocinero; no camina solo a ningún sitio.
 */
fun ejecutarTortilla(receta: RecetaTortilla, programa: Programa): TrazaTortilla =
    EjecucionTortilla(receta).correr(programa)

/** Se lanza al añadir el paso que lleva el error, para cortar la ejecución desde donde esté. */
private class Parada : RuntimeException()

private data class Contexto(
    val vuelta: Int? = null,
    val llamada: List<Int>? = null,
    /** Recetas que se están ejecutando, de fuera a dentro. */
    val pila: List<String> = emptyList(),
)

private class RecetaGuardada(val cuerpo: List<Instruccion>, val ruta: List<Int>)

private class EjecucionTortilla(private val receta: RecetaTortilla) {
    private var cocina = receta.mundoInicial
    private val pasos = mutableListOf<PasoTortilla>()
    private val recetas = mutableMapOf<String, RecetaGuardada>()
    private var error: ErrorSimulacion? = null

    fun correr(programa: Programa): TrazaTortilla {
        try {
            bloques(programa.instrucciones, emptyList(), Contexto())
        } catch (e: Parada) {
            return TrazaDe(receta.id, pasos, cocina, objetivoCumplido = false, error = error)
        }
        val fallos = comprobarObjetivo(receta.objetivo, cocina)
        val final = if (fallos.isNotEmpty()) {
            ErrorSimulacion(TipoError.OBJETIVO_NO_CUMPLIDO, fallos.joinToString(" "))
        } else {
            estructurasQueFaltan(receta.objetivo.estructurasObligatorias.orEmpty(), usadas)
        }
        return TrazaDe(receta.id, pasos, cocina, objetivoCumplido = final == null, error = final)
    }

    /** Estructuras que se han ejecutado (no basta con que estén en el programa). */
    private val usadas = mutableSetOf<String>()

    private fun bloques(lista: List<Instruccion>, base: List<Int>, ctx: Contexto) {
        lista.forEachIndexed { i, b -> bloque(b, base + i, ctx) }
    }

    /** Añade un paso que va de [cocina] a [despues]. Si lleva error (o se pasa del límite), para. */
    private fun paso(
        b: Instruccion,
        ruta: List<Int>,
        ctx: Contexto,
        despues: Cocina = cocina,
        fallo: ErrorSimulacion? = null,
        resultado: Boolean? = null,
    ) {
        val indice = pasos.size
        var final = despues
        var err = fallo
        if (indice >= Limites.PASOS_MAX) {
            final = cocina
            err = sinFin("El programa no termina: el cocinero ha parado tras ${Limites.PASOS_MAX} pasos.")
        }
        err = err?.copy(paso = indice, ruta = ruta)
        pasos += PasoDe(indice, b.copy(cuerpo = null), cocina, final, err, ruta, ctx.vuelta, ctx.llamada, resultado)
        cocina = final
        if (err != null) {
            error = err
            throw Parada()
        }
    }

    private fun falla(b: Instruccion, ruta: List<Int>, ctx: Contexto, fallo: ErrorSimulacion): Nothing {
        paso(b, ruta, ctx, fallo = fallo)
        throw Parada() // no se llega: paso() ya ha parado
    }

    private fun bloque(b: Instruccion, ruta: List<Int>, ctx: Contexto) {
        val nombre = b.nombre
        if (nombre !in AccionesTortilla.TODAS && nombre !in Estructuras.TODAS) {
            falla(b, ruta, ctx, desconocida("El cocinero no conoce «$nombre»."))
        }
        if (nombre !in receta.instruccionesDisponibles) {
            falla(b, ruta, ctx, desconocida("En esta receta no se puede usar «$nombre»."))
        }
        if (nombre in Estructuras.TODAS) usadas += nombre
        when (nombre) {
            Estructuras.REPETIR -> {
                val veces = b.veces
                if (veces == null || veces !in Limites.VECES_MIN..Limites.VECES_MAX) {
                    falla(b, ruta, ctx, desconocida("«repetir» necesita un número de veces entre ${Limites.VECES_MIN} y ${Limites.VECES_MAX}."))
                }
                val cuerpo = cuerpoDe(b, ruta, ctx)
                for (v in 1..veces) bloques(cuerpo, ruta, ctx.copy(vuelta = v))
            }

            Estructuras.REPETIR_HASTA -> {
                validarCondicion(b, ruta, ctx)
                var v = 1
                while (true) {
                    val cumple = evaluar(b)
                    val vctx = ctx.copy(vuelta = v)
                    if (cumple) {
                        paso(b, ruta, vctx, resultado = true)
                        break
                    }
                    if (v > Limites.VUELTAS_MAX) {
                        paso(
                            b, ruta, vctx, resultado = false,
                            fallo = sinFin("He repetido ${Limites.VUELTAS_MAX} veces y «${b.condicion}» no se cumple: el bucle no termina."),
                        )
                    }
                    paso(b, ruta, vctx, resultado = false)
                    val cuerpo = b.cuerpo.orEmpty()
                    if (cuerpo.isEmpty()) accion(ESPERA_DE_UNA_VUELTA, ruta, vctx)
                    else bloques(cuerpo, ruta, vctx)
                    v++
                }
            }

            Estructuras.SI -> {
                validarCondicion(b, ruta, ctx)
                val cuerpo = cuerpoDe(b, ruta, ctx)
                val cumple = evaluar(b)
                paso(b, ruta, ctx, resultado = cumple)
                if (cumple) bloques(cuerpo, ruta, ctx)
            }

            Estructuras.APRENDER -> {
                val nombreReceta = b.receta?.trim()
                if (nombreReceta.isNullOrEmpty()) {
                    falla(b, ruta, ctx, desconocida("«aprender» necesita un nombre para la receta."))
                }
                val cuerpo = cuerpoDe(b, ruta, ctx)
                recetas[nombreReceta] = RecetaGuardada(cuerpo, ruta)
                paso(b, ruta, ctx)
            }

            Estructuras.USAR_RECETA -> {
                val nombreReceta = b.receta?.trim().orEmpty()
                val guardada = recetas[nombreReceta] ?: falla(
                    b, ruta, ctx,
                    desconocida("No hay ninguna receta guardada con el nombre «$nombreReceta». Guárdala antes con «aprender»."),
                )
                if (nombreReceta in ctx.pila) {
                    falla(b, ruta, ctx, sinFin("La receta «$nombreReceta» se usa a sí misma: no terminaría nunca."))
                }
                if (ctx.pila.size >= Limites.PROFUNDIDAD_MAX) {
                    falla(b, ruta, ctx, sinFin("Demasiadas recetas dentro de recetas (como mucho ${Limites.PROFUNDIDAD_MAX})."))
                }
                paso(b, ruta, ctx)
                bloques(guardada.cuerpo, guardada.ruta, ctx.copy(llamada = ruta, pila = ctx.pila + nombreReceta))
            }

            else -> accion(b, ruta, ctx)
        }
    }

    private fun cuerpoDe(b: Instruccion, ruta: List<Int>, ctx: Contexto): List<Instruccion> {
        val cuerpo = b.cuerpo
        if (cuerpo.isNullOrEmpty()) falla(b, ruta, ctx, desconocida("«${b.nombre}» necesita bloques dentro."))
        return cuerpo
    }

    private fun validarCondicion(b: Instruccion, ruta: List<Int>, ctx: Contexto) {
        val c = b.condicion
        if (c == null || c !in Condiciones.TODAS) {
            falla(b, ruta, ctx, desconocida("«${b.nombre}» necesita una condición: ${Condiciones.TODAS.joinToString()}."))
        }
        if (c == Condiciones.TENGO_OBJETO && cosaDesde(b.objeto) == null) {
            falla(b, ruta, ctx, desconocida("«tengo_objeto» necesita un objeto: patatas, huevos, aceite, cuenco, plato, cuchillo o sal."))
        }
    }

    private fun evaluar(b: Instruccion): Boolean {
        val c = cocina
        val s = c.sarten
        val valor = when (b.condicion) {
            Condiciones.MANOS_VACIAS -> c.cocinero.manos == null
            Condiciones.PATATAS_DORADAS -> patatasDoradas(c)
            Condiciones.TORTILLA_CUAJADA -> s.huevo && !s.volteada && s.cuajado >= Tiempos.TORTILLA_CUAJADA
            Condiciones.TORTILLA_LISTA -> tortillaLista(c)
            Condiciones.FUEGO_ENCENDIDO -> c.fuegoEncendido
            Condiciones.FUEGO_APAGADO -> !c.fuegoEncendido
            Condiciones.TENGO_OBJETO -> {
                var o = cosaDesde(b.objeto)
                if (o == Cosa.HUEVOS && c.huevos.posicion == PosicionObjeto.USADO) o = Cosa.CUENCO
                val h = c.cocinero.manos
                h != null && (h == o || (esPlato(o) && esPlato(h)))
            }
            else -> false
        }
        return if (b.negada == true) !valor else valor
    }

    /** Una acción: su efecto y después sus tics de cocción (1, o `segundos` en `esperar`). */
    private fun accion(b: Instruccion, ruta: List<Int>, ctx: Contexto) {
        val (despues, fallo) = hacer(cocina, b)
        if (fallo != null) paso(b, ruta, ctx, despues, fallo)
        val tics = if (b.nombre == AccionesTortilla.ESPERAR) b.segundos ?: SEGUNDOS_POR_DEFECTO else 1
        var c = despues
        repeat(tics) {
            val (siguiente, quemada) = tic(c)
            c = siguiente
            if (quemada != null) paso(b, ruta, ctx, c, quemada)
        }
        paso(b, ruta, ctx, c)
    }
}

private const val SEGUNDOS_POR_DEFECTO = 3

/** Lo que hace un `repetir_hasta` sin bloques dentro en cada vuelta. */
private val ESPERA_DE_UNA_VUELTA = Instruccion(AccionesTortilla.ESPERAR, segundos = 1)

// --- Tiempo ---------------------------------------------------------------

/** Pasa un tic: con el fuego encendido se cocina lo que haya en la sartén. */
private fun tic(c0: Cocina): Pair<Cocina, ErrorSimulacion?> {
    val c = c0.copy(tic = c0.tic + 1)
    if (!c.fuegoEncendido) return c to null
    val s = c.sarten
    return when {
        s.patatas && !s.huevo -> {
            val n = s.copy(coccionPatatas = s.coccionPatatas + 1)
            if (n.coccionPatatas >= Tiempos.PATATAS_QUEMADAS) {
                c.copy(sarten = n.copy(quemada = true)) to
                    quemada("Las patatas han estado demasiado tiempo al fuego y se han quemado.")
            } else c.copy(sarten = n) to null
        }
        s.huevo && !s.volteada -> {
            val n = s.copy(cuajado = s.cuajado + 1)
            if (n.cuajado >= Tiempos.TORTILLA_CUAJADA + Tiempos.MARGEN_QUEMADO) {
                c.copy(sarten = n.copy(quemada = true)) to
                    quemada("La tortilla se ha quemado por abajo: había que darle la vuelta a tiempo.")
            } else c.copy(sarten = n) to null
        }
        s.huevo && s.volteada && !s.rota -> {
            val n = s.copy(coccionVuelta = s.coccionVuelta + 1)
            if (n.coccionVuelta >= Tiempos.TORTILLA_LISTA + Tiempos.MARGEN_QUEMADO) {
                c.copy(sarten = n.copy(quemada = true)) to
                    quemada("La tortilla se ha quemado: había que apagar el fuego a tiempo.")
            } else c.copy(sarten = n) to null
        }
        else -> c to null
    }
}

private fun patatasDoradas(c: Cocina) =
    c.sarten.patatas && !c.sarten.quemada && c.sarten.coccionPatatas >= Tiempos.PATATAS_DORADAS

private fun tortillaLista(c: Cocina) = c.sarten.let {
    it.huevo && it.volteada && !it.rota && it.coccionVuelta >= Tiempos.TORTILLA_LISTA
}

// --- Acciones ---------------------------------------------------------------

private typealias Resultado = Pair<Cocina, ErrorSimulacion?>

private fun ok(c: Cocina): Resultado = c to null

private fun hacer(c: Cocina, b: Instruccion): Resultado {
    val aqui = c.cocinero.lugar
    val manos = c.cocinero.manos
    fun mal(e: ErrorSimulacion): Resultado = c to e

    when (b.nombre) {
        AccionesTortilla.IR_A -> {
            val destino = lugarDesde(b.lugar)
                ?: return mal(desconocida("«ir_a» necesita un lugar: $LUGARES."))
            return ok(c.copy(cocinero = c.cocinero.copy(lugar = destino)))
        }

        AccionesTortilla.COGER -> return coger(c, b)

        AccionesTortilla.DEJAR -> {
            val h = manos ?: return mal(precondicion("No llevo nada en las manos."))
            if (b.lugar != null) {
                val l = lugarDesde(b.lugar) ?: return mal(desconocida("«dejar»: el lugar tiene que ser $LUGARES."))
                if (l != aqui) return mal(lugarEquivocado(LEJOS.getValue(l)))
            }
            val donde = aqui ?: return mal(
                lugarEquivocado("Aquí no hay ningún mueble donde dejarlo. Primero ve a un sitio con «ir_a»."),
            )
            if (donde == LugarCocina.MESA && esPlato(h) && c.plato(h).racion) return servir(c)
            if (donde == LugarCocina.NEVERA && !c.neveraAbierta) return mal(precondicion("La nevera está cerrada."))
            return ok(c.soltar(donde.posicion))
        }

        AccionesTortilla.CORTAR -> {
            if (c.patatas.cortadas) return mal(precondicion("Las patatas ya están cortadas."))
            if (aqui != LugarCocina.ENCIMERA) return mal(lugarEquivocado(LEJOS.getValue(LugarCocina.ENCIMERA)))
            val p = c.patatas.posicion
            if (p == PosicionObjeto.MANOS) {
                return mal(precondicion("Tengo las patatas en la mano: así no puedo cortarlas. Primero déjalas en la tabla."))
            }
            if (p != PosicionObjeto.ENCIMERA) return mal(noDisponible("Aquí no hay patatas que cortar."))
            if (manos != Cosa.CUCHILLO) {
                return mal(
                    noDisponible(
                        if (manos == null) "¿Con qué? Para cortar necesito el cuchillo en la mano."
                        else "Para cortar necesito el cuchillo en la mano, pero llevo ${NOMBRE.getValue(manos)}. Primero suéltalo.",
                    ),
                )
            }
            return ok(c.copy(patatas = c.patatas.copy(cortadas = true)))
        }

        AccionesTortilla.BATIR -> {
            if (c.cuenco.batido) return mal(precondicion("Los huevos ya están batidos."))
            if (aqui != LugarCocina.ENCIMERA) return mal(lugarEquivocado("Aquí no está el cuenco."))
            if (c.cuenco.posicion != PosicionObjeto.ENCIMERA && c.cuenco.posicion != PosicionObjeto.MANOS) {
                return mal(noDisponible("Aquí no está el cuenco."))
            }
            if (c.cuenco.posicion == PosicionObjeto.MANOS) {
                return mal(precondicion("Tengo el cuenco en la mano: así no puedo batir. Déjalo en la encimera."))
            }
            val h = c.huevos.posicion
            if (h == PosicionObjeto.MANOS) {
                return mal(precondicion("Tengo los huevos en la mano: así no puedo batirlos. Primero déjalos junto al cuenco."))
            }
            if (h != PosicionObjeto.ENCIMERA) return mal(noDisponible("Aquí no hay huevos."))
            val sinHuevos = c.conPosicion(Cosa.HUEVOS, PosicionObjeto.USADO)
            return ok(sinHuevos.copy(cuenco = sinHuevos.cuenco.copy(batido = true)))
        }

        AccionesTortilla.ENCENDER_FUEGO, AccionesTortilla.APAGAR_FUEGO -> {
            val encender = b.nombre == AccionesTortilla.ENCENDER_FUEGO
            if (aqui != LugarCocina.FOGON) return mal(lugarEquivocado("Aquí no está el fogón."))
            if (c.fuegoEncendido == encender) {
                return mal(precondicion(if (encender) "El fuego ya está encendido." else "El fuego ya está apagado."))
            }
            return ok(c.copy(fuegoEncendido = encender))
        }

        AccionesTortilla.ECHAR -> return echar(c, b)

        AccionesTortilla.REMOVER -> {
            if (aqui != LugarCocina.FOGON) return mal(lugarEquivocado(LEJOS.getValue(LugarCocina.FOGON)))
            if (!c.sarten.patatas) return mal(precondicion("No hay nada que remover."))
            if (c.sarten.huevo) return mal(precondicion("Ahora no hace falta remover: ya está el huevo."))
            // Remover fríe un tic más (y el tic propio de la acción viene después).
            return ok(if (c.fuegoEncendido) c.copy(sarten = c.sarten.copy(coccionPatatas = c.sarten.coccionPatatas + 1)) else c)
        }

        AccionesTortilla.ESPERAR -> {
            val s = b.segundos
            if (s != null && s !in 1..Limites.SEGUNDOS_MAX) {
                return mal(desconocida("«esperar» necesita entre 1 y ${Limites.SEGUNDOS_MAX} segundos."))
            }
            return ok(c)
        }

        AccionesTortilla.DAR_LA_VUELTA -> {
            val s = c.sarten
            if (aqui != LugarCocina.FOGON) return mal(lugarEquivocado(LEJOS.getValue(LugarCocina.FOGON)))
            if (!s.huevo) return mal(precondicion("Todavía no hay tortilla a la que dar la vuelta."))
            if (s.volteada) return mal(precondicion("Ya le he dado la vuelta."))
            if (!esPlato(manos)) return mal(noDisponible("Necesito un plato en la mano para darle la vuelta."))
            if (c.plato(manos!!).racion) return mal(precondicion("El plato ya tiene una ración."))
            if (s.cuajado < Tiempos.TORTILLA_CUAJADA) {
                return c.copy(sarten = s.copy(volteada = true, rota = true)) to ErrorSimulacion(
                    TipoError.TORTILLA_ROTA,
                    "Todavía estaba líquida: al darle la vuelta, la tortilla se ha roto.",
                )
            }
            return ok(c.copy(sarten = s.copy(volteada = true, coccionVuelta = 0)))
        }

        AccionesTortilla.EMPLATAR -> {
            if (aqui != LugarCocina.FOGON) return mal(lugarEquivocado(LEJOS.getValue(LugarCocina.FOGON)))
            if (!tortillaLista(c)) {
                return mal(precondicion(if (c.sarten.huevo) "La tortilla aún no está hecha." else "No hay tortilla en la sartén."))
            }
            if (!esPlato(manos)) return mal(noDisponible("No llevo ningún plato en las manos."))
            val plato = manos!!
            if (c.plato(plato).racion) return mal(precondicion("Ya llevo un plato lleno. Primero lo sirvo en la mesa."))
            val sacadas = c.sarten.racionesSacadas + 1
            val sarten = if (sacadas >= 2) Sarten() else c.sarten.copy(racionesSacadas = sacadas)
            return ok(c.conPlato(plato, c.plato(plato).copy(racion = true)).copy(sarten = sarten))
        }

        AccionesTortilla.SERVIR -> return servir(c)

        AccionesTortilla.ABRIR, AccionesTortilla.CERRAR -> {
            val abrir = b.nombre == AccionesTortilla.ABRIR
            if (aqui != LugarCocina.NEVERA) return mal(lugarEquivocado(LEJOS.getValue(LugarCocina.NEVERA)))
            if (c.neveraAbierta == abrir) {
                return mal(precondicion(if (abrir) "La nevera ya está abierta." else "La nevera ya está cerrada."))
            }
            return ok(c.copy(neveraAbierta = abrir))
        }

        AccionesTortilla.LIMPIAR -> {
            val quedan = c.charcos.filter { it.lugar != aqui }
            if (quedan.size == c.charcos.size) return mal(precondicion("Aquí no hay nada que limpiar."))
            return ok(c.copy(charcos = quedan))
        }
    }
    return mal(desconocida("El cocinero no conoce «${b.nombre}»."))
}

private fun coger(c: Cocina, b: Instruccion): Resultado {
    val manos = c.cocinero.manos
    fun mal(e: ErrorSimulacion): Resultado = c to e

    val cosa: Cosa
    if (b.objeto == null) {
        val aqui = Cosa.entries.filter { c.estaAqui(it) && !c.servido(it) }
        if (aqui.isEmpty()) {
            val cerrada = c.cocinero.lugar == LugarCocina.NEVERA && !c.neveraAbierta
            return mal(noDisponible(if (cerrada) "La nevera está cerrada." else "Aquí no hay nada que coger."))
        }
        val distintos = aqui.map { NOMBRE.getValue(if (esPlato(it)) Cosa.PLATO else it) }.distinct()
        if (distintos.size > 1) return mal(precondicion("¿Qué cojo? Aquí hay ${distintos.joinToString(" y ")}."))
        cosa = aqui.first()
    } else {
        val pedido = cosaDesde(b.objeto)
            ?: return mal(desconocida("«coger» necesita un objeto: patatas, huevos, aceite, cuenco, plato, cuchillo o sal."))
        if (esPlato(pedido)) {
            if (esPlato(manos)) return ok(c) // ya lleva un plato: no es un error
            cosa = listOf(Cosa.PLATO, Cosa.PLATO2).firstOrNull { c.estaAqui(it) && !c.servido(it) }
                ?: return mal(aquiNo(c, Cosa.PLATO))
        } else {
            if (manos == pedido) return ok(c)
            if (pedido == Cosa.HUEVOS && c.huevos.posicion == PosicionObjeto.USADO) {
                return mal(precondicion("Los huevos ya están batidos en el cuenco."))
            }
            if (!c.estaAqui(pedido)) return mal(aquiNo(c, pedido))
            cosa = pedido
        }
    }
    if (cosa == Cosa.CUENCO && !c.cuenco.batido) {
        return mal(precondicion("El cuenco se queda en la encimera hasta que batas los huevos."))
    }
    if (manos != null) {
        return mal(ErrorSimulacion(TipoError.MANOS_OCUPADAS, "Tengo las manos ocupadas con ${NOMBRE.getValue(manos)}. Primero déjalo."))
    }
    return ok(c.conPosicion(cosa, PosicionObjeto.MANOS).copy(cocinero = c.cocinero.copy(manos = cosa)))
}

private fun echar(c: Cocina, b: Instruccion): Resultado {
    val manos = c.cocinero.manos
    val s = c.sarten
    fun mal(e: ErrorSimulacion): Resultado = c to e

    var o = if (b.objeto != null) {
        cosaDesde(b.objeto) ?: return mal(desconocida("«echar» necesita un objeto: aceite, patatas, huevos o sal."))
    } else {
        manos ?: return mal(precondicion("¿Qué echo? Primero coge algo, por ejemplo el aceite."))
    }
    if (o == Cosa.HUEVOS && c.huevos.posicion == PosicionObjeto.USADO) o = Cosa.CUENCO
    if (o == Cosa.HUEVOS) return mal(precondicion("Primero hay que batir los huevos en el cuenco."))
    if (o == Cosa.CUCHILLO) return mal(precondicion("¿El cuchillo? Eso no se echa en ningún sitio."))
    if (o == Cosa.SAL) return echarSal(c)
    if (esPlato(o)) return mal(precondicion("¿El plato a la sartén? Mejor «dar_la_vuelta» o «emplatar»."))
    if (manos != o) return mal(noDisponible("No llevo ${EN_LAS_MANOS.getValue(o)} en las manos."))
    if (o == Cosa.CUENCO && !c.cuenco.batido) return mal(precondicion("El cuenco está vacío. Bate los huevos primero."))

    val aqui = c.cocinero.lugar
    if (aqui != LugarCocina.FOGON) {
        // Lo echa donde está: al suelo.
        return when (o) {
            Cosa.ACEITE -> c.copy(charcos = c.charcos + Charco(TipoCharco.ACEITE, aqui)) to
                lugarEquivocado("¡Ups! Aquí no está la sartén: el aceite ha caído al suelo.")
            Cosa.PATATAS -> c.soltar(PosicionObjeto.SUELO) to
                lugarEquivocado("¡Ups! Aquí no está la sartén: las patatas han caído al suelo.")
            else -> c.copy(cuenco = c.cuenco.copy(batido = false), charcos = c.charcos + Charco(TipoCharco.HUEVO, aqui)) to
                lugarEquivocado("¡Noooo! Aquí no está la sartén: el huevo batido ha caído al suelo.")
        }
    }
    return when (o) {
        Cosa.ACEITE -> {
            if (s.aceite) mal(precondicion("La sartén ya tiene aceite."))
            else ok(c.copy(sarten = s.copy(aceite = true)))
        }
        Cosa.PATATAS -> when {
            !c.patatas.cortadas -> mal(precondicion("Primero hay que cortar las patatas en la encimera."))
            !s.aceite -> mal(precondicion("Sin aceite se pegarían. Echa aceite primero."))
            s.patatas -> mal(precondicion("La sartén ya está ocupada."))
            else -> ok(c.soltar(PosicionObjeto.SARTEN).copy(sarten = s.copy(patatas = true, coccionPatatas = 0)))
        }
        else -> when {
            s.huevo -> mal(precondicion("La sartén ya tiene huevo."))
            !s.patatas -> mal(precondicion("Antes hay que freír las patatas."))
            s.coccionPatatas < Tiempos.PATATAS_DORADAS -> mal(precondicion("Las patatas aún no están doradas. Espera un poco."))
            else -> ok(
                c.copy(cuenco = c.cuenco.copy(batido = false, sal = false), sarten = s.copy(huevo = true, sal = c.cuenco.sal, cuajado = 0)),
            )
        }
    }
}

/** La sal va al cuenco de la encimera. Fuera de la encimera cae al suelo (el cocinero es literal). */
private fun echarSal(c: Cocina): Resultado {
    fun mal(e: ErrorSimulacion): Resultado = c to e
    if (c.cocinero.manos != Cosa.SAL) return mal(noDisponible("No llevo el salero en las manos."))
    val aqui = c.cocinero.lugar
    if (aqui != LugarCocina.ENCIMERA) {
        return c.copy(charcos = c.charcos + Charco(TipoCharco.SAL, aqui)) to
            lugarEquivocado("¡Ups! Aquí no está el cuenco: la sal ha caído al suelo.")
    }
    if (c.cuenco.posicion != PosicionObjeto.ENCIMERA) return mal(noDisponible(AQUI_NO.getValue(Cosa.CUENCO)))
    if (!c.cuenco.batido) return mal(precondicion("El cuenco está vacío: la sal va con el huevo batido."))
    if (c.cuenco.sal) return mal(precondicion("El huevo ya tiene sal. ¡Más y quedaría salado!"))
    return ok(c.copy(cuenco = c.cuenco.copy(sal = true)))
}

private fun servir(c: Cocina): Resultado {
    val manos = c.cocinero.manos
    if (!esPlato(manos)) return c to noDisponible("No llevo ningún plato en las manos.")
    if (!c.plato(manos!!).racion) return c to precondicion("El plato está vacío. Primero emplata en el fogón.")
    if (c.cocinero.lugar != LugarCocina.MESA) return c to lugarEquivocado(LEJOS.getValue(LugarCocina.MESA))
    if (c.fuegoEncendido) return c to precondicion("Antes apaga el fuego, que no se queme nada.")
    return ok(c.soltar(PosicionObjeto.MESA).copy(racionesServidas = c.racionesServidas + 1))
}

// --- Objetivo ---------------------------------------------------------------

private fun comprobarObjetivo(o: ObjetivoTortilla, c: Cocina): List<String> = buildList {
    fun exige(esperado: Boolean?, real: Boolean, siFalta: String, siSobra: String) {
        if (esperado != null && esperado != real) add(if (esperado) siFalta else siSobra)
    }
    exige(o.patatasCortadas, c.patatas.cortadas, "Faltan las patatas por cortar.", "Las patatas no había que cortarlas.")
    exige(
        o.huevosBatidos, c.cuenco.batido || c.sarten.huevo,
        "Faltan los huevos por batir.", "Los huevos no había que batirlos.",
    )
    exige(o.neveraCerrada, !c.neveraAbierta, "Te has dejado la nevera abierta.", "La nevera tenía que quedarse abierta.")
    exige(o.fuegoEncendido, c.fuegoEncendido, "El fuego tenía que acabar encendido.", "El fuego tenía que acabar apagado.")
    exige(o.aceiteEnSarten, c.sarten.aceite, "Falta el aceite en la sartén.", "La sartén no tenía que llevar aceite.")
    exige(o.patatasDoradas, patatasDoradas(c), "Las patatas aún no están doradas.", "Las patatas no tenían que freírse.")
    exige(o.tortillaVolteada, c.sarten.volteada, "Falta darle la vuelta a la tortilla.", "La tortilla no había que darle la vuelta.")
    exige(o.tortillaLista, tortillaLista(c), "La tortilla aún no está lista por los dos lados.", "La tortilla no tenía que estar lista.")
    exige(o.sinCharcos, c.charcos.isEmpty(), "Queda algún charco en el suelo.", "Tenía que haber un charco.")
    exige(o.manosVacias, c.cocinero.manos == null, "Al terminar hay que soltar lo que llevas en las manos.", "Tenías que acabar con algo en las manos.")
    exige(
        o.salEnTortilla, c.sarten.sal || (c.cuenco.batido && c.cuenco.sal),
        "A la tortilla le falta sal: había que echarla en el cuenco con el huevo.", "La tortilla no tenía que llevar sal.",
    )
    o.racionesServidas?.let {
        if (c.racionesServidas != it) add("Hay ${c.racionesServidas} raciones en la mesa y tenía que haber $it.")
    }
}

/**
 * Los grupos de [obligatorias] sin ninguna estructura usada. Si falta alguno, `objetivo_no_cumplido` con un
 * mensaje que dice qué concepto practica la misión y qué estructura usar (sin decir dónde ni cómo).
 */
private fun estructurasQueFaltan(obligatorias: List<List<String>>, usadas: Set<String>): ErrorSimulacion? {
    val grupos = obligatorias.filter { it.isNotEmpty() && it.none { e -> e in usadas } }
    if (grupos.isEmpty()) return null
    val faltan = grupos.flatten().distinct()
    val conceptos = faltan.mapNotNull { CONCEPTO_DE_ESTRUCTURA[it] }.distinct().joinToString(" y ").ifEmpty { "esta estructura" }
    val usa = grupos.joinToString(" y ") { g -> g.joinToString(" o ") { "«${NOMBRE_DE_ESTRUCTURA[it] ?: it}»" } }
    return ErrorSimulacion(
        TipoError.OBJETIVO_NO_CUMPLIDO,
        "La receta sale bien, pero esta misión es para practicar $conceptos: usa $usa.",
        estructurasQueFaltan = faltan,
    )
}

private val CONCEPTO_DE_ESTRUCTURA = mapOf(
    Estructuras.REPETIR to "los bucles",
    Estructuras.REPETIR_HASTA to "los bucles",
    Estructuras.SI to "las condiciones",
    Estructuras.APRENDER to "las funciones",
    Estructuras.USAR_RECETA to "las funciones",
)

private val NOMBRE_DE_ESTRUCTURA = mapOf(
    Estructuras.REPETIR to "repetir",
    Estructuras.REPETIR_HASTA to "repetir hasta",
    Estructuras.SI to "si",
    Estructuras.APRENDER to "aprender",
    Estructuras.USAR_RECETA to "usar receta",
)

// --- Ayudas sobre el estado ---------------------------------------------------

private val LugarCocina.posicion: PosicionObjeto
    get() = when (this) {
        LugarCocina.NEVERA -> PosicionObjeto.NEVERA
        LugarCocina.DESPENSA -> PosicionObjeto.DESPENSA
        LugarCocina.ENCIMERA -> PosicionObjeto.ENCIMERA
        LugarCocina.FOGON -> PosicionObjeto.FOGON
        LugarCocina.ARMARIO -> PosicionObjeto.ARMARIO
        LugarCocina.MESA -> PosicionObjeto.MESA
    }

private fun esPlato(c: Cosa?) = c == Cosa.PLATO || c == Cosa.PLATO2

private fun Cocina.posicionDe(c: Cosa): PosicionObjeto = when (c) {
    Cosa.PATATAS -> patatas.posicion
    Cosa.HUEVOS -> huevos.posicion
    Cosa.ACEITE -> aceite.posicion
    Cosa.CUENCO -> cuenco.posicion
    Cosa.PLATO -> plato.posicion
    Cosa.PLATO2 -> plato2.posicion
    Cosa.CUCHILLO -> cuchillo.posicion
    Cosa.SAL -> sal.posicion
}

private fun Cocina.conPosicion(c: Cosa, p: PosicionObjeto): Cocina = when (c) {
    Cosa.PATATAS -> copy(patatas = patatas.copy(posicion = p))
    Cosa.HUEVOS -> copy(huevos = huevos.copy(posicion = p))
    Cosa.ACEITE -> copy(aceite = aceite.copy(posicion = p))
    Cosa.CUENCO -> copy(cuenco = cuenco.copy(posicion = p))
    Cosa.PLATO -> copy(plato = plato.copy(posicion = p))
    Cosa.PLATO2 -> copy(plato2 = plato2.copy(posicion = p))
    Cosa.CUCHILLO -> copy(cuchillo = cuchillo.copy(posicion = p))
    Cosa.SAL -> copy(sal = sal.copy(posicion = p))
}

private fun Cocina.plato(c: Cosa): Plato = if (c == Cosa.PLATO2) plato2 else plato
private fun Cocina.conPlato(c: Cosa, p: Plato): Cocina = if (c == Cosa.PLATO2) copy(plato2 = p) else copy(plato = p)

/** Suelta lo que lleva en las manos en [p]. */
private fun Cocina.soltar(p: PosicionObjeto): Cocina {
    val h = cocinero.manos ?: return this
    return conPosicion(h, p).copy(cocinero = cocinero.copy(manos = null))
}

/** El objeto está junto al cocinero y se puede coger (lo de la nevera, solo con la nevera abierta). */
private fun Cocina.estaAqui(c: Cosa): Boolean {
    val aqui = cocinero.lugar ?: return false
    val p = posicionDe(c)
    return p == aqui.posicion && (p != PosicionObjeto.NEVERA || neveraAbierta)
}

/** Un plato con su ración ya en la mesa: está servido y no se recoge. */
private fun Cocina.servido(c: Cosa) = esPlato(c) && posicionDe(c) == PosicionObjeto.MESA && plato(c).racion

private fun aquiNo(c: Cocina, o: Cosa): ErrorSimulacion {
    val enNevera = if (esPlato(o)) false else c.posicionDe(o) == PosicionObjeto.NEVERA
    if (enNevera && c.cocinero.lugar == LugarCocina.NEVERA && !c.neveraAbierta) return noDisponible("La nevera está cerrada.")
    return noDisponible(AQUI_NO.getValue(if (esPlato(o)) Cosa.PLATO else o))
}

private fun lugarDesde(texto: String?): LugarCocina? = when (texto) {
    "nevera" -> LugarCocina.NEVERA
    "despensa" -> LugarCocina.DESPENSA
    "encimera" -> LugarCocina.ENCIMERA
    "fogon" -> LugarCocina.FOGON
    "armario" -> LugarCocina.ARMARIO
    "mesa" -> LugarCocina.MESA
    else -> null
}

private fun cosaDesde(texto: String?): Cosa? = when (texto) {
    "patatas" -> Cosa.PATATAS
    "huevos" -> Cosa.HUEVOS
    "aceite" -> Cosa.ACEITE
    "cuenco" -> Cosa.CUENCO
    "plato" -> Cosa.PLATO
    "plato2" -> Cosa.PLATO2
    "cuchillo" -> Cosa.CUCHILLO
    "sal" -> Cosa.SAL
    else -> null
}

private const val LUGARES = "nevera, despensa, encimera, fogon, armario o mesa"

// Mensajes del prototipo (index.html).
private val LEJOS = mapOf(
    LugarCocina.NEVERA to "Aquí no está la nevera.",
    LugarCocina.DESPENSA to "Aquí no está la despensa.",
    LugarCocina.ENCIMERA to "Aquí no está la tabla de cortar.",
    LugarCocina.FOGON to "Aquí no está la sartén.",
    LugarCocina.ARMARIO to "Aquí no está el fregadero.",
    LugarCocina.MESA to "Aquí no está la mesa.",
)
private val AQUI_NO = mapOf(
    Cosa.PATATAS to "Aquí no hay patatas.",
    Cosa.HUEVOS to "Aquí no hay huevos.",
    Cosa.ACEITE to "Aquí no hay aceite.",
    Cosa.CUENCO to "Aquí no está el cuenco.",
    Cosa.PLATO to "Aquí no hay platos.",
    Cosa.CUCHILLO to "Aquí no está el cuchillo.",
    Cosa.SAL to "Aquí no está el salero.",
)
private val NOMBRE = mapOf(
    Cosa.PATATAS to "las patatas", Cosa.HUEVOS to "los huevos", Cosa.ACEITE to "el aceite",
    Cosa.CUENCO to "el cuenco", Cosa.PLATO to "un plato", Cosa.PLATO2 to "un plato",
    Cosa.CUCHILLO to "el cuchillo", Cosa.SAL to "el salero",
)
private val EN_LAS_MANOS = mapOf(
    Cosa.PATATAS to "las patatas", Cosa.HUEVOS to "los huevos", Cosa.ACEITE to "el aceite",
    Cosa.CUENCO to "el cuenco", Cosa.PLATO to "ningún plato", Cosa.PLATO2 to "ningún plato",
    Cosa.CUCHILLO to "el cuchillo", Cosa.SAL to "el salero",
)

private fun desconocida(m: String) = ErrorSimulacion(TipoError.INSTRUCCION_DESCONOCIDA, m)
private fun precondicion(m: String) = ErrorSimulacion(TipoError.PRECONDICION_NO_CUMPLIDA, m)
private fun lugarEquivocado(m: String) = ErrorSimulacion(TipoError.LUGAR_EQUIVOCADO, m)
private fun noDisponible(m: String) = ErrorSimulacion(TipoError.OBJETO_NO_DISPONIBLE, m)
private fun quemada(m: String) = ErrorSimulacion(TipoError.COMIDA_QUEMADA, m)
private fun sinFin(m: String) = ErrorSimulacion(TipoError.BUCLE_SIN_FIN, m)
