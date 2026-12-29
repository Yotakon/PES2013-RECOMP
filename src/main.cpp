// pes2013 - ReXGlue Recompiled Project

#include <cstdlib>

#include <rex/app/title_app.h>
#include <rex/logging/log_category.h>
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
    settings_ = &settings;
    // The app may read its own system log: it keeps the abort message of an earlier crash.
    std::system(
        "mkdir -p /storage/emulated/0/PES2013/logs && "
        "logcat -d -v threadtime -t 4000 > /storage/emulated/0/PES2013/logs/logcat.txt 2>&1");
    const auto set = [&](const char* name, const char* value) {
      return settings.SetText(rex::SettingLayer::kTitle, name, value);
    };
    REX_TRY_VOID(set("title.game_root", "/storage/emulated/0/PES2013"));
    REX_TRY_VOID(set("app.log_root", "/storage/emulated/0/PES2013/logs"));
    REX_TRY_VOID(set("app.config_file", "/storage/emulated/0/PES2013/pes2013.toml"));
    return TitleApp::OnConfigure(settings);
  }

  // The GPU settings exist only once the modules are loaded.
  rex::Result<void> OnInit() override {
    REX_TRY_VOID(TitleApp::OnInit());
    // Show frames even while some pipelines are still being built, instead of a black screen.
    const char* name = "gpu.vulkan.async_skip_incomplete_frames";
    if (auto set = settings_->SetText(rex::SettingLayer::kTitle, name, "false"); !set) {
      REXLOG_WARN("{}", set.error().GetDescription());
    } else {
      REXLOG_INFO("{} = false", name);
    }
    // Diagnostic build: also copy resolved frames to guest memory so they can be inspected.
    if (auto set = settings_->SetText(rex::SettingLayer::kTitle, "gpu.vulkan.readback_resolve",
                                      "true");
        !set) {
      REXLOG_WARN("{}", set.error().GetDescription());
    }
    return rex::Ok();
  }

 private:
  rex::SettingsRegistry* settings_ = nullptr;
#endif
};

REX_TITLE_APP(Pes2013App)
