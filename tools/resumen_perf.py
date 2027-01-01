#!/usr/bin/env python3
"""Resumen de logs/partido.csv o logs/perf.csv de PES 2013 Recomp por bloques.

Uso:
  python3 tools/resumen_perf.py partido.csv [--bloque 120] [--inicio 60] [--fin N]

Imprime medianas de cada bloque para comparar experimentos A/B. Acepta las
columnas de partido.csv (wall_ms, readback_copies, ...) y las de perf.csv
(frame_time_us, gpu_busy_us, resolve_copies, ...). --inicio descarta cuadros de
calentamiento; sin --bloque resume todo el rango indicado.
"""
import argparse
import csv
import statistics
import sys


def col(row, names, default=0.0):
    for name in names:
        if name in row and row[name] not in ("", None):
            try:
                return float(row[name])
            except ValueError:
                pass
    return default


def med(rows, names, scale=1.0):
    values = [col(r, names) * scale for r in rows]
    return statistics.median(values) if values else 0.0


def ms(rows, ms_name, us_name):
    if ms_name in rows[0]:
        return med(rows, [ms_name])
    return med(rows, [us_name], 0.001)


def summary(rows, label):
    wall = med(rows, ["wall_ms", "frame_us"], 1.0)
    if "frame_us" in rows[0] and "wall_ms" not in rows[0]:
        wall = med(rows, ["frame_us"], 0.001)
    frame_time = med(rows, ["frame_time_us"])
    fps = 1e6 / frame_time if frame_time else (1000.0 / wall if wall else 0.0)
    gpu = med(rows, ["gpu_ms", "gpu_busy_us"], 1.0)
    if "gpu_busy_us" in rows[0] and "gpu_ms" not in rows[0]:
        gpu = med(rows, ["gpu_busy_us"], 0.001)
    parts = [
        ("wall_ms", wall), ("gpu_ms", gpu),
        ("draw", med(rows, ["draw_ms", "gpu_draw_us"], 0.001)),
        ("edram", med(rows, ["edram_ms", "gpu_edram_transfer_us"], 0.001)),
        ("resolve", med(rows, ["resolve_ms", "gpu_resolve_us"], 0.001)),
        ("texture", med(rows, ["texture_ms", "gpu_texture_us"], 0.001)),
        ("upload", med(rows, ["upload_ms", "gpu_upload_us"], 0.001)),
        ("swap", med(rows, ["swap_ms", "gpu_swap_us"], 0.001)),
        ("other", med(rows, ["other_ms", "gpu_other_us"], 0.001)),
        ("copies", med(rows, ["resolve_copies"])),
        ("rb_copies", med(rows, ["readback_copies"])),
        ("rb_KB", med(rows, ["readback_bytes"]) / 1024.0),
        ("rb_wait", ms(rows, "readback_wait_ms", "readback_wait_us")),
        ("rb_none", med(rows, ["readback_none"])),
        ("rb_prev", med(rows, ["readback_previous"])),
        ("frame_wait", ms(rows, "frame_await_ms", "frame_await_us")),
        ("gpu_wait", ms(rows, "gpu_wait_ms", "gpu_wait_us")),
        ("stalls", med(rows, ["cmd_stalls", "command_buffer_stalls"])),
        ("draws", med(rows, ["draw_calls"])),
        ("passes", med(rows, ["render_passes", "render_passes_begun"])),
        ("subs", med(rows, ["submissions", "gpu_submissions"])),
        ("ph_draws", med(rows, ["placeholder_draws", "async_placeholder_draws_skipped"])),
        ("skip_frm", med(rows, ["skipped_frames", "frames_skipped_incomplete"])),
        ("pipe_new", med(rows, ["pipelines_created", "pipelines_created_on_gpu_thread"])),
        ("pipe_crt", med(rows, ["pipeline_create_ms"])),
        ("pipe_awt", med(rows, ["pipeline_await_ms"])),
    ]
    print(f"{label}: n={len(rows)} fps={fps:.1f} " +
          " ".join(f"{k}={v:.1f}" for k, v in parts))


def main():
    ap = argparse.ArgumentParser(description=__doc__,
                                 formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("csv", help="partido.csv o perf.csv")
    ap.add_argument("--bloque", type=int, default=0,
                    help="cuadros por bloque (0: solo el rango completo)")
    ap.add_argument("--inicio", type=int, default=0, help="primer cuadro a resumir")
    ap.add_argument("--fin", type=int, default=-1, help="ultimo cuadro a resumir (-1: final)")
    args = ap.parse_args()
    try:
        with open(args.csv, newline="") as f:
            rows = list(csv.DictReader(f))
    except OSError as e:
        sys.exit(f"No se pudo leer {args.csv}: {e}")
    if not rows:
        sys.exit("CSV vacío")
    rows = rows[args.inicio:] if args.fin < 0 else rows[args.inicio:args.fin + 1]
    if not rows:
        sys.exit("Rango sin cuadros")
    if not args.bloque:
        summary(rows, f"cuadros {args.inicio}-{args.inicio + len(rows) - 1}")
        return
    for start in range(0, len(rows), args.bloque):
        block = rows[start:start + args.bloque]
        summary(block, f"cuadros {args.inicio + start}-{args.inicio + start + len(block) - 1}")


if __name__ == "__main__":
    main()
