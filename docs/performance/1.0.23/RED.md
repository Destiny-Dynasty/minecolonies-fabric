# Dos jugadores, planos y persistencia

## Red del servidor dedicado

El servidor local de Minecraft 1.20.1 se enlazó a `127.0.0.1` con puerto efímero y RCON desactivado. Para el ensayo de dos clientes se usó un inicio local sin autenticar. Se restauraron después los ajustes de autenticación del entorno. Se reutilizó la instalación de laboratorio con Java 17, Fabric Loader 0.15.11 en el dedicado y 0.19.5 en los clientes. El límite de heap fue 1.616 MiB en el servidor y 1.584 MiB en cada cliente con dos procesadores visibles por JVM. Se limitaron los clientes a 640 × 400 y 20 FPS. Las pruebas de renderizado del pack completo se detallan en [Cliente](CLIENTE.md).

La [sesión con la compilación `127ac822`](sesion.json) es `pair10`. Las [ventanas individuales](observadores.csv) incluyen otra sesión anterior de desarrollo, `pair7`, con menos sondas. Son verificaciones funcionales de la rama en distintas etapas. No se emparejan como un ensayo de mejora contra 1.0.22.

### Mediciones de la versión de entrega

| Fase del dedicado | TPS | MSPT p50 | p95 | p99 | Máx. | B/tick del hilo | Codificaciones | Envíos | B enviados |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Obra y reparto | 20 | 1,618 | 2,464 | 6,283 | 19,913 | 182.753 | 35 | 70 | 182.114 |
| Fin de combate y vigilancia | 20 | 1,460 | 2,004 | 2,523 | 8,070 | 161.438 | 15 | 30 | 47.956 |
| Un jugador en el Nether | 20 | 1,546 | 2,343 | 5,619 | 16,516 | 287.487 | 26 | 26 | 19.320 |

Cada fila abarca 480 ticks del dedicado. La ventana simultánea de cada cliente abarca 220 fotogramas. En la primera fase, 91.057 B codificados dieron lugar a 182.114 B distribuidos a los dos observadores. La segunda fase, identificada como `still`, incluye el golpe final del guardia, la muerte y un alta de entidad. La tercera arranca después de cambiar de dimensión. Justo antes de empezar, el servidor registró un retraso de 3.040 ms al entrar al Nether. La sesión anterior también registró una demora de 4.377 ms en esa transición. El tiempo de transición queda fuera de la medición estable. No se ha aislado cuánto corresponde al terreno, a Minecraft o al port.

Los dos jugadores entraron antes de crear la colonia. Ambos vieron el nombre inicial y el nombre nuevo, tras una única modificación. El constructor terminó los 17 bloques en 1.042 ticks. El repartidor completó las dos solicitudes en 279 ticks desde la petición. El guardia acertó tres golpes y derrotó al enemigo. El número de observadores pasó de dos a uno al separarlos por dimensión, volvió a dos al regresar y bajó a cero al desconectar a ambos. Se verificó el cambio de propietario de la parcela bajo jugadores inmóviles, la previsualización y la recuperación de los límites.

### Inventarios y vistas

Se insertaron siete fragmentos de amatista en una casilla libre del guardia. Después se retiraron cuatro y por último los otros tres. Los dos clientes observaron **7 → 3 → 0** en la misma casilla de un inventario de 27 posiciones. Se mantuvieron los identificadores de objeto de cada vista y de su inventario a lo largo de las tres lecturas. La sonda de servidor no solicitó sincronizaciones extra. Los tiempos hasta leer ambos acuses fueron 3,14, 2,66 y 2,24 segundos, incluido el sondeo de cada cliente. Esto comprueba la sincronización eventual. La actualización no es instantánea.

El mapa mostró cuatro teselas. Tras 48 cambios de escala mantuvo la textura de referencia, las uniones de las teselas y un estado de OpenGL sin errores. El coste de actualizar el mapa fue de 63,6 µs de mediana y 121,8 µs en p95 por cambio, con 9.800 y 9.952 B asignados respectivamente. Al cerrarlo y retirar los mapas se comprobó que la vista quedó vacía.

