package remoto

import android.util.Base64
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom

/** Callback exclusivo de recuperación, con PKCE S256. No acepta tokens JWT ni enlaces ajenos. */
object RecuperacionPkceDonna {
    const val REDIRECT = "com.donnaluna.pizzeriaapp://auth/recovery"
    private val formatoCodigo = Regex("^[A-Za-z0-9_-]{8,256}$")
    fun codigoValido(codigo: String) = formatoCodigo.matches(codigo)

    fun codigoDeEnlace(enlace: String?): String? {
        if (enlace == null || enlace.length > 4096) return null
        return runCatching {
            val uri = URI(enlace)
            if (uri.scheme != "com.donnaluna.pizzeriaapp" || uri.host != "auth" ||
                uri.rawPath != "/recovery" || uri.port != -1 || uri.rawUserInfo != null ||
                uri.rawFragment != null) return null
            val codigos = uri.rawQuery.orEmpty().split('&').mapNotNull {
                val clave = it.substringBefore('=')
                if (clave == "code") URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") else null
            }
            codigos.singleOrNull()?.takeIf(::codigoValido)
        }.getOrNull()
    }

    internal fun generarVerificador(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    }

    fun desafio(verificador: String): String {
        require(verificador.matches(Regex("^[A-Za-z0-9._~-]{43,128}$")))
        val hash = MessageDigest.getInstance("SHA-256").digest(verificador.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(hash, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }
}
