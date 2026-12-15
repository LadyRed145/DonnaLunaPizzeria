# ☾ Donna Luna Pizzería 2.0 — Semana 8

**Desarrollo de Aplicaciones Móviles I (PMY2201) · Aplicando Android UI**

Proyecto Android Studio desarrollado en Kotlin y Jetpack Compose. En esta entrega se conserva la arquitectura **MVVM, SOLID y KISS** de Semana 7 y se incorpora persistencia Room/SQLite, componentes nativos de Android, validaciones de negocio y la interfaz Enchanted Edition de Donna Luna 2.0, con temas claro y oscuro.

## 📱 Interfaz

| Pantalla | Función |
|---|---|
| 🌙 Inicio | Portada, carrusel de seis especialidades, pausa y acceso al nuevo pedido. |
| 👤 Cliente | Formulario con validación por campo, avance de datos y resumen dinámico. |
| 🍕 Menú | 23 productos en seis categorías, imágenes locales, cantidades y stock compartido. |
| 🛵 Entrega | Zona, notas, promociones semanales, totales y confirmación protegida. |
| 📊 Panel | Detalle del pedido, seguimiento, jornada e inventario. |
| 📋 Pedidos | Activity nativa para consultar pedidos y marcar su preparación como lista. |
| 🛵 Reparto | Activity nativa para gestionar entregas, avisos y estado Wi-Fi. |
| 🔗 Seguimiento | Activity de lectura local por UUID, sin datos de contacto ni cambios del pedido. |

Los pedidos confirmados se guardan en **Room/SQLite** antes de publicar su estado observable. Los ViewModels conservan el borrador durante cambios de configuración; no se garantiza su recuperación tras cerrar completamente el proceso. El menú superior permite acceder a las pantallas y las Activities operativas, con navegación validada. La portada, las tarjetas, las paletas y los modificadores visuales emplean Compose Material 3, no CSS.

## 🧩 Arquitectura Gradle y MVVM

```text
PizzeriaApp/
├── app/             → Activities, Service, Provider, Receiver, tema y pruebas instrumentadas
├── datos/           → Model: modelo/, repositorios/, servicios/, anotaciones/, persistencia/
├── utilidades/      → validaciones, constantes y cálculos reutilizables
├── ui/              → View y ViewModel
│   ├── pantallas/   → Inicio, Cliente, Menú, Entrega, Panel y gestión operativa
│   ├── componentes/→ elementos de UI reutilizables e imágenes
│   ├── animaciones/→ transiciones y microanimaciones
│   ├── estado/     → datos de presentación
│   ├── navegacion/ → PantallaPrincipal, menú y FlujoPizzeria
│   └── viewmodel/  → Main, Registro, Consulta, GestionOperativa y fábrica
├── scripts/         → validar_semana7.py (nombre histórico; valida Semana 8)
├── evidencias/      → capturas y reportes de Semana 8
└── gradle/          → wrapper y catálogo de versiones
```

**Dependencias:** `app → ui → datos → utilidades`, además de `app → datos` y `ui → utilidades`. Los paquetes de UI se encuentran bajo `ui/src/main/java/com/donnaluna/pizzeriaapp/ui/`.

| Capa / componente | Responsabilidad |
|---|---|
| Model | `Cliente`, `Producto`, `Pedido`, `PromocionPedido`, catálogo, inventario y reglas comerciales. |
| Repositorios | `ClienteRepository`, `ProductoRepository`, `PedidoRepository`; implementaciones locales `RegistroClientesService`, `InventarioService`, `JornadaService`. |
| Persistencia | `JornadaOperativa`, `JornadaRoom`, `AlmacenSesionRoom`, `SesionDao` y `CodificadorJornada`; operaciones serializadas, control de revisiones y recuperación de datos. |
| MainViewModel | Navegación, resumen observable y estados del Panel. |
| RegistroViewModel | Formularios, validaciones delegadas, fecha comercial y confirmación/avance de pedidos. |
| ConsultaViewModel | Catálogo, categorías, selección y disponibilidad de ingredientes. |
| GestionOperativaViewModel | Estado observable y transiciones de pedidos en las Activities operativas. |
| View | Composables, eventos y animaciones; sin instanciar repositorios. |
| Fábrica y flujo | `PizzeriaViewModelFactory` inyecta la sesión común; `FlujoPizzeria` coordina los eventos entre ViewModels. |

Flujo: **View → evento → ViewModel → Model/repositorio → persistencia confirmada → estado observable → View**. La sesión de producción se comparte entre Activities y se recupera del almacenamiento privado al iniciar el proceso.

### SOLID y KISS

