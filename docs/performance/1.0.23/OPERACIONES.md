# Coste de las operaciones internas

Las mediciones de [operaciones.csv](operaciones.csv) se ejecutan dentro del servidor local sobre las clases remapeadas. Cada fila identifica el JAR, el tamaño y, cuando procede, el modo. Se conservan las dos filas de cada comparación. El código de cada lote está en [ColonyLoadProbe.java](../../../project/minecolonies/tools/perf/ColonyLoadProbe.java).

Las columnas `bytes` y `ns` miden el hilo que ejecuta el lote. Predominan las medianas de repeticiones tras calentamiento. En `RETRY_REPORT` se divide el tiempo y las asignaciones de 400 ticks de prueba entre 400. Los tiempos de lotes pequeños son sensibles al JIT, a la resolución del reloj y al resto de procesos. Los resultados de partida, en [el informe de la versión](../../PERFORMANCE_1.0.23.md), sirven para contrastar el efecto conjunto.

## Qué incluye cada fila

| Serie | Trabajo medido y controles |
| --- | --- |
| `QUEUE_REPORT` | Puntuar y elegir una tarea de repartidor. `scoreB` y `scoreNs` corresponden a la puntuación, `bytes` y `ns` a priorizar. Se comprueban la cabecera de la cola y la posición de inserción. |
| `RETRY_REPORT` | Mantener la cuenta atrás con solicitudes pendientes sin despachar los identificadores simulados. |
| `ASSIGN_REPORT` | Asignar la entrega al proveedor más cercano aunque sea el último registrado. `attempts` cuenta los intentos. `reverseB` y `reverseNs` corresponden a 128 búsquedas inversas. |
| `UPDATE_REPORT` | 128 avisos de actualización de colonia con hasta 512 resolutores de edificio y un filtro que no selecciona solicitudes. |
| `RACK_REPORT` | Contar objetos y pilas en un conjunto de inventarios de estanterías. |
| `RACK_WIRE` | NBT de actualización de una estantería. `lastSlot=-1` identifica la vacía. `wireBytes` es el tamaño del contenido serializado. Se comprueban también las posiciones intermedias. |
| `RACK_INDEX` | 27 tipos de flecha. En modo 0 se extrae y repone una unidad 16 veces. En modo 1 se recarga el inventario guardado. Se cotejan los recuentos con y sin etiquetas y el espacio restante. |
| `RACK_SCAN` | 32 búsquedas de estanterías en un chunk. `indexed` identifica la implementación que usa el índice. |
| `CHEST_REPORT`, `BATCH_REPORT` | Aviso de modificación de un cofre y tandas de 1 o 16 notificaciones con aplicación de cambios pendientes. Modos 0, 1 y 2 corresponden al cofre sin registrar, asociado al edificio y desvinculado. `reads` cuenta accesos al inventario. |
| `HUT_VIEWS`, `HUT_REQUEST` | 16 rondas de consulta con distintos números de contenedores y 32 intentos de satisfacer la siguiente petición abierta. |
| `MODULE_REPORT` | Los modos 0 a 4 consultan configuración, módulo por condición, módulos con tick, ciudadanos asignados y presencia de un módulo. Los modos 5 y 6 usan las nuevas vistas de módulos y residentes. Estas dos filas se comparan con los modos 2 y 3 cuando el consumidor solo lee. |
| `WORKER_RECIPES`, `RECIPE_REPORT` | 16 lecturas del oficio con más recetas y consultas por clave. El modo 0 accede a la colección de recetas y el modo 1 usa el acceso directo. |
| `MATERIALS_REPORT` | Recuento de materiales y preparación de la vista de construcción. Se valida cada cantidad y se compara `legacyOrder` tras reproducir el orden de la 1.0.22. `digest` puede diferir al estabilizar el orden del mapa. |
| `PROTECTION_REPORT` | Comprobaciones de permisos con 1, 10 y 50 colonias y vuelta a una después de descargarlas. |
| `PLACEMENT_REPORT` | 16 cambios de bloque por lote, alternando el orden de las variantes. Modo 0 usa `WorldUtil` y modo 1 la operación de Minecraft. Forma 0 alterna piedra y tierra, forma 1 piedra y aire. Se comprueban el estado final y los navegadores activos. |
| `SAVED_STATE` | Preparar la representación NBT de las colonias en memoria. Modo 0 sin cambios y modo 1 tras marcar la colonia modificada. Se valida el contenido completo. La compresión, escritura a disco y reinicio se evalúan por separado. |
| `PLAN_REPORT` | Plano de Colonial. Los modos 0 a 3 miden la obtención del plano, la localización de la cabaña y dos recorridos consecutivos del volumen. Se comparan las huellas de ambos recorridos y de ambas versiones. |

