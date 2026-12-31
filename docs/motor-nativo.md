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

| Elemento | Shader de vértices | Shader de píxel | Notas |
|---|---|---|---|
| Césped | ae7e789b423f7aea | 34c88b76a7a0b696 | 1 dibujo por mosaico, 3585 índices, 2 texturas |
| Resto del estadio | ae7e789b423f7aea | 1fdf11d6e9ec7544 | |
| Cuerpo de jugadores | ab9b0a69758aa661 | 2de64e30 | |
| Pelo | fd2bd3e7217eeae2 | a55e0785 | |
| Balón | db45eadc2dfc44e9 | 4cf7fd10 / 45878a80 | el píxel cambia según el estadio |
| Árbitro y personas con esqueleto | 0cab48b320e066ab | c09f9023 | |
| Sombras en el césped | 17b0bd665b05fff3 | ead5fa2b | superficie 1040 sin MSAA |
| Público | c100674e8f2cab16 | 8068295f | |

La pasada principal se envía dos veces (mosaicos de 640x720 por el límite de la EDRAM): los 91 dibujos del primer mosaico se repiten idénticos en el segundo. Dibujarla una sola vez a 1280x720 es la primera ganancia del motor.

## Enfoque de la parte 1

1. Identificar cada par de shaders del partido omitiéndolo y mirando qué desaparece.
2. Dibujar césped y jugadores por un camino propio dentro del procesador de comandos Vulkan, elegido por el hash del shader, sobre objetivos normales de Vulkan.
3. Interruptor en el launcher para volver al camino emulado.

## Riesgos conocidos

- Mientras una pasada mezcle dibujos propios y emulados habrá que copiar entre ambos; la mejora puede no notarse hasta que la pasada principal entera sea propia.
- Este camino sigue leyendo los comandos de la GPU de la consola. Skate 3 engancha las funciones del juego y evita también ese coste.
- En PC (llvmpipe) los jugadores se ven mal; su validación solo vale en el equipo.

## Mosaicos (predicated tiling): dónde se decide

Medido con un depurador sobre la compilación de PC:

| Función / dato | Qué es |
|---|---|
| sub_822A7980 | Envoltorio del juego para empezar los mosaicos: r3 = número, r4 = rectángulos. Con 1 o menos no hay mosaicos |
| sub_822EE998 | BeginTiling de D3D (número 2 en el partido) |
| sub_822EE828 | SetPredication (máscara de mosaico) |
| sub_822ED748 | Resolve (rectángulo de origen en r5, textura en r6, punto de destino en r7) |
| 0x833D80F0 | Tabla {0,0,640,720} {640,0,1280,720} |
| 0x833D933C | Rectángulo completo {0,0,1280,720} |

Para dibujar una sola vez hay que pasar a un mosaico y quitar el MSAA 2x: con él, color y profundidad a 1280x720 no caben en los 10 MB de EDRAM. Pendiente: localizar dónde se crean las superficies y probar el resultado.

## Dibujar una vez con MSAA 2x: datos medidos y diseño

Cuadro grabado con registros (PC):

| | Mosaico 0 | Mosaico 1 |
|---|---|---|
| bin_select | 0x3 | 0xc |
| Superficie | pitch 640, MSAA 2x, color base 736, profundidad base 0 | igual |
| Desplazamiento de ventana | 0 | x = -640 |
| Tras dibujar | resolve de color y de profundidad con borrado | igual, a la mitad derecha |

Pitch 1280 no cabe en la EDRAM emulada (2 x 1440 mosaicos > 2048), así que P13VK usa imágenes propias:

1. En el mosaico 0, dibujar en color y profundidad de 1280x720 MSAA 2x (viewport y scissor a 1280), incluyendo los dibujos cuya máscara solo cubre el mosaico 1.
2. Antes de cada resolve, copiar la mitad correspondiente a la superficie de 640 del emulador; la entrega al postproceso no cambia.
3. En el mosaico 1, no dibujar.

Riesgo a comprobar: paquetes de estado con predicado propios de un solo mosaico.

## Repetir un cuadro en PC (`tools/pc-frame-replay.patch`)

Herramienta solo para PC: graba un cuadro del juego y lo repite en bucle, para comparar P13VK
contra la imagen de referencia sin navegar de nuevo hasta el partido. No va en `patches/` (no entra
en el APK). Se aplica sobre el SDK ya parcheado.

- Grabar: `P13_CAPTURE=cuadro.p13` + `--gpu.xenos.readback_resolve=full`; `touch /tmp/p13capture` en la escena.
- Repetir: `P13_REPLAY=cuadro.p13` + el mismo flag. En el quinto cuadro detiene los hilos del juego,
  restaura memoria y registros y repite los paquetes PM4; registra el tiempo cada 10 cuadros.
- El archivo contiene memoria del juego: nunca se sube al repo público.

Comprobado: el título y un cuadro 3D (jugadores, césped, tribunas) se ven como en el juego, y tres
capturas de pantalla de la repetición del cuadro 3D son idénticas píxel a píxel.

