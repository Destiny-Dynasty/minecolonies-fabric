# MineColonies Fabric 1.20.1

Port comunitario de MineColonies para Minecraft 1.20.1 y Fabric. El repositorio
conserva el espacio de trabajo completo de desarrollo, referencias y pruebas;
por eso el código fuente no está en la raíz.

## Rendimiento y revisión de IA en 1.0.23-port

El [informe de la rama](docs/PERFORMANCE_1.0.23.md) compara las pruebas locales con 1.0.22, detalla las correcciones de IA y explica cómo actualizar y revertir el conjunto de JAR. Para explorar los resultados sin conexión, abre [informe.html](docs/performance/1.0.23/informe.html) desde una copia local del repositorio.

## Estructura

- `project/minecolonies`: mod principal MineColonies Fabric.
- `project/libs`: ports Fabric de BlockUI, Domum Ornamentum, Structurize y MultiPiston.
- `references`: repositorios upstream usados como referencia; no son el código objetivo.
- `test-instance`: instancias aisladas de prueba.
- `docs`: estado del port, distribución, pruebas y limitaciones conocidas.
- `logs`: registros y evidencias conservados.

El JAR principal requiere los cuatro mods de `project/libs`. Para un servidor,
el paquete documentado incluye MineColonies, esas cuatro dependencias y Fabric API.
Usa las mismas versiones en el cliente y en el servidor. Los pasos y resultados
de despliegue están en [docs/SERVER_DISTRIBUTION.md](docs/SERVER_DISTRIBUTION.md).

## Compilar

Usa un JDK 17 para ejecutar Gradle. Desde la raíz del repositorio, genera los
JAR en este orden porque los módulos consumen los JAR de desarrollo de los
anteriores:

```powershell
cd project/libs/blockui
./gradlew.bat remapJar
cd ../domum-ornamentum
./gradlew.bat remapJar
cd ../structurize
./gradlew.bat remapJar
cd ../multipiston
./gradlew.bat remapJar
cd ../../minecolonies
./gradlew.bat remapJar
```

Los artefactos remapeados de distribución quedan en `project/**/build/libs`;
los `*-sources.jar` y `*-dev.jar` no son builds de producción.
Los JAR locales de `build/devlibs` ya usan el namespace `named`. Decláralos
con `implementation` para que Loom los use directamente durante el desarrollo.

## Distribución

Los JAR para el launcher se publican en
[Destiny-Dynasty/Mod-Releases](https://github.com/Destiny-Dynasty/Mod-Releases),
siguiendo la guía de publicación de ese repositorio. Cada mod usa su propio tag y
canal. El manifiesto del modpack debe apuntar al canal `latest` correspondiente
para habilitar actualizaciones automáticas.

## Estado

La base de pruebas estable y las verificaciones pendientes están documentadas en
[docs/WORKSPACE_LAYOUT.md](docs/WORKSPACE_LAYOUT.md),
[docs/KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md) y
[docs/NEXT_STEPS.md](docs/NEXT_STEPS.md). Una compilación exitosa por sí sola no
reemplaza la validación manual de cliente y gameplay descrita allí.