Las pruebas de rutas y movimiento tienen sus propias tablas. En [rutas.csv](rutas.csv) se contrasta la huella para los destinos deterministas y la tasa de éxito de los aleatorios. En [colisiones.csv](colisiones.csv) se contrastan los desplazamientos y la huella antes de interpretar el coste. Algunas filas corresponden a etapas de desarrollo intermedias y se identifican por su SHA-256.

## Comparación con la compilación de referencia de la rama

Se reinició el servidor para cada conjunto de operaciones. Se contrastaron la 1.0.22 y la 1.0.23 `127ac822` con los mismos lotes. Los tiempos se expresan en microsegundos. Los bytes corresponden a cada lote completo. Los ensayos muestran cuándo se evita trabajo repetido. Las filas con 96 tareas o 50 colonias exploran el crecimiento del coste con el tamaño de la colección.

| Operación | Bytes 1.0.22 → 1.0.23 | µs 1.0.22 → 1.0.23 |
| --- | ---: | ---: |
| Priorizar 96 tareas del repartidor | 3.012.176 → 7.376 | 1.657,1 → 49,4 |
| Asignar con 96 proveedores candidatos | 48.664 → 1.160 | 62,8 → 10,7 |
| 128 avisos con 512 resolutores | 83.968 → 4.096 | 290,1 → 22,0 |
| 16 avisos sucesivos del cofre de un edificio y aplicación de cambios | 3.644.928 → 120 | 1.917,1 → 3,4 |
| Preparar la vista de 96 materiales | 15.992 → 856 | 357,5 → 37,7 |
| Contar existencias en 96 estanterías | 22.080 → 16 | 247,0 → 46,4 |
| Extraer y reponer 16 veces en una estantería | 1.457.896 → 25.600 | 2.471,1 → 137,2 |
| Programar las estanterías de un chunk con 96 barriles, 32 veces | 137.472 → 2.048 | 346,1 → 63,8 |
| Comprobar permiso de colocación 128 veces con 50 colonias registradas | 167.892.992 → 2.048 | 28.717,6 → 75,5 |
| Preparar el guardado de colonia sin cambios | 971.976 → 1.120 | 504,6 → 1,3 |
| Preparar el guardado con la colonia modificada | 1.806.424 → 1.131.232 | 1.506,9 → 887,1 |

- La posición de inserción en la cola grande siguió siendo 92. Al buscar el proveedor con el más cercano registrado en último lugar, los intentos de asignación pasaron de 96 a uno. El ensayo de reintentos con 96 solicitudes pendientes registró 5.832 → 0 B por tick mientras corría la cuenta atrás.
- En el lote de avisos del cofre, las lecturas de casilla bajaron de 432 a cero. Se envían notificaciones de modificación sobre contenido constante y sin solicitudes que resolver. En la vista de 96 materiales, las lecturas pasaron de 2.592 a 27, con 655 unidades de piedra disponibles en ambas versiones. La actualización de red de una estantería vacía pasó de 386 a 116 B y la del ejemplo con la última casilla ocupada de 452 a 236 B.
- La prueba de protección publica eventos de colocación del propietario. Las colonias adicionales aportan receptores y permisos, sin carga de terreno ni trabajadores. Esta fila incluye el efecto del cambio en el bus. Las 128 llamadas artificiales se miden conjuntamente.
- Hubo costes de signo contrario. Consultar el índice de estanterías en un chunk vacío costó 5,3 → 19,0 µs por las 32 llamadas, que incluyen la invocación por reflexión de la sonda en la versión nueva. La vista de un solo material tardó 20,2 → 26,5 µs. El alta y acceso directo a 128 recetas pasó de 10.240 a 13.312 B aunque tardó 20,2 → 11,8 µs. Conviene distinguir el acceso directo de obtener la colección completa antes de cada consulta.

