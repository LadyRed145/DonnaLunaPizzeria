package repositorios

import modelo.Cliente

/** Contrato del registro de clientes, independiente de su almacenamiento. */
interface ClienteRepository {
    fun registrar(cliente: Cliente): Boolean
    fun cantidadRegistrada(): Int
    fun ultimoClienteRegistrado(): Cliente?
}
