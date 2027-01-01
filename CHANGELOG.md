# Versiones

## 1.14

- Se retira la opción «MSAA 2x nativo»: desactivarla no quita MSAA, lo emula con 4x (máscara de 2 muestras) y no mejora el rendimiento.

## 1.13

- El menú del launcher hace scroll vertical con foco o arrastre cuando las filas no caben, y muestra una barra de posición.
- El orden de mandos configurado (`pad_map`) se aplica también al launcher: confirmar, atrás y direcciones, con las etiquetas de los botones en las pistas.

## 1.12

- Nueva opción «MSAA 2x nativo» en Configuraciones (activada por defecto) para comparar el coste de la pasada principal con y sin MSAA 2x nativo (`gpu.xenos.native_2x_msaa`).

## 1.11

- Instrumento de rendimiento: `logs/partido.csv` guarda 600 cuadros desde la primera pasada principal de partido con copias/lecturas, esperas de fences, resolución y creación de pipelines; nueva opción «Prueba de partido (600 cuadros)».
- `logs/perf.csv` añade contadores por cuadro de bytes de resolve/readback, esperas de readback y de fence de cuadro, y tiempo de creación/espera de pipelines.

## 1.10

- Se retira el cambio de la 1.9 en la copia de profundidad: no demostró más FPS en el dispositivo.

## 1.9

- Menos trabajo de GPU al copiar la profundidad: el stencil solo se redibuja donde puede no ser cero.

## 1.8

- El registro de rendimiento guarda cuánto tarda la GPU en cada pasada de dibujo (logs/passes.csv).
- Nueva opción "Prueba de píxeles" en Configuraciones (apagada por defecto): la imagen se oscurece unos segundos cada cierto tiempo para medir cuánto cuesta pintar los píxeles.

## 1.7

- Nueva pantalla "Controles" en Configuraciones para reasignar los botones del mando.
- Se quita la opción "Borrados aplazados": apenas mejoraba el rendimiento.

## 1.6

- Nueva opción "Borrados aplazados" en Configuraciones (apagada por defecto): la GPU hace menos pasadas de dibujo.

## 1.5

- El hilo del juego ya no ocupa un núcleo mientras espera el siguiente cuadro (menos calor y consumo).

## 1.4

- El hilo principal ya no ocupa un núcleo entero esperando eventos (menos calor y consumo).

## 1.3

- El registro de rendimiento separa el tiempo de GPU por tipo de trabajo (dibujo, EDRAM, copias, texturas, subida de datos, presentación)
- El registro de CPU muestra la función exacta, el tiempo en kernel y las pausas de cada hilo caliente.

## 1.2

- Corregido un cierre al nombrar los hilos del juego.
- El registro de CPU indica en qué función está cada hilo que más consume.

## 1.1

- Copia de GPU a CPU completa por defecto; la copia bajo demanda queda como opción.
- La barra de notificaciones se oculta al volver a la app y se muestra un momento al deslizar.
- Caché de shaders en disco para no compilarlos de nuevo en cada arranque.
- Registro de rendimiento activo; se conserva el del arranque anterior.

## 1.0

- Nombre de la app: PES 2013 Recomp.
- Menú principal: iniciar partido, configuraciones, editar (Data Packs), extras, créditos y salir; con botones Xbox y adaptado a pantallas anchas.
- Instalación de Data Packs (DLC) desde la carpeta `PES2013Recomp/dlc`.
- Carpeta única `PES2013Recomp` para juego, partidas, DLC y registros (se mueve lo que había).
- Copia de la GPU a la CPU bajo demanda: menos trabajo en el hilo gráfico.
- Registro de rendimiento por fotograma (CPU, hilo gráfico y GPU).
- Juego del disco de Brasil con la actualización 4 (Ver. 1.04).
- Idioma a elegir: español (por defecto) o portugués.
- Teclado propio en pantalla para escribir con mando o táctil.
- Datos del juego desde la ISO (se extraen) o desde una carpeta (se mueven a `PES2013Recomp`).
- La actualización 4 viene incluida en la app.

## 0.7 (build-12)
- Jugadores visibles.
- La espera a la GPU ya no ocupa un núcleo entero.
- Registro del uso de CPU por hilo en PES2013/logs/cpu.txt.

## 0.6 (build-11)
- Icono adaptable.

## 0.5 (build-10)
- Se retira el análisis de fotogramas que distorsionaba el rendimiento.

## 0.4 (build-7)
- Diagnóstico: valores exactos del fotograma.

## 0.3 (build-5)
- Diagnóstico: contadores de fotogramas y registro del sistema.

## 0.2 (build-4)
- Archivo de ajustes en PES2013/pes2013.toml.
- No se descartan fotogramas incompletos.

## 0.1 (build-2)
- Primer APK para Android 13+.