### Plano compartido y estanterías

En la primera ejecución ampliada, `pair8`, ambos clientes se cerraron al intentar mostrar una estantería del plano. El adaptador de Indigo esperaba su contexto interno y recibió el de Structurize. Se detuvo la cadena de pruebas, se [corrigió el modelo](REVISION.md) y se repitió la sesión desde el principio. Los recuentos de la ejecución interrumpida no figuran como sesiones aprobadas.

- Los dos clientes mostraron el plano del constructor del pack de pruebas, que contenía además un archivo de 1.030.000 bytes para ejercitar la fragmentación. El pack personal de igual nombre mantuvo su contenido. El observador recibió el desplazamiento de un bloque, la rotación de 90° y la retirada. En las tres posiciones la identidad local del plano fue la misma.
- La sonda comparó el framebuffer antes y después de dibujar fuera de las mediciones. Cambiaron 27.427 y 27.114 píxeles de 256.000. Tras el giro cambiaron 46.996 y 46.403, sin errores de OpenGL. Este control detecta una vista vacía. No certifica por sí solo la corrección de cada textura.
- Tras descartar los primeros 16 de 96 fotogramas, el dibujo medido costó 0,224 y 0,213 ms de mediana por cliente, con 119.280 y 124.976 B asignados por pasada. El primer dibujo necesitó 4,91 y 16,20 ms. La vista con geometría reutilizada sigue teniendo un coste por fotograma.
- En un contexto sin datos de entidad de bloque, las estanterías individuales vacía y llena generaron las 32 y 104 caras previstas. Las dobles generaron 50 y 194. Con inventarios reales se comprobó también la textura de diamante de la individual y el cambio de oro a esmeralda en la doble.

### Entradas, salidas y recargas

La sonda registró de forma independiente los eventos nativos de Fabric y los entregados por el port. Las [cuentas de la sesión](sesion.json) coincidieron en todos los puntos observados.

| Tramo | Inicios y finales del servidor, por fase | Inicios y finales de cada dimensión, por fase | Fin de tick del jugador | Altas de entidades | Entradas | Salidas |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Sesión completa | 4.794 | 4.794 | 6.927 | 77 | 13 | 13 |
| Reinicio | 179 | 179 | 137 | 22 | 2 | 2 |

El contador de cada dimensión se contrastó por separado para el mundo principal, el Nether y el End. Tras diez reconexiones y tres recargas de datos, ambos clientes recuperaron la colonia renombrada, los tres ciudadanos, los cinco edificios y los 17 bloques. No reapareció la orden terminada. Los dos clientes, el servidor y su reinicio devolvieron código 0. La configuración local de cada cliente conservó su huella.

Los [histogramas después de GC](recargas.csv) se tomaron fuera de las ventanas cronometradas, con los clientes de vuelta en el menú. Se compararon las vueltas 0, 1, 3, 5, 7 y 10. En `pair10` hubo 67 suscriptores del bus de cliente y 58 del servidor en las seis lecturas. Las entradas de reparto fueron 46 en el cliente y 96 → 98 en el servidor, estables desde la primera vuelta. Hubo cuatro bandejas de fragmentos por proceso. La cuenta de clases cargadas pasó de 26.393 a 26.445 en el cliente y de 25.903 a 25.923 en el servidor.

En el servidor hubo siempre tres dimensiones y una colonia. Los objetos de jugador pasaron de dos a uno. En una captura anterior con dos jugadores aún presentes, la ruta de referencias fuertes pasaba por la lista pasiva de entidades de Minecraft (`EntityTickList.passive`). En el menú del cliente hubo un mundo y un jugador local en la primera lectura y dos de cada uno desde la primera reconexión hasta la décima. El ensayo anterior sin la vista ampliada de planos registraba un mundo. Un recuento estable no descarta retención de datos de una conexión anterior.

### Repetición y rastreo de memoria