### Planos del estilo Colonial

Para cada tamaño se hicieron seis recorridos de calentamiento y once observaciones. El ensayo obtiene el plano, localiza el bloque principal y después lee todas las posiciones dos veces en el mismo plano. Se verifica que coincidan la posición y la huella, formada con los estados de bloque, la cantidad de entidades y la presencia de datos de entidad de bloque. Coincidieron ambos recorridos de las dos versiones en los tres tamaños.

| Plano | Posiciones | B al localizar el bloque principal | B en el primer recorrido | B en el segundo recorrido |
| --- | ---: | ---: | ---: | ---: |
| Constructor 1 | 5.324 | 2.505.128 → 0 | 212.984 → 405.712 | 212.984 → 24 |
| Almacén 5 | 8.640 | 4.102.280 → 0 | 345.624 → 658.296 | 345.624 → 24 |
| Ayuntamiento 5 | 35.112 | 16.657.464 → 0 | 1.404.504 → 2.676.008 | 1.404.504 → 24 |

En el ayuntamiento, la localización del bloque principal pasó de 13,381 ms a 0,008 ms. La primera lectura completa asignó más objetos, que se reutilizaron después. La segunda lectura pasó de 1,188 a 0,465 ms. Obtener el propio plano siguió costando 11,99 → 12,36 ms y unos 7,8 MB por llamada en este lote. La lectura del archivo y la creación inicial siguen siendo costosas. Los ensayos de solicitudes simultáneas y obsoletas de un edificio verifican además cuándo es correcto compartir la lectura.

En el lote de colocación de 16 bloques con 140 navegadores registrados, alternar piedra y tierra con la función del port pasó de 101.248 a 9.600 B, igual que Minecraft en ese lote. Al alternar piedra y aire se midieron 107.520 → 15.776 B. Los navegadores adicionales corresponden a vacas sin IA añadidas para variar el tamaño del conjunto.

## Progreso de la colonia

### Construcción y reparto

Cada partida usa cuatro cabañas de constructor, un almacén, dos repartidores y dos tipos de materiales. Las cuatro órdenes son independientes y el plano reducido de cada una requiere colocar piedra, roca y quince bloques de hojas. Las construcciones se realizan por la vía normal de la IA. Se registra el momento en que se detecta la necesidad de suministro y se invoca la comprobación de la cabaña. La llegada de cada una de las dos solicitudes se cuenta cuando pasa a `COMPLETED` o `RECEIVED`. Para cerrar la obra se exige que la haya aceptado su constructor, que ya no esté en curso ni en el gestor de órdenes, que figuren las dos entregas y que el mundo contenga los 17 bloques correctos.

Un primer ensayo de desarrollo, `jobs-b1`, se detuvo al cerrar una obra con los 17 bloques colocados y una de las dos entregas sin registrar. El contador original solo miraba `COMPLETED`. Si el constructor ya había recogido el material en el mismo tick, la lectura podía ser `RECEIVED`. El registro de aquel ensayo no incluía el estado final de la solicitud. Se excluyó el ensayo incompleto y se amplió la sonda para aceptar ambos estados y detallar cualquier falta. Los seis ensayos de la tabla superaron la comprobación de materiales, finalización y bloques.

