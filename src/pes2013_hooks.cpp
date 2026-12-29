// pes2013 - ReXGlue Recompiled Project

#include <chrono>
#include <thread>

#include "generated/default/pes2013_funcs.h"

// sub_822EA8F8 is the guest's Direct3D "still waiting for the GPU?" check. Its six callers spin on
// it until a fence or a ring buffer position moves, pausing only with db16cyc, which costs nothing
// here: the waiting thread takes a whole core (perf on the menus: 98% of the main thread). Sleeping
// before each check changes when the guest looks, not what it computes.
REX_EXTERN(__imp__sub_822EA8F8);

REX_HOOK_RAW(sub_822EA8F8) {
  std::this_thread::sleep_for(std::chrono::microseconds(50));
  __imp__sub_822EA8F8(ctx, base);
}