En la [segunda ejecución de `127ac822`](sesion-repetida.json), `pair11`, la entrega volvió a completarse en 279 ticks y la obra en 1.064. Ambos jugadores recibieron las actualizaciones de inventario, el plano y su giro. La mediana de dibujo de cada cliente fue de 0,190 y 0,185 ms. Los tres escenarios de 480 ticks mantuvieron 20 TPS. Se volvió a observar una demora de 2.850 ms durante la transición al Nether. Los contadores del port volvieron a coincidir con los de Fabric en 4.916 ticks antes de reiniciar y 184 después. El servidor salió con 13 entradas y 13 salidas. En el reinicio hubo dos de cada una.

Después de desconectar a los clientes en esta repetición, el servidor pasó de dos objetos de jugador en la lectura inicial a ninguno en la primera vuelta y se mantuvo así. En el menú del propietario se reprodujo la subida de un mundo a dos y se conservaron ambos hasta la décima vuelta. Al terminar se tomó una captura HPROF de objetos vivos en ese cliente. El recorrido partió de las raíces de la JVM y los campos estáticos de las clases cargadas. Se excluyó el campo `Reference.referent` para no contar referencias débiles, blandas o fantasma como fuertes.

| Ruta examinada | Observación |
| --- | --- |
| `LevelRenderer.context` → `WorldRenderContextImpl.entity` | El contexto de Fabric conservaba al jugador local y, a través de él, un mundo. |
| `LevelRenderer.context` → `WorldRenderContextImpl.world` | El mismo contexto retenía el segundo mundo. |
| Hilo de renderizado de terreno → `TerrainRenderContext.chunkInfo` → `ChunkRenderInfo.blockView` | Al omitir las salidas del contexto anterior, quedó una ruta al segundo mundo a través de la región de renderizado de Indigo. |
| Omitiendo las salidas de ambos contextos | No se encontró otra ruta fuerte hasta ninguno de los dos objetos `ClientLevel` ni hasta las dos instancias de `ColonyView`. |

El análisis se limitó a ese estado y a las versiones de Fabric e Indigo del laboratorio. Se mantuvo el comportamiento de las bibliotecas externas. El ensayo descarta un crecimiento continuo **en esas diez vueltas** y conserva como incidencia la retención observada en el menú. Los histogramas, las cuentas y las rutas relevantes se resumen aquí. Se eliminó el volcado de memoria después de analizarlo.

## Guardado y cambio de versión

Se usaron copias desechables con generación de criaturas desactivada y carga fija del terreno de prueba. Se verificaron cuatro escrituras por ejecución mediante `save-all flush` fuera de la medición de ticks. El primer guardado siguió a la carga del escenario. Los siguientes se solicitaron dejando pasar un segundo desde la respuesta anterior.

En [guardados.csv](guardados.csv), `flushMs` es la diferencia entre la recepción de las líneas de inicio y final de guardado y `roundTripMs` va desde la petición de consola hasta el acuse. El primero incluye el guardado de todo el servidor y la latencia del registro. El segundo incluye además la espera para procesar el comando. Ninguno mide de forma aislada la escritura de MineColonies. Se volvió a leer de disco el archivo comprimido de colonias tras cada acuse. `size` corresponde a los bytes de ese archivo. Los recuentos `uniqueIds` distinguen la pareja colonia y ciudadano. Los campos `uuids` y `uniqueUUIDs` cuentan los identificadores de entidad persistidos por el port. La versión 1.0.22 conserva el UUID en los datos de la entidad de Minecraft y carece de ese campo adicional en el registro de habitantes.

| Partidas y momento | Por versión | Duración mediana 1.0.22 → 1.0.23 | Duración máxima | Petición a respuesta, mediana |
| --- | ---: | ---: | ---: | ---: |
| Todas, primera escritura | 7 | 60,13 → 62,14 ms | 73,37 → 68,53 ms | 75,75 → 74,75 ms |
| Todas, siguientes | 21 | 25,80 → 26,00 ms | 32,41 → 43,31 ms | 42,80 → 44,53 ms |
| Solo 100 residentes, primera escritura | 3 | 61,92 → 65,18 ms | 62,24 → 65,45 ms | 75,75 → 74,75 ms |
| Solo 100 residentes, siguientes | 9 | 29,39 → 31,19 ms | 32,41 → 43,31 ms | 69,96 → 64,13 ms |

