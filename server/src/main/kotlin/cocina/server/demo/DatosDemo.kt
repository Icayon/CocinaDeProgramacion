package cocina.server.demo

import cocina.server.intentos.NuevoFallo
import cocina.server.intentos.NuevoIntento
import cocina.server.intentos.conceptoDe
import cocina.server.recetas.CatalogoRecetas
import cocina.server.recetas.Nivel
import cocina.server.tutor.NuevaPista
import cocina.server.tutor.OrigenPista
import cocina.server.tutor.Predefinidas
import cocina.server.tutor.nivelDePista
import cocina.shared.Instruccion
import cocina.shared.Instrucciones
import cocina.shared.Programa
import cocina.shared.ejecutar
import cocina.shared.jsonCocina
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/** Un intento de demo con la fecha en la que "ocurrió". */
data class IntentoDemo(val intento: NuevoIntento, val creadoEn: Instant)

data class PistaDemo(val pista: NuevaPista, val creadoEn: Instant)

/** Todo lo que se carga de una vez: intentos (con sus fallos) y pistas. */
data class PaqueteDemo(val intentos: List<IntentoDemo>, val pistas: List<PistaDemo>)

/**
 * Datos de ejemplo para enseñar la demo sin tener que hacer intentos a mano antes de presentar.
 * Todo está predefinido: no se llama a Gemini, no hay estudios (se piden en directo) ni instrucciones
 * del profesor. Los programas pasan por el simulador de verdad, así que las trazas se pueden repetir
 * en el panel del profesor igual que las de un intento real.
 *
 * La historia (guion en docs/DEMO.md):
 * - Los tres alumnos empiezan con el programa inicial de `verter_200ml` y fallan en el **mismo paso**
 *   (inclinan el vaso antes de llegar a la cazuela: `vaso_derramado` en el paso 3).
 * - **ana** falla mucho por **precondiciones** (arrastra el vaso, lo suelta desde arriba, inclina sin
 *   cogerlo), recibe pistas cada vez más directas y acaba resolviendo.
 * - **luis** va bien: un fallo en cada receta y las resuelve.
 * - **sara** resuelve la primera y se **atasca** en `medir_200ml`: espera de más y de menos.
 *
 * Los ids son fijos ([idDemo]): así se sabe si la demo ya está cargada y la carga es idempotente.
 */
object DatosDemo {
    const val VERTER = "verter_200ml"
    const val MEDIR = "medir_200ml"
    val ALUMNOS = listOf("ana", "luis", "sara")

    /** Las fechas se reparten en los últimos días, en horario de clase de España. */
    private val ZONA = ZoneId.of("Europe/Madrid")

    /** Id fijo de una fila de demo: siempre el mismo para la misma clave. */
    fun idDemo(clave: String): UUID = UUID.nameUUIDFromBytes("cocina-demo:$clave".toByteArray())

    /** El primer intento de la demo: si ya está guardado, la demo está cargada. */
    val ID_MARCA: UUID get() = idDemo("intento-ana-1")

    // ── Variantes de la solución (cada una con un error típico) ──────────────────────────────────

    private enum class Variante {
        INICIAL, // el programa inicial de la receta
        SOLUCION,
        ARRASTRA, // no levanta el vaso antes de moverlo
        SUELTA_ARRIBA, // abre la mano sin bajar el vaso
        INCLINA_SIN_COGER, // no cierra la mano sobre el vaso
        NO_VUELVE, // no vuelve la mano a reposo
        ESPERA_3, // espera 3 segundos en vez de 4
        ESPERA_5,
        ESPERA_6,
    }

    private fun programa(nivel: Nivel, variante: Variante): Programa {
        val solucion = nivel.solucion.instrucciones
        fun sin(nombre: String) = solucion.toMutableList().apply { removeAt(indexOfFirst { it.nombre == nombre }) }
        fun esperando(segundos: Int) = solucion.map {
            if (it.nombre == Instrucciones.ESPERAR) Instruccion(Instrucciones.ESPERAR, segundos = segundos) else it
        }
        val instrucciones = when (variante) {
            Variante.INICIAL -> nivel.programaInicial.instrucciones
            Variante.SOLUCION -> solucion
            Variante.ARRASTRA -> sin(Instrucciones.LEVANTAR_MANO)
            Variante.SUELTA_ARRIBA -> sin(Instrucciones.BAJAR_MANO)
            Variante.INCLINA_SIN_COGER -> sin(Instrucciones.CERRAR_MANO)
            Variante.NO_VUELVE -> solucion.dropLast(1)
            Variante.ESPERA_3 -> esperando(3)
            Variante.ESPERA_5 -> esperando(5)
            Variante.ESPERA_6 -> esperando(6)
        }
        return Programa(instrucciones)
    }

    /** Un paso de la historia: un intento y, si [pista], la pista que pide justo después. */
    private data class Evento(
        val alumno: String,
        val receta: String,
        val variante: Variante,
        val diasAtras: Long,
        val hora: String,
        val pista: Boolean = false,
    )