| Principio | Aplicación concreta |
|---|---|
| SRP | Entidades, inventario, persistencia, integración Android y presentación con responsabilidades diferenciadas. |
| OCP | Interfaces de repositorios y componentes de UI reutilizables. |
| LSP | Pruebas de contratos de las implementaciones locales; no certifican implementaciones futuras. |
| ISP | Contratos específicos de clientes, productos y pedidos. |
| DIP | Inyección de operaciones y repositorios mediante la fábrica. |
| KISS | Reglas comunes de cantidades, disponibilidad y precios, sin duplicar lógica comercial en las vistas. |

### Componentes nativos de Android

| Componente | Implementación |
|---|---|
| Activity | `MainActivity`, `PedidosActivity`, `RepartoActivity`, `SeguimientoActivity`; carga común mediante `JornadaActivity`. |
| Service | `ServicioAvisosPedido`: trabajo breve en ejecutor serial y notificaciones locales para En camino/Entregado. Requiere permiso cuando corresponde; no es un servicio permanente ni una cola remota. Android puede restringir su inicio desde segundo plano. |
| Content Provider | `PedidosProvider`: lectura por aplicaciones autorizadas con permiso de firma, limitado a ID y estado; rechaza SQL externo, columnas privadas y escritura. |
| Broadcast Receiver | `MonitorWifi` y `ReceptorWifi`: registro dinámico durante RepartoActivity y filtro para cambios del Wi-Fi; no equivale a conectividad a Internet ni sincroniza pedidos con un servidor. |
| Intents | Navegación explícita, `ACTION_SEND` mediante selector y `ACTION_VIEW` mediante `donnaluna://seguimiento/pedido/UUID`, de lectura en la misma instalación. |

Stack: Gradle 9.9.0, AGP 9.5.3, plugin Kotlin Compose 2.2.10, Compose BOM 2026.02.01, Lifecycle 2.11.1, coroutines 1.10.2, Room 2.8.5 y KSP 2.3.6. `minSdk = 24`, `compileSdk = 37`, `targetSdk = 37`; desugaring 2.1.5. El daemon solicita JDK 25. La validación funcional registrada corresponde al emulador `sdk_gphone64_x86_64`, API 37; no certifica todos los dispositivos compatibles.

## 🍕 Comportamiento de negocio

- 23 productos: cinco pizzas, dos cafés, cuatro gaseosas, cuatro batidos, cuatro jugos y cuatro Donnas. Precios en pesos chilenos con IVA del 19 % incluido.
- Descuento por volumen del 10 % a partir de cuatro pizzas. Las bebidas y Donnas no activan ese beneficio.
- Promociones automáticas: **lunes a miércoles 15 %**, **viernes a domingo 18 %**, jueves sin promoción semanal. Fecha comercial `America/Santiago`; Margarita, Pepperoni y Cuatro Quesos son elegibles. Se vuelve a comprobar la fecha al confirmar.
- Nombre y dirección obligatorios, teléfono y correo opcionales con validación, zonas Centro/Norte/Costa y notas de hasta 300 caracteres.
- Selección total entre 1 y 100 unidades. Inventario inicial de 20 porciones por ingrediente, validación preventiva de ingredientes compartidos y comprobación definitiva antes del descuento. Los faltantes no descuentan stock.
- Confirmación protegida mediante UUID de intento, bloqueo de guardado y revisión transaccional. Los reintentos con el mismo identificador no duplican pedidos; un nuevo intento legítimo puede tener los mismos productos.
- Estados En preparación → Listo → En camino → Entregado, además de Rechazado. Asignación de repartidores, jornada, inventario y detalle económico.

## ▶️ Ejecutar y verificar

1. Abre en Android Studio la carpeta `Semana 8/PizzeriaApp/` que contiene `settings.gradle.kts`.
2. Sincroniza Gradle con el JDK y SDK configurados (SDK API 37). `local.properties` se genera localmente; no se distribuye.
3. Inicia un AVD o dispositivo compatible y ejecuta `app`.
4. Desde Inicio, registra un cliente, agrega productos de distintas categorías y confirma en Entrega.
5. Comprueba Panel, Jornada y Stock; desde el menú superior, abre Pedidos y Reparto, avanza el estado, autoriza los avisos cuando corresponda y verifica ambos temas del sistema.

## 🧪 Pruebas automatizadas incluidas

| Suite / configuración | Resultado del cierre funcional |
|---|---:|
| Unitarias — datos | 43/43 |
| Unitarias — utilidades | 17/17 |
| Unitarias — ui | 38/38 |
| Instrumentadas — API 37, claro | 49/49 |
| Instrumentadas — API 37, oscuro | 49/49 |
| Adaptabilidad — compacto, claro (360 × 640 dp nominales) | 2/2 |
| Adaptabilidad — tablet simulada, oscuro (800 × 1280 dp nominales) | 2/2 |
| Evento real de Wi-Fi | 1/1 |
| **Total de resultados de la matriz** | **201/201** |

