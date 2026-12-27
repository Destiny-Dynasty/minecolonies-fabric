# Pruebas locales de rendimiento para Fabric 1.20.1

Estas fuentes se compilan fuera de los JAR de distribución. Las sondas crean colonias, bloques y entidades en mundos desechables. Usa una carpeta de juego independiente, sin enlaces a partidas, un servidor local aislado y clientes de prueba. Los JAR generados en `build/perf` pertenecen al laboratorio.

## Preparación

Desde `project/minecolonies`, con el mismo JDK 17, Gradle y caché de Loom de la compilación del port, ejecuta

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=1 -I tools/perf/paths.gradle writePerfPaths
python -B tools/perf/prepare.py
```

El script utiliza el classpath de prueba, compila las sondas con `--release 17` y las remapea a intermediary. Si hay varias cachés de mapeos, indica el `mappings.tiny` de esta compilación con `--mappings`. Se necesitan Python 3.10 o posterior y un JDK completo. Solo `scene.py` requiere `nbtlib`.

- Añade `-javaagent:<ruta absoluta de build/perf/agent.jar>` a la JVM y copia `rec.jar` en `mods`. Usa el lanzador de Fabric con ASM disponible. Para el control del bus basta con esos dos componentes.
- Para los escenarios activos, añade `probe.jar` a `mods`. Activa únicamente la sonda de la prueba mediante las propiedades JVM indicadas más abajo. El fichero `codex-perf-temporary` debe contener la ruta absoluta de la carpeta de juego sin salto de línea.
- Para medir el perfil completo sin las órdenes del servidor, puedes utilizar `probe-client.jar` en lugar de `probe.jar`. Ambos tienen el mismo identificador. Esta variante omite la inicialización de la IA de laboratorio, que depende de búsquedas de ruta que aún no existían en 1.0.1. Utiliza el mismo fichero a ambos lados del ensayo.
- `benches.jar` contiene las pruebas aisladas. Usa el classpath nombrado de `build/perf-runtime.txt` y el nombre de clase del ensayo. Las pruebas de eventos pueden ejecutarse contra los JAR remapeados.

Un ejemplo para preparar una carpeta vacía desde PowerShell

```powershell
$lab = (New-Item -ItemType Directory -Path .\build\perf\ensayo).FullName
[IO.File]::WriteAllText((Join-Path $lab 'codex-perf-temporary'), $lab)
```

## Comparación del bus de eventos

Usa el mismo mundo inicial, modpack, configuración, JDK y cámara en los dos lados. Para aislar el cambio en `MinecraftForge`, prepara una copia del JAR de referencia con sus clases de reparto sustituidas. El script verifica las demás entradas sin comprimir. Rechaza los destinos existentes y los JAR firmados. Conserva las dependencias de la referencia durante los dos ensayos.

```powershell
python -B tools/perf/isolate_dispatch.py $base .\build\perf\control.jar --candidate $candidate
```

Para la API anterior de 1.0.1 usa `--legacy-log-api <ruta de log4j-api-2.19.0.jar>` en lugar de `--candidate`. Esa versión carecía de `receiveCanceled` y siempre entregaba los eventos cancelados. Este modo solo sirve para aislar la reflexión con la política antigua.

1. Espera a que el servidor termine de cargar. Usa `-Dprobe.server=600` para medir 600 ticks o `-Dprobe.client=480` para 480 fotogramas. El valor predeterminado de ambos es 600. Para medir en integrado, crea ambos disparadores en la misma carpeta.
2. Crea en la carpeta de juego un archivo vacío llamado `measure-server` o `measure-client`. Comprueba `PROBE_STARTED` y `PROBE_FINISHED`. Antes de repetir, conserva `measure-*.csv` con nombres nuevos respetando el sufijo `-events.csv`.
3. Alterna el orden entre pares y usa varias JVM independientes. Comprueba el registro, la población viva, las acciones y los tiempos de progreso. Separa las ejecuciones con Java Flight Recorder. Compara muestras de asignación del mismo tipo y duración.
4. Analiza cada CSV principal o varios pares de la misma escena. Usa `--client` para comparar fotogramas con ticks de cliente que dependen del reloj.

```powershell
python -B tools/perf/analyze.py .\a.csv .\b.csv --csv
python -B tools/perf/compare.py --pair .\a.csv .\b.csv --pair .\a2.csv .\b2.csv
```

`compare.py` coteja la cantidad de muestras y los recuentos por clase de evento. Calcula los porcentajes por pareja y la mediana de esos porcentajes. Un porcentaje negativo indica una reducción del valor. Los bytes del reparto incluyen a los receptores y están incluidos en el total del hilo. Los recuentos por clase incluyen eventos anidados. El total imputado al bus solo mide la llamada exterior. Los bytes asignados miden el volumen de objetos creados. La memoria residente es una magnitud distinta. `threadMsIncludingGaps` incluye el trabajo entre callbacks y mitiga la resolución limitada del contador de CPU por tick en Windows. `processCores` expresa segundos de CPU de todo el proceso por segundo de reloj.

Por defecto el comparador rechaza diferencias de eventos fuera de la tolerancia de reloj. En una segunda lectura, `--client --allow-single-sound` permite una diferencia de un único `PlaySoundEvent` y la muestra en `incidentalCounts`. Anota cualquier excepción en la tabla y conserva los recuentos originales. Descarta vistas que cambian a mitad de la captura o presentan pérdidas de instrumentación.

Para localizar el origen de las asignaciones, puedes iniciar JFR después del calentamiento y detenerlo al final de la ventana. La columna de reflexión de `JfrSummary` cuenta muestras de asignación que tienen tanto `EventBus.post` como `getDeclaredMethods`, `Method` o `Arrays.toString` en la pila. El cálculo de pesos descarta el primer peso por hilo porque puede incluir trabajo anterior. Los recuentos de reflexión sí incluyen la primera muestra. Los pesos y recuentos son estimaciones, así que usa el contador por hilo para calcular bytes por evento.

```powershell
jcmd $javaPid JFR.start name=pack settings=profile maxsize=90m 'jdk.ExecutionSample#period=10ms' 'jdk.ObjectAllocationSample#throttle=150/s'
# Al acabar la ventana de medidas
jcmd $javaPid JFR.stop name=pack filename=prueba.jfr
java -XX:ActiveProcessorCount=1 -Xmx192m -cp .\build\perf\benches.jar JfrSummary .\prueba.jfr
```

La ruta de salida de `jcmd` se resuelve en la JVM medida. Para el dedicado se puede usar `settings=profile maxsize=48m` sin personalizar la frecuencia.

## Campo de pruebas

En un servidor local dedicado con `server-ip=127.0.0.1`, mundo de pruebas plano vacío y ningún jugador conectado, fija la misma hora y carga los chunks antes de preparar el escenario. En consola del servidor dedicado usa

```text
gamerule doMobSpawning false
gamerule doWeatherCycle false
weather clear
gamerule doDaylightCycle false
time set 3000
gamerule randomTickSpeed 0
forceload add 6336 6336 6463 6463
execute if loaded 6352 64 6352 if loaded 6448 64 6448 if loaded 6400 64 6400 run say FIELD_LOADED
```

Tras ver `FIELD_LOADED`, crea el suelo y, para las pruebas de población, las paredes exteriores

```text
fill 6352 64 6352 6448 64 6448 minecraft:stone
fill 6352 65 6352 6448 66 6352 minecraft:stone
fill 6352 65 6448 6448 66 6448 minecraft:stone
fill 6352 65 6353 6352 66 6447 minecraft:stone
fill 6448 65 6353 6448 66 6447 minecraft:stone
```

Con `-Dprobe.colony=true -Dprobe.repeat=true` escribe cada instrucción en un temporal y renómbralo a `probe-order`, sin reemplazar órdenes pendientes. Usa una instancia limpia para cada fila.

| Prueba | Instrucciones y comprobación |
| --- | --- |
| Población | `0 idle`, `10 idle`, `10 walk`, `50 idle`, `50 walk`, `100 idle`, `100 walk`. Espera `LOAD_READY`, pide `report`, mide 400 ticks y pide otro `report`. Comprueba ciudadanos, órdenes, destinos y metros. |
| Destinos completos | `100 trips`, luego `report`. Mide 1140 ticks. Exige 300 llegadas y 0 caducidades en `LOAD_TRIPS`. Sus columnas indican llegadas, caducidades, mediana, p95, p99 y máximo en ticks. Cada orden dura hasta quedar a menos de 1,5 bloques o consumir 320 ticks. |
| Construcción | `0 idle`, `construct`, espera `WORK_READY`, `build`. Mide al aparecer `WORK_STARTED`. Espera las cuatro filas `WORK_DONE` y `WORK_COMPLETE` aunque haya terminado la grabación. |
| Incursión | `0 idle`, `guard`, espera `RAID_READY`, `raid`. Comprueba el combate antes de interpretar los tiempos. |
| Colisiones | `steps`. Compara las cuatro filas `WALK_REPORT`, incluidos sus controles de desplazamiento. |
| Inventario y planos | `queue` o `plans`. Recoge los registros de cada operación y coteja cantidades, lecturas y resultados. |

### Persistencia de un escenario grande

Al terminar la ventana y recoger los contadores, ejecuta `save-all flush` en la consola local. Repite tres veces con al menos un segundo de separación. En cada intento usa un reloj monótono para observar el intervalo entre el envío de la orden y la confirmación de guardado. Registra también el intervalo entre las líneas «Saving the game» y «Saved the game». Este segundo intervalo incluye el mundo, los chunks y la lectura de la consola. Verifica el archivo comprimido `world/data/minecolonies_colonies.dat` después de cada confirmación. Contrasta el número de colonias, los edificios, los identificadores de ciudadano únicos por colonia y las identidades de entidad persistentes.

Para comprobar una actualización, termina los recorridos de `100 trips` con la versión de referencia, guarda y cierra el servidor. Mantén el mundo y la configuración de la prueba. Cambia el conjunto de JAR por el de destino y conserva los chunks forzados. Arranca sin la sonda de población. Verifica la cantidad de entidades con `execute if entity @e[type=minecolonies:citizen]` y sus identificadores con `execute as @e[type=minecolonies:citizen] run data get entity @s UUID`. Guarda, cierra y contrasta las entidades con el campo `residentEntity` y los miembros de los equipos de la colonia en `world/data/scoreboard.dat`. Repite el arranque con los mismos JAR para comprobar que la asignación no cambia.

### Rutas deterministas y aleatorias

Para las rutas utiliza solo el suelo, `-Dprobe.routes=true -Dprobe.rounds=120` y los siguientes obstáculos

```text
fill 6408 65 6393 6408 68 6407 minecraft:stone
fill 6415 65 6415 6419 68 6419 minecraft:stone
fill 6416 65 6416 6418 68 6418 minecraft:air
```

Crea `measure-routes` y espera el cierre de `routes.csv`. Se descartan 48 rondas. Comprueba destino, longitud y huella de la ruta para las búsquedas deterministas. En los recorridos aleatorios comprueba el éxito y la distribución.

## Cliente

`python -B tools/perf/scene.py $lab` crea `saves/Probe` una sola vez y prepara funciones en el espacio `probe` para comparar la misma escena con el pack resuelto. Para poblaciones usa `--population` y activa `-Dprobe.integrated=true -Dprobe.colony=true` en la JVM del cliente. En este modo solo se aceptan las órdenes de población y `report`. Para pruebas de dos observadores en servidor local utiliza `-Dprobe.scenario=true` y `scenario-order` en el servidor. `-Dprobe.clientControl=true` habilita `client-order` y `client-result` en cada cliente de laboratorio. El cliente de prueba registra también el estado de la interfaz para detectar menús o desconexiones durante las mediciones.

### Escenas y controles

Abre el mundo `Probe` con la resolución, la cámara y los ajustes del ensayo. `PERF_WARM` precede al calentamiento. En cada aviso `PERF_EMPTY`, `PERF_TOWN`, `PERF_CROWD`, `PERF_AWAY` y `PERF_EXTRA` crea ambos disparadores y espera los CSV de 480 fotogramas y 264 ticks. Rechaza las ventanas que alcancen el cambio de escena siguiente. El poblado artificial tiene doce casas y 48 entidades vanilla. Para medir ciudadanos reales se usa el escenario de población por separado. Con `--population`, tras preparar el suelo, envía órdenes como `100 walk` por `probe-order` y pide `population` al cliente para verificar la escena y las entidades que recibe.

Usa el mismo mecanismo de escritura temporal y cambio de nombre para `client-order` y `scenario-order`. Lee las líneas nuevas de `client-result` y espera el acuse `ACK` antes de enviar otra instrucción. La sonda del cliente se detiene ante un error.

El servidor local con las tres dimensiones de Minecraft admite además `-Dprobe.audit=true` junto con `-Dprobe.scenario=true`. La sonda comprueba el orden de las fases y compara los receptores del port con los callbacks directos de Fabric. Al apagar el servidor, busca `SCENARIO_AUDIT`. El primer número debe ser cero y los dos vectores deben coincidir. Por orden, son inicio y fin del servidor, inicio y fin de cada dimensión (mundo principal, Nether y End), jugadores al final del tick, altas de entidades, conexiones y desconexiones. No se debe activar este control en servidores con dimensiones adicionales.

| Control | Ensayo |
| --- | --- |
| `worldhook`, `scroll` | En el menú, comprueba el estado de mundo, el desplazamiento de listas largas, las filas recicladas y los residuos de la plantilla XML. |
| `population`, `labels` | Con una colonia cargada, comprueba la cámara, el padrón y las tareas locales. La segunda orden devuelve el número de ciudadanos cargados, cuántos tienen el nombre permanente y cuántos ofrecen interacciones visibles. Usa mundos nuevos con `[gameplay] alwaysrendernametag` activado y desactivado para comparar. |
| `connect <puerto>`, `leave`, `report`, `exit` | Conexión a 127.0.0.1, regreso al menú, estado y cierre del cliente. |
| `start`, `report`, `guard`, `combat` | En el dedicado de dos jugadores, prepara el campo anterior con el punto de aparición en 6400 65 6414. Conecta primero a `ProbeOwner` y después a `ProbeObserver`. Activa `-Dprobe.scenario=true` en los tres procesos. Comprueba los encargos, la obra y los golpes en el registro del servidor. |
| `rename <nombre>`, `claims` | Comprueba vistas de los dos jugadores, la frontera, los cambios de dimensión y el regreso. Repite tras reiniciar el servidor. |
| `shelves`, `change` | Envía cada orden primero al servidor y después a los clientes. Comprueba los lados de las estanterías y la actualización del artículo expuesto. Cada cliente también contrasta el número de caras de las cuatro variantes visibles sin entidad de bloque con el modelo base mediante un contexto ajeno a Indigo. Busca las líneas `PREVIEW_RACK`. |
| `sample-begin`, `sample-partial`, `sample-end` | Después de la prueba de combate, ejecuta en el servidor una orden cada vez. Consulta en cada cliente `inventory <id> <casilla>` con los valores de `SCENARIO_INVENTORY`. Espera a que los dos clientes vean 7, 3 y 0 fragmentos de amatista, respectivamente. La prueba usa inserción y extracción reales sin forzar una actualización de red. La respuesta incluye también las identidades locales de la vista y el inventario y el tamaño del inventario. |
| `maps`, `mapshow`, `mapzoom`, `mapoff`, `unmap` | Instala cuatro mapas en el servidor, abre, cambia la escala 48 veces y cierra en el cliente. Retira los mapas en el servidor. Comprueba pérdidas de texturas, discontinuidades y errores GL. |
| `looks` | Comprueba la reutilización de modelos y los cambios de textura cuando varían los metadatos. |
| `planwatch`, `planshow`, `planmove`, `planturn`, `planmeter`, `planpixels`, `planvisible`, `planclose` | Instala un pack de prueba sincronizable llamado `ColonyBenchShared` que contenga `fundamentals/builder1.blueprint`. Activa la vista del observador antes de abrir la del propietario. Comprueba identidad, posición, rotación, píxeles y retirada. Para los tiempos de la vista previa se descartan los primeros 16 de 96 fotogramas. |

Detén los procesos de prueba antes de retirar la carpeta desechable. Conserva las métricas, los hashes de los JAR, la configuración y cualquier evidencia de un fallo pendiente. Los resultados y las limitaciones de la campaña se describen en [el informe de la versión](../../../../docs/PERFORMANCE_1.0.23.md).

## Informe interactivo sin conexión

Ejecuta `python -B tools/perf/test_metrics.py` para comprobar los cálculos de percentiles y tasas, el tratamiento de los contadores de ventana y los filtros de emparejamiento.

Desde `project/minecolonies`, ejecuta `python -B tools/perf/report.py` para regenerar [informe.html](../../../../docs/performance/1.0.23/informe.html) con los CSV de la rama. Solo necesita la biblioteca estándar de Python y se abre directamente en el navegador. También admite una carpeta de CSV como primer argumento y `--output ruta.html` para cambiar el destino. Los enlaces a las tablas y los documentos usan rutas relativas a la carpeta del informe.

Ejecuta `python -B tools/perf/medians.py` para reconstruir [las tablas de medianas](../../../../docs/performance/1.0.23/MEDIANAS.md). Ambos informes emparejan las filas por lado, escenario y número y comprueban que las condiciones disponibles coincidan. Para el ensayo de nombres exigen los mismos JAR de distribución y de medida. La selección de la versión final compara el SHA-256 completo del JAR de prueba con el manifiesto de distribución.

Cada fila representa una escena. Elige un lado, una medida y luego una fila para ver los valores de cada ejecución. Cuando hay grabaciones JFR o varias compilaciones, puedes limitar las mediciones en el selector de la derecha. La prueba de la colonia de Destiny muestra por defecto las ventanas sin JFR. El generador descarta las ventanas excluidas por el protocolo y detecta duplicados, parejas incompletas o recuentos de muestras desiguales. La variación se calcula dentro de cada pareja antes de resumir sus porcentajes.
