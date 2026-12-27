# Medición aislada del reparto de eventos

El primer objetivo de las dos notas de Destiny era reducir al menos un 95 % los bytes asignados por el reparto a igualdad de eventos. Los ensayos de esta página sustituyen únicamente las clases de `MinecraftForge` y mantienen los receptores de cada versión. La [comparación de la versión completa](../../PERFORMANCE_1.0.23.md) incluye también los demás cambios de la rama.

## Qué se cambió

Antes, cada llamada a `post` volvía a enumerar métodos de los receptores, comprobaba anotaciones y preparaba la lista ordenada. Esto costaba tiempo y memoria incluso sin jugadores. Ahora se guarda la información de cada clase en un `ClassValue` sin enlazar instancias. Cada bus publica sus propios receptores ordenados para el tipo de evento concreto. Un alta o baja invalida los resultados del bus afectado. El envío en curso conserva su lista y uno anidado ve los cambios. Los receptores se invocan sin mantener el bloqueo de registro.

El [código](../../../project/minecolonies/src/main/java/com/minecolonies/fabric/common/MinecraftForge.java) y las [pruebas de regresión](../../../project/minecolonies/src/test/java/com/minecolonies/fabric/common/EventBusTest.java) cubren herencia, métodos estáticos y privados, prioridades y empates, cancelación y reactivación, métodos inválidos, excepciones, altas y bajas durante una llamada, envíos anidados, dos buses y 9.000 publicaciones concurrentes. Una baja afecta al siguiente envío. Las excepciones de consumidores directos se propagan como antes.

## Controles y método

| Referencia | SHA-256 de la referencia | SHA-256 del control |
| --- | --- | --- |
| 1.0.1-port | `41d8e254915bb62e00d2f41fdd986cc9ef7bd3d02859a276a1a81d54a51c2ea8` | `430a95d7b41abbfeab6294699873c9c949b71bb1a696e0be1882dccc900426de` |
| 1.0.22-port | `076191467be3371e49cc174d91e76974b00afe97ef54dd82dc07dd9ed1ba48ce` | `df888077a58dd3803da128028986e80389c909618fe7acb3e43bd26082d82982` |

El [generador del control](../../../project/minecolonies/tools/perf/isolate_dispatch.py) coteja las entradas del JAR sin comprimir. La API de 1.0.1 entregaba los eventos cancelados a todos los receptores. Se compiló el cambio para esa API con esa misma política. En la 1.0.22 se conserva la opción `receiveCanceled` de cada suscripción. Por eso las dos comprobaciones del orden de los receptores cancelados de `CheckDispatch.java` tienen resultados esperados distintos en 1.0.22.

Las columnas A y B resumen las medianas de las ejecuciones de cada lado. La reducción resume la mediana de los cambios **por pareja**. Las dos fórmulas pueden diferir, en especial en p99. El coste imputado a `post` incluye sus receptores. Las cuentas por evento incluyen los anidados y la suma del tiempo exterior evita contarlos dos veces. Los bytes asignados miden tráfico de objetos. Para ver cuánta RAM queda libre durante una prueba, consulta `pcFreeMinGiB` en los CSV.

### Reutilización del plan

En los controles con la caché activa se sumaron los contadores por clase para contrastarlos con los envíos de cada ventana. El número de aciertos directos se obtiene restando las entradas en `prepare` a los envíos. La sonda cuenta también inserciones e invalidaciones y observa el tamaño de la tabla en cada inserción. Estos contadores se recogen en los hilos medidos.

- Las nueve ventanas de dedicado con el cambio aislado sumaron 43.200 envíos. En el pack con el control de la 1.0.22 hubo otros 17.625 en cliente y 84.744 en servidor integrado. En todas estas ventanas la caché ya estaba preparada. Se registraron cero entradas en `prepare`, inserciones e invalidaciones.
- En la 1.0.23, las ventanas de [población](poblacion.csv) sumaron 75.600 envíos directos a los planes ya preparados. Las tres de [obra](oficios.csv) sumaron 29.704 envíos, de los que dos necesitaron preparar e insertar una entrada. Se llegó a observar un tamaño de 22 planes. Las ventanas sin inserciones indican cero en esa columna porque la sonda solo lee el tamaño al insertar.

### Servidor dedicado

JDK 17, Fabric Loader 0.15.11, G1, límite de 1.616 MiB, dos procesadores visibles y distancias 3/3. Cada fila contiene tres pares de 600 ticks. Se usaron la misma copia inicial en cada par y un proceso nuevo por ejecución. En cada ventana hubo 1.200 eventos de servidor y 3.600 de nivel. El escenario con población tenía cuatro colonias, 16 ciudadanos registrados y diez cargados al comprobar la escena.

