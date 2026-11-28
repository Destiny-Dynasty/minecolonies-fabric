# MineColonies Fabric 1.20.1 con el overhaul de IA

La revisión parte de `1.0.20-port` en `3887a3e6a6`, que incluye el historial
de la rama `ai-overhaul` y las correcciones posteriores del constructor,
el almacén y el repartidor. La distribución de esta revisión es `1.0.21-port`.

Pasaron las **158 pruebas obligatorias dentro de Minecraft** y las **13
pruebas unitarias** de la compilación entregada. La última ejecución usó
un mundo nuevo y las métricas de IA activadas. Las pruebas incluyen al
constructor trabajando hasta terminar un edificio, la navegación del
agricultor, los encargos del repartidor, la preparación de incursiones
y el ciclo de sueño. [Resultados de GameTest](2026-11-28-estabilidad-ia-gametest.xml)
y [verificación de los JAR, el multijugador y la actualización](2026-11-28-estabilidad-ia-verificacion.json).

## Cambios de la versión

- Una recogida rutinaria pendiente se cancela al desactivar la prioridad de
  recogida de la cabaña. Los depósitos que se suman al mismo lote conservan el
  plazo original de 400 ticks y evitan recorrer los estantes en cada depósito.
  Al vencer el plazo se comprueba cuánto se puede retirar. La recogida manual
  sigue siendo inmediata.
- El repartidor descarta encargos que ya desaparecieron de una cola guardada.
  El constructor calcula correctamente el excedente cuando la reserva abarca
  dos pilas. Por ejemplo, de dos pilas de 32 con una reserva de 48 quedan
  disponibles 16 unidades.
- Las rutas de patrulla conservan la decisión de llegada tomada por la
  búsqueda. La navegación distingue dos pisos separados por 256 bloques,
  calcula correctamente las alturas negativas y libera los datos de las rutas
  fallidas al expirar la espera. Los trayectos largos almacenan solo los chunks
  cargados pertinentes. Al cerrar el mundo se interrumpen las búsquedas en
  curso y se cancelan las que aún esperaban en la cola.
- El florista vuelve a comprobar que haya una planta admitida sobre tierra
  compostada antes de cosechar. Para una planta de dos bloques comprueba ambos
  espacios. La tierra conserva la flor seleccionada, la probabilidad y los
  ticks de abono pendientes al guardar. Las plantas de la etiqueta del
  florista pueden permanecer en esa tierra después de una actualización vecina.
- Las instalaciones nuevas dejan desactivado el registro detallado de
  navegación. Las configuraciones existentes conservan su selección. Las
  pruebas de migración comprueban los dos casos.
- El ayuntamiento resuelve el rango en el momento de aplicar la edición.
  Si otro administrador ya eliminó el rango o el jugador de la lista,
  la edición caducada se descarta. Un cambio de rango válido deja de
  generar un error en el registro del servidor.
- Con Architectury 9.2.14, dos mods intentaban reemplazar la misma
  comprobación de aparición de criaturas. MineColonies ahora aplica el
  veto de la colonia y delega al resto de la cadena cuando permite el
  intento. También se corrigió una actualización duplicada del registro
  del sistema de encargos con configuraciones de Log4j personalizadas.
- La distribución excluye ocho plantillas de arte con mayúsculas que
  Fabric descartaba al abrir el cliente. Las fuentes siguen disponibles
  para generar iconos. Se conservaron las pieles e iconos utilizables.

## Incidencias reproducidas en la revisión

En el dedicado con los seis JAR de `1.0.20`, una amapola creció sobre tierra
compostada y cayó al modificar el bloque contiguo. La amapola de control
sobre tierra normal permaneció plantada.

La primera ejecución de la suite se interrumpió en el propio planificador
de GameTest de Minecraft 1.20.1. La prueba de navegación del agricultor
registraba nuevas acciones mientras el juego recorría su tabla de acciones.
Los pasos anidados de las pruebas ahora se programan como secuencias. Se
conservaron las aserciones y los tiempos de espera.

Una segunda ejecución reveló que la prueba de incursiones asumía que un
campamento se prepara durante tres actualizaciones. El juego concede seis
si el campamento queda cerca de la colonia. La prueba ahora comprueba la
transición dentro del límite real antes de validar la ruta y el combate.

## Distribución probada

Código de la versión en `b8cd9ce74f`. Se generó con Java 17.0.15,
Gradle 8.6 y Fabric Loom 1.6.12. Los seis JAR del ZIP pasaron la
comprobación de CRC. La inspección abrió los JAR anidados declarados
en los manifiestos, comprobó las clases de mixin y su mapa de nombres
y leyó los 1.430 JSON de recursos y datos de MineColonies.

| Archivo | Tamaño en bytes | SHA-256 |
| --- | ---: | --- |
| JAR de MineColonies `1.0.21-port` | 72.482.682 | `e366d783ea910b3bb3bffe8cb090e7c70e1c9f578a13aeaef96651ce174e6d2b` |
| ZIP para el servidor | 72.134.341 | `60fadc69796a8187190c6f404f57c13243b4c06df229c1ea4124d4ad59670a8b` |

El ZIP incluye BlockUI 0.0.2-port, Domum Ornamentum 1.0.2-port,
Multi-Piston 0.0.5-port, Structurize 1.0.4-port y Fabric API
0.92.2+1.20.1. Los primeros cuatro archivos coinciden byte por byte
con los del perfil de CurseForge.

