# Cliente y perfiles de Destiny

## Arranque y compatibilidad de los JAR de distribución

Se utilizó una instalación local temporal con los manifiestos de Destiny, Destiny Lite y Destiny Staff. Se copiaron las dependencias resueltas de cada perfil y se sustituyeron los JAR del port por los de la rama. Los tres recorridos completos se hicieron con la compilación inmediatamente anterior al [arreglo del plano compartido](cambio-cliente.json). La [distribución definitiva](distribucion.json) se identifica por separado. Se excluyen del recuento las sondas del laboratorio. No se publicó ni se actualizó el modpack en uso.

Los tres perfiles arrancaron con Minecraft 1.20.1, Java 21, Fabric Loader 0.19.5, Fabric API 0.92.12+1.20.1, Create 6.0.8.1+build.1744-mc1.20.1 y Forge Config API Port 8.0.3. G1, 3 procesadores visibles y un máximo de 3.968 MiB de heap dejaron margen para las tareas simultáneas del PC. El protocolo de referencia usaba 6 GiB. Se mantuvieron 1.280 × 720, 10 chunks de distancia de renderizado, 5 de simulación, sin shaders, VSync desactivado y límite de 90 FPS.

| Perfil | Mods | FPS por escena, mín. a máx. | Peor intervalo p99 de fotograma | Peor MSPT p99 del integrado | Mínimo de RAM libre en las ventanas |
| --- | ---: | ---: | ---: | ---: | ---: |
| Destiny | 172 | 87,76 a 90,01 | 19,74 ms | 19,70 ms | 14,06 GiB |
| Destiny Lite | 168 | 89,48 a 90,01 | 12,25 ms | 9,78 ms | 14,11 GiB |
| Destiny Staff | 174 | 89,28 a 90,03 | 12,28 ms | 9,95 ms | 13,60 GiB |

Las [30 ventanas](perfiles.csv) cubren cinco escenas por perfil, con 480 fotogramas de cliente y 264 ticks del servidor integrado cada una. Comprenden terreno vacío, doce casas, las mismas casas con 48 entidades de Minecraft, la vista opuesta y un conjunto de bloques y entidades del pack. Se usó una captura JFR en Destiny. Los números reflejan la compatibilidad y la carga observada de cada arranque. No se ha intentado clasificar los tres perfiles por velocidad. La frecuencia máxima queda limitada por la prueba.

Los tres servidores integrados mantuvieron 20 TPS y guardaron al salir. Los tres clientes volvieron al menú y cerraron con código 0. La sonda hizo 3.456 consultas de disponibilidad de mundo en cada estado de cada perfil, sin fallos ni asignaciones detectadas en el bucle caliente. El índice de EMI terminó sin repetir las 63 excepciones de devolución de ingredientes de MineColonies del control 1.0.22. Las texturas del port dejaron de limitar el atlas de bloques a mip 1. En este pack otra textura, `companions:block/eternal_fire`, limita el atlas a mip 2. Persisten avisos de otros componentes del pack, por ejemplo sobre etiquetas y categorías de recetas.

## Colonia real y control de población

La [escena de colonia](clientes-colonia.csv) usa Destiny completo y un ayuntamiento con un observador local en modo creativo. La cámara queda en 0,5 / 84,5 / 43,5 con giro 180° e inclinación 24°. El servidor integrado ejecuta la IA. El mundo plano nuevo usa la semilla 10987654 y una pista de piedra de 97 × 97 bloques. El laboratorio desactiva cambios de clima, ciclo de día y aparición espontánea de criaturas. Los ciudadanos se crean por la API del mod fuera de las ventanas, a razón de dos como máximo por tick. En movimiento, reciben órdenes escalonadas con destino alterno cada 120 ticks.

Se exigen una colonia activa y 140 ticks de preparación tras cambiar de fase. Se comprueban cámara, menús, ciudadanos vivos, padrón de la colonia y entidades disponibles para el renderizador. Una entidad registrada puede estar oculta tras otra o fuera de la vista. Las tareas locales se cuentan por separado de las decisiones del servidor.

