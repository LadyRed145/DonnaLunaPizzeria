package com.donnaluna.pizzeriaapp.ui.componentes

import modelo.EstadoPedido
import org.junit.Assert.*
import org.junit.Test

/** Pruebas de estados de avance y confirmación visual del panel. */
class ProgresoPanelTest {
    @Test fun progresoCorrespondeATodasLasEtapasYAlCasoSinPedido() {
        assertEquals(0, etapasPedidoDonna(null))
        assertEquals(1, etapasPedidoDonna(EstadoPedido.EN_PREPARACION))
        assertEquals(2, etapasPedidoDonna(EstadoPedido.LISTO))
        assertEquals(3, etapasPedidoDonna(EstadoPedido.EN_CAMINO))
        assertEquals(4, etapasPedidoDonna(EstadoPedido.ENTREGADO))
        assertEquals(0, etapasPedidoDonna(EstadoPedido.RECHAZADO))
    }

    @Test fun panelSoloReproduceConfirmacionDeSuPropiaConsultaPendiente() {
        assertFalse(confirmacionPanelDonna(true, -1L, 1L))
        assertFalse(confirmacionPanelDonna(true, 2L, 3L))
        assertFalse(confirmacionPanelDonna(false, 3L, 3L))
        assertTrue(confirmacionPanelDonna(true, 3L, 3L))
    }
}
