# MineColonies 1.0.23-port para Fabric 1.20.1

Trabajo de la rama `perf/colony-ai-fabric` sobre la 1.0.22 de desarrollo con el rework de IA. Se conservaron la velocidad de trabajo y los intervalos funcionales. La revisión abarca el reparto de eventos, el ciclo de vida de la colonia, la navegación, la logística, los oficios, el combate, el guardado, la sincronización, las interfaces y el renderizado.

**[Abrir el informe interactivo local](performance/1.0.23/informe.html)** · [Tablas de medianas](performance/1.0.23/MEDIANAS.md) · [Qué cambió y qué debe comprobarse al migrar](performance/1.0.23/REVISION.md) · [Cómo se midió](performance/1.0.23/DATOS.md)

Para usar el visor desde GitHub, abre el HTML de una copia local del repositorio en el navegador. Los datos se incluyen en el archivo. Los enlaces a los CSV y documentos funcionan en la estructura de carpetas del repositorio.

## Resultado y alcance

El coste más constante detectado en las notas de Destiny se debía a volver a buscar y ordenar los métodos de los suscriptores en cada envío. La [prueba que aisló solo ese cambio](performance/1.0.23/EVENTOS.md) superó el objetivo del 95 % de reducción en asignaciones del bus. En el dedicado con cuatro colonias, sobre la misma 1.0.22, el reparto bajó de 1.468.396 a 852 B/tick. Las asignaciones del hilo completo bajaron un 72,95 % de mediana por pareja. En el cliente del pack completo bajaron un 30,81 % por fotograma.

Las cifras de bytes son **objetos asignados por el hilo** durante la ejecución. El cambio en memoria residente, la latencia de otro servidor y los FPS con shaders dependen del mundo, el equipo y el conjunto de mods. Las pruebas se hicieron con instancias locales aisladas en un equipo compartido, con carga y RAM disponibles anotadas en los CSV. No se actualizaron el servidor de juego ni el modpack publicado.

La serie larga se midió con la compilación `127ac822`. Después, la prueba de colocación creativa encontró una lectura de metadatos sin extensión y se corrigió también el nivel inicial de los edificios. El [detalle de los cambios](performance/1.0.23/cambio-planos.json) identifica las cuatro clases funcionales y las dos de prueba que cambiaron en el JAR entregado. Las comprobaciones de distribución llevan una sección propia y un SHA-256 distinto.

## Verificación directa del JAR entregado

Se hizo una [comparación adicional en dedicado](performance/1.0.23/verificacion.csv) entre la 1.0.22 y el JAR `0cb2be44` de la 1.0.23. Cada servidor empezó con el mismo mundo de prueba. Se introdujeron directamente 100 ciudadanos y se midieron 400 ticks sin órdenes externas y 400 en marcha. El registro de IA y la captura JFR estaban desactivados. Es una pareja independiente de la serie larga y tiene menos calentamiento. El orden fue 1.0.22 y después 1.0.23.

| Escena | MSPT p50 | p95 | p99 | B/tick del hilo principal | Cambio |
| --- | ---: | ---: | ---: | ---: | ---: |
| 100 sin órdenes | 2,237 → 1,816 | 3,570 → 2,622 | 5,706 → 5,179 | 1.683.102 → 379.875 | −77,4 % |
| 100 en marcha | 2,070 → 1,761 | 2,865 → 2,318 | 3,581 → 2,536 | 1.528.831 → 272.559 | −82,2 % |

Las dos versiones mantuvieron **20 TPS y 100 residentes vivos**. Ningún tick superó 50 ms. Con órdenes de marcha el tiempo mediano del tick bajó un 14,9 % y el p99 un 29,2 %. Durante los 410 ticks de seguimiento se emitieron 349 órdenes por lado. Se contaron 48 y 50 llegadas antes de reemplazar el destino, con 7.293 y 7.225 bloques recorridos en conjunto. Sin órdenes externas, los paseos sumaron 2.384 y 2.104 bloques. Es una reducción del 11,7 % de distancia de paseo en esta pareja.

