@file:OptIn(ExperimentalJsExport::class)

package cocina.shared

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/**
 * Ejemplo provisional: comprueba que `shared` se usa desde el servidor (JVM)
 * y desde la web (JavaScript). Se sustituirá por el simulador.
 */
@JsExport
fun saludo(nombre: String): String = "Hola, $nombre. El robot cocinero está listo."