### Resultados sin grabación de perfiles

En las cuatro parejas se pasó por 0, 10 y 50 residentes, seguidos por las dos fases de 100. Se tomaron 660 fotogramas en cliente y 400 ticks en el integrado por ventana. Las tres parejas sin Java Flight Recorder en las fases de 100 dieron las siguientes medianas. Los JAR y los extremos de cada distribución se pueden consultar en [clientes-colonia.csv](clientes-colonia.csv). El porcentaje es la mediana del cambio por pareja.

| Lado y escena | Frecuencia | p50 en ms | p95 en ms | p99 en ms | B por fotograma o tick | Cambio |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Cliente, 100 sin órdenes | 89,10 → 89,79 FPS | 11,101 → 11,102 | 12,024 → 11,815 | 15,261 → 12,910 | 2.319.437 → 2.008.250 | −14,7 % |
| Cliente, 100 en marcha | 89,49 → 89,70 FPS | 11,103 → 11,101 | 11,973 → 11,873 | 16,093 → 12,960 | 2.390.586 → 2.057.534 | −13,6 % |
| Integrado, 100 sin órdenes | 20 → 20 TPS | 5,853 → 4,292 | 10,942 → 8,249 | 20,084 → 12,326 | 3.791.114 → 591.659 | −84,4 % |
| Integrado, 100 en marcha | 20 → 20 TPS | 5,677 → 4,079 | 11,137 → 8,179 | 15,418 → 11,134 | 3.856.276 → 685.001 | −82,2 % |

El cliente permaneció cerca del límite de 90 FPS. El p99 de los **intervalos entre fotogramas** pasó de 15,27 a 12,92 ms sin órdenes y de 16,10 a 12,97 ms en marcha. En esas ventanas de marcha se registraron 346 búsquedas por servidor de mediana en ambas ramas. Los 100 habitantes siguieron presentes y activos en el cliente. Las 500 tareas de IA que el cliente mantenía en sus selectores bajaron a cero. La simulación de los oficios sigue en el servidor.

En la pareja `city-a4` y `city-b4` los 400 ticks en marcha pasaron de 1.020 envíos y 2.090.940 B útiles del port a cero. Se mide **solo el canal de MineColonies** durante esa ventana, con un observador ya suscrito y sin modificaciones de edificio. El movimiento normal, el seguimiento de entidades de Minecraft y el tráfico de los demás mods continúan. La [prueba con dos observadores](RED.md) comprueba que los cambios de estado sí se entregan.

### Perfilado y episodios de carga

En la primera pareja se grabó JFR en las dos ventanas de 100. Al empezar la primera grabación se observaron 28,30 y 31,69 FPS y un p99 de intervalo de 97,28 y 85,47 ms. En marcha se midieron 86,38 y 88,91 FPS y 25,17 y 18,09 ms, respectivamente. Los contadores de tick por segundo superaron puntualmente 20 en las ventanas de recuperación. No se usa ese régimen como medida de juego estable.

Sumando las cuatro parejas y las cinco fases hubo 90 y 11 ticks de más de 50 ms sobre 8.000 por rama. Los once de la rama nueva se concentraron en la ventana inicial de 100 con JFR. En la referencia `city-a3` hubo 50 de esos picos repartidos entre todas las fases, once ya con la colonia vacía. En esa fase el máximo fue 206,74 ms y solo el 1,17 % del tiempo acumulado de esos ticks transcurrió dentro del bus. El patrón de repetición cada 20 ticks merece seguimiento y su causa no quedó aislada. Los avisos de retraso global del reloj de juego se produjeron fuera de las ventanas. Los contadores de [cliente-detalle.csv](cliente-detalle.csv) conservan también los avisos de arranque.

## Nombres permanentes con el JAR definitivo

Las [mediciones de nombres](nombres.csv) usan el mismo JAR de distribución, `0cb2be44`, y la misma sonda en Destiny con 172 mods. Cada ejecución arranca de nuevo. Solo se cambia `alwaysrendernametag` en la sección `[gameplay]` de `minecolonies-server.toml`. Al terminar se vuelven a leer las opciones y se comprueba que coincidan con el control salvo por esa clave. Los hashes del JAR, la sonda y el TOML se guardan por fila. El registro de IA está desactivado y `workeraispeedmultiplier` vale 2,0.

