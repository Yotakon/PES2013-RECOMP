/**
 * pes2013 - which thread uses the CPU, and in which function
 */
#pragma once

#include <dirent.h>
#include <dlfcn.h>
#include <signal.h>
#include <sys/syscall.h>
#include <unistd.h>
#include <unwind.h>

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

inline void SampleHandler(int) {
  g_frame_count = 0;
  _Unwind_Backtrace(
      [](_Unwind_Context* context, void*) {
        if (g_frame_count == kMaxFrames) {
          return _URC_END_OF_STACK;
        }
        g_frames[g_frame_count++] = _Unwind_GetIP(context);
        return _URC_NO_REASON;
      },
      nullptr);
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
inline void Run(const char* path) {
  FILE* out = std::fopen(path, "w");
  if (!out) {
    return;
  }
  struct sigaction action {};
  action.sa_handler = SampleHandler;
  action.sa_flags = SA_RESTART;
  sigaction(SampleSignal(), &action, nullptr);
  const double tick_hz = static_cast<double>(sysconf(_SC_CLK_TCK));
  std::map<std::string, unsigned long> previous;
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
          WriteStack(out, std::atoi(id.c_str()));
        }
      }
      previous[id] = user + system;
    }
    closedir(tasks);
    std::fflush(out);
    period = seconds < 60 ? 2 : 10;
    std::this_thread::sleep_for(std::chrono::seconds(period));
  }
  std::fclose(out);
}

}  // namespace cpulog
