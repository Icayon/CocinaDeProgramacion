package cocina.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class SaludoTest {
    @Test
    fun saludaPorElNombre() {
        assertEquals("Hola, Ana. El robot cocinero está listo.", saludo("Ana"))
    }
}
