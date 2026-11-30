# ☾ Donna Luna Pizzería — Semana 6

**Desarrollo de Aplicaciones Móviles I (PMY2201) · Avanzando hacia Android Studio**

Proyecto completo de la Semana 6, construido sobre la entrega funcional de Semana 5. Se mantienen las cuatro pantallas, el catálogo, la gestión de clientes, pedidos, promociones, inventario, repartidores, validaciones y el diseño Material 3 original.

## 📱 Interfaz

| Pantalla | Función |
|---|---|
| 👤 Cliente (inicio) | Formulario validado, avance de campos y **resumen dinámico** de clientes, pedidos y último cliente |
| 🍕 Pizzas | Cinco especialidades, fotos locales y cantidad total de 1 a 100 |
| 🛵 Entrega | Zona, notas, promoción por fecha y confirmación |
| 📊 Panel | **Resumen dinámico**, progreso del último pedido, jornada e inventario |

El resumen inicia en **0 clientes / 0 pedidos / Aún no hay clientes**. Al confirmar un pedido, `PizzeriaViewModel` actualiza los datos mediante `viewModelScope.launch` y `LiveData`; Compose los observa mediante `observeAsState()`. Los datos de demostración se almacenan **en memoria durante la sesión**, no en una base de datos persistente. El ViewModel conserva la sesión en rotaciones de pantalla. La actualización manual y la generación del resumen utilizan corrutinas y estados observables; el indicador distingue la carga real de la confirmación visual posterior. La barra del formulario refleja los campos revisados y la del Panel las etapas del último pedido.

## 🧩 Arquitectura Gradle

```text
PizzeriaApp/
├── app/              → Android application; MainActivity y tema
├── datos/            → Android library; modelo/, servicios/, anotaciones/
├── utilidades/       → Android library; utils/
├── ui/               → Android library; cuatro pantallas Compose,
│                      widgets, resumen y PizzeriaViewModel
├── evidencias/       → Evidencias organizadas de Semana 6
├── gradle/           → Wrapper y catálogo de versiones
├── settings.gradle.kts
├── build.gradle.kts
└── README.md
```

**Dependencias:** `app → ui → datos → utilidades` y `ui → utilidades`.

Los archivos `PantallaCliente.kt`, `PantallaPizzas.kt`, `PantallaEntrega.kt`, `PantallaPanel.kt`, `PantallaPrincipal.kt`, `ResumenActividad.kt` y `ComponentesDonnaLuna.kt` se mantienen separados para facilitar mantenimiento. `MainActivity` inicia Compose mediante `DonnaLunaTheme`, con paletas centralizadas en `Color.kt` y configuración independiente en `Theme.kt`.

Las dependencias incluyen Jetpack Compose + Material 3, `lifecycle-viewmodel-compose`, `lifecycle-viewmodel-ktx`, `lifecycle-livedata-ktx`, `compose-runtime-livedata` y `kotlinx-coroutines-android`, declaradas mediante el catálogo de versiones y Gradle Kotlin DSL. Configuración: Gradle 9.9.0, AGP 9.5.3, Kotlin Compose 2.2.10, Compose BOM 2026.02.01, Lifecycle 2.11.1 y coroutines 1.10.2. `minSdk = 24`, `compileSdk = 37`, `targetSdk = 37`; desugaring 2.1.5 en los cuatro módulos para las APIs de Java utilizadas. Validación ejecutada en API 36 y 37, no en API 24.

## 🍕 Comportamiento de negocio preservado

- Cinco pizzas con fotografías locales.
- IVA 19 % ya incorporado a los precios.
- Descuento por volumen de 10 % cuando se superan tres pizzas.
- Promoción 5 % durante noviembre de 2026 para productos elegibles.
- Validación reactiva de cliente (nombre, dirección, teléfono y correo), fecha y cantidades. Campos erróneos muestran mensajes al editar; la navegación y la confirmación vuelven a verificar las mismas reglas.
- Comprobación y descuento atómico del inventario (20 porciones por ingrediente).
- Repartidores y estados de preparación, listo, en camino, entregado y rechazado.
- Reporte de jornada y detalle económico del último pedido.
- Menú superior desplegable que evita saltarse validaciones al avanzar.

## ▶️ Ejecutar y verificar

