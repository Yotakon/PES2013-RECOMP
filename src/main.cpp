// pes2013 - ReXGlue Recompiled Project

#include <cstdlib>

#ifdef __ANDROID__
#include <cstdio>
#include <thread>

#include "cpu_log.h"
#endif

#include <rex/app/title_app.h>
#include <rex/settings_registry.h>

#include "generated/default/pes2013_init.h"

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
    std::rename("/storage/emulated/0/PES2013Recomp/logs/passes.csv",
                "/storage/emulated/0/PES2013Recomp/logs/passes_anterior.csv");
    std::rename("/storage/emulated/0/PES2013Recomp/logs/partido.csv",
                "/storage/emulated/0/PES2013Recomp/logs/partido_anterior.csv");
    // Where the renderer writes the GPU time of each pass (patches/zzz-pass-timing.patch).
    setenv("P13_LOG_DIR", "/storage/emulated/0/PES2013Recomp/logs", 1);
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
    std::thread(cpulog::Run, "/storage/emulated/0/PES2013Recomp/logs/cpu.txt").detach();
    return TitleApp::OnConfigure(settings);
  }
#endif
};

REX_TITLE_APP(Pes2013App)
