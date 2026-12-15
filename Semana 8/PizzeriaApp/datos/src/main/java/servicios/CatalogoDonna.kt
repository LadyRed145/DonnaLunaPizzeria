package servicios

import modelo.CategoriaProducto
import modelo.Producto
import java.math.BigDecimal

/** Catálogo ampliado. Precios de demostración con IVA incluido; recetas en porciones. */
object CatalogoDonna {
    private fun crear(nombre: String, precio: Int, categoria: CategoriaProducto,
                      vararg receta: Pair<String, Int>): Producto =
        Producto(nombre, BigDecimal.valueOf(precio.toLong()), receta.toMap(), categoria)

    val cafes = listOf(
        crear("Espresso", 1800, CategoriaProducto.CAFE, "Café en grano" to 1),
        crear("Cappuccino", 2800, CategoriaProducto.CAFE, "Café en grano" to 1, "Leche" to 1)
    )
    val gaseosas = listOf(
        crear("Coca-Cola", 1500, CategoriaProducto.GASEOSA, "Coca-Cola unidad" to 1),
        crear("Coca-Cola Zero", 1500, CategoriaProducto.GASEOSA, "Coca-Cola Zero unidad" to 1),
        crear("Fanta", 1500, CategoriaProducto.GASEOSA, "Fanta unidad" to 1),
        crear("Sprite", 1500, CategoriaProducto.GASEOSA, "Sprite unidad" to 1)
    )
    val batidos = listOf(
        crear("Batido de frutilla", 3500, CategoriaProducto.BATIDO, "Leche" to 1, "Helado de vainilla" to 1, "Frutilla" to 1),
        crear("Batido de chocolate", 3500, CategoriaProducto.BATIDO, "Leche" to 1, "Helado de vainilla" to 1, "Chocolate" to 1),
        crear("Batido de vainilla", 3200, CategoriaProducto.BATIDO, "Leche" to 1, "Helado de vainilla" to 1),
        crear("Batido de plátano", 3500, CategoriaProducto.BATIDO, "Leche" to 1, "Helado de vainilla" to 1, "Plátano" to 1)
    )
    val jugos = listOf(
        crear("Jugo de naranja", 2500, CategoriaProducto.JUGO, "Naranja" to 1),
        crear("Jugo de piña", 2500, CategoriaProducto.JUGO, "Piña" to 1),
        crear("Jugo de mango", 2800, CategoriaProducto.JUGO, "Mango" to 1),
        crear("Jugo de frutilla", 2800, CategoriaProducto.JUGO, "Frutilla" to 1)
    )
    val donnas = listOf(
        crear("Donna de chocolate", 1800, CategoriaProducto.DONNA, "Donna base" to 1, "Chocolate" to 1),
        crear("Donna de vainilla glaseada", 1700, CategoriaProducto.DONNA, "Donna base" to 1, "Glaseado de vainilla" to 1),
        crear("Donna de frambuesa", 1900, CategoriaProducto.DONNA, "Donna base" to 1, "Frambuesa" to 1),
        crear("Donna de manjar", 1900, CategoriaProducto.DONNA, "Donna base" to 1, "Manjar" to 1)
    )
    val menu: List<Producto> = CatalogoPizzas.menu + cafes + gaseosas + batidos + jugos + donnas

    init {
        require(menu.size == 23 && menu.distinct().size == menu.size)
        require(menu.all { it.precio.signum() > 0 && it.ingredientes.isNotEmpty() })
    }
}
