# ☾ Donna Luna Pizzería — Semana 7

**Desarrollo de Aplicaciones Móviles I (PMY2201) · Utilizando patrones en Aplicaciones Móviles**

Proyecto Android Studio desarrollado en Kotlin y Jetpack Compose. En esta entrega se reestructura la aplicación de Semana 6 mediante **MVVM, SOLID y KISS**, conservando el flujo comercial, la identidad visual y los modos claro y oscuro. Se incorporan repositorios desacoplados, tres ViewModels especializados, promociones semanales automáticas y pruebas de integración y animaciones.

## 📱 Interfaz

| Pantalla | Función |
|---|---|
| 👤 Cliente (inicio) | Formulario validado, avance de campos y resumen dinámico de la sesión. |
| 🍕 Pizzas | Cinco especialidades, fotografías locales, selección y cantidades de 1 a 100. |
| 🛵 Entrega | Zona, notas, promociones semanales y confirmación. |
| 📊 Panel | Resumen, seguimiento del pedido, jornada e inventario. |

Los datos se mantienen **en memoria durante la sesión**, no en una base de datos persistente. El resumen comienza con 0 clientes y 0 pedidos; se consulta mediante corrutinas y se publica con `LiveData`, observado mediante `observeAsState()`. Los formularios y demás estados de presentación emplean estados observables de Compose. Los ViewModels se conservan durante cambios de configuración; no se garantiza persistencia tras cerrar el proceso.

## 🧩 Arquitectura Gradle y MVVM

```text
PizzeriaApp/
├── app/             → MainActivity, tema Material 3 y pruebas instrumentadas
├── datos/           → Model: modelo/, repositorios/, servicios/, anotaciones/
├── utilidades/      → validaciones, constantes y cálculos reutilizables
├── ui/              → View y ViewModel
│   ├── pantallas/   → Cliente, Pizzas, Entrega y Panel
│   ├── componentes/→ elementos de UI reutilizables
│   ├── animaciones/→ transiciones y microanimaciones
│   ├── estado/     → datos de presentación
│   ├── navegacion/ → PantallaPrincipal, menú y FlujoPizzeria
│   └── viewmodel/  → Main, Registro, Consulta y fábrica
├── scripts/         → validar_semana7.py
├── evidencias/      → evidencias y reportes finales de Semana 7
└── gradle/          → wrapper y catálogo de versiones
```

**Dependencias:** `app → ui → datos → utilidades`, además de `ui → utilidades`. Los paquetes de UI se encuentran bajo `ui/src/main/java/com/donnaluna/pizzeriaapp/ui/`.

| Capa / componente | Responsabilidad |
|---|---|
| Model | `Cliente`, `Producto`, `Pedido`, `PromocionPedido`, inventario y reglas comerciales. `SesionPizzeria` coordina las operaciones del modelo. |
| Repositorios | `ClienteRepository`, `ProductoRepository`, `PedidoRepository`; implementaciones locales `RegistroClientesService`, `InventarioService`, `JornadaService`. |
| MainViewModel | Navegación, resumen observable, estados de carga y datos del Panel. |
| RegistroViewModel | Estado de formularios, validación delegada, fecha comercial, eventos de confirmación y avance del pedido. |
| ConsultaViewModel | Catálogo, selección observable de productos, cantidades y validaciones delegadas. |
| View | Composables de presentación, eventos y animaciones; sin acceso directo a repositorios. |
| Fábrica y flujo | `PizzeriaViewModelFactory` inyecta una sesión común. `FlujoPizzeria` coordina eventos entre ViewModels sin poseer datos de negocio. |

Flujo: **View → evento → ViewModel → Model/repositorio → estado observable → View**. El antiguo `PizzeriaViewModel` monolítico se retiró; las cuatro pantallas mantienen su comportamiento.

### SOLID y KISS

| Principio | Aplicación concreta |
|---|---|
| SRP | Entidades, inventario, registro, jornada, estados y presentación tienen responsabilidades diferenciadas. |
| OCP | Interfaces de repositorios permiten incorporar otras implementaciones sin alterar las vistas. |
| LSP | Pruebas de contratos verifican el comportamiento esperado de las implementaciones locales; no certifican todas las implementaciones futuras. |
| ISP | Interfaces específicas para clientes, productos y pedidos. |
| DIP | Inyección de contratos y operaciones del modelo mediante la fábrica; la UI no instancia repositorios concretos. |
| KISS | Validaciones y cálculos comunes centralizados, coordinación explícita y componentes reutilizables; sin nuevos frameworks innecesarios. |