En las 56 lecturas coincidieron los habitantes con los identificadores únicos de la colonia. La 1.0.23 tenía además tantas identidades de entidad distintas como residentes. Con 100 residentes, la mediana del archivo comprimido en el primer guardado pasó de 11.471 a 13.442 B. El coste adicional es compatible con persistir las identidades. El resto de los datos del mundo y la compresión también pueden variar. Aquí no se observó una aceleración sistemática del guardado completo y todas las primeras escrituras superaron los 50 ms. Las tres repeticiones sobre cada partida comparten estado y cachés. Un guardado forzado de todo el servidor no equivale al guardado ordinario de una colonia.

### Actualización de una colonia con 100 residentes

En [migracion.json](migracion.json) se recoge la prueba de actualización del mundo de los 300 viajes `trip-a2`. Se cerró el servidor de la 1.0.22 y se conservaron su partida y configuración. Se leyeron los datos de los 100 ciudadanos de la región de entidades antes de cambiar la versión. Se usaron los seis JAR de la compilación `127ac822` verificados por SHA-256 y se hicieron **dos inicios independientes** del dedicado, sin sondas de Minecraft ni agente de perfilado.

| Control | Antes | Primer inicio 1.0.23 | Segundo inicio 1.0.23 |
| --- | ---: | ---: | ---: |
| Entidades guardadas y UUID distintos | 100 | 100 | 100 |
| Mismos UUID asociados a los mismos números de colonia y ciudadano que en la partida inicial | 100 | 100 | 100 |
| Campo `residentEntity` guardado en la ficha de ciudadano | 0 | 100 | 100 |
| Identificadores UUID en el equipo de la colonia | 0 | 100 | 100 |
| Miembros del equipo | 100 | 100 | 100 |

En cada inicio se esperó a que el juego cargase las entidades. Se contrastaron los 100 UUID consultados a través de la consola con los del archivo de colonias, la región de entidades y el equipo del marcador. En el primer inicio, `retainedBindings` es cero porque cuenta los campos `residentEntity` anteriores. `sameBindingsAsBase` comprueba cada asociación contra las entidades originales guardadas en los chunks, incluso si ese campo aún no existía. En ambos inicios los nombres, identificadores, asignaciones y edificios comparados se mantuvieron. No se registraron intentos de recrear el mismo equipo. Se guardaron las tres dimensiones y el servidor terminó con código 0 en ambas ejecuciones.

La prueba cubre una colonia generada para el ensayo. Una partida que ya contenga duplicados o identificadores reutilizados requiere especial cuidado. Consulta las [condiciones de migración](REVISION.md) antes de aplicar el cambio.

### Volver a cargar cuatro colonias

Se tomó otra copia de la partida que se había usado para [aislar la mejora del bus](EVENTOS.md). En esta prueba se sustituyó el conjunto completo de la versión y se comprobó el funcionamiento del [JAR de la serie `127ac822`](recuperacion.csv). Había cuatro colonias, 16 ciudadanos registrados, 16 edificios y dos campos. Se cargó un cuadrado de 9 × 9 chunks alrededor de cada centro mediante órdenes de consola, sin jugadores conectados. Al hacerlo, el dedicado con dos procesadores visibles y 1.616 MiB de heap registró una demora inicial de 4.607 ms. Diez entidades de ciudadano estaban cargadas en la comprobación previa.

Después de 22 segundos de espera se midieron 600 ticks con JFR. Se registraron 3,950 ms de mediana, 10,860 ms en p95 y 20,458 ms en p99. El máximo fue de 33,364 ms. El reparto, con ocho eventos por tick, asignó 32,77 B/tick y el conjunto del hilo del servidor 758.603 B/tick. No hubo recolecciones en esa ventana. La captura es un control de recuperación aislado. Las comparaciones emparejadas del bus se ejecutaron con su propio control.

