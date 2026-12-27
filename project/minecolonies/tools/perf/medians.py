"""Regenerate the Spanish tables from the same complete pairs as the offline viewer."""
import argparse
import json
from collections import defaultdict
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path
from statistics import median

from report import DEFAULT, paired_rows

SCENES = {
    "0i": "0", "10i": "10 sin órdenes", "10w": "10 en marcha", "50i": "50 sin órdenes",
    "50w": "50 en marcha", "100i": "100 sin órdenes", "100w": "100 en marcha",
    "100t": "300 viajes", "jobs": "Obra y reparto", "raid": "Incursión"
}
SECTIONS = {
    "poblacion": "Servidor dedicado",
    "viajes": "Recorridos completos",
    "oficios": "Constructores y repartidores",
    "incursion": "Ocho guardias frente a 24 bárbaros",
    "clientes-colonia": "Destiny con colonia",
    "nombres": "Nombres permanentes activados y desactivados",
    "poblacion-debug": "Dedicado con diagnóstico de IA durante el desarrollo",
}
METRICS = [
    ("rate", 2), ("ms50", 3), ("ms95", 3), ("ms99", 3), ("interval99", 2),
    ("cpuMs", 3), ("threadBytes", 0), ("%threadBytes", 1), ("mib", 2),
]
MOVEMENT = [
    ("pathRate", 1), ("workerBytesPerTick", 0), ("workerCpuMsPerTick", 3), ("issued", 0),
    ("reached", 0), ("speed", 1), ("gcCount", 1), ("gcMs", 1),
]
WORK = {
    "viajes": [("Llegadas", "arrived", 0), ("Caducados", "timeouts", 0), ("p50", "travel50", 0),
               ("p95", "travel95", 0), ("p99", "travel99", 0), ("Máximo", "travelMax", 0)],
    "oficios": [("Obras", "projects", 0), ("Bloques", "blocks", 0), ("Bloques/min", "blocksPerMinute", 2),
                ("Entregas", "deliveries", 0), ("Entregas/min", "deliveriesPerMinute", 2),
                ("Entrega p50", "delivery50", 1), ("Entrega máx.", "deliveryMax", 0), ("Fin", "workTicks", 0)],
    "incursion": [("Supervivientes", "guards", 0), ("Enemigos vivos", "enemies", 0),
                  ("Golpes dados", "strikes", 0), ("Recibidos", "counterHits", 0),
                  ("Primer golpe", "firstStrike", 0), ("Zona despejada", "clearedBy", 0)],
}


def number(value, places):
    rounded = Decimal(str(value)).quantize(Decimal(1).scaleb(-places), rounding=ROUND_HALF_UP)
    return f"{rounded:,.{places}f}".translate(str.maketrans(",.", ".,"))


def metric(row, key):
    if key == "mib":
        return float(row["threadBytes"]) * float(row["rate"]) / 1048576
    if key == "pathRate":
        return float(row["paths"]) * float(row["rate"]) / float(row["samples"])
    if key == "speed":
        return float(row["meters"]) * 20 / float(row["progressTicks"])
    return float(row[key])


def comparison(pairs, key, places):
    try:
        values = [(metric(a, key.lstrip("%")), metric(b, key.lstrip("%"))) for a, b in pairs]
    except (KeyError, ZeroDivisionError):
        return "—"
    if key.startswith("%"):
        if any(a == 0 for a, _ in values):
            return "—"
        return number(median(100 * (b / a - 1) for a, b in values), places) + " %"
    return " → ".join(number(median(side), places) for side in zip(*values))


def table(title, headers, groups, columns):
    if not groups:
        return []
    lines = [title, "", "| " + " | ".join(["Escenario", "Pares", *headers]) + " |",
             "| --- |" + " ---: |" * (len(headers) + 1)]
    for label, pairs in groups:
        cells = [label, str(len(pairs)), *(comparison(pairs, *column) for column in columns)]
        lines.append("| " + " | ".join(cells) + " |")
    return [*lines, ""]


