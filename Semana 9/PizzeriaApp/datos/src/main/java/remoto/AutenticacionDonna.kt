package remoto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class RolDonna {
    CLIENTE, PERSONAL, REPARTIDOR, ADMIN;
    val personal: Boolean get() = this == PERSONAL || this == ADMIN
    val nombre: String get() = when(this) {
        CLIENTE -> "Cliente"; PERSONAL -> "Personal"; REPARTIDOR -> "Repartidor"; ADMIN -> "Administración"
    }
}

data class PerfilDonna(val id: UUID, val rol: RolDonna)

object ValidacionAccesoDonna {
    fun correo(valor: String) = valor.trim().length <= 254 &&
        Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(valor.trim())
    fun claveNueva(valor: String) = valor.length in 8..72 && valor.any(Char::isLetter) && valor.any(Char::isDigit)
}

/** Nunca usar data class para tokens/contraseñas: su toString podría revelar secretos. */
internal class CredencialesSesion(val sesion: SesionSupabaseDonna, val refresh: String, val vence: Long)

internal class APIAuthDonna(private val transporte: TransporteHttp) {
    suspend fun solicitar(ruta: String, metodo: String = "POST", cuerpo: JSONObject? = null,
                          token: String? = null): String {
        val cabeceras = linkedMapOf("apikey" to ConfiguracionDonnaRemota.CLAVE_PUBLICABLE,
            "Accept" to "application/json")
        cuerpo?.let { cabeceras["Content-Type"] = "application/json; charset=utf-8" }
        token?.let { cabeceras["Authorization"] = "Bearer $it" }
        val r = transporte.ejecutar(PeticionHttp(metodo, ConfiguracionDonnaRemota.URL + "/auth/v1/" + ruta,
            cabeceras, cuerpo?.toString()))
        if (r.codigo !in 200..299) throw FalloServidorDonna(r.codigo, null)
        return r.cuerpo
    }

    fun credenciales(json: String): CredencialesSesion {
        val r = JSONObject(json)
        val token = r.getString("access_token")
        val refresh = r.getString("refresh_token")
        val vence = System.currentTimeMillis()/1000 + r.getLong("expires_in")
        require(refresh.isNotBlank() && vence > System.currentTimeMillis()/1000)
        return CredencialesSesion(SesionSupabaseDonna(UUID.fromString(r.getJSONObject("user").getString("id")), token),
            refresh, vence)
    }
}