En [obras.csv](obras.csv), `requested`, `stoneAt`, `cobbleAt` y `done` son instantes desde el comienzo del trabajo, en ticks. `stoneTicks` y `cobbleTicks` restan el instante de la solicitud. El ritmo de trabajo se calcula con 1.200 ticks por minuto, hasta acabar el último proyecto en un caso y hasta recibir el último suministro en el otro. El tamaño de las dos colas de reparto se suma cada 100 ticks y cuando termina la tanda. El máximo observado fue cuatro en ambas versiones. Las seis últimas muestras tenían valor cero. El muestreo puede omitir cambios breves entre dos lecturas.

Las tres ejecuciones de cada versión incluyen 12 proyectos y 24 entregas. El p95 de las esperas individuales fue de 685 y 690 ticks, con máximos de 846 y 731. En cada orden se seleccionó el recorrido de construcción una sola vez. El registro `plan-window` pasó de dos apariciones por obra, `new_plan` y `window_refilled`, a una sola, `new_plan`. El contador corresponde a ventanas de trabajo del constructor, no mide lecturas completas desde disco.

Las colas, las solicitudes duplicadas, la recogida física en el almacén y los reintentos ante bloqueo se cubren además en [las pruebas de regresión](pruebas.csv). El muestreo de la cola por sí solo no detectaría una solicitud transitoria duplicada.

### Defensa de una colonia

Los [ensayos de combate](incursion.csv) enfrentan a ocho guardias con espada de piedra y armadura de cuero contra 24 bárbaros en tres anillos. Se crea un evento de incursión en curso y se inscriben los enemigos en él. La IA controla el movimiento, los objetivos, los ataques y el daño. El ensayo se concentra en combate cercano. Las oleadas naturales, los jefes, los arqueros y el desembarco de barcos requieren otros controles.

Cada tick se observan las bajadas de vida de los dos grupos. `strikes` y `counterHits` cuentan pérdidas netas de salud de atacantes y defensores. `engaged` es el mayor número de entidades vivas con objetivo en un tick, contando ambos bandos. `firstStrike` es el primer tick con daño a un bárbaro. `clearedBy` es la **primera muestra cada 50 ticks** sin atacantes vivos. El último enemigo pudo caer hasta 49 ticks antes de esa lectura.

### Diagnósticos de rutas

En [navegacion.csv](navegacion.csv) se recogen los avisos `[AI-NAV] path-summary` de 17 ejecuciones de población, construcción y defensa con el diagnóstico activo. Las 6.416 muestras indicaron un destino alcanzable. Los contadores incluidos en ellas sumaron 8.055 trabajos, sin intentos registrados como aplazados o fallidos. La geometría era plana. En cada ciudadano el diagnóstico espera 100 ticks entre mensajes, o al menos 20 si cambia el resultado. Por eso solo se atribuye al trabajo resumido el resultado de cada línea. El resto puede incluir búsquedas interrumpidas o sustituidas. Las ventanas de rendimiento cuentan los envíos al ejecutor de rutas por separado.

`medianMs` y `p95Ms` miden el cálculo. `receiptMedianMs` y `receipt95Ms` incluyen la cola y el tiempo hasta que el hilo de la entidad recibe el resultado. Un cálculo inferior a un milisegundo puede tardar hasta el tick siguiente en consumirse. Para los destinos imposibles se usan pruebas con obstáculos y los [GameTests de navegación](pruebas.csv).

### Aparición natural de criaturas

Se compararon dos variantes de la pista plana en dificultad normal a medianoche, con un ayuntamiento y un observador sintético. En la primera, el jugador entró en el punto inicial del mundo y la sonda lo llevó a la pista. Los 240 ticks no produjeron ninguna comprobación de aparición en ninguna de las dos versiones. Se conservaron esos ceros en [apariciones.json](apariciones.json), con el estado `no-checks`. La prueba de las celdas se hizo después de esa ventana.

