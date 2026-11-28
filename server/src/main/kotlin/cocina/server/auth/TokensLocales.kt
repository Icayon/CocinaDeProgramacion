package cocina.server.auth

import cocina.server.usuarios.Usuario
import com.auth0.jwt.JWT
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.algorithms.Algorithm
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

data class TokenEmitido(val token: String, val caducaEn: Instant) {
    override fun toString() = "TokenEmitido(caducaEn=$caducaEn)"
}

/**
 * Tokens JWT del login local (proveedor "local"): HS256 firmados con JWT_SECRET.
 * Contenido: `sub` = id del usuario, `rol`, `iat` y `exp` (8 horas por defecto).
 * Los tokens de Auth0 no pasan por aquí: los firma Auth0 y se validan con su JWKS.
 */
class TokensLocales(
    secreto: String,
    private val duracion: Duration = Duration.ofHours(8),
    private val reloj: Clock = Clock.systemUTC(),
) {
    private val algoritmo = Algorithm.HMAC256(secreto)

    val verificador: JWTVerifier = JWT.require(algoritmo)
        .withIssuer(EMISOR)
        .withAudience(AUDIENCIA)
        .build()

    fun emitir(usuario: Usuario): TokenEmitido {
        // JWT guarda segundos: se trunca para que caducaEn coincida exactamente con "exp".
        val ahora = reloj.instant().truncatedTo(ChronoUnit.SECONDS)
        val caducaEn = ahora.plus(duracion)
        val token = JWT.create()
            .withIssuer(EMISOR)
            .withAudience(AUDIENCIA)
            .withSubject(usuario.id.toString())
            .withClaim(CLAIM_ROL, usuario.rol.valor)
            .withIssuedAt(ahora)
            .withExpiresAt(caducaEn)
            .sign(algoritmo)
        return TokenEmitido(token, caducaEn)
    }

    companion object {
        const val EMISOR = "cocina-de-programacion"
        const val AUDIENCIA = "cocina-api"
        const val CLAIM_ROL = "rol"
    }
}
