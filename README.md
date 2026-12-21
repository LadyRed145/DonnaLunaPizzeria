# ☾ Donna Luna Pizzería 2.0 — Semana 9 · EFT

**Desarrollo de Aplicaciones Móviles I (PMY2201) · Evaluación Final Transversal**

Aplicación Android nativa para digitalizar una pizzería: gestión de clientes y pedidos, coordinación de repartidores, seguimiento, historial y avisos automáticos. Desarrollada en Kotlin y Jetpack Compose Material 3, con arquitectura **MVVM, SOLID y KISS**, PostgreSQL/Supabase como fuente de verdad compartida y Room/SQLite para persistencia local e intenciones idempotentes. Conserva la identidad visual Enchanted Edition y los temas claro y oscuro.

## 📱 Interfaz

| Pantalla | Función |
|---|---|
| 🔐 Acceso | Supabase Auth, validación de credenciales, recuperación PKCE y accesos ficticios de evaluación. |
| 🌙 Inicio | Portal de personal, especialidades animadas y navegación. |
| 👤 Clientes | Alta, búsqueda, consulta, edición y archivo lógico. |
| 🍕 Pedidos | Categorías, variantes, stock, promociones, preparación y entrega estimadas, edición y filtros. |
| 📋 Detalle e historial | Receta, importe, estados y registro de cambios. |
| 🛵 Reparto | Asignación y transiciones autorizadas; seguimiento de entregas. |
| 👤 Portal cliente | Consulta exclusiva de pedidos propios, historial y avisos. |
| 🔔 Avisos | Cambio de estado, recordatorios de entrega y promociones; notificación nativa en segundo plano. |

El portal autenticado es la entrada principal. La jornada local de semanas anteriores se conserva como regresión interna, no como vía de acceso alternativa. El formulario remoto permite registrar cliente, zona, dirección, preferencias, categoría, producto, tamaño, cantidad y estimaciones independientes. El precio, las recetas, el inventario y las promociones los resuelve el servidor.

El APK académico debug incluye tres accesos ficticios exclusivos de evaluación. El repositorio público no contiene el archivo de contraseñas demo ni el APK; el ZIP académico entregado al evaluador sí contiene la versión íntegra comprobada. El botón no constituye un bypass: cada acceso utiliza Supabase Auth y las reglas RLS del rol. No reutilizar estas cuentas en producción; revocarlas después de la evaluación.

## 🧩 Arquitectura Gradle y MVVM

```text
PizzeriaApp/
├── app/             → Activities, Service, Provider, Receiver y JobScheduler
├── datos/           → entidades, repositorios, reglas, Room y acceso remoto
├── utilidades/      → validaciones, constantes y cálculos reutilizables
├── ui/              → composables, pantallas, animaciones, estado y ViewModels
├── supabase/
│   ├── migrations/ → seis migraciones SQL versionadas
│   └── verificaciones/ → pruebas SQL y resultados transaccionales
├── scripts/         → validación, evidencias, aprovisionamiento y demo
├── evidencias/semana9/ → índice visual y reportes vigentes
├── gradle/          → wrapper y catálogo de versiones
└── README.md
```

Dependencias: `app → ui → datos → utilidades`, con dependencias directas adicionales de app a datos y de UI a utilidades. **View → ViewModel → modelo/repositorio → operación remota o persistencia → estado observable → View.**

| Capa / componente | Responsabilidad |
|---|---|
| Presentación | Jetpack Compose Material 3, componentes y estados observables; formularios y eventos separados de la persistencia. |
| ViewModel | PortalDonnaViewModel, MainViewModel, RegistroViewModel, ConsultaViewModel y GestionOperativaViewModel coordinan navegación, validaciones y estados. |
| Modelo | Entidades, catálogo, reglas comerciales, validadores reutilizables y modelos del portal. |
| Repositorios | Rutas HTTPS explícitas, operaciones RPC, bitácora de reintentos y repositorios locales. |
| Persistencia | Room guarda la jornada local y las intenciones con UUID; Supabase conserva clientes, pedidos, historial, avisos e inventario compartido. |
| Seguridad | Supabase Auth, Android Keystore, JWT, PKCE S256, roles y políticas RLS en las 13 tablas públicas; ninguna clave administrativa en el APK. |
| Seguimiento | WebSocket Supabase Realtime con confirmación de suscripción, invalidación de consultas y respaldo REST; pausa fuera de vista y conciliación acotada. |

