// pes2013 - ReXGlue Recompiled Project

#include <cstdlib>

#ifdef __ANDROID__
#include <dirent.h>
#include <unistd.h>

#include <chrono>
#include <cstdio>
#include <cstring>
#include <map>
#include <string>
#include <thread>
#endif

#include <rex/app/title_app.h>
#include <rex/settings_registry.h>

#include "generated/default/pes2013_init.h"

#ifdef __ANDROID__
namespace {

// Every 10 s, writes the CPU share of each thread that used more than 2% of a core, so a test on
// the device says where the time and the heat go.
void LogThreadCpu() {
  FILE* out = std::fopen("/storage/emulated/0/PES2013Recomp/logs/cpu.txt", "w");
  if (!out) {
    return;
  }
  const double tick_hz = static_cast<double>(sysconf(_SC_CLK_TCK));
  std::map<std::string, unsigned long> previous;
  for (int seconds = 0;; seconds += 10) {
    DIR* tasks = opendir("/proc/self/task");
    if (!tasks) {
      break;
    }
    std::fprintf(out, "t=%ds", seconds);
    while (const dirent* entry = readdir(tasks)) {
      // ".." is /proc/self, whose stat adds up every thread.
      if (std::strcmp(entry->d_name, ".") == 0) {
        continue;
      }
      char path[300];
      std::snprintf(path, sizeof(path), "/proc/self/task/%s/stat", entry->d_name);
      FILE* stat = std::fopen(path, "r");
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
      if (last != previous.end()) {
        const double percent = (user + system - last->second) * 10.0 / tick_hz;
        if (percent > 2.0) {
          const bool total = std::strcmp(entry->d_name, "..") == 0;
          std::fprintf(out, " | %.*s %.0f%%", total ? 5 : static_cast<int>(close - open - 1),
                       total ? "TOTAL" : open + 1, percent);
        }
      }
      previous[id] = user + system;
    }
    closedir(tasks);
    std::fputc('\n', out);
    std::fflush(out);
    std::this_thread::sleep_for(std::chrono::seconds(10));
  }
  std::fclose(out);
}

}  // namespace
#endif

class Pes2013App : public rex::app::TitleApp {
 public:
  Pes2013App() : TitleApp("pes2013", GetRecompiledModule()) {}

#ifdef __ANDROID__
 protected:
  // Android starts the app with no command line: the game files and the optional settings file
  // live in a shared folder.
  rex::Result<void> OnConfigure(rex::SettingsRegistry& settings) override {
    // The app may read its own system log: it keeps the abort message of an earlier crash.
    // The measurements of the previous launch are kept: opening the game again does not lose them.
    std::rename("/storage/emulated/0/PES2013Recomp/logs/cpu.txt",
                "/storage/emulated/0/PES2013Recomp/logs/cpu_anterior.txt");
    std::rename("/storage/emulated/0/PES2013Recomp/logs/perf.csv",
                "/storage/emulated/0/PES2013Recomp/logs/perf_anterior.csv");
    std::system(
        "mkdir -p /storage/emulated/0/PES2013Recomp/logs && "
        "logcat -d -v threadtime -t 4000 > /storage/emulated/0/PES2013Recomp/logs/logcat.txt 2>&1");
    const auto set = [&](const char* name, const char* value) {
      return settings.SetText(rex::SettingLayer::kTitle, name, value);
    };
    REX_TRY_VOID(set("title.game_root", "/storage/emulated/0/PES2013Recomp"));
    // Saves and installed DLC stay beside the game, not inside Android/data.
    REX_TRY_VOID(set("app.user_root", "/storage/emulated/0/PES2013Recomp/user"));
    REX_TRY_VOID(set("app.log_root", "/storage/emulated/0/PES2013Recomp/logs"));
    REX_TRY_VOID(set("app.config_file", "/storage/emulated/0/PES2013Recomp/pes2013.toml"));
    // The game builds textures on the GPU that its CPU then reads back: without the copy the
    // players are invisible. "fast" is the full copy that works on the device; the on-demand one
    // ("lazy", patches/lazy-readback.patch) stays as a launcher option.
    REX_TRY_VOID(set("gpu.xenos.readback_resolve", "fast"));
    // Spanish unless the launcher says otherwise (XLanguage 5).
    REX_TRY_VOID(set("kernel.user_language", "5"));
    std::thread(LogThreadCpu).detach();
    return TitleApp::OnConfigure(settings);
  }
#endif
};

REX_TITLE_APP(Pes2013App)
