package remoto

import java.text.Normalizer
import java.util.Locale
import java.util.UUID

/** Filtros de presentación: sólo operan sobre los registros que RLS ya autorizó. */
object FiltrosPortalDonna {
    private fun normalizar(texto: String) = Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)

    fun clientes(lista: List<ClientePortal>, texto: String, ascendente: Boolean): List<ClientePortal> {
        val q = normalizar(texto)
        val filtrados = lista.filter { c ->
            q.isEmpty() || listOf(c.nombre,c.telefono,c.correo,c.direccion,c.preferencias).any { normalizar(it).contains(q) }
        }
        return if(ascendente) filtrados.sortedBy { normalizar(it.nombre) }
        else filtrados.sortedByDescending { normalizar(it.nombre) }
    }

    fun pedidos(lista: List<PedidoPortal>, clientes: Map<UUID,String>, texto: String, estado: String?,
                zona: String?, ascendente: Boolean): List<PedidoPortal> {
        val q=normalizar(texto).removePrefix("#")
        val filtrados=lista.filter { p ->
            (estado==null || p.estado==estado) && (zona==null || p.zona==zona) &&
                (q.isEmpty() || listOf(p.numero.toString(),clientes[p.cliente].orEmpty(),p.direccion,p.notas)
                    .any { normalizar(it).contains(q) })
        }
        return if(ascendente) filtrados.sortedBy { it.numero } else filtrados.sortedByDescending { it.numero }
    }

    fun eventos(lista: List<EventoPortal>, tipo: String?, recientesPrimero: Boolean): List<EventoPortal> {
        val filtrados=lista.filter { tipo==null || it.tipo==tipo }
        return if(recientesPrimero) filtrados.sortedByDescending { it.fecha } else filtrados.sortedBy { it.fecha }
    }
}
