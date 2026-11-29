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
 * La historia (guion en docs/DEMO.md), con las tres misiones de pinche:
 * - Los tres alumnos fallan su primer intento de `pinche_1_patata` en el **mismo paso**: intentan cortar
 *   con la patata aún en la mano (`precondicion_no_cumplida` en el paso 4).
 * - **luis** va bien: un fallo en la patata y otro en la tortilla (echa el huevo antes de que se doren las
 *   patatas) y resuelve las tres.
 * - **ana** falla mucho: en la patata corta sin cuchillo y se queda con el cuchillo en la mano; en los
 *   huevos bate con ellos en la mano; en la tortilla echa el huevo con las patatas sin dorar (dos veces) y
 *   se olvida de la sal. Recibe pistas cada vez más directas y resuelve las tres.
 * - **sara** resuelve la patata y se **atasca** en `pinche_2_huevos`: bate con los huevos en la mano e
 *   intenta coger los huevos con la nevera cerrada, una y otra vez.
 *
 * Los ids son fijos ([idDemo]): así se sabe si la demo ya está cargada y la carga es idempotente.
 */
object DatosDemo {
    const val PATATA = "pinche_1_patata"
    const val HUEVOS = "pinche_2_huevos"
    const val COCINAR = "pinche_3_cocinar"
    val ALUMNOS = listOf("ana", "luis", "sara")

    /** Las fechas se reparten en los últimos días, en horario de clase de España. */
    private val ZONA = ZoneId.of("Europe/Madrid")

    /** Id fijo de una fila de demo: siempre el mismo para la misma clave. */
    fun idDemo(clave: String): UUID = UUID.nameUUIDFromBytes("cocina-demo:$clave".toByteArray())

    /** El primer intento de la demo: si ya está guardado, la demo está cargada. */
    val ID_MARCA: UUID get() = idDemo("intento-ana-1")

    // ── Variantes de la solución (cada una con un error típico) ──────────────────────────────────

    private enum class Variante {
        SOLUCION,
        // pinche_1_patata
        CORTA_EN_LA_MANO, // no deja la patata ni coge el cuchillo: corta con la patata en la mano
        CORTA_SIN_CUCHILLO, // deja la patata en la tabla, pero no coge el cuchillo
        SE_QUEDA_EL_CUCHILLO, // no suelta el cuchillo al final → objetivo no cumplido (manos vacías)
        // pinche_2_huevos
        BATE_EN_LA_MANO, // no deja los huevos junto al cuenco antes de batir
        NEVERA_CERRADA, // intenta coger los huevos sin abrir la nevera
        // pinche_3_cocinar
        HUEVO_SIN_DORAR, // no espera a que se doren las patatas antes de echar el huevo
        SIN_SAL, // se salta la sal → objetivo no cumplido (sal en la tortilla)
    }

    private fun programa(nivel: Nivel, variante: Variante): Programa {
        val solucion = nivel.solucion.instrucciones
        fun sin(nombre: String) = solucion.toMutableList().apply { removeAt(indexOfFirst { it.nombre == nombre }) }
        val instrucciones = when (variante) {
            Variante.SOLUCION -> solucion
            Variante.CORTA_EN_LA_MANO -> sin(AccionesTortilla.DEJAR).filterNot { it.objeto == "cuchillo" }
            Variante.CORTA_SIN_CUCHILLO -> solucion.filterNot { it.objeto == "cuchillo" }
            Variante.SE_QUEDA_EL_CUCHILLO -> solucion.dropLast(1)
            Variante.BATE_EN_LA_MANO -> sin(AccionesTortilla.DEJAR)
            Variante.NEVERA_CERRADA -> sin(AccionesTortilla.ABRIR)
            Variante.HUEVO_SIN_DORAR -> sin(AccionesTortilla.ESPERAR)
            // la sal son los cinco primeros pasos: ir a la despensa, coger, ir a la encimera, echar y dejar
            Variante.SIN_SAL -> solucion.drop(5)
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
        // Hace 3 días: primera clase, cortar la patata. Los tres cortan con la patata en la mano.
        Evento("ana", PATATA, Variante.CORTA_EN_LA_MANO, 3, "10:05", pista = true),
        Evento("luis", PATATA, Variante.CORTA_EN_LA_MANO, 3, "10:07"),
        Evento("sara", PATATA, Variante.CORTA_EN_LA_MANO, 3, "10:08"),
        Evento("ana", PATATA, Variante.CORTA_SIN_CUCHILLO, 3, "10:11", pista = true),
        Evento("luis", PATATA, Variante.SOLUCION, 3, "10:12"),
        Evento("sara", PATATA, Variante.SOLUCION, 3, "10:15"),
        Evento("ana", PATATA, Variante.SE_QUEDA_EL_CUCHILLO, 3, "10:17"),
        Evento("ana", PATATA, Variante.SOLUCION, 3, "10:20"),
        // Hace 2 días: batir los huevos. luis y ana salen adelante; sara se atasca.
        Evento("luis", HUEVOS, Variante.SOLUCION, 2, "09:40"),
        Evento("ana", HUEVOS, Variante.BATE_EN_LA_MANO, 2, "09:43"),
        Evento("sara", HUEVOS, Variante.BATE_EN_LA_MANO, 2, "09:45", pista = true),
        Evento("ana", HUEVOS, Variante.SOLUCION, 2, "09:48"),
        Evento("sara", HUEVOS, Variante.NEVERA_CERRADA, 2, "09:52", pista = true),
        // Ayer: a cocinar la tortilla. sara sigue con los huevos.
        Evento("luis", COCINAR, Variante.HUEVO_SIN_DORAR, 1, "10:02"),
        Evento("ana", COCINAR, Variante.HUEVO_SIN_DORAR, 1, "10:04", pista = true),
        Evento("sara", HUEVOS, Variante.BATE_EN_LA_MANO, 1, "10:06", pista = true),
        Evento("luis", COCINAR, Variante.SOLUCION, 1, "10:09"),
        Evento("ana", COCINAR, Variante.HUEVO_SIN_DORAR, 1, "10:11"),
        Evento("sara", HUEVOS, Variante.NEVERA_CERRADA, 1, "10:13"),
        Evento("ana", COCINAR, Variante.SIN_SAL, 1, "10:16", pista = true),
        Evento("sara", HUEVOS, Variante.BATE_EN_LA_MANO, 1, "10:18", pista = true),
        Evento("ana", COCINAR, Variante.SOLUCION, 1, "10:21"),
    )

    /**
     * Construye los datos de demo. [alumnos] va de nombre de usuario (ana, luis, sara) a su id.
     * Las fechas son relativas a [ahora]: «hace 3 días a las 10:05», etc.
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
            check(intento.exito == (evento.variante == Variante.SOLUCION)) {
                "La variante ${evento.variante} de ${evento.receta} no da lo que cuenta la demo (${simulacion.error})"
            }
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