### SOLID y KISS

| Principio | Aplicación concreta |
|---|---|
| SRP | Presentación, autenticación, repositorios, persistencia y tareas Android separadas. |
| OCP | Interfaces de repositorios y componentes UI reutilizables. |
| LSP | Pruebas de contratos de implementaciones; no certifican implementaciones futuras. |
| ISP | Contratos específicos de clientes, catálogo y pedidos. |
| DIP | Fábricas e inyección de dependencias entre capas. |
| KISS | Validadores y reglas compartidas, sin duplicar privilegios ni totales sensibles en las vistas. |

### Componentes nativos de Android

| Componente Android | Implementación |
|---|---|
| Activity e Intents | AccesoDonnaActivity, navegación local protegida, Activities operativas internas, compartir y seguimiento local. |
| Service | ServicioAvisosPedido, publicación local breve y control del permiso de notificaciones. |
| Content Provider | PedidosProvider, solo lectura de identificador y estado, permiso de firma; rechaza cambios y consultas externas no permitidas. |
| Broadcast Receiver | MonitorWifi y ReceptorWifi, registro y liberación según ciclo de vida; detecta cambio real de Wi-Fi. |
| JobScheduler | AvisosPortalJob, consulta con red y deduplicación por UUID; sujeto a las restricciones de Android. |

Stack: Gradle 9.9.0, AGP 9.5.3, Kotlin Compose 2.2.10, Compose BOM 2026.02.01, Lifecycle 2.11.1, coroutines 1.10.2, Room 2.8.5, KSP 2.3.6, OkHttp 5.3.0. JDK 25, minSdk 24 y compileSdk/targetSdk 37. La validación se ejecutó en AVD API 37; no certifica todos los dispositivos físicos.

## 🍕 Comportamiento de negocio

- 23 productos comerciales y 38 variantes activas; cinco pizzas con cuatro variantes cada una (ESTANDAR, INDIVIDUAL, MEDIANA y FAMILIAR), recetas asociadas e inventario compartido. Los tamaños adicionales se calculan desde ESTANDAR al 75 %, 100 % y 150 % respectivamente.
- Zonas Centro, Norte y Costa, nombre y dirección obligatorios, correo/teléfono opcionales validados y preferencias/notas de hasta 300 caracteres. Cantidad total de 1 a 100 unidades.
- Promociones semanales (lunes a miércoles 15 %, viernes a domingo 18 %; jueves sin promoción semanal, productos elegibles), descuentos y precios en CLP según reglas del servidor. Fecha comercial America/Santiago.
- Pedido con **Listo en (minutos)** y **Entrega en (minutos)**: valores iniciales 20 y 30, rango 1–1440 y entrega no anterior a preparación. El cron usa la fecha de entrega.
- Estados En preparación → Listo → En camino → Entregado; Rechazado cuando corresponde. Asignación a repartidores autorizados, historial auditable y archivado lógico. No se archiva un pedido en camino o listo.
- Clientes y pedidos admiten alta, consulta, actualización y archivado. Filtros por estado, zona, número, cliente o dirección; orden y búsqueda normalizada.
- RPC transaccional con nueve operaciones, clave UUID por usuario y revisión esperada. Repetir la misma solicitud devuelve el resultado original; otra carga con la misma clave se rechaza. El servidor controla stock, precios, historial y avisos.
- Supabase Cron genera avisos de entrega próxima (ventana de 30 minutos) y promoción vigente deduplicada. Frecuencia habitual: cinco minutos; durante la presentación autorizada, un minuto. La consulta Android periódica tiene intervalo mínimo de 15 minutos y consulta inicial; no es push FCM ni entrega instantánea garantizada.

## ▶️ Ejecutar y verificar

1. Abrir [`Semana 9/PizzeriaApp/`](Semana%209/PizzeriaApp/) en Android Studio, sincronizar Gradle y disponer del SDK API 37/JDK 25.
2. Ejecutar `app` en emulador o dispositivo. No se distribuye la configuración local de SDK.
3. Ingresar con una cuenta autorizada. En el APK académico debug se pueden elegir los tres perfiles ficticios desde el botón de accesos EFT.
4. Recorrer Clientes, Pedidos, Historial y Avisos; probar un inicio inválido, validaciones de tiempo, filtro de estado, cambio de rol y permiso de notificaciones.
5. Recuperación: solicitar un enlace legítimo, abrirlo en el mismo dispositivo, cambiar la contraseña y volver al inicio de sesión. El SMTP integrado gratuito tiene restricciones de destinatarios y frecuencia; no enviar solicitudes a los correos ficticios ni grabar enlaces, tokens o contraseñas personales.