Para la repetición se colocó el punto de entrada en la propia pista y se fijó en cero la dispersión inicial. Se confirmó que el jugador entraba en 6400,5 / 65 / 6401,5 y que no había otras entidades en la plataforma antes de activar las apariciones. Se dejó que el juego decidiera cuándo y dónde generar criaturas, sin invocarlas por comandos. Las apariciones dependen del azar. Los totales siguientes sirven para comprobar el funcionamiento del puente con actividad real. No se usan como parejas de rendimiento del bus.

| Control | 1.0.22 | 1.0.23 |
| --- | ---: | ---: |
| Comprobaciones de posición en la ventana | 111 | 115 |
| Altas de entidades en la ventana, en todo el servidor | 106 | 111 |
| Entidades distintas del jugador en la plataforma al final | 46 | 40 |
| Eventos de servidor / dimensión / jugador en 240 ticks | 480 / 1.440 / 240 | 480 / 1.440 / 240 |
| Altas en la sesión completa según Fabric y el port | 139 / 139 | 144 / 144 |
| Accesos a `post` para posición, B por llamada incluidos los receptores | 139.818,59 | 46,68 |
| Accesos a `post` para alta, B por llamada incluidos los receptores | 140.064,75 | 725,98 |

La segunda pareja completó 464 ticks por sesión con los doce contadores de Fabric y del port iguales y sin fases fuera de orden. La posición se comprueba antes de que Minecraft termine de decidir si genera la criatura. Las altas también cubren otras entidades y lugares. Los dos números no tienen por qué coincidir. El observador sintético aparece como una entrada y cero desconexiones de red en ambos contadores. Las [sesiones con dos clientes](RED.md) comprueban las desconexiones reales. El ensayo demuestra que se distribuyen eventos de aparición natural. No aísla por sí solo el veto dentro de cada edificio protegido.

### Recuperación después de abrir un paso

Se encerró a diez ciudadanos en celdas independientes de un bloque de ancho y cuatro de altura. La primera orden hacia el este produjo diez resultados `NO_PROGRESS` en cada versión. El intento de vuelta al punto de salida no requiere salir de la celda. Se comprobó la posición de cada ciudadano antes de quitar las paredes y después de otros 190 ticks. En ese intervalo se emitió una nueva orden hacia el este para cada uno.

| Control | 1.0.22 | 1.0.23 |
| --- | ---: | ---: |
| Ciudadanos en su propia celda antes de abrir | 10 | 10 |
| Resultados alcanzables registrados al reabrir | 10 | 10 |
| Avanzaron más de seis bloques y siguieron sobre el suelo | 10 | 10 |
| Desplazamiento al este, mínimo / mediana / máximo | 7,96 / 14,64 / 19,49 | 7,25 / 11,50 / 17,99 |

Los [datos de la prueba](apariciones.json) comprueban el movimiento con una orden nueva tras el bloqueo. La distribución de distancias fue inferior en la ejecución de la rama. Esta prueba no determina el tiempo hasta el destino ni garantiza que una orden agotada se reanude sin petición de la IA. Los [viajes completos](viajes.csv) se miden en otra pista, sin celdas.

### Trabajo de los hilos de rutas

En [rutas.csv](rutas.csv) se comparan `route-a4` y `route-w2`. Se midieron 120 rondas de diez trabajos después de 48 de calentamiento. El [ensayo](../../../project/minecolonies/tools/perf/RouteProbe.java) usa una entidad zombi de Minecraft para dar dimensiones y opciones al buscador del port, con tramos de constructor y movimiento a una ubicación. Los ensayos de población y los viajes se hicieron con ciudadanos. Se separa la creación del trabajo en el servidor del cálculo en el ejecutor.