98 pruebas unitarias y 49 casos instrumentados distintos en la matriz principal (98 ejecuciones); se añaden cuatro ejecuciones de adaptabilidad y una auditoría Wi-Fi. Cero fallos, errores u omisiones unitarias. Tras corregir el desplazamiento de una prueba, se repitieron tres casos del Panel en cada tema (6 recontroles aprobados adicionales). Se conserva el registro del primer fallo de pantalla compacta por trazabilidad; la repetición final pasó.

Validación funcional registrada: 220 tareas Gradle, 34,983 s; Lint: **0 errores y 13 advertencias** (5 `UseKtx`, 4 `NewerVersionAvailable`, 3 `GradleDependency` y 1 `AndroidGradlePluginVersion`). No se actualizaron dependencias durante el cierre.

La auditoría posterior de fuentes ordena imports y comentarios y centraliza dos fragmentos de lógica equivalentes. Los resultados anteriores y su APK corresponden al cierre funcional previo a ese pulido; no se presentan como una nueva ejecución Android. Se comprobó sintaxis Kotlin y equivalencia del cálculo de inventario mediante pruebas JVM aisladas, sin certificar Room ni Compose desde ese entorno. La validación posterior al pulido se ejecutó correctamente: 98/98 unitarias (43 datos, 17 utilidades, 38 UI), compilación en 25 s y Lint con 0 errores y 13 advertencias en app; los demás módulos no registraron advertencias. No se repitió la instrumentación Android. Los XML, SARIF y el registro de esta ejecución se incluyen por separado en `reportes/03_auditoria_codigo/`.

Desde la raíz del proyecto (terminal Fish):

```fish
bash ./gradlew :datos:testDebugUnitTest :utilidades:testDebugUnitTest :ui:testDebugUnitTest :app:assembleDebug lintDebug --console=plain
```

Con un AVD encendido y ADB disponible, ejecutar la matriz principal de ambos temas:

```fish
python3 scripts/validar_semana7.py --dispositivo emulator-5554
```

El nombre del script es histórico. `--rapido` ejecuta solo unitarias de forma incremental. `--reanudar` reutiliza reportes unitarios y Lint existentes; usarlo únicamente si corresponden al código vigente. El modo completo genera reportes en `evidencias/semana8/reportes/`. Las pruebas adicionales de adaptabilidad y Wi-Fi del cierre tienen registros independientes; el comando anterior ejecuta la matriz principal de 196 resultados.

## 📸 Evidencias — Semana 8

Se seleccionaron 28 capturas originales de recorridos automatizados en Android, organizadas por perfil, tema y orden del flujo. No se retocaron los píxeles de las imágenes. Los informes conservan su contenido original, separados por ejecución y propósito.

| Orden | Evidencia | Descripción |
|---|---|---|
| 01 | [Móvil claro](Semana%208/PizzeriaApp/evidencias/semana8/capturas/01_movil_claro/) · [Móvil oscuro](Semana%208/PizzeriaApp/evidencias/semana8/capturas/02_movil_oscuro/) | Inicio, Cliente, Entrega, confirmación, Jornada, Pedidos y Reparto; Menú en claro. |
| 02 | [Compacto claro](Semana%208/PizzeriaApp/evidencias/semana8/capturas/03_compacto_claro/) · [Tablet simulada oscura](Semana%208/PizzeriaApp/evidencias/semana8/capturas/04_tablet_simulada_oscuro/) | Adaptabilidad; incluye Menú en ambos perfiles. |
| 03 | [Evento Wi-Fi](Semana%208/PizzeriaApp/evidencias/semana8/capturas/05_evento_wifi/10_evento_wifi_real.png) · [Prueba real](Semana%208/PizzeriaApp/evidencias/semana8/reportes/02_cierre_adaptabilidad/wifi-real.txt) | Evento del sistema en la Activity de reparto. |
| 04 | [Regresión funcional original](Semana%208/PizzeriaApp/evidencias/semana8/reportes/01_regresion_funcional/resultado.json) · [Cierre y adaptabilidad](Semana%208/PizzeriaApp/evidencias/semana8/reportes/02_cierre_adaptabilidad/cierre.json) | 201 resultados aprobados, 6 recontroles; se conserva el fallo inicial y su repetición aprobada. |
| 05 | [Auditoría posterior del código](Semana%208/PizzeriaApp/evidencias/semana8/reportes/03_auditoria_codigo/) | 98 unitarias, XML, compilación y SARIF de Lint posteriores al pulido. |
| 06 | [Auditorías de componentes](Semana%208/PizzeriaApp/evidencias/semana8/reportes/04_componentes/) | Persistencia tras reinicio, permisos concedido/denegado y aislamiento IPC del Content Provider. |
| 07 | [Rendimiento del carrusel](Semana%208/PizzeriaApp/evidencias/semana8/reportes/05_rendimiento_carrusel/resultado.json) | Medición exploratoria original, con datos brutos antes y después. |

