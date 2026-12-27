# Cómo leer las pruebas

Los CSV de esta carpeta usan coma como separador de campos y punto decimal. El [informe](../../PERFORMANCE_1.0.23.md) emplea notación española. Para reconstruir una comparación usa la pareja, el escenario y el lado. La etiqueta `base` identifica el JAR 1.0.22-port de referencia. La etiqueta `23` identifica una compilación de la rama de desarrollo. **El SHA-256 de cada fila identifica qué compilación se midió.** La rama se ensayó por etapas para poder detectar regresiones entre cambios. Los controles del bus llevan sus propias [referencias y versiones](EVENTOS.md).

## Compilaciones de la 1.0.23

- `295720f6` es la compilación usada en los recorridos de cinco escenas de los tres perfiles. En la siguiente se corrigió la previsualización de estanterías. [Cambió una clase del cliente](cambio-cliente.json).
- `127ac822` identifica los ensayos repetidos del dedicado, las dos sesiones con dos clientes, el cambio de versión de la colonia y las últimas parejas de la serie de cinco fases del cliente con IA. El filtro «Antes del ajuste de planos» permite seleccionar solo esas parejas en series que incluyen versiones previas.
- `0cb2be44` es el [JAR de la distribución](distribucion.json). El [detalle de las seis clases modificadas](cambio-planos.json) distingue los cambios de colocación y metadatos de las dos pruebas que se ampliaron. Las dos comparaciones binarias se hicieron leyendo las entradas descomprimidas de los JAR sin contar directorios. Los datos de una versión anterior conservan su SHA original.

### Dos empaquetados con el mismo MineColonies

Las mediciones de la 1.0.23 con 100 residentes, nombres, migración y colocaciones usaron la revisión `48ecf968` de BlockUI 0.0.3-port. Las pruebas finales de arranque en los tres perfiles usan la revisión `eb0dd57f` de la misma biblioteca. Solo varía [TextField.class](cambio-blockui.json) entre las 146 entradas de ambos JAR de BlockUI. El resto de las dependencias se mantiene al empaquetar el nuevo ZIP. En las filas de [nombres](nombres.csv) y [arranques](arranques.csv), `blockuiSHA256` permite contrastar la biblioteca directamente. La huella de MineColonies figura en `jarSHA256`.

## Magnitudes y límites

| Columna | Interpretación |
| --- | --- |
| `scene`, `side`, `samples`, `rate` | Escenario, hilo, número de observaciones y frecuencia medida. Una observación es un tick del servidor o un fotograma del cliente. La frecuencia resulta del intervalo medio entre comienzos. |
| `ms50`, `ms95`, `ms99`, `interval99` | Duración del trabajo dentro de la llamada y percentil 99 del intervalo entre comienzos, en milisegundos. Con el servidor a 20 TPS, un intervalo de 50 ms incluye espera. El analizador ordena los valores y toma el índice entero inferior de la fracción por `n-1`. |
| `msMean`, `msMax`, `over50`, `over50Ms`, `over50BusMs` | Media y máximo de duración dentro de la llamada. Se cuentan los ticks o fotogramas de más de 50 ms y se acumulan dos tiempos en esas llamadas, la duración completa y la parte dentro del bus. Las pausas y esperas que coincidan con el reparto también quedan incluidas. El límite de FPS puede añadir espera dentro de la llamada del cliente. |
| `cpuMs`, `threadMsIncludingGaps`, `processCores` | CPU del hilo dentro de la llamada, CPU de ese mismo hilo incluyendo los huecos entre llamadas, ambas normalizadas por observación, y CPU del proceso en núcleos equivalentes durante la ventana. En ticks cortos el temporizador de CPU de Windows puede registrar ceros o escalones. |
| `threadBytes`, `workerBytesPerTick`, `workerCpuMsPerTick` | Bytes asignados por observación en el hilo medido y, por separado, tráfico y CPU de los hilos de rutas identificados en la captura. Un objeto temporal cuenta aunque se libere inmediatamente. Para interpretar la memoria retenida se usan histogramas fuera de las mediciones. |
| `posts`, `busUs`, `busBytes`, `bytesPerEvent` | Promedio de envíos a través del bus, tiempo en microsegundos y bytes asignados por observación. La última columna divide bytes entre envíos. El reparto incluye a sus receptores y ya forma parte de los totales del hilo. |
| `plans`, `invalidations`, `misses`, `maxPlansOnBuild` | Inserciones, invalidaciones, llamadas a preparar una entrada ausente y tamaño máximo observado al insertar. Una ausencia en caché puede ser la primera aparición de un tipo. El evento se procesa. Sin inserciones, el máximo observado en esa ventana vale cero aunque la caché esté caliente. |
| `paths`, `encodes`, `sends`, `encodedB`, `sentB` | Trabajos enviados al ejecutor de rutas, codificaciones, envíos y bytes antes y después de distribuir a los destinatarios durante toda la ventana. Se cuentan los buffers del canal antes de la compresión del transporte. Un mensaje codificado una vez puede llegar a dos personas. |
| `gcCount`, `gcMs`, `JFR` | Recolecciones y tiempo acumulado de los recolectores de la JVM en la ventana, y activación de Flight Recorder. El registro JFR abarca también transiciones entre escenas. |
| `pcCpuMean`, `pcCpuMax`, `pcFreeMinGiB`, `pcSamples` | Carga media y máxima del equipo, mínimo de memoria física disponible y número de lecturas de entorno en el intervalo de medida con 0,5 s de margen. Son muestras periódicas del PC compartido. Un campo en blanco indica que faltan datos para esa ventana. |