Stack: Gradle 9.9.0, AGP 9.5.3, plugin Kotlin Compose 2.2.10, Compose BOM 2026.02.01, Lifecycle 2.11.1, coroutines 1.10.2. `minSdk = 24`, `compileSdk = 37`, `targetSdk = 37`; desugaring 2.1.5. La configuración del daemon solicita JDK 25. La validación final registrada se realizó en Pixel Tablet API 36; El funcionamiento en celular API 37 fue comprobado manualmente; API 24 no fue validada.

## 🍕 Comportamiento de negocio

- Cinco pizzas con fotografías locales; precios con IVA chileno del 19 % incluido.
- Descuento por volumen del 10 % a partir de cuatro pizzas.
- Promociones automáticas: **lunes a miércoles 15 %**, **viernes a domingo 18 %**, jueves sin promoción semanal. Fecha comercial `America/Santiago`, sin fecha fija ni conexión externa.
- Margarita, Pepperoni y Cuatro Quesos participan en la promoción; se calcula después del descuento por volumen sobre el importe elegible. Se vuelve a comprobar la fecha al confirmar el pedido.
- Nombre y dirección obligatorios; teléfono y correo opcionales con validación cuando se ingresan. Cantidades y navegación validadas antes de confirmar.
- Inventario inicial de 20 porciones por ingrediente; comprobación del lote antes de descontar existencias. Rechazo sin descontar stock cuando faltan ingredientes.
- Asignación de repartidor, estados En preparación → Listo → En camino → Entregado, y estado Rechazado. Jornada, inventario y detalle económico.

## ▶️ Ejecutar y verificar

1. Abre en Android Studio la carpeta `Semana 7/PizzeriaApp/` que contiene `settings.gradle.kts`.
2. Sincroniza Gradle con el JDK y SDK configurados (SDK API 37 y dependencias disponibles). `local.properties` se genera localmente; no se distribuye.
3. Inicia un AVD o dispositivo compatible y ejecuta la configuración `app`.
4. Registra un cliente, selecciona al menos una pizza, visita Entrega y confirma el pedido.
5. En Panel comprueba el resumen, los importes, el avance hasta Entregado, Jornada y Stock. Verifica las promociones y ambos temas del sistema.

## 🧪 Pruebas automatizadas incluidas

| Suite / configuración | Resultado registrado |
|---|---:|
| Unitarias — datos | 26/26 |
| Unitarias — utilidades | 12/12 |
| Unitarias — ui | 27/27 |
| Instrumentadas — Pixel Tablet API 36, claro | 6/6 |
| Instrumentadas — Pixel Tablet API 36, oscuro | 6/6 |
| **Total de resultados** | **77/77** |

65 pruebas unitarias distintas y 6 casos instrumentados distintos ejecutados en dos temas (12 ejecuciones). **Cero fallos, errores u omisiones unitarias.** Los casos cubren validaciones, contratos de repositorios, inventario, calendario, ViewModels, navegación, integración de pedidos, resumen y animaciones. `RegresionTemasTest` recorre la aplicación real; `TransicionesDonnaTest` usa una escena debug que reutiliza la transición de producción y comprueba fotogramas intermedios, avance, regreso y cambios rápidos. Las dos ejecuciones auxiliares de captura no se suman al total.

Validación completa registrada: 218 tareas Gradle, 47,425 s; suma de tiempos reportados por las suites unitarias: 1,120 s. Lint: **0 errores y 7 advertencias**, todas relativas a versiones disponibles de dependencias o Gradle; no se actualizaron durante el cierre para conservar el entorno validado.

Desde `Semana 7/PizzeriaApp/` (terminal Fish):

```fish
bash ./gradlew :datos:testDebugUnitTest :utilidades:testDebugUnitTest :ui:testDebugUnitTest :app:assembleDebug lintDebug --console=plain
```

Con un AVD encendido y ADB disponible, ejecutar la matriz de pruebas en ambos temas:

```fish
python3 scripts/validar_semana7.py
```

El modo `--rapido` ejecuta las unitarias de forma incremental. El modo `--reanudar` reutiliza los XML y reportes Lint **solo si existen y corresponden al código vigente**. El modo completo genera reportes en `evidencias/semana7/reportes/`. Para la primera ejecución desde el ZIP limpio, usar el modo completo.

## 📸 Evidencias — Semana 7

[**Abrir índice de evidencias**](Semana%207/PizzeriaApp/evidencias/semana7/00_Indice.html). Las 18 capturas de funcionamiento (9 por tema) fueron generadas automáticamente sobre la Activity real mediante Compose Test y Android UiAutomation. Se presentan en orden del flujo. No se incluyen evidencias de Semana 6.