| Escenario | B/tick de reparto A → B | Reducción | Reducción de B/tick de todo el hilo | MSPT p50 A → B | p95 A → B | p99 A → B |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| [1.0.1, vacío](bus-servidor-1.0.1.csv) | 671.361 → 1.145 | 99,83 % | 95,46 % | 0,841 → 0,579 | 1,163 → 0,877 | 1,421 → 1,541 |
| [1.0.22, vacío](bus-servidor.csv) | 686.639 → 904 | 99,87 % | 95,58 % | 0,864 → 0,568 | 1,196 → 1,041 | 1,593 → 1,460 |
| [1.0.22, cuatro colonias](bus-servidor.csv) | 1.468.396 → 852 | 99,94 % | 72,95 % | 5,515 → 5,095 | 8,310 → 7,739 | 12,556 → 8,826 |

Los tres escenarios mantuvieron 20 TPS. En el vacío la resolución del contador de CPU de Windows y los procesos externos pesan mucho frente a ticks inferiores a un milisegundo. En 1.0.1 la mediana del p99 incluso aumentó. El resultado más consistente es el descenso en asignaciones. Con cuatro colonias también descendió el p99.

### Destiny completo con 1.0.22

En [los 15 pares por lado](bus-destiny.csv), cada uno de los tres arranques por variante recorre cinco vistas. El cliente registra 480 fotogramas, con 960 eventos de renderizado. El servidor integrado registra 264 ticks, con 528 eventos de servidor, 4.752 de nivel y 264 de jugador. La escena se invalida si cambia la cámara antes del final. Se verifica la frecuencia de los ticks de cliente con tolerancia de 1 Hz. Dos pares de cliente difieren en un evento incidental de sonido, marcado en `incidentalSoundDiff`.

| Hilo | B/evento A → B | Reducción | Reparto por fotograma o tick | Total del hilo por fotograma o tick | Reducción del total |
| --- | ---: | ---: | ---: | ---: | ---: |
| Cliente | 107.117 → 127 | 99,88 % | 262.135 → 310 B | 847.427 → 578.167 B | 30,81 % |
| Servidor integrado | 107.022 → 32 | 99,97 % | 2.248.128 → 664 B | 2.556.169 → 291.562 B | 88,59 % |

El servidor integrado pasó de 4,08 a 3,08 ms de mediana por tick, de 9,28 a 7,05 ms en p95 y de 20,56 a 10,40 ms en p99. El cliente estaba limitado a 90 FPS. Las medianas fueron 89,58 y 89,75 FPS con un p99 de intervalo de 12,37 y 12,10 ms. La prueba demuestra el ahorro de asignaciones con la misma carga de eventos. El límite de FPS impide estimar la ganancia máxima de renderizado.

### Destiny completo con 1.0.1

Los [pares admitidos](bus-destiny-1.0.1.csv), las [ventanas originales](bus-destiny-1.0.1-todas.csv) y los [contadores por clase](bus-destiny-1.0.1-clases.csv) separan el caso de la versión que motivó las notas. Un valor `accepted=0` excluye la pareja completa de ese lado y escena. La API antigua provoca además excepciones de búsqueda de clase en la consulta de mundo del cliente. Este coste sigue presente en ambos controles históricos y se corrige por separado en la rama.

Se repitieron cuatro arranques por variante y cinco escenas por arranque. Se admitieron 20 de 20 parejas en el servidor integrado y 18 de 20 en cliente. Las dos exclusiones fueron en la vista de 48 entidades. Hubo 0 y 2 eventos de sonido en la primera y 0 y 3 en la segunda, fuera de la tolerancia de una llamada incidental. En las cuatro ventanas sí coincidieron los 960 eventos de renderizado y los 214 de tick de cliente.

| Hilo | B/evento A → B | Reducción | Reparto por fotograma o tick | Total del hilo por fotograma o tick | Reducción del total |
| --- | ---: | ---: | ---: | ---: | ---: |
| Cliente | 106.519 → 1.186 | 98,89 % | 260.782 → 2.904 B | 847.200 → 588.676 B | 28,90 % |
| Servidor integrado | 105.400 → 66 | 99,94 % | 2.213.881 → 1.384 B | 2.515.481 → 300.797 B | 88,33 % |

