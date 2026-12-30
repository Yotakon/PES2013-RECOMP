// pes2013 - ReXGlue Recompiled Project

#include <chrono>
#include <thread>

#include "generated/default/pes2013_funcs.h"

// sub_822EA840 is the guest's Direct3D "still waiting for the GPU?" check. Its six callers spin on
// it until a fence or a ring buffer position moves, pausing only with db16cyc, which costs nothing
// here: the waiting thread takes a whole core (perf on the menus: 98% of the main thread). Sleeping
// before each check changes when the guest looks, not what it computes.
REX_EXTERN(__imp__sub_822EA840);

REX_HOOK_RAW(sub_822EA840) {
  std::this_thread::sleep_for(std::chrono::microseconds(50));
  __imp__sub_822EA840(ctx, base);
}

// sub_82480040, run by the guest's gameThread, paces itself by calling Sleep(0) and reading the
// timer until its frame period has passed. Sleep(0) only yields, so the thread takes a core while it
// waits (PC, in a match: 84% of its samples were in this loop). 0x82480154 is the return address of
// that one call. Sleeping there changes when the guest reads the timer, not what it computes.
REX_EXTERN(__imp__sub_82A49690);

REX_HOOK_RAW(sub_82A49690) {
  if (ctx.lr == 0x82480154 && ctx.r3.u32 == 0) {
    std::this_thread::sleep_for(std::chrono::microseconds(200));
  }
  __imp__sub_82A49690(ctx, base);
}
