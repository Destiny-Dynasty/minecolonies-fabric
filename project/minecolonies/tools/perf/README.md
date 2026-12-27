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

### Control de la distribución y migración

Para repetir [la verificación final](../../../../docs/performance/1.0.23/verificacion.csv), prepara dos veces el mismo mundo vacío, sin las fases de 0 a 50. Con el diagnóstico de IA desactivado, usa `100 idle` y `100 walk` con los 400 ticks y los dos informes de cada fase. Guarda y cierra la referencia antes de cambiar los JAR.

En otro arranque del mundo de la 1.0.22, retira los agentes y las sondas y deja únicamente los seis JAR de distribución. Conserva el terreno forzado y la configuración. Anota los UUID originales en los chunks de entidades y su relación con los identificadores de colonia y habitante. Al arrancar espera a que haya 100 ciudadanos.

```text
execute if entity @e[type=minecolonies:citizen]
execute as @e[type=minecolonies:citizen] run data get entity @s UUID
save-all flush
stop
```

Compara los UUID vivos, los guardados en entidades, las entradas del equipo en `data/scoreboard.dat` y el campo `residentEntity` de `data/minecolonies_colonies.dat`. Repite en un segundo arranque. El escenario usa una colonia en el supramundo y comprueba identificadores, oficios, nombres y edificios tras el cierre.

### Apariciones nocturnas y paso bloqueado

En una copia nueva de la pista sin paredes exteriores, usa las opciones `-Dprobe.colony=true -Dprobe.scenario=true -Dprobe.audit=true -Dprobe.server=240` y el JAR completo de la sonda. Estas dos comprobaciones se ejecutan fuera de las mediciones de población. Sirven para provocar de verdad las llamadas de aparición y para observar el comportamiento tras retirar un obstáculo.

1. Para activar la aparición natural, prepara el punto de entrada con `gamerule spawnRadius 0` y `setworldspawn 6400 65 6401` antes de crear al observador. Fija `time set midnight` y `difficulty normal`. Envía `0 idle` a la sonda de colonia. Al obtener `LOAD_READY 0 false`, usa `gamemode creative BenchColony` y vuelve a fijar medianoche.
2. Crea `measure-server`. Tras `PROBE_STARTED` activa `gamerule doMobSpawning true`. Al recibir `PROBE_FINISHED` desactívalo y cuenta las entidades que quedan en el campo con `execute if entity @e[type=!minecraft:player,x=6352,y=65,z=6352,dx=96,dy=8,dz=96]`. El CSV debe incluir comprobaciones de posición, altas y las dos fases de cada tick del servidor y de sus tres niveles.
3. Para reproducir el ensayo de celdas, repite la preparación en otro mundo dejando el punto de entrada original. La sonda traslada al observador a la pista y no se exige que aparezcan criaturas en esa variante. Usa `difficulty peaceful` y `time set 3000`. Ejecuta `fill 6373 65 6385 6393 68 6387 minecraft:stone`. En cada X par de 6374 a 6392, abre una celda vertical con `fill X 65 6386 X 68 6386 minecraft:air`. Envía `10 walk`.
4. Cuando aparezca `LOAD_READY 10 true`, anota las posiciones mediante `execute as @e[type=minecolonies:citizen] run data get entity @s Pos`. Retira los obstáculos con `fill 6373 65 6385 6393 68 6387 minecraft:air`. Pide `report` hasta que hayan pasado al menos 190 ticks desde la lectura inicial. Compara las posiciones por ciudadano, el avance hacia el este, la altura y los diagnósticos de ruta antes y después.
5. Restaura la dificultad del mundo de laboratorio, guarda y cierra. Comprueba el vector `SCENARIO_AUDIT`. El observador sintético no establece una conexión de red real. La prueba con dos jugadores valida las entradas y salidas de clientes.

### Persistencia de un escenario grande