Los hilos de navegación en marcha pasaron de 143.243 a 14.863 B/tick con 361 y 353 búsquedas. El contador de CPU de esos hilos subió de 0,078 a 0,234 ms/tick. La CPU del proceso bajó de 0,117 a 0,088 núcleos equivalentes. La referencia registró una recolección de 12 ms y la nueva versión ninguna. La carga media de la máquina fue 4,72 % y 3,22 %. Las observaciones breves de CPU y las pausas varían entre arranques.

Se conservaron el mundo y la configuración de la 1.0.22 y se sustituyeron los mods por los seis JAR del primer ZIP `790431e7`, sin sondas. Esta comprobación en dedicado se hizo antes del ajuste final del campo de texto de BlockUI. La [migración de la distribución](performance/1.0.23/migracion-final.json) conservó la relación original de los 100 ciudadanos con sus 100 entidades, el equipo y los edificios en dos inicios consecutivos.

Tras actualizar BlockUI se hicieron [dos reinicios de la colonia de 100 habitantes](performance/1.0.23/reinicios.json) en el dedicado local sin sondas. Se verificaron las huellas de los seis JAR del ZIP definitivo y se conservaron las 100 asociaciones de identidad, los edificios y la pertenencia al equipo en ambos reinicios.

## Servidor dedicado con 0 a 100 ciudadanos

Se compararon las mismas siete fases en tres parejas con registro de depuración de IA desactivado. Cada ejecución empezó con una copia del mismo mundo plano. Se midieron 400 ticks por fase, con una colonia activa y un observador de laboratorio. Los valores siguientes corresponden **solo a la pareja de la compilación `127ac822`**. Las [medianas de las tres parejas](performance/1.0.23/MEDIANAS.md) y las [42 ventanas](performance/1.0.23/poblacion.csv) incluyen dos compilaciones de desarrollo. La referencia de cada pareja es 1.0.22-port.

| Escena | MSPT p50 | p95 | p99 | B/tick del hilo principal | Cambio |
| --- | ---: | ---: | ---: | ---: | ---: |
| 0 ciudadanos | 1,079 → 0,792 | 1,645 → 1,275 | 4,665 → 3,335 | 1.207.564 → 216.227 | −82,1 % |
| 10 en marcha | 1,179 → 0,929 | 1,632 → 1,195 | 1,960 → 1,454 | 1.082.263 → 63.828 | −94,1 % |
| 50 en marcha | 1,587 → 1,265 | 2,142 → 1,609 | 2,401 → 1,758 | 1.281.645 → 157.330 | −87,7 % |
| 100 sin órdenes externas | 2,037 → 1,559 | 2,799 → 2,106 | 3,426 → 2,369 | 1.502.976 → 214.105 | −85,8 % |
| 100 en marcha | 2,025 → 1,689 | 2,713 → 2,222 | 3,050 → 2,477 | 1.538.884 → 283.930 | −81,5 % |

Con 100 en marcha, ambas versiones mantuvieron 20 TPS. El máximo pasó de 8,04 a 4,96 ms. Los hilos de navegación pasaron de 105.765 a 12.292 B por tick con 348 y 354 búsquedas. La JVM registró dos recolecciones con 13 ms acumulados en la referencia y ninguna en la nueva versión. La carga media del PC fue del 3,7 y 3,9 %. En esta pareja el uso de CPU de todo el proceso fue de 0,066 y 0,084 núcleos equivalentes. Los intervalos son cortos y la CPU medida varía entre repeticiones. La mejora más clara se observa en bytes asignados y duración del tick.

En las tres parejas, las medianas con 100 en marcha fueron **2,233 → 1,737 ms por tick** y **1.538.884 → 281.922 B/tick**. La escena sin ciudadanos se ejecutó primero, con el servidor menos caliente. Las diferencias entre filas no sirven para calcular el coste marginal de añadir un ciudadano. Un [ensayo anterior con diagnóstico](performance/1.0.23/poblacion-debug.csv) incluye una ejecución suelta con p99 de 227 ms y carga media del PC de casi el 62 %. Se conserva la fila fuera de las comparaciones emparejadas.

### Movimiento y progreso de la IA

