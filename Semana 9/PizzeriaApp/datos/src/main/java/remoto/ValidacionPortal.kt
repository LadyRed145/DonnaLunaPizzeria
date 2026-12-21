package remoto

import utils.revisarDatosCliente
import utils.revisarDireccion
import utils.revisarEntrega
import utils.esCantidadTotalValida
import utils.textoSinControles

/** Contrato de entrada del portal: reutiliza las reglas del dominio local. */
object ValidacionPortal {
    private val formatoTelefono = Regex("^\\+?[0-9 ()-]+$")

    /** El teléfono formateado se valida por sus dígitos, sin aceptar separadores solos. */
    fun erroresCliente(c: BorradorCliente): utils.ErroresCliente {
        val original = c.telefono.trim()
        val compacto = original.filter { it.isDigit() || it == '+' }
        val valido = textoSinControles(c.telefono) && (original.isEmpty() ||
            (original.length <= 25 && formatoTelefono.matches(original) && compacto.isNotEmpty()))
        val errores = revisarDatosCliente(c.nombre, c.direccion, compacto, c.correo)
        return if (valido) errores else errores.copy(telefono = "Ingresa un teléfono válido.")
    }

    fun errorPreferencias(c: BorradorCliente): String? = when {
        c.preferencias.length > 300 -> "Las preferencias admiten hasta 300 caracteres."
        !textoSinControles(c.preferencias) -> "Las preferencias contienen caracteres no permitidos."
        else -> null
    }

    fun cliente(c: BorradorCliente): Boolean =
        erroresCliente(c).esValido && errorPreferencias(c) == null

    fun errorDireccionPedido(direccion: String): String? =
        revisarDireccion(direccion)

    fun pedido(p: BorradorPedido): Boolean =
        errorDireccionPedido(p.direccion) == null && revisarEntrega(p.zona, p.notas).esValido &&
            esCantidadTotalValida(p.lineas.values) &&
            FechasPortalDonna.tiemposValidos(p.preparacion, p.entrega)

    fun estados(rol: RolDonna, actual: String): List<String> = when {
        rol.personal && actual == "EN_PREPARACION" -> listOf("LISTO", "RECHAZADO")
        rol.personal && actual == "LISTO" -> listOf("EN_CAMINO")
        rol == RolDonna.REPARTIDOR && actual == "LISTO" -> listOf("EN_CAMINO")
        (rol.personal || rol == RolDonna.REPARTIDOR) && actual == "EN_CAMINO" -> listOf("ENTREGADO")
        else -> emptyList()
    }
}