def scenarios(path, release):
    sections = defaultdict(lambda: defaultdict(list))
    for side, scene, _, a, b in paired_rows(path):
        sections[side][scene].append((a, b))

    for side in ("server", "client"):
        scenes = sections.get(side)
        if not scenes:
            continue
        groups = [(SCENES[s], pairs) for s, pairs in scenes.items()]
        for name, pairs in scenes.items():
            final = [(a, b) for a, b in pairs if b["jarSHA256"] == release]
            quiet = [(a, b) for a, b in pairs if a["JFR"] == "0"]
            if final and len(final) < len(pairs):
                groups.append((SCENES[name] + " · JAR final", final))
            if path.stem == "clientes-colonia" and quiet and len(quiet) < len(pairs):
                groups.append((SCENES[name] + " · sin JFR", quiet))
        yield side, groups


def render(folder, names=SECTIONS):
    release = json.loads((folder / "distribucion.json").read_text(encoding="utf-8-sig"))["minecolonies"]["sha256"]
    lines = [
        "# Medianas de los ensayos con colonia", "",
        "La primera cifra corresponde a la 1.0.22 y la segunda a la rama 1.0.23. En la prueba de nombres se "
        "compara el mismo JAR 1.0.23 con los nombres permanentes activados y desactivados. Los CSV indican el "
        "SHA-256 de cada ejecución. Las filas **JAR final** separan las parejas con la distribución definitiva "
        "cuando una serie incluye compilaciones previas. En Destiny se separan también las sesiones **sin JFR** "
        "en las fases con grabaciones de Java Flight Recorder.", "",
        "Cada cifra es la mediana de las ejecuciones de ese lado. La columna **Cambio de B** resume las variaciones "
        "porcentuales calculadas dentro de cada pareja. Puede diferir del cociente de las dos medianas. Cada p99 "
        "resume los p99 individuales. **Pares** indica cuántas parejas completas entran en la fila.", "",
        "Las duraciones y la CPU del hilo se expresan en milisegundos y las asignaciones en bytes por tick o "
        "fotograma. La columna MiB/s se calcula a partir de esos bytes y de la frecuencia medida. Un guion indica "
        "una medida ausente. Consulta la [guía de columnas](DATOS.md) para distinguir las ventanas de medida "
        "de los intervalos de progreso.", "",
    ]
    for name in names:
        lines += ["## " + SECTIONS[name], "", f"[Ejecuciones individuales]({name}.csv)", ""]
        for side, groups in scenarios(folder / (name + ".csv"), release):
            server = side == "server"
            headers = ["TPS" if server else "FPS", "p50", "p95", "p99", "Intervalo p99", "CPU del hilo",
                       "B/tick" if server else "B/fotograma", "Cambio de B", "MiB/s"]
            lines += table("### Servidor" if server else "### Cliente", headers, groups, METRICS)
            if server:
                routes = [(label, pairs) for label, pairs in groups
                          if any(float(row["paths"]) for pair in pairs for row in pair)]
                headers = ["Rutas/s", "B de rutas/tick", "CPU de rutas/tick", "Órdenes", "Llegadas",
                           "Bloques por 20 ticks", "Pausas de GC", "GC acumulado en ms"]
                lines += table("#### Navegación y pausas de la JVM", headers, routes, MOVEMENT)
                if name in WORK:
                    lines += table("#### Progreso y tiempos en ticks", [title for title, *_ in WORK[name]], groups,
                                   [(key, places) for _, key, places in WORK[name]])
    lines += [
        "En el integrado, los contadores de GC pertenecen a la JVM compartida por cliente y servidor. Los dos "
        "hilos miden intervalos de distinta duración. Las búsquedas de ruta incluyen las que inicia la IA por sí "
        "misma. La distancia es la suma del desplazamiento muestreado de todos los ciudadanos. Para interpretar "
        "las llegadas con órdenes que se sustituyen, consulta la [prueba de viajes hasta el destino](viajes.csv).", ""
    ]
    return "\n".join(lines)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", nargs="?", type=Path, default=DEFAULT)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    target = args.output or args.folder / "MEDIANAS.md"
    target.write_text(render(args.folder), encoding="utf-8")
    print(target)
