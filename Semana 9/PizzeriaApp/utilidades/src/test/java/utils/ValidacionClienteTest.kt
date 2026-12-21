package utils

import org.junit.Assert.*
import org.junit.Test

/** Pruebas de límites, formatos de contacto y entradas inválidas. */
class ValidacionClienteTest {
    @Test fun formularioVacioBloqueaElAvance() {
        val errores = revisarDatosCliente("", "", "", "")
        assertFalse(errores.esValido)
        assertNotNull(errores.nombre)
        assertNotNull(errores.direccion)
        assertNull(errores.telefono) // Opcional
        assertNull(errores.correo) // Opcional
    }

    @Test fun espaciosEnBlancoNoSeAceptanComoNombreNiDireccion() {
        assertFalse(revisarDatosCliente("  ", "   ", "", "").esValido)
    }

    @Test fun nombreConNumerosSeRechaza() {
        assertNotNull(revisarDatosCliente("123456", "Calle Real 12", "", "").nombre)
        assertNotNull(revisarDatosCliente("Ana123", "Calle Real 12", "", "").nombre)
    }

    @Test fun nombreConTildesYApostrofesEsValido() {
        assertTrue(revisarDatosCliente("  María José O'Connor ", "Calle del Bosque 12", "", "").esValido)
    }

    @Test fun direccionDemasiadoCortaYCorreoEnLugarDeDireccionSeRechazan() {
        assertNotNull(revisarDatosCliente("Ana", "A2", "", "").direccion)
        assertNotNull(revisarDatosCliente("Ana", "ana@ejemplo.cl", "", "").direccion)
    }

    @Test fun datosValidosConOpcionalesVaciosPermitenContinuar() {
        assertTrue(revisarDatosCliente("Ana", "Av. Siempre Viva 123", "", "").esValido)
    }

    @Test fun telefonoMalFormadoBloqueaElAvance() {
        assertNotNull(revisarDatosCliente("Ana", "Calle 123", "123", "").telefono)
        assertTrue(revisarDatosCliente("Ana", "Calle 123", "987654321", "").esValido)
    }

    @Test fun correoMalFormadoBloqueaElAvance() {
        assertNotNull(revisarDatosCliente("Ana", "Calle 123", "", "ana@-ejemplo.cl").correo)
        assertTrue(revisarDatosCliente("Ana", "Calle 123", "", "ana@ejemplo.cl").esValido)
    }

    @Test fun erroresSeRecalculanTrasCorregirLosDatos() {
        val primero = revisarDatosCliente("", "Calle 123", "", "")
        val despues = revisarDatosCliente("Ana", "Calle 123", "", "")
        assertNotNull(primero.primerError())
        assertNull(despues.primerError())
    }

    @Test fun controlesInvisiblesNoSeAceptanEnCamposDeUnaLinea() {
        val errores = revisarDatosCliente("Ana\n", "Calle 123\u0000", "912345678\t", "ana@ejemplo.cl\u200B")
        assertNotNull(errores.nombre)
        assertNotNull(errores.direccion)
        assertNotNull(errores.telefono)
        assertNotNull(errores.correo)
    }

    @Test fun nombreYDireccionRespetanLimites() {
        assertTrue(revisarDatosCliente("A".repeat(80), "C".repeat(160), "", "").esValido)
        assertNotNull(revisarDatosCliente("A".repeat(81), "Calle 123", "", "").nombre)
        assertNotNull(revisarDatosCliente("Ana", "C".repeat(161), "", "").direccion)
        assertNotNull(revisarDatosCliente("A-", "Calle 123", "", "").nombre)
    }

    @Test fun opcionalesVaciosNoOcultanCaracteresDeControl() {
        assertTrue(revisarDatosCliente("Ana", "Calle 123", "  ", " ").esValido)
        assertNotNull(revisarDatosCliente("Ana", "Calle 123", "\n", "").telefono)
        assertNotNull(revisarDatosCliente("Ana", "Calle 123", "", "\t").correo)
    }

    @Test fun entregaAceptaZonasConocidasYNotasMultilinea() {
        ReglasEntrega.zonas.forEach { assertTrue(revisarEntrega(it, "Sin cortar.\nTocar timbre").esValido) }
        assertTrue(revisarEntrega("Centro", "").esValido)
        assertNotNull(revisarEntrega("Desconocida", "").zona)
        assertNotNull(revisarEntrega("", "").zona)
    }

    @Test fun notasRespetanLimiteYRechazanControlesSinSilenciarErrores() {
        assertTrue(revisarEntrega("Centro", "a".repeat(300)).esValido)
        assertEquals(ReglasEntrega.ERROR_NOTAS_LONGITUD, revisarEntrega("Centro", "a".repeat(301)).notas)
        assertEquals(ReglasEntrega.ERROR_NOTAS_CONTROLES, revisarEntrega("Centro", "Nota\u0000").notas)
        assertFalse(revisarEntrega("Otra", "Nota\u202E").esValido)
    }
}