Al terminar la ventana y recoger los contadores, ejecuta `save-all flush` en la consola local. Repite tres veces con al menos un segundo de separación. En cada intento usa un reloj monótono para observar el intervalo entre el envío de la orden y la confirmación de guardado. Registra también el intervalo entre las líneas «Saving the game» y «Saved the game». Este segundo intervalo incluye el mundo, los chunks y la lectura de la consola. Verifica el archivo comprimido `world/data/minecolonies_colonies.dat` después de cada confirmación. Contrasta el número de colonias, los edificios, los identificadores de ciudadano únicos por colonia y las identidades de entidad persistentes.

Para comprobar una actualización, termina los recorridos de `100 trips` con la versión de referencia, guarda y cierra el servidor. Antes de actualizar, lee los campos `colony`, `citizen` y `UUID` de las entidades `minecolonies:citizen` en los datos Anvil de `world/entities/r.12.12.mca`. Esta región abarca la pista de la prueba. Comprueba que haya exactamente 100 pares diferentes de colonia y ciudadano y 100 UUID. Mantén el mundo y la configuración de la prueba. Cambia el conjunto de JAR por el de destino y conserva los chunks forzados. Arranca sin la sonda de población. Verifica la cantidad de entidades con `execute if entity @e[type=minecolonies:citizen]` y sus identificadores con `execute as @e[type=minecolonies:citizen] run data get entity @s UUID`. Guarda, cierra y contrasta las entidades con el campo `residentEntity` y los miembros de los equipos de la colonia en `world/data/scoreboard.dat`. Vuelve a leer la región tras cada cierre. Contrasta cada par de colonia y ciudadano contra su UUID original, y conserva solo los recuentos agregados. Repite el arranque con los mismos JAR para comprobar que la asignación no cambia.

### Comprobación de los planos de distribución

Con `nbtlib` instalado ejecuta `python -B tools/perf/check_huts.py build/libs/minecolonies-fabric-1.20.1-1.0.23-port.jar`. Se lee el JAR sin extraerlo. El control recorre los planos de MineColonies, verifica la posición y el bloque del ancla de cabaña y compara el nivel del nombre con el de los metadatos. El informe separa los planos que solo contienen edificios secundarios y los que requieren inferir el ancla. La comprobación de portales se ejecuta por separado con `python -B tools/perf/check_nether.py`.

### Persistencia en el JAR remapeado

En el servidor local desechable añade el módulo `fabric-gametest-api-v1` del entorno y activa estas propiedades de la JVM. Crea un mundo plano independiente del escenario de población.

```text
-Dfabric-api.gametest.command=true
-Dminecolonies.persistence-tests=true
-Dminecolonies.citizen-interaction-tests=true
-Dminecolonies.creative-placement-tests=true
```

Usa el mismo mundo en los cuatro arranques. Espera el éxito de cada prueba antes de la siguiente. En cada fila guarda con `save-all flush`, apaga con `stop` y comprueba el cierre. Las órdenes se ejecutan desde la consola local del servidor.

| Inicio | Orden o secuencia de órdenes |
| --- | --- |
| 1 | `execute positioned 0 80 0 run test run claims_prepare` |
| 2 | `execute positioned 0 80 0 run test run claims_verify` y `execute positioned 32 80 0 run test run claims_mixed_roundtrip` |
| 3 | `execute positioned 0 80 0 run test run claims_remove` |
| 4 | `execute positioned 0 80 0 run test run claims_verify_removed` y `execute positioned 32 80 0 run test run citizen_right_click` |

Para el control de colocación en el cuarto inicio ejecuta además `execute positioned 1056 80 0 run test run creative_miner_pretty`, luego `execute positioned 2080 80 0 run test run creative_miner_complete` y por último `execute positioned 4128 80 0 run test run creative_miner_pretty_2`. El modo `Pretty` protege el suelo válido y registra la mina con el estilo, plano, reflejo y nivel correspondientes. El modo `Complete` conserva el esquema en bruto y sus marcadores. Comprueba los registros de los lectores de planos además del resultado de las pruebas.