El informe agrupa **175 parejas**. Las ventanas incluidas suman 96.420 ticks de servidor y 66.000 fotogramas de cliente al contar ambos lados de las comparaciones. Una pareja identifica una escena, un hilo y una repetición. Varias parejas pueden proceder del mismo arranque. Las pruebas de compatibilidad de perfiles, los ensayos de operaciones y las muestras de red con dos clientes se informan aparte.

## Controles de progreso

- En población, `0i`, `10i`, `50i` y `100i` dejan actuar a la colonia sin enviar una orden de movimiento desde la sonda. En `10w`, `50w` y `100w` las órdenes para cada individuo cambian de extremo cada 120 ticks. Se muestrea la distancia cada diez ticks. Una orden nueva puede sustituir un destino antes de alcanzarlo. Los recuentos de progreso cubren `progressTicks`, que incluyen el tiempo de pedir el informe.
- En `100t` cada ciudadano debe completar tres recorridos. La siguiente orden espera a que llegue a menos de 1,5 bloques o se agote el plazo de 320 ticks. `arrived`, `timeouts` y los tiempos `travel*` en ticks permiten comprobar si una reducción de CPU perjudica a los viajeros. Los tiempos de viaje se ordenan por duración y usan los índices enteros de la fracción por `n` de recorridos completados en la sonda Java. En las rutas deterministas se comparan también nodos, destino y huella. El patrón aleatorio se contrasta por éxitos.
- En obras se registra el final de las cuatro órdenes y las ocho entregas aunque superen la ventana de CPU. Los ritmos por minuto usan la duración de la tarea completa. En incursiones se comprueban los golpes efectivos, los supervivientes y la primera muestra sin invasores.
- En cliente con población se comprueban cámara, ausencia de menús, ciudadanos vivos y número de entidades observadas. Los contadores de tareas del cliente sirven para comprobar la eliminación de trabajo local redundante. Las decisiones de IA se toman en el servidor.
- El dedicado de población usa un observador sintético que mantiene activa la colonia sin abrir un socket. Para interpretar los envíos se usan los dos clientes del ensayo de red y el cliente de Destiny con servidor integrado.
- Los microensayos de operaciones miden lotes de llamadas y se usan para localizar costes concretos. Sus tiempos no se deben sumar ni extrapolar directamente a un tick completo.

El [código de medida](../../../project/minecolonies/tools/perf) detalla los disparadores, el entorno y la preparación del mundo. La instrumentación usa instancias locales desechables y se queda fuera del ZIP del servidor.
