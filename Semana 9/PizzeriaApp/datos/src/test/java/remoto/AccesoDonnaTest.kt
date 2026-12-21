package remoto

import org.junit.Assert.*
import org.junit.Test

class AccesoDonnaTest {
    @Test fun correo_valido() { assertTrue(ValidacionAccesoDonna.correo(" natalia@example.org ")) }
    @Test fun correo_invalido() { listOf("", "sin@", "a b@x.org", "a@@x.org", "a@x").forEach { assertFalse(ValidacionAccesoDonna.correo(it)) } }
    @Test fun clave_segura() { assertTrue(ValidacionAccesoDonna.claveNueva("Luna2026!")) }
    @Test fun clave_debil() { listOf("123456789","abcdefgh","A1", "A1".repeat(40)).forEach { assertFalse(ValidacionAccesoDonna.claveNueva(it)) } }
    @Test fun codigo_pkce_valido() {
        val codigo="12345678-1234-1234-1234-123456789abc"
        assertEquals(codigo, RecuperacionPkceDonna.codigoDeEnlace(RecuperacionPkceDonna.REDIRECT+"?code="+codigo))
        assertNull(RecuperacionPkceDonna.codigoDeEnlace("https://otro.example/auth/recovery?code="+codigo))
    }
    @Test fun enlace_ambiguo_o_inseguro_rechazado() {
        val base=RecuperacionPkceDonna.REDIRECT
        listOf(base, base+"?code=123", base+"?code=12345678&code=87654321",
            base+"#access_token=secreto", base+"?code=12345678#token", base+"/otro?code=12345678",
            "com.donnaluna.pizzeriaapp://auth@otro/recovery?code=12345678").forEach {
            assertNull(RecuperacionPkceDonna.codigoDeEnlace(it))
        }
    }
    @Test fun verificador_aleatorio_valido_y_distinto() {
        val a=RecuperacionPkceDonna.generarVerificador()
        val b=RecuperacionPkceDonna.generarVerificador()
        assertTrue(a.matches(Regex("^[a-f0-9]{64}$")))
        assertNotEquals(a,b)
    }
    @Test fun roles_privilegiados() { assertTrue(RolDonna.ADMIN.personal); assertTrue(RolDonna.PERSONAL.personal); assertFalse(RolDonna.CLIENTE.personal); assertFalse(RolDonna.REPARTIDOR.personal) }
}
