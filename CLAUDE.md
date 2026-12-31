# PES 2013 Recomp: instrucciones para Claude

## Architecture Context

This project is a PES 2013 recompilation with a custom Vulkan rendering engine on Android (starting from a single-pass render with 2x smoothing, removing the original double full-scene draw). Target hardware: Qualcomm Adreno 650 (Snapdragon 865/870, TBDR architecture), aiming for stable frame pacing without thermal throttling. Current code has NOT been tuned for mobile-specific constraints.

## Mandatory Adreno 650 Rules

1. **Protect the Single-Pass Gain & 2x Smoothing:** Keep 2x smoothing inside TBDR-friendly paths (subpasses / transient attachments when possible). Do not introduce full-screen extra copies or unrequested MSAA resolves across render passes. Downscale offscreen effects (shadows, bloom, DoF, blur) to half/quarter resolution before compositing.

2. **TBDR Memory Traffic:** Minimize VkRenderPass splits. Use VK_ATTACHMENT_LOAD_OP_DONT_CARE / CLEAR and STORE_OP_DONT_CARE for transient depth or intermediate buffers that do not feed the next frame.

3. **Texture & Bandwidth Discipline:** Favor hardware-compressed formats (ASTC or ETC2) with full mip chains over uncompressed RGBA8 in hot paths. Reduce dependent texture reads and overdraw on pitch, crowds, and overlays.

4. **CPU Recording & Buffers:** Sort draws by pipeline/atlas to cut vkCmdBindPipeline and vkCmdBindDescriptorSets calls; use vkCmdPushConstants for per-draw transforms/offsets. Use persistently mapped ring buffers (HOST_VISIBLE | HOST_COHERENT) with zero malloc/new, zero VkBuffer recreation, and zero VkDeviceWaitIdle inside the frame loop.

5. **Shader Precision (FP16):** Use mediump in fragment shaders for UVs, colors, normals, and lighting; keep highp strictly for positions, skinning matrices, and depth.

6. **Measure First:** Before refactoring a pass, separate CPU submission time, GMEM/DDR bandwidth, and fragment ALU/overdraw using lightweight timers or VkQueryPool timestamps.

## Estado actual (2026-12-30)

- Medir siempre antes y después; lo que no aporte en la medición no entra.
- Sin aproximaciones ni invenciones: una optimización debe conservar la imagen (comparación píxel a píxel) salvo que el usuario apruebe el cambio visual. Esto afecta a las reglas 3 (recomprimir texturas) y 5 (mediump).
- El paso único NO está en el APK: es un parche de PC en la rama `motor-nativo` (`tools/p13-single-pass.patch`, sobre `tools/pc-frame-replay.patch`; plan en `docs/motor-nativo.md`).
- Ese parche incumple hoy la regla 1: añade copias MSAA antes y después del paso.
- Medido en PC (llvmpipe, cuadro 3D de la presentación): ~800 ms por cuadro sin el parche y ~970 ms con él; CPU del hilo gráfico ~20,6 ms frente a ~21 ms (sin mejora). Sin medir en el Adreno 650.
- La 1.8 mide el tiempo de GPU por pasada (`patches/zzz-pass-timing.patch`, `logs/passes.csv`, opción «Prueba de píxeles»). Probado en PC; faltan los datos del Retroid. No elegir qué optimizar antes de tenerlos.
- Datos del Retroid (1.8, partido): ~40 ms por cuadro; copias EDRAM 8 ms, resoluciones 5,9, texturas 4; píxeles ~15 ms.
- La 1.9 (saltar redibujados de stencil) se retiró en la 1.10: en el Retroid las copias EDRAM bajaron de 8,0 a 5,8 ms en escenas no comparables, sin más FPS, y el usuario vio una textura cian al arrancar (causa sin confirmar). Probar el arranque además de un cuadro suelto antes de publicar.
- Decisión del usuario (2026-12-30): dejar de emular la GPU. El motor intercepta las funciones Direct3D del juego (inventario en `docs/motor-nativo.md`, rama `motor-nativo`). No publicar APK intermedios sin una mejora real.
