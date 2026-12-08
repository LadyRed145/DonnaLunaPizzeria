package servicios

import repositorios.ClienteRepository

import modelo.Cliente

/** Prevención efectiva de duplicados usando el contrato equals/hashCode. */
class RegistroClientesService : ClienteRepository {
    private val clientes = linkedSetOf<Cliente>()
    private var ultimo: Cliente? = null

    override fun registrar(cliente: Cliente): Boolean {
        val agregado = clientes.add(cliente)
        if (agregado) ultimo = cliente
        return agregado
    }
    override fun cantidadRegistrada(): Int = clientes.size
    override fun ultimoClienteRegistrado(): Cliente? = ultimo
}