Se forzó el guardado y se apagó el servidor. Se compararon ID, nombre, dimensión, centro, propietario, número y nombre de ciudadano, trabajo y lugar de trabajo, tipos de edificio, coordenadas, niveles y posiciones de los campos. Se mantuvieron los datos comparados y no aparecieron avisos de equipo duplicado.

### Parcelas y acciones después de cuatro arranques

La prueba de [persistencia en el JAR de distribución `0cb2be44`](persistencia.json) hizo cuatro arranques seguidos sobre la misma partida desechable. Se comprobaron las reclamaciones de chunks, la cola de cambios de terreno aún descargado y la separación entre dimensiones.

1. Se prepararon la colonia, las reclamaciones manuales y las de edificio, y se dejaron actualizaciones pendientes.
2. Se comprobó que la cola persistía, que una entrada consumida modificaba el chunk y que el estado se volvía a marcar para guardado. Se cubrieron cambios de propietario y de edificio en una misma serialización.
3. Se comprobó que el cambio aplicado ya era persistente y no se reproducía al arrancar. Se retiraron las reclamaciones y se guardó una nueva modificación de la colonia.
4. Tras el último inicio se comprobó que no reaparecían los antiguos propietarios y edificios, que la última modificación prevalecía y que la retirada pendiente seguía aplicándose al cargar el terreno.

Se verificaron además la interacción con botón derecho, la construcción `Pretty` de una mina Pagoda de nivel 1 y otra de nivel 2, el pegado de esquema `Complete` y el cambio de nombre de un residente. Se comprobó en disco que solo uno conservaba el nombre nuevo con su identidad de entidad. Cada servidor guardó las tres dimensiones y terminó con código cero.

En el ensayo previo con `127ac822`, la mina parecía correcta y había superado sus comprobaciones, pero había una excepción de archivo inexistente en la lectura asíncrona de los metadatos. Se [corrigió la ruta y la selección del nivel](REVISION.md) y se repitieron las cuatro fases con el JAR de distribución. Los registros quedaron sin excepciones ni avisos de ancla o de plano ausente. Los jugadores sintéticos de esta prueba carecen de receptor para los ajustes del servidor y generan el aviso correspondiente. La recepción de ajustes se comprueba por separado con clientes completos.

### Migración adicional con el JAR definitivo de MineColonies

En [migracion-final.json](migracion-final.json) se repitió el protocolo completo con el mundo de `check-a1` de la [pareja de verificación](verificacion.csv). Se partió de una colonia distinta de la de los viajes y se arrancó dos veces sin agentes con los seis archivos del ZIP `790431e7`. Sus versiones coinciden con las de [distribucion.json](distribucion.json). Después cambió [una clase de interfaz en BlockUI](cambio-blockui.json). Los otros cinco JAR se mantienen idénticos. Antes de sustituir los JAR había 100 relaciones únicas entre identificadores de residente y UUID en las entidades de la región y ninguna en el campo nuevo de colonias. En ambos arranques coincidieron los 100 originales con las entidades vivas, los datos guardados, las entradas del equipo y los vínculos de colonia. No hubo avisos de equipos duplicados. Se conservaron los nombres, trabajos, edificios, niveles y campos de la colonia.

### Comprobación de los seis JAR del último ZIP

Los [dos reinicios de distribución](reinicios.json) reutilizaron la colonia de 100 habitantes de la prueba de rendimiento de la 1.0.23, check-b1. La partida ya tenía las identidades de la versión nueva. Se contrastaron los seis JAR con cada SHA-256 del ZIP definitivo, incluido el nuevo BlockUI, y se arrancó dos veces en el dedicado local sin sondas. En cada arranque se cargó el terreno, se contaron y comprobaron las identidades en vivo, se escribió el mundo y se verificaron de nuevo las entidades, los ciudadanos y el equipo. Las 100 asociaciones originales coincidieron en las dos ocasiones. Los nombres, trabajos y edificios se mantuvieron. Ambos procesos salieron normalmente. Este ensayo comprueba la persistencia tras el último cambio de interfaz. Las actualizaciones desde 1.0.22 se detallan arriba.
