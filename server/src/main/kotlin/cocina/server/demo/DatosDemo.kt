package cocina.server.demo

import cocina.server.intentos.NuevoIntento
import cocina.server.intentos.validarIntento
import cocina.server.recetas.CatalogoRecetas
import cocina.server.recetas.Nivel
import cocina.server.tutor.NuevaPista
import cocina.server.tutor.OrigenPista
import cocina.server.tutor.Predefinidas
import cocina.server.tutor.nivelDePista
import cocina.shared.AccionesTortilla
import cocina.shared.Condiciones
import cocina.shared.Estructuras
import cocina.shared.Instruccion
import cocina.shared.Instrucciones
import cocina.shared.Programa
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
 * - Ayer, en la cocina de la tortilla, los tres **queman las patatas** en la misión de bucles en el mismo
 *   bloque (6.1, `remover` dentro de `repetir 6 veces`): es el atasco común que ve el profesor. ana prueba
 *   `repetir 3` (salen bien, pero sin «repetir hasta») y lo resuelve; luis llega hasta las funciones; sara
 *   se queda en los bucles (se le queman y luego se le quedan crudas).
 *
 * Los ids son fijos ([idDemo]): así se sabe si la demo ya está cargada y la carga es idempotente.
 */
object DatosDemo {
    const val VERTER = "verter_200ml"
    const val MEDIR = "medir_200ml"
    const val T1 = "tortilla_1_secuencia"
    const val T2 = "tortilla_2_programa"
    const val T3 = "tortilla_3_bucles"
    const val T4 = "tortilla_4_condiciones"
    const val T5 = "tortilla_5_funciones"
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
        // Tortilla
        REMUEVE_2, // misión de bucles: repetir 2 veces → patatas crudas
        REMUEVE_3, // repetir 3 veces → salen doradas, pero no usa repetir_hasta
        REMUEVE_8, // repetir 8 veces → se queman (en la misma vuelta que con 6)
        SI_SIN_ESPERAR, // misión de condiciones: «si está cuajada, dale la vuelta» sin esperar → no la voltea
        RACIONES_A_MANO, // misión de funciones: las dos raciones bien, pero sin aprender ni usar_receta
    }

    private fun programa(nivel: Nivel, variante: Variante): Programa {
        val solucion = nivel.solucion.instrucciones
        val inicial = nivel.programaInicial.instrucciones
        fun sin(nombre: String) = solucion.toMutableList().apply { removeAt(indexOfFirst { it.nombre == nombre }) }
        fun esperando(segundos: Int) = solucion.map {
            if (it.nombre == Instrucciones.ESPERAR) Instruccion(Instrucciones.ESPERAR, segundos = segundos) else it
        }
        fun removiendo(veces: Int) = inicial.map { if (it.nombre == Estructuras.REPETIR) it.copy(veces = veces) else it }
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
            Variante.REMUEVE_2 -> removiendo(2)
            Variante.REMUEVE_3 -> removiendo(3)
            Variante.REMUEVE_8 -> removiendo(8)
            Variante.SI_SIN_ESPERAR -> inicial.map {
                if (it.nombre == AccionesTortilla.DAR_LA_VUELTA) {
                    Instruccion(Estructuras.SI, condicion = Condiciones.TORTILLA_CUAJADA, cuerpo = listOf(it))
                } else {
                    it
                }
            }
            Variante.RACIONES_A_MANO -> inicial.toMutableList().apply {
                // arregla la segunda ración (le faltaba ir al fogón antes de emplatar)
                add(indexOfLast { it.nombre == AccionesTortilla.EMPLATAR }, Instruccion(AccionesTortilla.IR_A, lugar = "fogon"))
            }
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
        // Ayer después del recreo: la cocina de la tortilla. Los tres queman las patatas en la misión de
        // bucles con el mismo bloque (el atasco que ve el profesor); sara se queda ahí.
        Evento("ana", T1, Variante.INICIAL, 1, "12:00"),
        Evento("luis", T1, Variante.SOLUCION, 1, "12:02"),
        Evento("sara", T1, Variante.INICIAL, 1, "12:03"),
        Evento("ana", T1, Variante.SOLUCION, 1, "12:04"),
        Evento("luis", T2, Variante.INICIAL, 1, "12:06"),
        Evento("sara", T1, Variante.SOLUCION, 1, "12:07"),
        Evento("ana", T2, Variante.SOLUCION, 1, "12:08"),
        Evento("luis", T2, Variante.SOLUCION, 1, "12:09"),
        Evento("sara", T2, Variante.SOLUCION, 1, "12:11"),
        Evento("ana", T3, Variante.INICIAL, 1, "12:12", pista = true),
        Evento("luis", T3, Variante.INICIAL, 1, "12:13"),
        Evento("sara", T3, Variante.INICIAL, 1, "12:15", pista = true),
        Evento("ana", T3, Variante.REMUEVE_3, 1, "12:16", pista = true),
        Evento("luis", T3, Variante.SOLUCION, 1, "12:18"),
        Evento("sara", T3, Variante.REMUEVE_8, 1, "12:19"),
        Evento("ana", T3, Variante.SOLUCION, 1, "12:20"),
        Evento("luis", T4, Variante.INICIAL, 1, "12:22"),
        Evento("sara", T3, Variante.INICIAL, 1, "12:23", pista = true),
        Evento("ana", T4, Variante.INICIAL, 1, "12:25"),
        Evento("luis", T4, Variante.SI_SIN_ESPERAR, 1, "12:26", pista = true),
        Evento("sara", T3, Variante.REMUEVE_2, 1, "12:27", pista = true),
        Evento("luis", T4, Variante.SOLUCION, 1, "12:30"),
        Evento("ana", T4, Variante.SOLUCION, 1, "12:31"),
        Evento("luis", T5, Variante.INICIAL, 1, "12:35"),
        Evento("luis", T5, Variante.RACIONES_A_MANO, 1, "12:40", pista = true),
        Evento("luis", T5, Variante.SOLUCION, 1, "12:46"),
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
            val numero = numeroPorAlumno.merge(evento.alumno, 1, Int::plus)!!
            val creadoEn = hoy.minusDays(evento.diasAtras).atTime(LocalTime.parse(evento.hora)).atZone(ZONA).toInstant()

            val (intento, simulacion) = validarIntento(idDemo("intento-${evento.alumno}-$numero"), alumnoId, nivel, programa)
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
                    texto = Predefinidas.para(
                        fallo.tipo, nivelPista, fallo.paso, nivel.mundo, fallo.bloque, simulacion.error?.estructurasQueFaltan,
                    ),
                    concepto = fallo.concepto,
                    origen = OrigenPista.PREDEFINIDA,
                )
                pistas += PistaDemo(pista, creadoEn.plusSeconds(60))
            }
        }
        return PaqueteDemo(intentos, pistas)
    }
}