    private val HISTORIA = listOf(
        // Hace 4 días: primera clase con verter_200ml.
        Evento("ana", VERTER, Variante.INICIAL, 4, "10:05"),
        Evento("ana", VERTER, Variante.ARRASTRA, 4, "10:09", pista = true),
        Evento("luis", VERTER, Variante.INICIAL, 4, "10:12"),
        Evento("ana", VERTER, Variante.ARRASTRA, 4, "10:16"),
        Evento("luis", VERTER, Variante.SOLUCION, 4, "10:18"),
        // Hace 3 días: ana sigue con las precondiciones; sara empieza.
        Evento("ana", VERTER, Variante.SUELTA_ARRIBA, 3, "11:02", pista = true),
        Evento("sara", VERTER, Variante.INICIAL, 3, "11:05"),
        Evento("ana", VERTER, Variante.INCLINA_SIN_COGER, 3, "11:08"),
        Evento("sara", VERTER, Variante.NO_VUELVE, 3, "11:10"),
        Evento("ana", VERTER, Variante.SUELTA_ARRIBA, 3, "11:14", pista = true),
        Evento("sara", VERTER, Variante.SOLUCION, 3, "11:17"),
        // Hace 2 días: ana resuelve; luis y sara pasan a medir_200ml.
        Evento("ana", VERTER, Variante.SOLUCION, 2, "09:40"),
        Evento("luis", MEDIR, Variante.INICIAL, 2, "09:45"),
        Evento("luis", MEDIR, Variante.SOLUCION, 2, "09:51"),
        Evento("sara", MEDIR, Variante.INICIAL, 2, "10:00"),
        Evento("sara", MEDIR, Variante.ESPERA_3, 2, "10:06", pista = true),
        // Ayer: sara sigue atascada midiendo.
        Evento("sara", MEDIR, Variante.ESPERA_6, 1, "10:03"),
        Evento("sara", MEDIR, Variante.ESPERA_5, 1, "10:09", pista = true),
        Evento("sara", MEDIR, Variante.ESPERA_3, 1, "10:15", pista = true),
    )

    /**
     * Construye los datos de demo. [alumnos] va de nombre de usuario (ana, luis, sara) a su id.
     * Las fechas son relativas a [ahora]: «hace 4 días a las 10:05», etc.
     */
    fun generar(alumnos: Map<String, UUID>, recetas: CatalogoRecetas, ahora: Instant): PaqueteDemo {
        val hoy = ahora.atZone(ZONA).toLocalDate()
        val intentos = mutableListOf<IntentoDemo>()
        val pistas = mutableListOf<PistaDemo>()
        val numeroPorAlumno = mutableMapOf<String, Int>()
        val fallosPorAlumnoYReceta = mutableMapOf<Pair<String, String>, Int>()

        for (evento in HISTORIA) {
            val alumnoId = alumnos[evento.alumno] ?: error("Falta el usuario de prueba ${evento.alumno}")
            val nivel = recetas.buscar(evento.receta) ?: error("Falta la receta ${evento.receta} en levels/")
            val programa = programa(nivel, evento.variante)
            val traza = ejecutar(nivel.receta, programa)
            val error = traza.error
            val numero = numeroPorAlumno.merge(evento.alumno, 1, Int::plus)!!
            val creadoEn = hoy.minusDays(evento.diasAtras).atTime(LocalTime.parse(evento.hora)).atZone(ZONA).toInstant()

            val intento = NuevoIntento(
                id = idDemo("intento-${evento.alumno}-$numero"),
                alumnoId = alumnoId,
                recetaId = nivel.id,
                programaJson = jsonCocina.encodeToString(programa),
                trazaJson = jsonCocina.encodeToString(traza),
                exito = traza.objetivoCumplido,
                fallo = error?.let { NuevoFallo(it.tipo, it.paso, it.mensaje, conceptoDe(it.tipo, nivel.conceptos)) },
            )
            intentos += IntentoDemo(intento, creadoEn)

            val fallo = intento.fallo
            if (fallo != null) fallosPorAlumnoYReceta.merge(evento.alumno to nivel.id, 1, Int::plus)
            if (evento.pista) {
                check(fallo != null) { "La demo pide una pista tras un intento correcto (${evento.alumno}, ${evento.hora})" }
                val nivelPista = nivelDePista(fallosPorAlumnoYReceta.getValue(evento.alumno to nivel.id))
                val pista = NuevaPista(
                    id = idDemo("pista-${evento.alumno}-$numero"),
                    alumnoId = alumnoId,
                    recetaId = nivel.id,
                    intentoId = intento.id,
                    nivel = nivelPista,
                    texto = Predefinidas.para(fallo.tipo, nivelPista, fallo.paso),
                    concepto = fallo.concepto,
                    origen = OrigenPista.PREDEFINIDA,
                )
                pistas += PistaDemo(pista, creadoEn.plusSeconds(60))
            }
        }
        return PaqueteDemo(intentos, pistas)
    }
}