En la comparación con la candidata anterior, los 7.614 archivos de
`assets/` y `data/` que se conservan coinciden byte por byte. Entre ellos
están las 431 pieles del Nether y sus 439 iconos. El cliente abrió la
distribución con los identificadores de recursos válidos.

## Actualización de un mundo con colonias

La copia de prueba se guardó con `1.0.20-port`. Se abrió con
`1.0.21-port`, se guardaron las tres dimensiones y se compararon los
datos nativos de ambas versiones. Coincidieron las cuatro colonias con
sus propietarios y centros, los 16 ciudadanos con sus oficios, los
16 edificios con sus niveles y posiciones y las dos parcelas.
El dedicado encontró físicamente a los repartidores y los ayuntamientos
de las dos colonias que se comprobaron por comando.

| Medición vanilla | 1.0.20-port | 1.0.21-port |
| --- | ---: | ---: |
| Segundos medidos | 120,05 | 120,01 |
| Ticks | 2.420 | 2.401 |
| Ticks por segundo | 20,16 | 20,01 |
| Chunks con carga forzada | 544 | 544 |
| Entidades de ciudadano cargadas, inicio → fin | 9 → 10 | 9 → 10 |

La medición de la candidata se hizo sin jugadores conectados. Las dos
versiones sostuvieron aproximadamente 20 TPS en esa carga. La capacidad
con jugadores simultáneos o colonias mayores queda pendiente de una
medición con ese tráfico.

## Comprobaciones en el dedicado

- El ZIP se extrajo sobre Fabric Loader 0.15.11 con Java 17. Un mundo
  nuevo aceptó la recarga de datos, respondió al protocolo multijugador
  763, guardó las tres dimensiones y cerró con código 0.
- La amapola y las dos mitades del girasol crecieron sobre tierra
  compostada y sobrevivieron al cambio de un bloque vecino. Después de
  guardar, reiniciar y cosechar, volvió a crecer un girasol sin abonar
  de nuevo. También se probaron las dos especies con Loader 0.19.5 y
  Fabric API 0.92.12+1.20.1.
- Se ejecutaron seis comprobaciones adicionales con el módulo de pruebas
  de Fabric en una copia de la distribución. Las reclamaciones, su
  eliminación y la interacción con ciudadanos y visitantes pasaron en
  cuatro procesos de servidor sucesivos sobre el mismo mundo. Los cuatro
  guardaron las tres dimensiones y cerraron con código 0.
- La copia de los 22 JAR de CurseForge arrancó con Loader 0.19.5.
  Fabric resolvió 69 módulos. Respondieron el ping multijugador y los
  comandos de colonia. En la copia se desactivó el panel web de
  DestinyDynasty para que la prueba sólo escuchara en la interfaz local.
  La clase transformada de Minecraft conserva las comprobaciones de
  MineColonies y Architectury en la generación de chunks.
  Una sonda externa verificó con un zombi que MineColonies puede
  permitir o vetar la aparición natural. En generación, el veto de la
  colonia se respetó y las otras tres decisiones llegaron a Architectury,
  que pudo denegar, permitir o delegar a Minecraft.

## Conexión de Minecraft

Un cliente real de Minecraft 1.20.1 se conectó por loopback en dos pruebas.
La primera usó los seis JAR del ZIP. La segunda usó los 22 del perfil en el
cliente y en el servidor. En ambas, el cliente recibió las 94 opciones de
servidor y dos comunes de MineColonies, además de las 15 de Structurize.
Un observador local comprobó el límite de ciudadanos y la velocidad de IA
dentro del juego. Cambiaron de 250 y 1,5 a 351 y 2,0 al conectar. Al
desconectar volvieron a 250 y 1,5. Los cuatro TOML del cliente conservaron
sus hashes y el proceso se cerró con código 0.

Se utilizó una identidad local de prueba y un escritorio de Windows
aislado en segundo plano. El acceso con una cuenta autenticada a través de
Internet queda fuera de estas pruebas.

## Mensajes de diagnóstico revisados

Minecraft emite 25 mensajes `No data fixer registered` al registrar
entidades del mod. Aparecieron también en la 1.0.20. La actualización
comprobada aquí abarca mundos Fabric 1.20.1 de esa versión.

En el mundo sintético de GameTest aparecieron avisos de `Primary Offset`
para el ayuntamiento, la vivienda y la cantería. Se leyeron los cinco
planos correspondientes disponibles en los estilos Colonial y Original
dentro del JAR. Cada posición declarada contiene el bloque de cabaña que
le corresponde. Las copias dedicadas del mundo poblado conservaron sus
edificios al guardar y volver a cargar.

## Entrega al perfil

El perfil local de CurseForge `Minecolonies Fabric` tiene una sola copia
activa de MineColonies `1.0.21-port`, con el SHA-256 del JAR del ZIP.
Los otros 21 archivos JAR del perfil coinciden con los que había antes de
instalar. La copia verificada de `1.0.20-port` está en
`mods/codex-backups/ai-stability-20261128-064256-009828/`.
La configuración local existente tiene `citizenaidebuglogging = true`,
que activa el registro detallado de navegación.

Para pasar desde 1.0.20 con las mismas versiones de los cuatro mods
compañeros, basta con sustituir MineColonies en cliente y servidor. El
ZIP completo sirve para preparar un servidor Fabric 1.20.1. El despliegue
al servidor oficial queda pendiente.