| Orden | Evidencia | Descripción |
|---|---|---|
| 01 | [Arquitectura MVVM (HTML)](Semana%207/PizzeriaApp/evidencias/semana7/01_Arquitectura/01_Estructura_MVVM.html) · [Árbol MVVM (PNG)](Semana%207/PizzeriaApp/evidencias/semana7/01_Arquitectura/02_Arbol_MVVM.png) | Estructura obtenida del código real; el PNG es una representación generada, no una captura de Android Studio. |
| 02 | [Flujo claro](Semana%207/PizzeriaApp/evidencias/semana7/02_Flujo_Claro/) | Cliente, catálogo, promociones, pedido, total, estado, jornada e inventario. |
| 03 | [Flujo oscuro](Semana%207/PizzeriaApp/evidencias/semana7/03_Flujo_Oscuro/) | El mismo recorrido en modo oscuro. |
| 04 | [Pruebas y Lint](Semana%207/PizzeriaApp/evidencias/semana7/04_Pruebas/01_Pruebas_y_Lint.html) | Resultados unitarios e instrumentados, registros y advertencias. |
| 05 | [Comparación A/B](Semana%207/PizzeriaApp/evidencias/semana7/05_Rendimiento/01_Comparacion_AB.html) | Métricas originales de rendimiento, mejoras y limitaciones. |

[Resultados originales de validación](Semana%207/PizzeriaApp/evidencias/semana7/reportes/20261207-220827-291210/resultado.json) · [Medición A/B original](Semana%207/PizzeriaApp/evidencias/semana7/reportes/ab-auto-20261207-224452-757827/resultado.json).

## ⚡ Rendimiento y optimizaciones

Se redujeron esperas artificiales, se aceleraron transiciones (Fade In/Out de 140 ms), se introdujeron estados derivados, precarga de fotografías, reutilización de validaciones y búsqueda de pedidos indexada por ID. Las pruebas usan sincronización de Compose y esperas condicionadas.

Comparación exploratoria: Pixel Tablet API 36, tema claro, APK debug del Bloque 6 y APK de Semana 7 con las promociones incorporadas. Mismo recorrido automatizado por ADB, una muestra por versión, reloj real y `dumpsys gfxinfo`. Los tiempos del recorrido incluyen sobrecarga de automatización.

| Métrica | Antes | Después | Diferencia |
|---|---:|---:|---:|
| Arranque (ms) | 1583 | 1488 | −6,0 % |
| Fotogramas | 4434 | 1464 | −67,0 % |
| Janky frames | 332 | 252 | −24,1 % |
| Jank (%) | 7,488 | 17,213 | +9,725 pp |
| P50 (ms) | 24 | 18 | −25,0 % |
| P90 (ms) | 32 | 48 | +50,0 % |
| P95 (ms) | 40 | 65 | +62,5 % |
| P99 (ms) | 81 | 150 | +85,2 % |
| Recorrido (s) | 159,842 | 153,773 | −3,8 % |

Se observó menor tiempo de arranque y P50, además de menos fotogramas totales y con jank en términos absolutos. Sin embargo, aumentaron la proporción de jank y los percentiles altos; por tanto, **no se afirma una mejora universal de fluidez**. Una sola muestra en emulador no demuestra significancia estadística ni aísla cada optimización. El APK medido coincide con el APK incluido en el respaldo de trabajo; las correcciones finales de documentación y KDoc no cambian la lógica, pero un nuevo binario puede tener otra huella.

SHA-256 del APK medido: `2e073a0c80d1c055e7f345ed38a74913d4a900a84be9d3533a48c7c5dcf536ff`.

## ✅ Trazabilidad de la evaluación

| Criterio | Implementación / evidencia |
|---|---|
| Organización MVVM | Módulos, paquetes y árbol de arquitectura (01). |
| Model y SRP | Entidades, servicios, contratos y pruebas de repositorios (01, 04). |
| ViewModels | Main, Registro y Consulta; estados, eventos e inyección (01, 04). |
| Vistas y KISS | Composables, cuatro pantallas, estados y capturas de los dos temas (02, 03). |
| SOLID y KISS | Interfaces específicas, separación de responsabilidades y validaciones comunes. |
| Integración | 65 pruebas unitarias y 12 ejecuciones instrumentadas aprobadas (04). |
| Documentación y entrega | README, índice ordenado, fuentes y reportes de la semana. |

La entrega se distribuye sin cachés, compilaciones generadas ni configuración local del SDK. Los reportes históricos de intentos intermedios se conservan en el respaldo de trabajo, no en la entrega. Las pruebas documentadas corresponden al último cierre funcional; el pulido final solo añade comentarios y documentación.
