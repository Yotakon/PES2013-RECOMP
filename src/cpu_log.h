/**
 * pes2013 - which thread uses the CPU, and in which function
 */
#pragma once

#include <dirent.h>
#include <dlfcn.h>
#include <signal.h>
#include <sys/syscall.h>
#include <ucontext.h>
#include <unistd.h>

#include <atomic>
#include <chrono>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <map>
#include <string>
#include <thread>

namespace cpulog {

inline constexpr int kMaxFrames = 24;
inline uintptr_t g_frames[kMaxFrames];
inline int g_frame_count = 0;
inline std::atomic<bool> g_sampled{false};

// The engine takes the low real-time signals to suspend and wake its threads.
inline int SampleSignal() { return SIGRTMAX - 2; }

// Takes the interrupted instruction from the signal context and follows the frame pointers from
// there. The unwinder stops at code with no unwind tables, such as the vDSO.
inline void SampleHandler(int, siginfo_t*, void* raw) {
  const mcontext_t& context = static_cast<ucontext_t*>(raw)->uc_mcontext;
#if defined(__aarch64__)
  const uintptr_t pc = context.pc, fp = context.regs[29], sp = context.sp;
  const uintptr_t link = context.regs[30];
#else
  const uintptr_t pc = context.gregs[REG_RIP], fp = context.gregs[REG_RBP],
                  sp = context.gregs[REG_RSP];
  const uintptr_t link = 0;
#endif
  int count = 0;
  g_frames[count++] = pc;
  if (link) {
    g_frames[count++] = link;
  }
  // Each frame holds the previous frame pointer and the return address. Only addresses above the
  // stack pointer, growing and within a stack's size are read.
  uintptr_t frame = fp, floor = sp;
  while (count < kMaxFrames && frame >= floor && frame - sp < (1u << 20) && !(frame & 7)) {
    const uintptr_t* words = reinterpret_cast<const uintptr_t*>(frame);
    if (!words[1]) {
      break;
    }
    g_frames[count++] = words[1];
    floor = frame + 16;
    frame = words[0];
  }
  g_frame_count = count;
  g_sampled.store(true, std::memory_order_release);
}

// Writes where one thread is right now, as library+address for llvm-addr2line.
inline void WriteStack(FILE* out, int tid) {
  g_sampled.store(false, std::memory_order_release);
  if (syscall(SYS_tgkill, getpid(), tid, SampleSignal()) != 0) {
    return;
  }
  for (int wait = 0; wait < 100 && !g_sampled.load(std::memory_order_acquire); ++wait) {
    std::this_thread::sleep_for(std::chrono::milliseconds(1));
  }
  if (!g_sampled.load(std::memory_order_acquire)) {
    return;
  }
  for (int i = 0; i < g_frame_count; ++i) {
    Dl_info info{};
    if (!dladdr(reinterpret_cast<void*>(g_frames[i]), &info) || !info.dli_fname) {
      continue;
    }
    const char* slash = std::strrchr(info.dli_fname, '/');
    std::fprintf(out, "    %s+0x%zx %s\n", slash ? slash + 1 : info.dli_fname,
                 static_cast<size_t>(g_frames[i] - reinterpret_cast<uintptr_t>(info.dli_fbase)),
                 info.dli_sname ? info.dli_sname : "");
  }
}

// Writes the CPU share of each thread above 2% of a core, and the stack of each one above 50%:
// every 2 s during the first minute, to see the start, and every 10 s afterwards.
inline long VoluntarySwitches(int tid) {
  char path[64], line[128];
  std::snprintf(path, sizeof(path), "/proc/self/task/%d/status", tid);
  FILE* status = std::fopen(path, "r");
  long switches = -1;
  while (status && std::fgets(line, sizeof(line), status)) {
    if (std::sscanf(line, "voluntary_ctxt_switches: %ld", &switches) == 1) {
      break;
    }
  }
  if (status) {
    std::fclose(status);
  }
  return switches;
}

inline void Run(const char* path) {
  FILE* out = std::fopen(path, "w");
  if (!out) {
    return;
  }
  struct sigaction action {};
  action.sa_sigaction = SampleHandler;
  action.sa_flags = SA_RESTART | SA_SIGINFO;
  sigaction(SampleSignal(), &action, nullptr);
  const double tick_hz = static_cast<double>(sysconf(_SC_CLK_TCK));
  std::map<std::string, unsigned long> previous, previous_kernel;
  std::map<std::string, long> previous_switches;
  int period = 0;
  for (int seconds = 0;; seconds += period) {
    DIR* tasks = opendir("/proc/self/task");
    if (!tasks) {
      break;
    }
    std::fprintf(out, "t=%ds\n", seconds);
    while (const dirent* entry = readdir(tasks)) {
      // ".." is /proc/self, whose stat adds up every thread.
      if (std::strcmp(entry->d_name, ".") == 0) {
        continue;
      }
      char stat_path[300];
      std::snprintf(stat_path, sizeof(stat_path), "/proc/self/task/%s/stat", entry->d_name);
      FILE* stat = std::fopen(stat_path, "r");
      if (!stat) {
        continue;
      }
      char line[512] = {};
      std::fgets(line, sizeof(line), stat);
      std::fclose(stat);
      // "tid (name) state ...": utime and stime are the 14th and 15th fields.
      const char* open = std::strchr(line, '(');
      const char* close = std::strrchr(line, ')');
      unsigned long user = 0, system = 0;
      if (!open || !close ||
          std::sscanf(close + 1, " %*c %*d %*d %*d %*d %*d %*u %*u %*u %*u %*u %lu %lu", &user,
                      &system) != 2) {
        continue;
      }
      const std::string id = entry->d_name;
      const auto last = previous.find(id);
      if (last != previous.end() && period) {
        const double percent = (user + system - last->second) * 100.0 / (tick_hz * period);
        const bool total = id == "..";
        if (percent > 2.0) {
          std::fprintf(out, "  %.*s [%s] %.0f%%\n",
                       total ? 5 : static_cast<int>(close - open - 1), total ? "TOTAL" : open + 1,
                       id.c_str(), percent);
        }
        if (!total && percent > 50.0) {
          const int tid = std::atoi(id.c_str());
          const long switches = VoluntarySwitches(tid);
          const long before = previous_switches.count(id) ? previous_switches[id] : -1;
          std::fprintf(out, "    kernel %.0f%%, sleeps/s %ld\n",
                       (system - previous_kernel[id]) * 100.0 / (tick_hz * period),
                       before < 0 ? -1 : (switches - before) / period);
          previous_switches[id] = switches;
          WriteStack(out, tid);
        }
      }
      previous[id] = user + system;
      previous_kernel[id] = system;
    }
    closedir(tasks);
    std::fflush(out);
    period = seconds < 60 ? 2 : 10;
    std::this_thread::sleep_for(std::chrono::seconds(period));
  }
  std::fclose(out);
}

}  // namespace cpulog
