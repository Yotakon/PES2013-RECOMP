# P13VK: motor gráfico propio

Objetivo: que el juego entero (partido y menús) deje de pasar por la emulación de la GPU de la Xbox 360.

## Orden

1. Césped y jugadores
2. Sombras y postproceso
3. 2D y menús

Cada parte se entrega en un APK y se valida en la Retroid Pocket 5 (Snapdragon 865).

## Inventario medido (PC, un cuadro por pantalla, 2026-12-30)

| Pantalla | Dibujos | Copias (resolve) | Pares de shaders |
|---|---|---|---|
| Menú principal | 550 | 18 | 9 |
| Selección de equipos | 512 | 28 | 7 |
| Saque inicial | 497 | 46 | 41 |

- Menús: un solo par de shaders hace casi todo (484 de 550 y 437 de 512 dibujos), con unos 4 índices por dibujo.
- Partido: la pasada principal usa superficie de ancho 640 con MSAA 2x. Hay una pasada de ancho 560 sin MSAA que repite la misma geometría con un único shader de píxel; parece la de sombras (sin confirmar).
- Todo el color es de 32 bits.

## Identificación de shaders (saque inicial, omitiendo uno a uno)

| Vértices (hash) | Qué dibuja | Notas |
|---|---|---|
| ae7e789b423f7aea | Césped y estructura del estadio | 18 dibujos, sin esqueleto; falta separar césped por shader de píxel |
| 0cab48b320e066ab | Árbitro / personajes con esqueleto | 40 dibujos, 229k índices |
| 17b0bd665b05fff3 | Sombras en el césped | superficie 1040 sin MSAA, 80 dibujos |
| c100674e8f2cab16 | Público | |
| 06732bd7a947f2f1 | Textura del público (fuera de pantalla) | superficies 1040 y 560 |

La pasada principal se envía dos veces (mosaicos de 640x720 por el límite de la EDRAM): los 91 dibujos del primer mosaico se repiten idénticos en el segundo. Dibujarla una sola vez a 1280x720 es la primera ganancia del motor.

## Enfoque de la parte 1

1. Identificar cada par de shaders del partido omitiéndolo y mirando qué desaparece.
2. Dibujar césped y jugadores por un camino propio dentro del procesador de comandos Vulkan, elegido por el hash del shader, sobre objetivos normales de Vulkan.
3. Interruptor en el launcher para volver al camino emulado.

## Riesgos conocidos

- Mientras una pasada mezcle dibujos propios y emulados habrá que copiar entre ambos; la mejora puede no notarse hasta que la pasada principal entera sea propia.
- Este camino sigue leyendo los comandos de la GPU de la consola. Skate 3 engancha las funciones del juego y evita también ese coste.
- En PC (llvmpipe) los jugadores se ven mal; su validación solo vale en el equipo.