1. Abre **la carpeta raíz de este ZIP** en Android Studio (la que contiene `settings.gradle.kts`).
2. Sincroniza Gradle. Utiliza el JDK compatible con Android Studio y Gradle, Android SDK API 37 y acceso a las dependencias si aún no están descargadas. Configura tu SDK local si la ruta difiere.
3. Abre el emulador AVD configurado en Android Studio o cualquier dispositivo con Android API 24 o superior.
4. Selecciona la configuración `app` y ejecuta la aplicación.
5. En **Cliente** comprueba el resumen 0/0 inicial. Introduce nombre y dirección y continúa.
6. En **Pizzas**, selecciona al menos una unidad y avanza a **Entrega**.
7. Confirma un pedido y comprueba que en **Panel** el resumen indique 1 cliente, 1 pedido y el nombre registrado.
8. Registra otro cliente y otro pedido, vuelve a **Panel** o **Cliente** y verifica que las cifras y el último nombre cambian.
9. Comprueba el flujo del pedido, el inventario, las promociones, las validaciones y las cuatro vistas.
10. Abre el menú superior y navega entre las opciones; observa Fade In/Fade Out. Pulsa **Actualizar** en el resumen de Cliente o Panel y comprueba la confirmación y su desaparición. Repite en tema claro y oscuro.

## 🧪 Pruebas automatizadas incluidas

La entrega incluye 35 pruebas unitarias JUnit: 6 en `datos`, 12 en `utilidades` y 17 en `ui`. La última prueba verifica que una suma válida no oculte una cantidad individual inválida. Cubren reglas de negocio, descuentos, promociones, inventario, validaciones, navegación, progreso y concurrencia del resumen.

- `datos/src/test/java/servicios/ReglasPizzeriaTest.kt`
- `utilidades/src/test/java/utils/{ValidacionesTest,ValidacionClienteTest}.kt`
- `ui/src/test/java/com/donnaluna/pizzeriaapp/ui/{NavegacionClienteTest,ProgresoClienteTest,IntegracionResumenTest,ProgresoPanelTest}.kt`
- `app/src/androidTest/java/com/donnaluna/pizzeriaapp/RegresionTemasTest.kt`: dos casos instrumentados con JUnit, Espresso y Compose Testing (Panel/resumen/pestañas y Cliente/validación/progreso), ejecutados en cuatro configuraciones.

Para ejecutarlas en una terminal **Fish** desde la raíz del proyecto:

```fish
bash ./gradlew :utilidades:testDebugUnitTest :datos:testDebugUnitTest :ui:testDebugUnitTest :app:assembleDebug lintDebug --console=plain
```

Con un solo AVD conectado, en modo claro:

```fish
adb -e shell cmd uimode night no
bash ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.temaEsperado=claro --console=plain
```

Para el modo oscuro, usa `adb -e shell cmd uimode night yes` y cambia el argumento `temaEsperado` a `oscuro`. Restaura el tema original al terminar. Repite en el otro AVD.

**Estado de validación anterior al pulido de cierre:** 34 resultados unitarios correctos y ocho ejecuciones instrumentadas aprobadas en Medium Phone API 37 y Pixel Tablet API 36. Los resultados unitarios vigentes fueron reutilizados por Gradle en la regresión final. Ver resultados y metodología más abajo.

## 📸 Evidencias exigidas — Semana 6

Se incluyen 13 evidencias principales nuevas (10 capturas PNG, 2 informes HTML y 1 video) en `evidencias/semana6/`, más una captura de referencia del inicio y los registros técnicos.

