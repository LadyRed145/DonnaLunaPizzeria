package remoto

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class AuditoriaPortalDonnaTest {
    @Test fun horario_verano_chile() {
        assertEquals("20/12/2026 16:00", FechasPortalDonna.mostrar("2026-12-20T19:00:00Z"))
    }
    @Test fun horario_invierno_chile() {
        assertEquals("20/07/2026 15:00", FechasPortalDonna.mostrar("2026-07-20T19:00:00+00:00"))
    }
    @Test fun fecha_invalida_y_vacia() {
        assertEquals("", FechasPortalDonna.mostrar(""))
        assertEquals("Fecha no disponible", FechasPortalDonna.mostrar("no-fecha"))
    }
    @Test fun entrega_se_calcula_al_confirmar_no_al_abrir() {
        val a=Instant.parse("2026-12-20T19:00:00Z")
        val b=a.plusSeconds(120)
        assertEquals("2026-12-20T19:20:00Z",FechasPortalDonna.entrega("20","",a))
        assertEquals("2026-12-20T19:22:00Z",FechasPortalDonna.entrega("20","",b))
    }
    @Test fun entrega_conserva_anterior_y_rechaza_limites_invalidos() {
        val ahora=Instant.parse("2026-12-20T19:00:00Z")
        assertEquals("anterior",FechasPortalDonna.entrega("","anterior",ahora))
        listOf("0","1441","-5","abc").forEach { assertEquals("INVALIDA",FechasPortalDonna.entrega(it,"",ahora)) }
        assertEquals("2026-12-21T19:00:00Z",FechasPortalDonna.entrega("1440","",ahora))
    }
    @Test fun restricciones_sql_desbloquean_solo_rechazos_definitivos() {
        assertTrue(RechazoOperacionDonna.esDefinitivo(FalloServidorDonna(409,null,"23505")))
        assertTrue(RechazoOperacionDonna.esDefinitivo(FalloServidorDonna(400,null,"23514")))
        assertTrue(RechazoOperacionDonna.esDefinitivo(FalloServidorDonna(400,"REVISION_DESACTUALIZADA")))
        assertTrue(RechazoOperacionDonna.esDefinitivo(FalloServidorDonna(400,null,"P0001")))
    }
    @Test fun red_autorizacion_y_conflictos_ambiguos_conservan_clave() {
        listOf(FalloServidorDonna(409,null),FalloServidorDonna(403,"NO_AUTORIZADO","42501"),
            FalloServidorDonna(429,null),FalloServidorDonna(503,null),FalloServidorDonna(400,null,"PGRST"))
            .forEach { assertFalse(RechazoOperacionDonna.esDefinitivo(it)) }
    }
}