[Créditos de las 18 fotografías de especialidades](Semana%208/PizzeriaApp/ui/src/main/assets/creditos_fotografias_donna.json): autor, fuente, licencia, cambios y SHA-256. Las fotografías son referenciales.

**Selección de evidencias:** el `cierre.json` original enumera 31 nombres de captura históricos. En la selección se excluyen `normal_claro_09_servicio_notificacion.png` y `normal_oscuro_09_servicio_notificacion.png` porque no muestran un aviso legible. `normal_oscuro_03_menu.png` se conserva como `02_movil_oscuro/02_cliente_completo.png`, ya que muestra el formulario completo, en lugar de la captura redundante `normal_oscuro_02_cliente.png` con teclado. El Menú oscuro se muestra en tablet simulada; no hay captura válida de Menú oscuro en móvil. La evidencia de notificaciones es funcional y se encuentra en los registros de permisos y la regresión. Los prefijos de perfil originales se reflejan en los nombres de las carpetas. Los informes históricos de etapas intermedias y la copia redundante de la regresión final no se incluyen en la selección de entrega. Los seis SARIF sin incidencias de datos, utilidades y UI (tres módulos en cada una de las dos etapas) son idénticos byte a byte; se conserva una sola copia en `03_auditoria_codigo/lint-sin-incidencias.sarif`. El JSON de la regresión y el registro de la auditoría identifican el resultado por módulo. Los dos SARIF de app se conservan por separado. Los resultados de distintas etapas no se suman como si fueran una sola ejecución.

## ⚡ Rendimiento y optimizaciones

Carga de imágenes fuera del hilo principal, caché acotada, precarga de las seis especialidades, estados derivados y listas con claves estables. El carrusel conserva 3,5 s de espera inicial, 4,5 s posteriores y desplazamiento de 320 ms; la confirmación incorpora destellos finitos. Se preservan paletas, gradientes y animaciones de Compose.

Comparación exploratoria del bloque 09-C6: mismo emulador, modo oscuro, APK debug y ventana de 30 segundos en Inicio por versión. Resultados registrados durante el desarrollo, anteriores al cierre definitivo:

| Métrica | Antes | Después | Diferencia |
|---|---:|---:|---:|
| Arranque (ms) | 952 | 936 | −1,68 % |
| Fotogramas | 1651 | 1731 | +4,85 % |
| Janky frames | 96 | 34 | −64,58 % |
| Jank (%) | 5,81 | 1,96 | −3,85 pp |
| P50 (ms) | 25 | 22 | −12,00 % |
| P90 (ms) | 40 | 27 | −32,50 % |
| P95 (ms) | 48 | 31 | −35,42 % |
| P99 (ms) | 81 | 53 | −34,57 % |

La proporción de jank disminuyó aproximadamente un 66,27 % en esa comparación. Una muestra por versión no demuestra significancia estadística. No se repitió la medición final (`--sin-perfil`), por lo que no se atribuye el resultado al APK definitivo ni a todos los dispositivos. El informe original del cierre consigna esta limitación.

SHA-256 del APK del cierre funcional: `cc20e9e48c7fc35671521e6cf3130dcac207c37c080ff28d6f3eec5fce8b50ba`.

## ✅ Trazabilidad de la evaluación

| Criterio | Implementación / evidencia |
|---|---|
| Componentes Android | Activities, Service, Provider y Receiver; contratos y pruebas instrumentadas. |
| UI y Material 3 | Compose, Inicio, formularios, gestión de pedidos, dos temas y capturas. |
| Intents | Navegación explícita, compartir y seguimiento local; pruebas de enlaces. |
| Validación e integración | Regresión principal, persistencia, inventario, protección de UUID y pruebas adaptativas. |
| Documentación y entrega | README, fuentes, créditos y registros originales de Semana 8. |

La entrega se distribuye sin cachés, compilaciones generadas ni configuración local del SDK. Alcance académico local: no servidor remoto, push, enlaces web verificados ni sincronización de pedidos. Se utilizaron animaciones nativas de Compose sin introducir Lottie; la adaptación se probó en tamaños simulados, no en hardware plegable real. No se certifica accesibilidad exhaustiva ni rendimiento en dispositivos no probados.