- Sin órdenes externas los ciudadanos siguen paseando. La búsqueda ahora elige un rumbo y una distancia alcanzable antes de expandir nodos. Con 100 habitantes se lanzaron de mediana 7,1 → 8,4 búsquedas por segundo. La distancia total de paseo por 20 ticks fue 117,9 → 104,2 bloques.
- En marcha se cambió el destino de cada ciudadano cada 120 ticks. En las tres parejas se enviaron 349 órdenes por ventana. La distancia conjunta por 20 ticks fue 359,4 → 358,7 bloques de mediana. Las llegadas antes de cambiar la orden variaron entre parejas, 55 → 47, 61 → 53 y 48 → 52. El cambio puede interrumpir un trayecto válido. Por eso se midió además el tiempo de llegar cuando la orden se mantiene.
- En las [tres parejas de recorridos](performance/1.0.23/viajes.csv) cada ciudadano recibió tres destinos con un límite de 320 ticks por trayecto. Las dos versiones completaron **900 de 900 viajes** y no caducó ninguno. La mediana de duración subió de 156 a 157 ticks, el p95 de 210 a 215 y el p99 pasó de 226 a 224. Hay una pequeña diferencia de latencia aunque las llegadas sean las mismas.
- Las dos parejas con la compilación `127ac822` completaron 600 viajes por versión. El MSPT mediano pasó de 2,120 a 1,657 y el p99 de 4,815 a 3,088. Las asignaciones del hilo principal bajaron de 1.582.077 a 299.828 B/tick y las de los hilos de rutas de 155.415 a 6.836 B/tick. Las búsquedas incluyeron también los paseos durante el tiempo restante de la ventana.

En la [pista de rutas](performance/1.0.23/OPERACIONES.md), el buscador de paseos con restricciones encontró un destino en 0 → 120 de 120 intentos en un recinto de 7 × 7 bloques y en 7 → 120 en un patio de 17 × 17. Se conservaron los seis caminos de destino fijo, incluidos dos parciales. Ambos grupos de diez ciudadanos salieron de sus celdas al abrir el camino y recibir la siguiente orden.

### Construcción, reparto e incursiones

Se conservaron los ritmos de trabajo y las órdenes normales de la IA. Los escenarios usan configuración y terreno de laboratorio. El diagnóstico está activo a ambos lados. Las ventanas son de 1.100 ticks para obras y 550 para combate. Se siguió observando el progreso hasta terminar. La primera pareja de cada escena incluye una compilación de desarrollo. Las dos últimas usan el JAR `127ac822`.

En las [seis ejecuciones de obra](performance/1.0.23/oficios.csv) se terminaron **24 encargos de 17 bloques y 48 entregas**. Las dos parejas finales pasaron de 1,516 a 1,153 ms de mediana por tick y de 6,413 a 3,814 ms en p99. Las asignaciones del hilo bajaron de 1.102.321 a 87.554 B/tick. La obra tardó 69 ticks más en una de las dos y 160 menos en la otra.

| Mediana por ejecución | Tres parejas | Dos parejas finales |
| --- | ---: | ---: |
| Bloques por minuto de juego | 63,65 → 61,68 | 59,34 → 61,04 |
| Entregas por minuto de juego | 11,87 → 11,43 | 10,88 → 11,19 |
| Espera mediana de una entrega en ticks | 369 → 385,5 | 385,8 → 397,8 |
| Duración de la obra en ticks | 1.282 → 1.323 | 1.382,5 → 1.337 |

Se redujo el coste de simular la obra. La muestra da resultados mixtos de productividad y una espera mediana algo mayor por entrega. En el [detalle de cada proyecto](performance/1.0.23/obras.csv) se puede comprobar cuándo se pidieron y llegaron los materiales. Al finalizar cada tanda los dos repartidores tenían la cola vacía.

En las [seis incursiones](performance/1.0.23/incursion.csv) sobrevivieron los ocho guardias y murieron los 24 bárbaros. Las dos parejas finales pasaron de 1,693 a 1,311 ms de mediana por tick, de 6,227 a 5,341 ms en p99 y de 1.146.378 a 97.744 B/tick. Los guardias recibieron de mediana 24 y 25 golpes con pérdida de vida, respectivamente. El primer daño a un enemigo llegó a los 56 y 57 ticks. El campo quedó despejado en la primera lectura a los 300 ticks en las dos referencias, y a los 300 y 250 con la compilación `127ac822`. La comprobación se hace cada 50 ticks.

## Cliente con Destiny completo