El cliente pasó de 89,42 a 89,08 FPS y el p99 de intervalo entre fotogramas de 13,46 a 13,99 ms. En el integrado la mediana del tick bajó de 3,97 a 3,19 ms, pero **el p95 subió de 8,77 a 12,50 ms y el p99 de 14,82 a 27,72 ms**. Ambas versiones mantuvieron unos 20 TPS.

En 5.280 ticks por variante histórica se contaron 3 y 22 ticks de más de 50 ms. En el control modificado esos 22 ticks sumaron 1.484,9 ms, de los que 15,74 ms, un 1,06 %, transcurrieron dentro del reparto. Ese tiempo incluye las operaciones de los receptores. En la 1.0.22 se observaron 25 y 4 ticks de más de 50 ms sobre 3.960 en cada lado. El máximo en esta última serie subió de 149,36 a 184,00 ms. La diferencia de asignaciones se repite en ambas bases. La variación de los picos impide atribuir al cambio aislado una mejora general de latencia. Las medidas tampoco permiten separar pausas externas o efectos indirectos del GC.

### Consulta de mundo en cliente

La [medición independiente de `isClientWorldEmpty()`](consulta-mundo.csv) compara el resultado con `Minecraft.level == null` al jugar y al volver al menú. Cada estado se comprueba 3.456 veces. Los bytes y nanosegundos por llamada proceden de la mediana de 21 lotes de 128 consultas después de seis lotes de calentamiento. Esos lotes iniciales también cuentan al comprobar las respuestas.

| Versión | Errores con el mundo abierto | Errores en el menú | B/consulta en el mundo | B/consulta en el menú |
| --- | ---: | ---: | ---: | ---: |
| 1.0.1 original y control del bus | 0 | 3.456 | 11.760 | 11.688 |
| 1.0.22 original y control del bus | 0 | 0 | 176 | 176 |
| Rama 1.0.23 | 0 | 0 | 0 | 0 |

El control histórico seguía devolviendo que había un mundo después de salir. Corregir únicamente el reparto de eventos dejaba intacto ese fallo. En la rama, la consulta del [puente común](../../../project/minecolonies/src/main/java/com/minecolonies/fabric/compat/FabricClientHooks.java) delega en la implementación de cliente ya registrada. Se evitan la búsqueda por reflexión y las referencias de cliente en el arranque dedicado. La medición de cero bytes se refiere al bucle caliente.

## Lectura de las capturas

El [resumen de las 36 grabaciones JFR](jfr.csv) incluye los identificadores de las ejecuciones, los hashes del mod, las pausas y su máximo, las muestras tomadas durante `post` y las que además incluían reflexión. Se obtiene con [JfrSummary](../../../project/minecolonies/tools/perf/JfrSummary.java). Una escena `all` abarca el recorrido completo, incluidas transiciones. Las muestras de CPU incluyen tanto métodos Java como nativos. Una cifra cero significa que no se observó ese tipo de muestra durante la grabación.

Para cada pareja se alternó el orden de arranque entre series. La primera de cada grupo incluye JFR. El contador de muestras con reflexión bajo `post` cayó de 507 a 0 en el dedicado 1.0.1, de 535 a 0 en el dedicado 1.0.22 vacío, de 1.347 a 0 con las cuatro colonias y de 4.607 a 0 en el pack con 1.0.22. En este último caso las pausas de GC de la grabación completa pasaron de 157 a 87 y su tiempo acumulado de 2.309 a 1.625 ms. La grabación abarca los cambios de escena, mientras que los contadores de las tablas solo cubren las ventanas indicadas.

En Destiny con la 1.0.1 histórica, las muestras de asignaciones con reflexión bajo `post` pasaron de 4.682 a 0. Hubo 165 y 113 pausas de GC, de 2.152,96 y 1.808,72 ms acumulados. El máximo individual pasó de 56,19 a 58,54 ms. La caída del tiempo acumulado no garantiza que se reduzca la pausa más larga.

También se procesaron las cuatro grabaciones de la [colonia de Destiny](CLIENTE.md) con 100 residentes. Al pasar del port 1.0.22 al 1.0.23 las muestras con reflexión bajo el envío bajaron de 311 a 0 en la fase sin órdenes y de 242 a 0 en marcha. Los renderizadores de texto siguen apareciendo en las dos versiones. Los pesos de las muestras JFR orientan la búsqueda de costes. Para cuantificar los bytes por tick y por fotograma se usa el contador del hilo.

Para reproducir los controles consulta [las instrucciones de las sondas](../../../project/minecolonies/tools/perf/README.md). Los JAR de comparación, el agente y las sondas son exclusivos del laboratorio.