Para una compilación nueva, ejecutar desde `Semana 9/PizzeriaApp/` (terminal Fish):

```fish
bash ./gradlew :datos:testDebugUnitTest :utilidades:testDebugUnitTest :ui:testDebugUnitTest :app:assembleDebug lintDebug --console=plain
python3 scripts/validar_semana9.py --dispositivo emulator-5554
```

El flujo real de demostración requiere el asset debug de las cuentas autorizadas, el APK de pruebas correspondiente y una sesión de Supabase válida. En la entrega académica puede ejecutarse con `scripts/demostrar_eft.py` en la revisión original validada; ejecutarlo antes de actualizar el README académico para conservar la huella de las pruebas. No repetir el flujo a ciegas: crea un pedido ficticio entregado y consume su stock; el otro pedido temporal se archiva.

## 🧪 Pruebas automatizadas incluidas

**Validación de la revisión del 20-12-2026, AVD API 37.**

| Módulo | Unitarias aprobadas | Errores Lint | Advertencias Lint |
|---|---:|---:|---:|
| app | — | 0 | 15 |
| datos | 90/90 | 0 | 0 |
| utilidades | 17/17 | 0 | 0 |
| ui | 38/38 | 0 | 0 |
| **Total** | **145/145** | **0** | **15** |

| Integración | Resultado |
|---|---:|
| Instrumentadas en tema claro | 60/60 |
| Instrumentadas en tema oscuro | 60/60 |
| Realtime con sesión autorizada | 1/1 |
| **Total de la matriz y Realtime** | **266/266** |

**Recorrido real adicional completado el 20-12-2026:** 1/1 aprobado en 192,15 s (3 min 12 s), con los tres perfiles autenticados, CRUD de clientes y pedidos, validación de tiempos, filtros, historial, entrega, recordatorio remoto y notificación nativa de Android confirmada con la Activity en segundo plano mediante ejecución controlada de JobScheduler. Se confirmó la pantalla de recuperación PKCE, no el envío ni la recepción de correo para las cuentas ficticias.

**Total acumulado: 267/267 resultados aprobados** (145 unitarias + 120 instrumentadas + 1 Realtime + 1 recorrido EFT adicional). No equivale a 267 casos distintos ni elimina los intentos previos fallidos; corresponde a la matriz original y al recorrido final aprobado.

Las ocho comprobaciones dirigidas de captura son adicionales/repetidas y no se suman a la matriz. Las advertencias Lint son recomendaciones de versiones de dependencias y uso de extensiones KTX, no errores.

Pruebas de la base: aislamiento por rol, nueve RPC, revisiones, idempotencia, catálogo/tamaños/recetas, validación cronológica, stock, historial, promociones, recordatorios y permisos administrativos. Los fixtures SQL de QA se revirtieron. Las evidencias incluyen la comprobación real de Supabase; no se extrapolan a entregas push ni a recuperación por correo no observada.

## 📸 Evidencias — Semana 9

| Orden | Evidencia | Descripción |
|---|---|---|
| 01 | [Índice principal](Semana%209/PizzeriaApp/evidencias/semana9/Indice_evidencias.html) | Resumen de validación, interfaz y trazabilidad. |
| 02 | [Pruebas de Supabase](Semana%209/PizzeriaApp/supabase/verificaciones/) | Aislamiento, idempotencia, reglas, tiempos y avisos. |
| 03 | [Migraciones SQL](Semana%209/PizzeriaApp/supabase/migrations/) | Seis migraciones versionadas. |
| 04 | Matriz de pruebas y rendimiento (ZIP académico) | 145 unitarias, 120 instrumentadas, 1 Realtime, Lint y perfil del APK. |
| 05 | Recorrido completo EFT (ZIP académico) | 1/1 aprobado; CRUD, tres perfiles, entrega, recordatorio y aviso Android. |