| Objetivo fijo | Nodos visitados / en el camino | B de preparación | B de cálculo | µs de cálculo |
| --- | ---: | ---: | ---: | ---: |
| Próximo | 6 / 6 | 5.832 → 2.152 | 9.968 → 2.208 | 30,6 → 25,8 |
| Diagonal | 471 / 38 | 7.208 → 3.456 | 712.048 → 55.904 | 698,5 → 415,8 |
| Rodear un muro | 505 / 37 | 6.944 → 3.232 | 769.184 → 66.448 | 689,8 → 405,8 |
| Puesto del constructor | 22 / 21 | 6.960 → 3.272 | 42.568 → 8.320 | 43,0 → 29,3 |
| Destino cerrado | 577 / 32 | 5.672 → 2.016 | 871.152 → 73.016 | 779,4 → 447,1 |
| Fuera de alcance | 401 / 30 | 6.840 → 3.352 | 613.752 → 51.000 | 574,7 → 330,5 |

En los seis casos fijos coincidieron en todas las rondas la huella de las coordenadas del camino, la posición final, la cantidad de nodos y el estado de llegada. Los dos últimos devuelven correctamente una ruta parcial. En los recorridos aleatorios se verificaron los límites y la diversidad del destino.

| Búsqueda aleatoria | Destino alcanzable sobre 120 | Destinos distintos | Mediana de visitados | B de cálculo |
| --- | ---: | ---: | ---: | ---: |
| Paseo libre | 120 → 120 | 103 → 92 | 316,5 → 19 | 478.576 → 5.772 |
| En torno a un punto | 120 → 120 | 32 → 32 | 196 → 28 | 303.808 → 8.376 |
| Recinto de 7 × 7 | 0 → 120 | 0 → 18 | 1.025 → 7 | 1.412.984 → 2.112 |
| Patio de 17 × 17 | 7 → 120 | 5 → 54 | 1.025 → 16 | 1.441.748 → 4.448 |

La distancia mínima solicitada de diez bloques no cabía en el recinto pequeño. La corrección acota el objetivo al espacio disponible. Las 120 rutas válidas del recinto terminaron en 18 posiciones distintas y las del patio en 54, con distancias medianas al origen de 3,6 y 9,2 bloques. En el paseo libre hubo menos destinos distintos en la ejecución nueva. Se midió una mediana de 12,2 → 12,0 bloques al origen.

La suma del tiempo de CPU de los trabajos en las 1.200 llamadas medidas fue de 859,4 → 265,6 ms (`cpuMsTotal`). El contador de Windows avanzaba a saltos de 15,625 ms, por lo que las lecturas individuales pueden ser cero aunque haya trabajo. Los tiempos `workerNs` proceden del reloj de alta resolución. Se excluye la espera para recibir el resultado en la entidad.

### Colisión y cruce de chunk

Cada lote ejecuta 512 movimientos de un ciudadano sobre piedra con el escalón automático desactivado. La prueba de marcha alterna cuatro avances y cuatro retrocesos de 0,24 bloques, con gravedad. Se repite cerca de un límite de chunk, con una pared al este y finalmente con componente vertical únicamente. Durante las 45 repeticiones de calentamiento y las 61 medidas se exige mantener el nivel del suelo y la suma de las posiciones X redondeadas a una milésima.

| Lote de 512 movimientos | Bytes asignados | Mediana en ms | p95 en ms |
| --- | ---: | ---: | ---: |
| Marcha | 1.581.144 → 729.936 | 2,355 → 1,953 | 3,709 → 2,969 |
| Cruce de chunk | 1.466.168 → 467.552 | 2,361 → 1,015 | 2,760 → 1,130 |
| Pared | 1.361.192 → 696.816 | 1,559 → 0,997 | 2,314 → 1,689 |
| Reposo | 1.105.920 → 253.952 | 0,900 → 0,294 | 1,520 → 0,308 |

Se compararon `steps-a3` y `steps-b3` de [colisiones.csv](colisiones.csv). Coincidieron las cuatro sumas con la 1.0.22. Para pendientes, líquidos, vallas y superficies parciales hay casos separados entre las pruebas de juego.