En las [tres parejas sin grabación de perfiles](performance/1.0.23/CLIENTE.md) con 100 ciudadanos en marcha, las asignaciones por fotograma bajaron un **13,6 %** de mediana por pareja. El p99 del intervalo entre fotogramas pasó de 16,10 a 12,97 ms. Los FPS se mantuvieron cerca del límite de 90. El servidor integrado pasó de 5,677 a 4,079 ms por tick de mediana y de 15,418 a 11,134 ms en p99, con un 82,2 % menos de asignaciones por tick. Esas cifras incluyen el resto del pack y se midieron durante el desarrollo.

Las 500 tareas locales del cliente desaparecieron sin perder ninguno de los 100 ciudadanos ni sus órdenes del servidor. La repetición de la lista de 10.000 filas eliminó los errores de desplazamiento y redujo el máximo de filas instanciadas de 47 a 10. En el [detalle de cliente](performance/1.0.23/CLIENTE.md) figuran también los dos arranques que se vieron afectados por la grabación JFR, los avisos de entidades y las pruebas de texturas.

En tres parejas adicionales con el JAR de MineColonies entregado, **desactivar los nombres permanentes** redujo en un 46,4 % las asignaciones de cliente por fotograma con 100 ciudadanos en marcha. El intervalo p99 pasó de 16,25 a 12,28 ms. Se compara el mismo mod con dos ajustes. Este porcentaje no se suma al de la actualización. [La prueba de nombres y su efecto en los avisos](performance/1.0.23/CLIENTE.md) explica cuándo conviene dejar activada esta opción.

Los [tres perfiles con la revisión definitiva de BlockUI](performance/1.0.23/arranques.csv) completaron el arranque, la entrada en un mundo de prueba y la vuelta al menú. Al abrir el inventario desaparecieron los dos avisos de Caxton por campo vacío. En los tres se comprobaron también el desplazamiento y los clics en listas de 10.000 filas.

## Guardado, sincronización y memoria

En 56 [guardados forzados](performance/1.0.23/guardados.csv) se comprobaron los habitantes y sus identificadores. Con 100 residentes, la primera escritura de todo el servidor pasó de 61,9 a 65,2 ms de mediana y el archivo comprimido de la colonia aumentó unos 2 KB. La asociación entre cada residente y su entidad queda guardada para distinguir duplicados y retiradas tardías.

La [actualización de la 1.0.22](performance/1.0.23/migracion.json) se hizo sobre la colonia que había completado los 300 viajes. Se compararon las entidades originales guardadas en los chunks con los archivos de colonia, las entidades vivas y la pertenencia al equipo. Los 100 ciudadanos conservaron las mismas identidades durante **dos arranques con los seis JAR de la serie `127ac822`** sin sondas.

En [dos sesiones con dos clientes](performance/1.0.23/RED.md), el constructor terminó la obra, el repartidor atendió ambas solicitudes y el guardia derrotó al enemigo. Los dos observadores vieron el cambio de inventario, parcela y nombre, y recuperaron la colonia tras el reinicio. El ensayo detectó un cierre al mostrar un plano con estanterías. Se corrigió y se repitieron las dos sesiones completas con la corrección en `127ac822`. Los eventos de servidor, dimensión, jugador, alta de entidad, entrada y salida coincidieron con los contadores de Fabric.

Cada sesión incluyó diez reconexiones, tres recargas y un cambio al Nether. La entrada al Nether registró retrasos de 3,04 y 2,85 s fuera de las ventanas estables. En el menú quedaron dos mundos de cliente, sin crecimiento adicional tras la primera reconexión. En la segunda sesión se rastrearon las referencias hasta los contextos de renderizado de Fabric e Indigo. El [análisis de referencias](performance/1.0.23/RED.md) detalla qué se pudo descartar.

En la [comprobación de persistencia de la distribución](performance/1.0.23/persistencia.json) se hicieron cuatro arranques consecutivos con el mismo mundo. Se revisaron las reclamaciones de terreno, la interacción con un ciudadano, el renombrado y tres colocaciones creativas de minas. Después del arreglo se conservaron los metadatos del plano y el nivel correcto al construir las dos minas, sin repetir el fallo de lectura.

## Comprobaciones y reproducción