## Paso único (`tools/p13-single-pass.patch`, activo con `P13_SINGLE=1`)

Se aplica en PC encima de `pc-frame-replay.patch`. Aún no está en `patches/`.

- El tile izquierdo se dibuja en imágenes de 1280 de ancho (2x MSAA); el derecho no se dibuja.
- Antes de cada resolve se copia la mitad correspondiente a los destinos de 640, y la entrega al
  juego no cambia.
- Comprobado en el cuadro 3D grabado (presentación previa al partido): imagen idéntica píxel a píxel.
- Medición repetida (dos corridas por modo): CPU del hilo gráfico 20,9 / 20,4 ms sin parche y
  21,1 / 20,8 ms con él. Sin las copias: ~870 ms frente a ~815 ms (imagen incorrecta, solo para medir).
- En PC (llvmpipe, render por CPU) es más lento: ~1,1 s por cuadro frente a ~0,9 s. Sospecha, sin
  medir por separado: las copias MSAA de carga y guardado. Falta quitarlas y medir en el 865.
- Sin comprobar: un cuadro de juego en movimiento, donde los dos tiles no dibujan lo mismo.

## Sin emulación de la GPU (decisión del usuario, 2026-12-30)

El motor sustituye las llamadas Direct3D del juego por Vulkan; no lee los comandos de la GPU de la
consola. No se publican APK intermedios: solo cuando haya una mejora real que probar.

### Funciones de dibujo (interceptadas en PC con REX_HOOK_RAW; r3 = dispositivo D3D)

| Función | Identificación | Argumentos observados | Base |
|---|---|---|---|
| sub_822F07B0 | DrawVertices | r4 primitiva, r5 primer vértice, r6 nº de vértices | argumentos en ejecución |
| sub_822F0BC8 | DrawIndexedVertices | r4 primitiva, r5 vértice base, r6 primer índice, r7 nº de índices | argumentos en ejecución |
| sub_822F02F0 | probable BeginVertices | r4 primitiva, r5 nº de vértices, r6 paso en bytes | argumentos; falta confirmar el valor devuelto |
| sub_822ED748 | Resolve | ver arriba | medido antes |
| sub_822EE998 | BeginTiling | ver arriba | medido antes |
| sub_822EE828 | SetPredication | ver arriba | medido antes |
| sub_822F20C0 | Swap | | único llamador de la función que escribe XE_SWAP |

El rango 0x822D0000-0x82310000 tiene además funciones internas que escriben comandos (borrados,
carga de shaders, fences). Falta identificar las que fijan estado: texturas, shaders, flujos de
vértices, índices, constantes y estados de dibujo.

## Estado de la GPU: se lee del dispositivo Direct3D (verificado en PC)

No hace falta interceptar cada función de estado: el juego guarda una copia de
los registros en su estructura de dispositivo (r3 de las funciones de dibujo).
Desplazamientos (bytes) → registro Xenos, sacados del código que los emite
(sub_822F07B0 y sub_822F44B8, 822F4120, 822F4360, 822F41E0):

| Dispositivo | Registro | Cantidad | Contenido |
|---|---|---|---|
| 1152 | 0x4800 | 192 | constantes fetch (texturas y vértices) |
| 1920 | 0x4000 | 1024 | constantes del vertex shader |
| 6016 | 0x4400 | 1024 | constantes del pixel shader |
| 10112 | 0x4900 | 40 | constantes bool y loop |
| 10272 | 0x2388 | 24 | |
| 10368 | 0x2000 | 16 | |
| 10444 | 0x2100 | 21 | |
| 10528 | 0x2180 | 5 | |
| 10548 | 0x2200 | 12 | |
| 10596 | 0x2280 | 21 | |
| 10680 | 0x2300 | 38 | |
| 10832 | 0x2380 | 8 | |

Otros campos: 12816 superficies de color (4), 12832 profundidad, 12836 streams
de vértices, 12904 strides, 13068 vertex shader, 13072 pixel shader.

Verificación (partido, comparando con los registros que recibe la GPU emulada):
en los dibujos del juego (sin listas de rectángulos ni de puntos) 2409 de 2425
registros coinciden en el 100 %. No coinciden: c252–c255 del pixel shader y
0x48BE, 0x2102, 0x2319 (causa sin confirmar; los escribe otra ruta).
Los dibujos de rectángulos y de un punto que no pasan por las tres funciones
interceptadas (limpiezas, resoluciones y similares) faltan por cubrir.
La prueba comprueba que cada valor aparece entre los leídos por el motor, no el
orden dibujo por dibujo.

## Shaders desde el motor y verificación en el campo (PC)

La verificación anterior (99 %) no sirve como prueba «en partido»: la segunda
captura con el mismo guion cayó en la pantalla de carga. Repetida con el césped
y las gradas en pantalla (imagen comprobada):

- Shader de píxeles en dispositivo+13068: `rec = obj + *(obj+64)`,
  dirección `*(obj+24) + *(rec+40)`, tamaño en bytes `*(rec+44)`.