El orden es activados y desactivados en la primera pareja, desactivados y activados en la segunda y activados y desactivados en la tercera. La primera incluye una fase de colonia vacía antes de añadir los 100 residentes. Las otras dos pasan directamente a 100. En todas se mide primero el paseo libre y luego las órdenes de marcha. La cámara y el límite de 90 FPS coinciden. Cada fase comprende 660 fotogramas y 400 ticks sin JFR.

Se consulta el estado del cliente al inicio y al final de la ventana. `permanent` cuenta entidades con el indicador de nombre permanente. `interactions` cuenta habitantes con avisos disponibles. El recuento de entidades seguidas no informa de cuántos rótulos superan las pruebas de distancia y oclusión del renderizador.

### Resultado de las tres parejas

Las columnas muestran la mediana con nombres permanentes y después sin ellos. El porcentaje se obtiene de las variaciones de cada pareja. Se incluyen las [medianas completas](MEDIANAS.md) con ambos hilos.

| Cliente | FPS | Intervalo p99 en ms | CPU del hilo en ms | B/fotograma | Cambio de B | MiB/s |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 100 sin órdenes | 86,82 → 88,97 | 19,77 → 15,29 | 9,967 → 8,120 | 1.999.817 → 1.179.602 | −40,6 % | 162,12 → 99,74 |
| 100 en marcha | 89,04 → 89,69 | 16,25 → 12,28 | 7,765 → 6,084 | 2.020.087 → 1.085.860 | −46,4 % | 171,53 → 92,87 |

En marcha, el ahorro de bytes por fotograma se situó entre el 45,2 y el 46,9 % en las tres repeticiones. Con nombres desactivados también bajó el p99 del intervalo en las tres. Cada control de población encontró 100 ciudadanos activos, cero tareas locales de IA y 100 o cero indicadores permanentes según la opción. No había avisos de interacción pendientes. El servidor integrado mantuvo 20 TPS. En marcha se observaron 360 órdenes por ventana de seguimiento en la mediana de ambos lados y 355,0 → 356,7 bloques recorridos por 20 ticks.

Sin órdenes, hubo 6 y 4 ticks de más de 50 ms, respectivamente, sobre 1.200 de cada modalidad. Se observaron tres fotogramas por encima de 50 ms por modalidad en esa fase. En marcha ningún tick ni fotograma superó 50 ms. Los avisos de retraso del reloj se registraron fuera de las mediciones. La carga media de CPU del PC varió entre el 7,95 y el 30,1 % por ventana. La lectura mínima de RAM disponible fue de 13,87 GiB.

La reducción de asignaciones del servidor integrado en marcha fue del 1,8 %. En paseo libre la variación fue de +0,2 %. El trabajo gráfico y el servidor integrado comparten la JVM y sus pausas. Esta prueba mide una opción visual de cliente y no permite prometer la misma ganancia en un dedicado.

### Efecto visual y configuración

El [renderizador del ciudadano](../../../project/minecolonies/src/main/java/com/minecolonies/coremod/client/render/RenderBipedCitizen.java) añade el icono de interacción dentro de `renderNameTag`. Al dejar de mostrar un rótulo también se puede perder el aviso sobre la cabeza. El [mapa de la colonia](../../../project/minecolonies/src/main/java/com/minecolonies/coremod/client/gui/map/WindowColonyMap.java) consulta los avisos por separado. Conviene mantener el valor predeterminado si se usan esos indicadores para localizar a quien necesita ayuda.

Para probar el ajuste visual se puede poner `alwaysrendernametag = false` en la sección existente `[gameplay]` del archivo de servidor y volver a cargar el mundo. Para restaurar el comportamiento habitual se usa `true`. El [cargador de configuración](../../../project/minecolonies/src/main/java/com/minecolonies/fabric/config/FabricConfiguration.java) prioriza `serverconfig/minecolonies-server.toml` si existe dentro del mundo. En su ausencia se usa `config/minecolonies-server.toml`. En multijugador el servidor envía la configuración. El mod conserva el valor predeterminado.