- [350 pruebas de regresión](performance/1.0.23/pruebas.csv) pasaron en desarrollo. Se ejecutaron 285 GameTests de Fabric, 56 pruebas unitarias de MineColonies y 9 de BlockUI. La [revisión del port](performance/1.0.23/REVISION.md) cubre las diferencias con Forge y los casos que siguen fuera de las pruebas.
- El control de las notas, `CheckDispatch`, pasó con los JAR remapeados 1.0.1, 1.0.22 y 1.0.23, con 9.000 publicaciones concurrentes en cada caso. La prueba respeta la política de cancelación de cada API. El [detalle del bus](performance/1.0.23/EVENTOS.md) incluye las mediciones con JFR.
- Los [ensayos de operaciones](performance/1.0.23/OPERACIONES.md) explican los controles de inventario, red, construcción, rutas, colisiones y persistencia. No se suman sus tiempos a los de partida.
- El [procedimiento del laboratorio](../project/minecolonies/tools/perf/README.md) incluye la preparación de las sondas, los escenarios, las comprobaciones y la regeneración de las tablas y el HTML. Los ensayos de dos clientes usan conexiones locales aisladas y perfiles de prueba. No representan un inicio de sesión autenticado.
- Cada ejecución de la rama lleva el SHA-256 correspondiente en los CSV. Cuando una serie incluye versiones anteriores de desarrollo, el visor permite seleccionar la compilación `127ac822`. Algunos ensayos se hicieron antes de la reparación del renderizado de las estanterías. La [comparación del contenido](performance/1.0.23/cambio-cliente.json) confirma que, respecto a esa compilación inmediata, solo cambió la clase de cliente `RackBakedModel` entre 19.055 archivos. Las comparaciones del bus llevan sus controles propios.

## Instalación y vuelta atrás

El ZIP definitivo tiene SHA-256 `e51aebf19aa10843957367b01af09f24ac34864edb16a9fee6558bf8215c3848`. Si ya se había copiado la primera compilación de esta rama del 27 de diciembre, conviene sustituir también el archivo `blockui-fabric-1.20.1-0.0.3-port.jar`. Conserva el número de versión y cambia la huella de `48ecf968` a `eb0dd57f`. La [comparación de BlockUI](performance/1.0.23/cambio-blockui.json) identificó una sola clase modificada. El JAR de MineColonies mantiene la misma huella.

El [manifiesto de distribución](performance/1.0.23/distribucion.json) identifica los seis JAR, tamaños, dependencias y huellas SHA-256. El [ZIP de servidor](SERVER_DISTRIBUTION.md) se genera con `serverModsBundle` en `project/minecolonies/build/distributions`. Contiene los mods necesarios para una instalación de Fabric existente. Los agentes de medición y las sondas quedan fuera.

| Mod | Versión anterior | Versión de destino |
| --- | --- | --- |
| MineColonies | 1.0.22-port | 1.0.23-port |
| BlockUI | 0.0.2-port | 0.0.3-port |
| Structurize | 1.0.4-port | 1.0.5-port |
| Multi-Piston | 0.0.5-port | 0.0.6-port |
| Domum Ornamentum | 1.0.2-port | 1.0.2-port |

Con el juego y el servidor detenidos, guarda antes de actualizar una copia del mundo completo, datos de colonias, configuración y JAR en uso. Sustituye los cuatro mods que cambian **en cliente y servidor**. Mantén una sola versión compatible de Fabric API. La distribución incluye 0.92.2+1.20.1 y los perfiles de Destiny usan 0.92.12+1.20.1.

El [verificador local](../project/minecolonies/tools/perf/README.md) admite `--mods` para contrastar una instalación con estos JAR. Examina el identificador interno y la huella de cada archivo. También avisa si encuentra otros identificadores repetidos. No modifica el perfil.

Para jugar sin diagnóstico continuo, comprueba `citizenaidebuglogging = false` dentro de `[pathfinding]` en el `minecolonies-server.toml` efectivo. Un archivo en `serverconfig` del mundo puede tener prioridad sobre el de `config`. Se conservan las preferencias existentes.

Antes de pasar la versión a una partida, revisa los [cambios de identidad, permisos, familias y recetas](performance/1.0.23/REVISION.md). Si necesitas revertir, restaura juntos los JAR y la configuración anteriores, y recupera la copia previa del mundo con sus colonias. La copia de los JAR por sí sola no permite deshacer los cambios de datos.
