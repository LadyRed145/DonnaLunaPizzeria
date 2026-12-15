package utils

// No admitir controles invisibles ni caracteres de formato en entradas de una línea.
internal fun textoSinControles(texto: String, multilinea: Boolean = false): Boolean =
    texto.none { c ->
        (c.isISOControl() || Character.getType(c) == Character.FORMAT.toInt() ||
            c == '\u2028' || c == '\u2029') && !(multilinea && c == '\n')
    }

/** Errores independientes por campo, utilizados tanto por Compose como por el ViewModel. */
data class ErroresCliente(
    val nombre: String? = null,
    val direccion: String? = null,
    val telefono: String? = null,
    val correo: String? = null
) {
    val esValido: Boolean get() = primerError() == null
    fun primerError(): String? = nombre ?: direccion ?: telefono ?: correo
}

/**
 * Punto único de validación del formulario de Cliente.
 * Teléfono y correo son opcionales; cuando se informan deben ser válidos.
 * Los mensajes se usan sin duplicarse en UI, navegación y confirmación.
 */
fun revisarDatosCliente(
    nombre: String,
    direccion: String,
    telefono: String,
    correo: String
): ErroresCliente {
    val nombreLimpio = nombre.trim()
    val direccionLimpia = direccion.trim()
    val telefonoLimpio = telefono.trim()
    val correoLimpio = correo.trim()

    val nombreCorrecto = textoSinControles(nombre) && nombreLimpio.length in 2..80 &&
        nombreLimpio.count(Char::isLetter) >= 2 &&
        nombreLimpio.all { it.isLetter() || it == ' ' || it == '-' || it == '\'' || it == '’' }
    val direccionCorrecta = textoSinControles(direccion) && direccionLimpia.length in 4..160 &&
        direccionLimpia.any(Char::isLetter) && '@' !in direccionLimpia

    return ErroresCliente(
        nombre = if (nombreCorrecto) null else "Ingresa un nombre válido (2 a 80 caracteres, letras, espacios, guiones y apóstrofes).",
        direccion = if (direccionCorrecta) null else "Ingresa una dirección física válida (4 a 160 caracteres, sin caracteres de control).",
        telefono = if (textoSinControles(telefono) && (telefonoLimpio.isBlank() || esTelefonoValido(telefonoLimpio))) null
            else "Teléfono inválido. Usa 9 o 10 dígitos nacionales, o +56 seguido del número.",
        correo = if (textoSinControles(correo) && (correoLimpio.isBlank() || esCorreoValido(correoLimpio))) null
            else Constantes.MENSAJE_CORREO_INVALIDO
    )
}
