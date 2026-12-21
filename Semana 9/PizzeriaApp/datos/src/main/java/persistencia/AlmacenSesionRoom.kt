package persistencia

/** Puerto de almacenamiento de la jornada; el códec del dominio se conecta por separado. */
class AlmacenSesionRoom(private val dao: SesionDao) {
    suspend fun cargar(): SesionPersistida? = dao.cargar()

    /**
     * Inserta la primera revisión o reemplaza atómicamente la revisión esperada.
     * Devuelve false si otro escritor ya avanzó; no elimina ni reinicia datos.
     */
    suspend fun guardar(esperada: Long?, formato: Int, contenido: String): Boolean {
        require(formato > 0) { "Versión de formato inválida" }
        require(contenido.isNotBlank()) { "La jornada no puede estar vacía" }
        require(esperada == null || esperada in 1L until Long.MAX_VALUE) { "Revisión inválida" }
        return if (esperada == null) {
            dao.insertarInicial(SesionPersistida(revision = 1, versionFormato = formato,
                contenido = contenido)) != -1L
        } else {
            dao.actualizar(esperada, esperada + 1, formato, contenido) == 1
        }
    }
}