La versión pública incluye un resumen técnico; la galería y los reportes íntegros se entregan exclusivamente en el ZIP académico. La selección base conserva 24 capturas de ambos temas y reportes vigentes, complementados con las evidencias del recorrido completo; las revisiones anteriores se retiraron.

Dos capturas del formulario de pedido remoto (una por tema) fueron omitidas en la primera ronda porque no se pudo aislar la ventana con seguridad. El recorrido real adicional finalizó correctamente y su informe y capturas se incorporaron al ZIP académico.

[Créditos de las fotografías](Semana%209/PizzeriaApp/ui/src/main/assets/creditos_fotografias_donna.json): autor, fuente, licencia y huellas. Las imágenes son referenciales.

## ⚡ Rendimiento y optimizaciones

Carga de imágenes fuera del hilo principal, caché acotada, precarga de especialidades, listas Compose con claves estables, filtros optimizados, lecturas REST paralelas, paginación estable, deduplicación de ráfagas Realtime y pausa del seguimiento cuando la vista no está activa. Transiciones fade in/out de mensajes, portada animada y microanimaciones finitas.

Medición real posterior: Inicio → Clientes → Pedidos → Historial → Avisos, sin grabación simultánea.

| Métrica | Resultado |
|---|---:|
| Arranque en frío (TotalTime) | 1293 ms |
| Fotogramas | 359 |
| Janky frames | 27 (7,52 %) |
| Janky frames (legacy) | 127 (35,38 %) |
| P50 / P90 | 16 ms / 36 ms |
| P95 / P99 | 42 ms / 117 ms |

Se consignan las métricas tal como Android las registró; no se afirma una mejora porcentual respecto a un recorrido distinto ni una ausencia absoluta de jank.

SHA-256 del APK validado: `64453f886b2372e698075c20879698f96a730f97b41d387803d1092506ed94c8`.

## ✅ Trazabilidad de la evaluación

| Criterio | Puntos | Implementación / evidencia |
|---|---:|---|
| Autenticación y recuperación | 10 | Auth real, roles, acceso inválido verificado, Keystore y PKCE; recuperación completa requiere correo legítimo. |
| CRUD, listas y categorías | 15 | Clientes y pedidos, filtros, categorías, archivado lógico y pruebas de RPC. |
| Registro y seguimiento | 15 | Historial, asignación, estados y Realtime autenticado, respaldo REST. |
| Notificaciones | 10 | Aviso de cambio de estado, recordatorio de entrega y entrega final verificados; notificación Android confirmada en segundo plano mediante JobScheduler. Promoción programada cuando corresponde. |
| Interfaz | 10 | Material 3, formularios, tarjetas y ambos temas, capturas representativas. |
| Animaciones | 10 | Portada animada, fade in/out, transiciones; mostrar movimiento en video. |
| Manejo de errores | 10 | Validación, credenciales inexistentes, revisión concurrente, conectividad y reintentos. |
| Optimización | 5 | Perfil del APK vigente, consultas, listas y optimizaciones de UI. |
| Presentación | 10 | Video Kaltura de 5–10 minutos, entrega independiente. |
| Código y APK | 5 | Fuentes auditadas; ZIP final y APK independiente verificados tras el recorrido completo. |
| **Total de la pauta** | **100** | La calificación corresponde al docente; no se predice automáticamente a partir del número de pruebas. |

**Entregables finales:** `DonnaLunaPizzeria_Entrega_EFT.zip` (227 fuentes, APK y documentación) y `DonnaLunaPizzeria.apk`, ambos generados y verificados al finalizar el recorrido. El video se entrega por Kaltura. Este README público resume la matriz original y el recorrido final adicional, sin atribuir una recompilación de producción inexistente. El repositorio público omite las credenciales demo, el APK y todas las capturas de la galería académica como medida de privacidad. El código, recursos visuales de la aplicación, pruebas y migraciones sí se conservan. Las cuentas de demostración, las pruebas que las requieren y el índice visual completo solamente están disponibles en la entrega académica. Kaltura se graba y entrega personalmente.

Restaurar el intervalo de Cron a cinco minutos después del video con `Semana 9/PizzeriaApp/supabase/verificaciones/restaurar_cron_despues_demo.sql`; después de la evaluación, revocar las cuentas de demostración. No modificar semanas anteriores.