| Evidencia | Descripción |
|---|---|
| [01_Fade_In.png](evidencias/semana6/capturas/celular/01_Fade_In.png) | Fade In inicial; fotograma obtenido con reloj Compose controlado. |
| [02_Fade_Out.png](evidencias/semana6/capturas/celular/02_Fade_Out.png) | Transición entre Cliente y Panel; fotograma intermedio con entrada y salida simultáneas. |
| [03_Menu_Desplegable.png](evidencias/semana6/capturas/celular/03_Menu_Desplegable.png) | Menú superior abierto en celular; fotograma real extraído del video a los 6,9 s. |
| [04_Progreso_Confirmacion.png](evidencias/semana6/capturas/celular/04_Progreso_Confirmacion.png) | Confirmación visual posterior a la actualización del resumen. |
| [05_Progreso_Finalizado.png](evidencias/semana6/capturas/celular/05_Progreso_Finalizado.png) | Resumen actualizado tras finalizar la confirmación. |
| [06_Pedido_Registrado.png](evidencias/semana6/capturas/celular/06_Pedido_Registrado.png) | Pedido de prueba #1001: un cliente, un pedido y estado En preparación. |
| [07_Tablet_Menu_Claro.png](evidencias/semana6/capturas/tablet/07_Tablet_Menu_Claro.png) | Menú abierto en tablet, modo claro. |
| [08_Tablet_Progreso_Claro_Confirmacion.png](evidencias/semana6/capturas/tablet/08_Tablet_Progreso_Claro_Confirmacion.png) | Confirmación visual de actualización en tablet, modo claro. |
| [09_Tablet_Menu_Oscuro.png](evidencias/semana6/capturas/tablet/09_Tablet_Menu_Oscuro.png) | Menú abierto en tablet, modo oscuro. |
| [10_Tablet_Progreso_Oscuro_Confirmacion.png](evidencias/semana6/capturas/tablet/10_Tablet_Progreso_Oscuro_Confirmacion.png) | Confirmación visual de actualización en tablet, modo oscuro. |
| [11_Pruebas_Automatizadas.html](evidencias/semana6/informes/11_Pruebas_Automatizadas.html) | Informe HTML de regresión, generado desde los registros originales. |
| [12_Comparacion_Rendimiento.html](evidencias/semana6/informes/12_Comparacion_Rendimiento.html) | Informe HTML de comparación A/B, basado en las mediciones originales. |
| [13_Demostracion.mp4](evidencias/semana6/videos/13_Demostracion.mp4) | Grabación real (aprox. 33 s): arranque, menú, actualización, Jornada, Stock y regreso a Cliente. |

La [referencia de inicio](evidencias/semana6/capturas/celular/referencias/01_referencia_inicio.png) complementa el fotograma Fade In. Las animaciones se documentan mediante fotogramas de pruebas con reloj controlado y video a velocidad real. Las imágenes de progreso muestran la confirmación posterior a la carga; la consulta en memoria puede terminar antes de que sea visible una captura del estado en curso. No se introdujo un retraso artificial en la consulta de producción para obtener evidencias.

Los registros originales de las pruebas y la comparación A/B se encuentran en [`evidencias/semana6/reportes/`](evidencias/semana6/reportes/). Las capturas de semanas anteriores se conservan como referencia histórica y no se cuentan entre las 13 nuevas evidencias. La entrega incluye el proyecto Android Studio completo y sus evidencias en ZIP.

<!-- DONNALUNA_ORGANIZACION_INICIO -->
Las evidencias se organizan por tipo y dispositivo: `capturas/celular/`, `capturas/tablet/`, `informes/`, `reportes/` (registros originales) y `videos/`, dentro de `evidencias/semana6/`. La referencia adicional de inicio queda en `capturas/celular/referencias/`. Las nueve capturas de referencia histórica se conservan en `evidencias/semana6/capturas/referencias_historicas/`.

La grabación original en modo claro tiene aproximadamente 15 FPS medios (498 fotogramas en 33,15 segundos); es una evidencia del flujo y no una medición de fluidez. Se conserva como fuente del fotograma del menú.

Video principal en modo oscuro (27,34 FPS medios; 720 × 1600; 28,2 s): [14_Demostracion_Oscuro.mp4](evidencias/semana6/videos/14_Demostracion_Oscuro.mp4). Grabación real con resolución reducida para disminuir la carga de captura; la frecuencia de captura no equivale a la fluidez de la aplicación.
<!-- DONNALUNA_ORGANIZACION_FIN -->

## 🔧 Revisión de calidad (correcciones y mejoras de Semana 6)

- Pulido de cierre: indicador compartido entre Cliente y Panel, validación de cantidades centralizada, constantes de descuentos y promoción reutilizadas, validación de fecha sin duplicación, etapas compartidas y catálogo Lifecycle unificado. Se retiró la plantilla tipográfica sin uso. Las evidencias y métricas A/B previas se conservan como registros de la versión medida; el APK recompilado se valida por separado.