/** Guarda valores de sesión o desafío temporal cifrados con Android Keystore. */
internal class AlmacenAuthDonna(contexto: Context, nombre: String = "donna_auth_v1",
                              private val alias: String = "donna.auth.v1") {
    private val archivo = File(contexto.applicationContext.noBackupFilesDir, nombre)
    private fun clave(crear: Boolean): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        check(crear) { "No existe clave de sesión" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    suspend fun guardar(refresh: String) = withContext(Dispatchers.IO) {
        val cifrador = Cipher.getInstance("AES/GCM/NoPadding")
        cifrador.init(Cipher.ENCRYPT_MODE, clave(true))
        val bytes = cifrador.doFinal(refresh.toByteArray(Charsets.UTF_8))
        val temp = File(archivo.parentFile, archivo.name + ".tmp")
        try {
            temp.writeBytes(byteArrayOf(cifrador.iv.size.toByte()) + cifrador.iv + bytes)
            check(temp.renameTo(archivo))
        } finally { temp.delete() }
    }
    suspend fun leer(): String? = withContext(Dispatchers.IO) {
        if (!archivo.exists()) return@withContext null
        try {
            val datos = archivo.readBytes()
            val longitud = datos.first().toInt()
            require(longitud == 12 && datos.size > longitud + 16)
            val cifrador = Cipher.getInstance("AES/GCM/NoPadding")
            cifrador.init(Cipher.DECRYPT_MODE, clave(false), GCMParameterSpec(128, datos.copyOfRange(1, longitud+1)))
            String(cifrador.doFinal(datos.copyOfRange(longitud+1, datos.size)), Charsets.UTF_8)
        } catch (_: Exception) { archivo.delete(); null }
    }
    suspend fun borrar() = withContext(Dispatchers.IO) {
        archivo.delete()
        File(archivo.parentFile, archivo.name + ".tmp").delete()
        Unit
    }
}

/** Revocación comprobada, distinta de un fallo temporal de conectividad. */
class SesionNoAutorizadaDonna : IOException("La sesión ya no está autorizada")

/** Un único administrador serializa login, renovación, cierre y recuperación. */
class AutenticacionDonna(contexto: Context) {
    private val api = APIAuthDonna(TransporteHttpsDonna())
    private val cliente = ClienteSupabaseDonna()
    private val almacen = AlmacenAuthDonna(contexto)
    private val almacenPkce = AlmacenAuthDonna(contexto, "donna_pkce_v1", "donna.pkce.v1")
    private val mutex = Mutex()
    private var credenciales: CredencialesSesion? = null
    private var recuperacion: CredencialesSesion? = null

    private suspend fun perfil(c: CredencialesSesion): PerfilDonna {
        val filas = JSONArray(cliente.consultar(c.sesion, ConsultaDonna.PERFIL, c.sesion.usuarioId))
        if (filas.length() != 1) throw SesionNoAutorizadaDonna()
        val p = filas.getJSONObject(0)
        if (!p.getBoolean("activo") || p.getString("id") != c.sesion.usuarioId.toString())
            throw SesionNoAutorizadaDonna()
        return PerfilDonna(c.sesion.usuarioId, RolDonna.valueOf(p.getString("rol")))
    }

    private suspend fun activar(c: CredencialesSesion): PerfilDonna {
        val p = perfil(c)
        almacen.guardar(c.refresh)
        credenciales = c
        return p
    }

    private suspend fun renovar(refresh: String): CredencialesSesion =
        api.credenciales(api.solicitar("token?grant_type=refresh_token",
            cuerpo = JSONObject().put("refresh_token", refresh)))

    suspend fun restaurar(): PerfilDonna? = mutex.withLock {
        credenciales?.let {
            if (it.vence > System.currentTimeMillis()/1000 + 90) return@withLock perfil(it)
        }
        val refresh = almacen.leer() ?: return@withLock null
        try {
            val c = renovar(refresh)
            // Persistir primero la rotación para conservar la sesión si falla una lectura posterior.
            almacen.guardar(c.refresh)
            activar(c)
        } catch (e: FalloServidorDonna) {
            if (e.codigoHttp in listOf(400,401,403)) { credenciales=null; almacen.borrar(); null } else throw e
        }
    }

    suspend fun ingresar(correo: String, clave: String): PerfilDonna = mutex.withLock {
        require(ValidacionAccesoDonna.correo(correo) && clave.isNotEmpty())
        recuperacion = null
        almacenPkce.borrar()
        val c = api.credenciales(api.solicitar("token?grant_type=password",
            cuerpo = JSONObject().put("email", correo.trim()).put("password", clave)))
        activar(c)
    }

    suspend fun sesion(perfil: PerfilDonna): SesionSupabaseDonna = mutex.withLock {
        var c = checkNotNull(credenciales) { "Sesión cerrada" }
        check(c.sesion.usuarioId == perfil.id) { "Otra sesión" }
        if (c.vence <= System.currentTimeMillis()/1000 + 90) {
            c = renovar(c.refresh)
            almacen.guardar(c.refresh)
            credenciales = c
        }
        val actual = this.perfil(c)
        if(actual != perfil) throw SesionNoAutorizadaDonna()
        c.sesion
    }

    suspend fun solicitarRecuperacion(correo: String) = mutex.withLock {
        require(ValidacionAccesoDonna.correo(correo))
        recuperacion = null
        val verificador = RecuperacionPkceDonna.generarVerificador()
        // Guardar antes de solicitar el correo, para soportar que el SO cierre el proceso.
        // No se guarda contraseña, OTP, JWT ni enlace.
        almacenPkce.guardar(JSONObject().put("email", correo.trim())
            .put("verificador", verificador).put("vence", System.currentTimeMillis()/1000 + 3600).toString())
        val destino = URLEncoder.encode(RecuperacionPkceDonna.REDIRECT, "UTF-8")
        try {
            api.solicitar("recover?redirect_to=" + destino, cuerpo = JSONObject()
                .put("email", correo.trim())
                .put("code_challenge", RecuperacionPkceDonna.desafio(verificador))
                .put("code_challenge_method", "s256"))
        } catch (cancelada: kotlinx.coroutines.CancellationException) { throw cancelada }
        catch (e: FalloServidorDonna) { almacenPkce.borrar(); throw e }
        // Ante un timeout de red el envío pudo aceptarse: conservar el verificador hasta vencer.
        Unit
    }

    suspend fun comprobarEnlace(codigo: String) = mutex.withLock {
        require(RecuperacionPkceDonna.codigoValido(codigo))
        val guardado = JSONObject(checkNotNull(almacenPkce.leer()) {
            "Solicita el enlace desde este dispositivo"
        })
        if (guardado.getLong("vence") <= System.currentTimeMillis()/1000) {
            almacenPkce.borrar()
            throw IOException("Solicitud expirada")
        }
        val verificador = guardado.getString("verificador")
        val respuesta = api.solicitar("token?grant_type=pkce",
            cuerpo = JSONObject().put("auth_code", codigo).put("code_verifier", verificador))
        val objeto = JSONObject(respuesta)
        val c = api.credenciales(respuesta)
        almacenPkce.borrar() // El código de autorización sólo se utiliza una vez.
        check(objeto.getJSONObject("user").getString("email").equals(guardado.getString("email"), ignoreCase=true))
        perfil(c) // Una cuenta inactiva no entra en el flujo protegido.
        // La sesión de recuperación es independiente y nunca habilita el portal operativo.
        credenciales = null
        almacen.borrar()
        recuperacion = c
        Unit
    }

    suspend fun cancelarRecuperacion() = mutex.withLock {
        almacenPkce.borrar()
        val c = recuperacion
        recuperacion = null
        if (c != null) try { api.solicitar("logout?scope=local", token = c.sesion.accessToken) }
        catch (_: IOException) { /* sesión temporal descartada localmente */ }
        Unit
    }

    suspend fun cambiarClave(nueva: String) = mutex.withLock {
        require(ValidacionAccesoDonna.claveNueva(nueva))
        val c = checkNotNull(recuperacion) { "Primero abre el enlace de recuperación" }
        api.solicitar("user", "PUT", JSONObject().put("password", nueva), c.sesion.accessToken)
        recuperacion = null
        // La sesión de recuperación nunca habilita el portal ni se conserva en disco.
        try { api.solicitar("logout?scope=local", token = c.sesion.accessToken) }
        catch (_: IOException) { /* contraseña ya cambiada; no conservar el token */ }
        Unit
    }

    /** Borrar sesión revocada localmente, sin exigir otra petición de red. */
    suspend fun descartarSesion() = mutex.withLock {
        credenciales=null; recuperacion=null
        almacen.borrar(); almacenPkce.borrar()
    }

    suspend fun cerrar() = mutex.withLock {
        val c = credenciales
        credenciales = null
        recuperacion = null
        almacen.borrar()
        almacenPkce.borrar()
        if (c != null) api.solicitar("logout?scope=local", token = c.sesion.accessToken)
        Unit
    }
}