Para verificar también las etiquetas, ejecuta `execute positioned 3104 80 0 run test run minecoloniesgametests.citizennametagschecktheplayerbeforeconsumption` antes del último guardado. Después del cierre busca en `world/data/minecolonies_colonies.dat` un solo residente cuyo nombre termine en ` Jr` y tenga el campo `residentEntity`.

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

Ejecuta `python -B tools/perf/medians.py` para reconstruir [las tablas de medianas](../../../../docs/performance/1.0.23/MEDIANAS.md). Ambos informes emparejan las filas por lado, escenario y número y comprueban que las condiciones disponibles coincidan. Para el ensayo de nombres exigen los mismos JAR de distribución y de medida. El filtro anterior al ajuste de planos usa el SHA-256 completo de la compilación registrada en [cambio-planos.json](../../../../docs/performance/1.0.23/cambio-planos.json). El control adicional con 100 ciudadanos y los ensayos de nombres usan el JAR distribuido.

Tras regenerar los CSV, ejecuta `python -B tools/perf/verify_results.py` para comprobar los controles de esta entrega sin abrir Minecraft. Contrasta el JAR usado en cada escenario, el historial de clases distintas entre compilaciones, cuatro arranques con el JAR de distribución, las fases de Fabric y las asignaciones del bus en cada pareja admitida. Comprueba también las llegadas, las entregas, la población, el combate, las etiquetas y las identidades guardadas. La prueba de dos clientes se coteja contra los contadores recogidos antes y después del reinicio. Este control comprueba la coherencia del informe. Para detectar cambios al modificar el código hay que repetir los escenarios con los JAR nuevos.

Para comprobar una copia del ZIP original de 1.0.23 sin extraerla ni instalar nada, pasa su ruta mediante `--bundle`. El verificador usa el tamaño y el SHA-256 de la distribución y de cada uno de los seis JAR. Comprueba también la lista completa de archivos en `mods/`. Si has vuelto a generar o comprimir el archivo puede cambiar el hash de la distribución.

```powershell
python -B tools/perf/verify_results.py --bundle .\build\distributions\minecolonies-fabric-1.20.1-1.0.23-port-server-mods.zip
```

Para comprobar una instalación existente en modo de solo lectura, pasa `--mods` seguido de la ruta del directorio de mods. Puedes combinarlo con `--bundle`. Por ejemplo, desde `project/minecolonies` para una instalación local de pruebas,

```powershell
python -B tools/perf/verify_results.py --mods 'C:\Minecraft\Instancia de prueba\mods'
```

El control lee los identificadores de Fabric de los JAR de primer nivel aunque hayan cambiado de nombre. Requiere los cinco JAR del port y una sola de las dos compilaciones ensayadas de Fabric API, 0.92.2 del ZIP o 0.92.12 de Destiny. Compara versiones, tamaños y SHA-256 con los archivos de esta entrega. Un resultado distinto indica que los archivos difieren de los medidos. Puede haber otras compilaciones compatibles. Se muestran aparte otros identificadores repetidos. Se omiten los respaldos en subcarpetas, las dependencias anidadas dentro de otros JAR y los archivos `.disabled`. El control no resuelve las dependencias de los demás mods ni inicia Fabric.

Cada fila representa una escena. Elige un lado, una medida y luego una fila para ver los valores de cada ejecución. Cuando hay grabaciones JFR o varias compilaciones, puedes limitar las mediciones en el selector de la derecha. La prueba de la colonia de Destiny muestra por defecto las ventanas sin JFR. El generador descarta las ventanas excluidas por el protocolo y detecta duplicados, parejas incompletas o recuentos de muestras desiguales. La variación se calcula dentro de cada pareja antes de resumir sus porcentajes.