- Validaciones de Cliente centralizadas en `:utilidades`; el ViewModel conserva los valores y las reglas al navegar. Los campos admiten avance por teclado y muestran errores contextuales.
- `MainActivity` simplificada y `DonnaLunaTheme` independiente, con paletas clara/oscura y temas nativos coherentes con la configuración del sistema.
- Transiciones de 180 ms mediante `AnimatedVisibility`, `fadeIn` y `fadeOut`, con desplazamiento suave y protección de interacciones en la pantalla saliente.
- `DropdownMenu` en la barra superior, con cuatro opciones e íconos y navegación sujeta a validaciones.
- Resumen de clientes y pedidos observado con LiveData/Compose; carga, generación, actualización, error y confirmación visual mediante `LinearProgressIndicator` y estados observables.
- Progreso de los campos del cliente y de las etapas del último pedido, diferenciado de la carga asíncrona del resumen.
- Optimización de composición del Panel, memorización de cálculos y reportes, reutilización de formas y especificaciones de animación, caché y precarga diferida de fotografías.
- Eliminación de recursos sin uso, respaldos residuales y avisos de compatibilidad de Lint; centralización de desugaring y actualización selectiva de dependencias.
- Verificación de la compilación y de los cuatro módulos: 0 errores Lint, 7 recomendaciones de actualización de dependencias en `app`; los demás módulos no presentan incidencias Lint. Se conserva el conjunto de versiones probado. Advertencias externas de Gradle se consideran por separado.
- Regresión automatizada en dos dispositivos y dos temas; comparación experimental antes/después en tablet. Se mantiene la lógica de negocio y se documentan los resultados favorables y las contrapartidas.

<!-- DONNALUNA_COMPARACION_INICIO -->
## 📈 Resultados finales y comparación de rendimiento

### Regresión funcional y calidad previa al pulido de cierre

| Prueba | Resultado |
|---|---:|
| JUnit — datos | 6/6 |
| JUnit — utilidades | 12/12 |
| JUnit — UI | 16/16 |
| Medium Phone API 37 — claro / oscuro | 2/2 + 2/2 |
| Pixel Tablet API 36 — claro / oscuro | 2/2 + 2/2 |
| Total de resultados funcionales | **42/42** |

34 pruebas unitarias distintas y 8 ejecuciones de dos casos instrumentados en cuatro configuraciones; Gradle reutilizó los resultados unitarios vigentes en la regresión final. Sin fallos, errores ni omisiones en las pruebas reportadas. Auditoría Lint previa a la optimización: 35 → 7 advertencias de dependencias, 0 errores; compilación y tareas Lint posteriores exitosas, con informes finales de 0 errores y 7 advertencias en app; datos, utilidades y UI sin incidencias. Las advertencias de Gradle se consideran por separado.

### Rendimiento del celular optimizado (medición manual previa)

| Métrica | Claro | Oscuro |
|---|---:|---:|
| Mediana de arranque (ms) | 1344 | 1497 |
| Jank reposo (%) | 4.85 | 4.12 |
| Jank activo (%) | 9.78 | 7.30 |
| P95 activo (ms) | 42 | 34 |
| P99 activo (ms) | 129 | 121 |
| PSS activa (MiB) | 82.95 | 81.41 |

Medium Phone API 37; sin medición anterior equivalente. Se presenta como referencia independiente, no como evidencia de mejora A/B.

### Comparación A/B en tablet

Se utilizaron los APK debug del ZIP anterior a la optimización y de la versión optimizada previa al pulido de cierre. Misma Pixel Tablet API 36, 3 arranques de proceso en frío por escenario (mediana de `am start -W`), 15 s de reposo y 30 s de interacción automatizada (dos ciclos de Panel → Actualizar → Jornada → Stock → Cliente). Orden: antes claro, después claro, después oscuro, antes oscuro. Los controles se localizaron mediante la jerarquía accesible fuera del intervalo cronometrado y se comprobó el regreso a Cliente al final de cada muestra. No se instrumentó cada transición durante la ventana cronometrada. Se midió `dumpsys gfxinfo` y `dumpsys meminfo`.