- Shader de vértices en dispositivo+13072: para la variante i (0 o 1),
  `rec = obj + *(obj+896+8*i)`, dirección `*(rec+872) + *(obj+32)`,
  tamaño `*(rec+876)`.
- XXH3-64 de esos bytes = hash del emulador. PS reconocidos 100 % de los
  dibujos, VS 95,9 %. Césped: 210 dibujos en el motor, 420 en el emulador
  (una vez por mosaico).
- Constantes c252–c255 (VS y PS) no están en la copia del dispositivo: se
  cargan con el shader (causa probable: literales del shader, sin confirmar).
- Sin contarlas, 3309 de 6360 dibujos del emulador (68,3 % del total) tienen un
  dibujo del motor con los mismos 2393 registros. Césped: 336 de 420. En los
  84 restantes difieren constantes del vertex shader (probable desfase de
  fotograma entre las dos capturas, sin confirmar).
- 1516 dibujos del emulador no tienen pareja: rectángulos, puntos y algunas
  tiras de triángulos (primitiva 6) que no pasan por las funciones
  interceptadas o quedan fuera de la ventana capturada.

## Qué copias EDRAM sobran (medido en PC, repetición de cuadro)

Interruptor temporal en `PerformTransfersAndResolveClears`:

| Cuadro | Sin cambios | Sin copias de color | Imagen |
|---|---|---|---|
| alineación 3D | 686 ms | 604 ms | 0 píxeles distintos |
| título | 119 ms | 101 ms | 0 píxeles distintos |

Sin copias de profundidad la imagen se rompe (244 151 píxeles distintos en la
alineación): son necesarias. Faltan por probar partido jugado, repeticiones y
menús. Tiempo en llvmpipe: no predice el del Adreno, donde el 88 % del relleno
copiado en el cuadro capturado eran bits de stencil (profundidad), así que se
espera una ganancia pequeña allí. Sin medir en el dispositivo.

## Césped: lo que el motor propio tiene que darle a la GPU

Objetivo (decisión del usuario): juego → funciones Direct3D → motor propio →
Vulkan, sin intérprete de comandos ni EDRAM emulada. Solo se traducen shaders y
texturas, porque la Adreno no entiende los formatos de Xbox 360.

- Un stream de vértices (vf0), 40 bytes por vértice: posición (3 float) en el
  desplazamiento 0, dos coordenadas de textura (2 float) en 24 y en 32.
- Constantes de vértices: c16–c22 (matrices) y c176–c180.
- Dos texturas 2D (tf0 y tf1).
- Constantes de píxeles: c6, c7 y c255 (literal del shader).

## Primer dibujo del motor propio: el césped (PC, fuera del juego)

`tools/p13vk/grass_offline.cpp` dibuja el césped de un cuadro capturado solo
con Vulkan (llvmpipe): 660 vértices, 3630 índices, dos texturas DXT1 lineales
usadas como BC1, matrices y constantes del juego. Los shaders GLSL escritos a
partir del microcódigo y los datos capturados no van en este repo.

- La geometría y las líneas coinciden a la vista con el cuadro del emulador.
- El color NO coincide (el nuestro es más oscuro y nítido). Falta aislar la
  salida del emulador para ese dibujo y comparar; causa sin confirmar
  (postproceso o rampa de gamma).
- MSAA 4x (llvmpipe no ofrece 2x), niveles de mip 0–5.
- Los datos se capturaron desde el emulador; falta leerlos en vivo desde las
  funciones Direct3D.

## Césped: comparación antes del postproceso (PC, llvmpipe)

Referencia: primera copia (resolve) de color del cuadro en el emulador, antes del postproceso.

- Con anisotropía 4x en el dibujo propio: diferencia media ~4,3 niveles (zona central 210x140).
- Sin anisotropía: zona central 210x300, 62,9 % de píxeles idénticos, 94,6 % a 1 nivel o menos, media 1,08.
- Franja izquierda 40x140: media 3,5 niveles; causa sin ver.
- El juego pide anisotropía 4:1 y el ajuste del emulador también es 4x, pero su salida en este PC coincide con «sin anisotropía»; causa sin comprobar. En el Adreno el motor propio debe usar 4:1.
- La mayor parte de la diferencia vista antes (imagen final) es el postproceso.

## Césped: datos en vivo desde la función de dibujo (PC)

Enganche temporal en sub_822F0BC8 (r4 primitiva, r6 primer índice, r7 número de índices), comparado en la misma sesión con lo que recibe el emulador.

- 180 de 180 dibujos del juego idénticos en índices, vértices, constantes (c16–c22, c176–c180; PS c6–c7) y fetch de texturas.
- El emulador registra el doble (359): dibuja cada uno dos veces por el tiling.
- En la muestra, índices, vértices y constantes no cambiaron (3 estados de textura): falta probar con cámara en movimiento.
- Búfer de índices: `*(dev+12812)`; dirección en `+24`.
- Direcciones guest: usar `REX_PHYS_HOST_OFFSET`; en Linux no se suma 0x1000 en 0xE0000000.
- Cada estadio tiene su malla de césped (3630 índices en una, 3585 en otra).