## Pruebas de interfaz fuera de las ventanas de juego

[Detalle del cliente](cliente-detalle.csv) recoge las muestras de mundo y menú, la inicialización de modelos y el coste de resolver texturas. Se contrasta un estilo existente con otro ausente que debe volver a la textura predeterminada. Se usan 21 lotes de 128 búsquedas por estilo después de seis de calentamiento. Se registran además la reutilización del modelo y la actualización de textura ante cambios de identificador, sexo y sufijo.

En BlockUI se recorre una lista de 10.000 filas, se encoge hasta vaciarla, se vuelve a rellenar y se prueba con alturas variables. Las comprobaciones abarcan el índice de la fila a la que se dirige un clic, su posición, la altura del contenido y las referencias de la plantilla XML. Los contadores de incidencias y filas máximas toman el peor valor de tres pasadas. El tiempo y los bytes de 16 refrescos se resumen por la mediana de 15 lotes tras ocho de calentamiento y la mediana de las tres pasadas.

### Resultado de las cuatro parejas de interfaz

| Comprobación | 1.0.22 | Rama 1.0.23 |
| --- | ---: | ---: |
| Incidencias de lista con altura fija | 44 | 0 |
| Incidencias de lista con altura variable | 15 | 0 |
| Máximo de filas instanciadas | 47 | 10 |
| Vinculaciones XML residuales | 11 | 0 |
| Mediana del tiempo de 16 actualizaciones | 627 µs | 25,3 µs |
| Bytes de una segunda inicialización de modelos, mediana | 6.759.960 | 0 |
| Bytes por búsqueda de textura con estilo ausente | 3.928 | 0 |
| Mediana por búsqueda con estilo ausente | 2.927 ns | 60 ns |

La segunda inicialización reutilizó el modelo. Al cambiar el identificador, el sexo o el sufijo se resolvió de nuevo la textura. El control anterior fallaba en los tres cambios. Se observaron dos avisos de ciudadanos ausentes de su sección al cambiar de posición en la referencia, uno en cada una de dos ejecuciones, y ninguno en las cuatro ejecuciones de la rama.

## Control de arranque tras el último cambio de BlockUI

Los [tres arranques finales](arranques.csv) usan el JAR de MineColonies del ZIP definitivo y el BlockUI corregido, con las versiones de los otros cuatro mods de cada perfil de Destiny. Se abrió un mundo plano sin colonia y se midieron 480 fotogramas y 264 ticks por perfil. Se comprobó la resolución de texturas, se volvió al menú, se abrió la interfaz de inventario y se repitió tres veces la prueba de la lista. Los tres clientes cerraron con código 0. Son ensayos breves de compatibilidad. Los recorridos en cinco escenarios de la versión previa se describen al principio del documento.

| Perfil | Mods | FPS | Intervalo p99 en ms | TPS | MSPT p99 | RAM libre mín. en GiB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Destiny | 172 | 90,02 | 12,42 | 20,00 | 8,11 | 14,07 |
| Lite | 168 | 90,03 | 11,99 | 20,00 | 7,70 | 14,02 |
| Staff | 174 | 89,86 | 12,00 | 20,00 | 8,45 | 13,87 |

En cada uno de los seis ensayos de nombres con la revisión anterior había dos avisos de medición de texto al abrir el inventario. En estos tres arranques se registraron cero. Se identifica esta incidencia en [cliente-detalle.csv](cliente-detalle.csv) por la traza que incluye la llamada desde la selección del campo de texto. Las pruebas de lista necesitaron como máximo diez filas y no registraron clics incorrectos ni referencias XML residuales. Las 3.456 comprobaciones de acceso al mundo abierto y las 3.456 del menú fueron correctas en cada perfil. Los tres ensayos tuvieron cero avisos de retraso dentro de la medición. Los registros de inicio y cierre también contienen mensajes de otros componentes del pack, incluidas referencias de recetas o bloques que no se resuelven.