| Tema | Métrica | Antes | Después | Diferencia (después − antes) |
|---|---|---:|---:|---:|
| Claro | Arranque mediano (ms) | 1250 | 1220 | -30 |
| Claro | Fotogramas reposo | 369 | 372 | +3 |
| Claro | Jank reposo (%) | 4.07 | 2.69 | -1.38 pp |
| Claro | P50 reposo (ms) | 24 | 17 | -7 |
| Claro | P90 reposo (ms) | 28 | 26 | -2 |
| Claro | P95 reposo (ms) | 32 | 27 | -5 |
| Claro | P99 reposo (ms) | 46 | 32 | -14 |
| Claro | Fotogramas activos | 1015 | 1111 | +96 |
| Claro | Jank activo (%) | 9.46 | 8.10 | -1.36 pp |
| Claro | P50 activo (ms) | 24 | 21 | -3 |
| Claro | P90 activo (ms) | 32 | 32 | +0 |
| Claro | P95 activo (ms) | 57 | 48 | -9 |
| Claro | P99 activo (ms) | 150 | 150 | +0 |
| Claro | PSS reposo (MiB) | 73.82 | 73.65 | -0.17 |
| Claro | PSS activa (MiB) | 80.36 | 84.93 | +4.57 |
| Oscuro | Arranque mediano (ms) | 1394 | 1224 | -170 |
| Oscuro | Fotogramas reposo | 369 | 370 | +1 |
| Oscuro | Jank reposo (%) | 2.71 | 2.70 | -0.01 pp |
| Oscuro | P50 reposo (ms) | 23 | 24 | +1 |
| Oscuro | P90 reposo (ms) | 26 | 27 | +1 |
| Oscuro | P95 reposo (ms) | 28 | 29 | +1 |
| Oscuro | P99 reposo (ms) | 32 | 32 | +0 |
| Oscuro | Fotogramas activos | 1011 | 1096 | +85 |
| Oscuro | Jank activo (%) | 8.70 | 8.85 | +0.15 pp |
| Oscuro | P50 activo (ms) | 23 | 24 | +1 |
| Oscuro | P90 activo (ms) | 32 | 32 | +0 |
| Oscuro | P95 activo (ms) | 61 | 65 | +4 |
| Oscuro | P99 activo (ms) | 150 | 150 | +0 |
| Oscuro | PSS reposo (MiB) | 73.65 | 73.87 | +0.22 |
| Oscuro | PSS activa (MiB) | 80.28 | 85.08 | +4.81 |

Valores menores de latencia, jank y PSS son preferibles; el número de fotogramas por sí solo no determina la fluidez. Las diferencias se informan sin asumir causalidad. Es una muestra debug en emulador, no una certificación de rendimiento físico; las cachés del sistema, carga del host y frecuencia de pantalla pueden afectar las métricas. La medición manual histórica no se mezcla con la comparación automatizada.

- SHA-256 APK anterior: `92f7f65fcbfd5f1586b4442a3c595ac45bceea586d89df58c17d7e20a3bf1246`
- SHA-256 APK optimizado: `8d970424e7d2a6fd667087bf809f9c4f31b71dfb0100b3b0e17f0c68c2c8c231`

Balance observado: el arranque mediano bajó de 1250 a 1220 ms en claro y de 1394 a 1224 ms en oscuro. El jank activo bajó en claro (9.46 % a 8.10 %) y subió levemente en oscuro (8.70 % a 8.85 %). El P99 activo permaneció en 150 ms y la memoria activa aumentó en ambos temas. No se afirma una mejora universal.

Optimizaciones: composición estable del Panel y resumen, memorización de cálculos e inventario, reutilización de formas y animaciones, caché y precarga diferida de imágenes, tema nativo claro/nocturno. Se conservan las animaciones y la lógica funcional.
<!-- DONNALUNA_COMPARACION_FIN -->
<!-- DONNALUNA_CIERRE_INICIO -->
### Revalidación tras el pulido de cierre

| Prueba | Resultado |
|---|---:|
| Unitarias — datos | 6/6 |
| Unitarias — utilidades | 12/12 |
| Unitarias — UI | 17/17 |
| Celular API 37 (claro / oscuro) | 2/2 + 2/2 |
| Tablet API 36 (claro / oscuro) | 2/2 + 2/2 |
| Total | **43/43** |

35 pruebas unitarias distintas y ocho ejecuciones de dos casos instrumentados. Cero errores Lint; advertencias: app: 7, datos: 0, utilidades: 0, ui: 0. Resultados y registros en [validación de cierre](evidencias/semana6/reportes/validacion_cierre/). Las capturas, videos y comparación A/B anteriores documentan la versión medida antes de este pulido; no se atribuyen sus métricas al nuevo binario.

- SHA-256 de fuentes y configuración: `08a3a3b262f1265104b550711ae15a5a5c0dcc8cfb280200a969eb503c6d236c`
- SHA-256 APK de cierre: `2534d03d2db07f205d1abc468618c6069eb5737bebdea7d681e29c117e7e98cb`
<!-- DONNALUNA_CIERRE_FIN -->
