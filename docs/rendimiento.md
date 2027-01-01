# Rendimiento de PES 2013 Recomp (Adreno 650)

Medido con `Prueba de partido` (600 cuadros, APK 1.11, `logs/partido.csv`): tramo final 510-599
a 18,4 fps (54,4 ms), GPU 53,6 ms: `draw` 23,5 (pasada 640/1/736 ~15,5 ms), `edram` 14,3,
`resolve` 9,7, `texture` 5,0, `upload` 0,6; 17 copias/cuadro con 67,5 MB de readback, todas
`readback_previous`, y `readback_wait` 26,7 ms que coincide con `gpu_wait` 26,5 ms. El arranque
(cuadros 60-209) va a 8,6 fps (116,5 ms) con 75 copias/cuadro. `placeholder_draws` y
`skipped_frames` son 0 en todo el partido.

Base anterior en partido estable (3.200-5.099): ~10-11 fps, `frame_us` ~92 ms, GPU ~67 ms:
`gpu_draw_us` 43,8, `gpu_resolve_us` 10,0, `gpu_edram_transfer_us` 6,8, `gpu_texture_us` 5,3,
`gpu_upload_us` 1,2. De `gpu_draw_us`, 32 ms son la pasada principal de partido
(pitch 640, MSAA 2x, color base 736; dos mosaicos). `gameThread` va al 52% (1286 esperas/s) y el
hilo `GPU Commands` espera en `vkWaitForFences`: el límite es la GPU.

## Dónde está cada cosa (SDK ReXGlue 0.16.0 parcheado)

- **Copias / readback**: `VulkanCommandProcessor::IssueCopy` llama a
  `VulkanRenderTargetCache::Resolve`; con `gpu.xenos.readback_resolve=fast` (forzado en `src/main.cpp`)
  entra en `IssueCopyReadbackResolvePath`, copia con `CmdVkCopyBuffer` a `readback_buffers_` y decide
  la espera con `readback::PlanResolveRead` (`ReadbackResolveMode`: none/fast/some/full/lazy).
  `diag_copies`/`resolve_copies` cuentan llamadas a `IssueCopy`, no copias de fence.
  El launcher cambia `gpu.xenos.readback_resolve` entre `lazy` y `fast` (`Copia GPU a CPU`).
- **Fences, colas y frames en vuelo**: `VulkanCommandProcessor::kMaxFramesInFlight = 3`;
  `BeginSubmission` llama a `CheckSubmissionFenceAndDeviceLoss` con el último envío cerrado y espera
  allí con `vkWaitForFences`; `EndSubmission` envía con un `VkFence`. El presentador usa
  `VulkanPresenter::PaintContext::kSubmissionCount = 3` y elige modo con
  `ChooseVulkanPresentMode` (`present_policy.h`): con `gpu.vsync=true` (defecto) y mailbox permitido
  (`gpu.vulkan.allow_present_mode_mailbox=true`) usa mailbox. `gpu.vulkan.submit_on_primary_buffer_end=true`
  cierra envío al terminar cada búfer primario (`OnPrimaryBufferEnd`).
- **Pipelines / `skipped_draws`**: `gpu.xenos.async_shader_compilation=true` y
  `gpu.vulkan.async_skip_incomplete_frames=true`; `VulkanPipelineCache::ConfigurePipeline` crea un
  `is_placeholder` y encola en `creation_queue_`; `VulkanCommandProcessor::IssueDraw` omite el dibujo y
  suma `async_placeholder_draws_skipped`; `IssueSwap` omite presentar y suma
  `frames_skipped_incomplete`. `InitializeShaderStorage`, `OpenDriverCache`/`SaveDriverCache`
  (`patches/pipeline-driver-cache.patch`) y `AwaitPipelineCreation` son el precalentamiento/espera.
- **Resolución, frontbuffer y memoria**: `GraphicsSettings::resolution_scale_x/y` = 1; el frente es
  1280x720 y la superficie 1920x1080; `present_letterbox=true`, `swap_post_effect=none`.
  `VulkanSharedMemory::Initialize` usa `SharedMemory::kBufferSize = 512 MB`; con
  `gpu.vulkan.sparse_shared_memory=true` intenta sparse y, si el dispositivo no lo soporta, crea el
  búfer completo de 512 MB (`Vulkan sparse binding is not used...`). Es coste de inicio, no por cuadro.
- **Timestep/FPS**: `gpu.vsync=true`, `gpu.frame_limit=0`, `gpu.vblank_rate=0`; el hilo «GPU VSync»
  genera vblanks con `GetVblankIntervalTicks`/`DeliverVblanks` (`vblank_pacing.h`, tope
  `kMaxVblankCatchUp=4`) y `src/pes2013_hooks.cpp` añade esperas de 50 µs y 200 µs en
  `sub_822EA840` y `sub_82A49690`. No hay tope de FPS del host.

## Experimento A/B y métrica que debe bajar

Cada experimento: una opción por ejecución, `Prueba de partido (600 cuadros)` activada, mismo
procedimiento (entrar a un partido), comparar con `tools/resumen_perf.py logs/partido.csv --inicio 60`.

1. ~~`gpu.xenos.native_2x_msaa=false`~~ **descartado**: en `render_target_cache.cpp`,
   `native_2x_msaa=false` crea objetivos de 4x y usa una máscara de 2 muestras (4x emulado), no
   desactiva el MSAA. Medido en el dispositivo: la pasada 640/1/736 sigue en 15-31 ms (6,5-30,9 ms
   por bloque) y el rendimiento no mejora; se retira la opción del launcher.
2. `gpu.xenos.readback_resolve` `fast` frente a `lazy`/`some`: deben bajar `readback_wait_ms`,
   `readback_copies`, `readback_bytes` y `resolve_ms`; imagen idéntica y sin errores de textura.
3. `gpu.xenos.exact_write_invalidation=true`: deben bajar `textures_loaded` (hoy ~21,5/cuadro),
   `texture_load_bytes` (~34,7 MB/cuadro), `upload_ms` y `wall_ms`; comprobar coherencia visual.
4. `gpu.vulkan.submit_on_primary_buffer_end=false`: deben bajar `submissions` (hoy 6/cuadro),
   `frame_await_ms` y `gpu_wait_ms`; la imagen no cambia.
5. `gpu.vulkan.dynamic_rendering=false`: comparar `render_passes` (hoy 197), `draw_ms`, `other_ms`
   y `wall_ms`; solo válido si mejora y la imagen es igual.
6. `gpu.vulkan.async_shader_compilation=false` (frente a `async_skip_incomplete_frames=false`):
   `placeholder_draws` y `skipped_frames` deben ser 0 durante los 600 cuadros; en el régimen estable
   ya son 0, así que solo mide el arranque, no los FPS del partido.
7. Control de timestep: `gpu.vsync=false` no debe cambiar `wall_ms` si el límite es GPU; si baja,
   revisar `frame_await_ms`/`gpu_wait_ms`. No es una optimización para publicar (puede romper imagen).

## Instrumento añadido

`patches/zzzz-frame-diag.patch` añade a `perf.csv` los contadores `resolve_bytes`,
`readback_copies/bytes/wait_us`, `readback_none/written/previous`, `frame_await_calls/us`,
`pipeline_create_us` y `pipeline_await_us`. Con `logs/partido` presente (opción del launcher),
`P13EndFrame` escribe `logs/partido.csv`: 600 cuadros exactos desde el primer cuadro con la pasada
principal de partido (etiqueta 640/1/736), con esas métricas y las ya existentes.
`tools/resumen_perf.py` imprime medianas por bloques para comparar A/B.
